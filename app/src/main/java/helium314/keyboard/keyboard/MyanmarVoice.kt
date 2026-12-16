// SPDX-License-Identifier: MIT AND GPL-3.0-only
package helium314.keyboard.keyboard

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.sqrt

object MyanmarVoiceEngine {
    private val lock = Any()
    private var opts: OrtSession.SessionOptions? = null
    private var session: OrtSession? = null
    private var vocab: HashMap<Int, String> = HashMap()

    fun ensureLoaded(ctx: Context) {
        if (session != null) return
        synchronized(lock) {
            if (session != null) return
            val app = ctx.applicationContext
            val model = SMBoardVoiceModelDownloader.modelFile(app)
            if (!SMBoardVoiceModelDownloader.isModelReady(app)) {
                // Dev builds may still bundle the model as an asset; release
                // builds download it once via SMBoardVoiceModelDownloader.
                val tmp = File(model.parentFile, "freococo.onnx.tmp")
                try {
                    app.assets.open("mspeech/freococo.onnx").use { inp ->
                        tmp.outputStream().use { out -> inp.copyTo(out, 65536) }
                    }
                } catch (_: Exception) {
                    tmp.delete()
                    throw IllegalStateException(
                        "Offline Voice Model မရှိသေးပါ — Settings > Translate & Voice AI မှာ Download လုပ်ပါ"
                    )
                }
                if (model.exists()) model.delete()
                tmp.renameTo(model)
            }
            val vJson = app.assets.open("mspeech/vocab.json").bufferedReader().use { it.readText() }
            val obj = JSONObject(vJson)
            val map = HashMap<Int, String>(obj.length())
            val it = obj.keys()
            while (it.hasNext()) { val k = it.next(); map[obj.getInt(k)] = k }
            vocab = map
            val o = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
            opts = o
            session = OrtEnvironment.getEnvironment().createSession(model.absolutePath, o)
        }
    }

    fun transcribe(ctx: Context, samples: FloatArray): String {
        if (samples.size < 7200) throw IllegalArgumentException("စကားသံ တိုလွန်းပါတယ်")
        ensureLoaded(ctx)
        synchronized(lock) {
            val s = session ?: throw IllegalStateException("အသံစနစ် ဖွင့်မရပါ")
            val env = OrtEnvironment.getEnvironment()
            val bb = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder())
            val fb = bb.asFloatBuffer().apply { put(samples); rewind() }
            val inp = OnnxTensor.createTensor(env, fb, longArrayOf(1L, samples.size.toLong()))
            try {
                val res = s.run(Collections.singletonMap("audio", inp), Collections.singleton("ids"))
                try {
                    val out = res.get(0) as OnnxTensor
                    val sb = StringBuilder()
                    var prev = -1L
                    val lb = out.longBuffer
                    if (lb != null) {
                        while (lb.hasRemaining()) {
                            val id = lb.get()
                            if (id != prev && id != 0L) vocab[id.toInt()]?.let { sb.append(if (id == 1L) "\uFFFD" else it) }
                            prev = id
                        }
                    } else {
                        val ib = out.intBuffer
                        while (ib != null && ib.hasRemaining()) {
                            val id = ib.get().toLong()
                            if (id != prev && id != 0L) vocab[id.toInt()]?.let { sb.append(if (id == 1L) "\uFFFD" else it) }
                            prev = id
                        }
                    }
                    return sb.toString()
                } finally { res.close() }
            } finally { inp.close() }
        }
    }

    fun release() = synchronized(lock) {
        runCatching { session?.close() }; session = null
        runCatching { opts?.close() }; opts = null
    }
}

object MyanmarVoiceController {
    private const val RATE = 16000
    /** Offline cap: segmentation transcribes as we go, so a long buffer is
     *  only ~7.7 MB of floats and segments are already done by stop time. */
    private const val MAX_SAMPLES_OFFLINE = RATE * 120
    /** Gemini is segmented like offline now, so the same long cap applies. */
    private const val MAX_SAMPLES_GEMINI = RATE * 120
    private const val MIN_TRANSCRIBE_SAMPLES = 7200 // 0.45 s, engine minimum
    /** Smart cleanup slower than this is discarded; basic text stays. */
    private const val SMART_TIMEOUT_MS = 15_000L
    private const val PRELOAD_COOLDOWN_MS = 60_000L
    private const val IDLE = 0; private const val REC = 1; private const val WORK = 2

    private val main = Handler(Looper.getMainLooper())
    /** Serial: segment transcriptions and the final assembly stay in order. */
    private val exec = Executors.newSingleThreadExecutor()
    /** Smart cleanup runs here so it never blocks ASR or insertion. */
    private val smartExec = Executors.newSingleThreadExecutor()
    private val recording = AtomicBoolean(false)
    private val manualStop = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)
    /** Incremented on start/cancel; stale segment results are discarded. */
    private val sessionGen = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var lastPreloadMs = 0L

    private var micRef: WeakReference<ImageButton>? = null
    private var txtRef: WeakReference<TextView>? = null
    private var imeRef: WeakReference<LatinIME>? = null
    private var baseColor: Int = 0xFFFFFFFF.toInt()
    private var uiState = IDLE
    private var uiMsg = ""
    private val clearTask = Runnable { setUi(IDLE, "") }

    fun attachViews(mic: ImageButton, status: TextView, color: Int) {
        micRef = WeakReference(mic); txtRef = WeakReference(status); baseColor = color
        applyUi()
        // Keyboard bottom bar is on screen: warm the models in background so
        // the first mic tap does not pay model-load latency.
        preload(mic.context)
    }

    /**
     * Warms the offline ASR model (and Gemma when enabled/ready) on the
     * executor. Safe to call repeatedly; throttled, never blocks UI, and
     * silently does nothing in Gemini mode or when models are absent.
     */
    @JvmStatic
    fun preload(ctx: Context) {
        val now = System.currentTimeMillis()
        if (now - lastPreloadMs < PRELOAD_COOLDOWN_MS) return
        lastPreloadMs = now
        val app = ctx.applicationContext
        exec.execute {
            if (SMBoardTranslateEngine.isGeminiAudioReady(app)) return@execute
            runCatching { MyanmarVoiceEngine.ensureLoaded(app) }
            if (SMBoardLocalAiEngine.isReadyAndEnabled(app)) {
                runCatching { SMBoardLocalAiEngine.ensureLoaded(app) }
            }
        }
    }

    fun isRecording(): Boolean = recording.get()

    @JvmStatic
    fun finishNow() {
        if (recording.get()) manualStop.set(true)
    }

    @JvmStatic
    fun toggle(ime: LatinIME) {
        if (recording.get()) { manualStop.set(true); return }
        if (busy.get()) return
        if (ContextCompat.checkSelfPermission(ime, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            try {
                ime.startActivity(Intent(ime, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                Toast.makeText(ime, "Settings > SM-Board > Permissions မှာ Microphone ဖွင့်ပေးပါ", Toast.LENGTH_LONG).show()
            }
            return
        }
        start(ime)
    }

    @JvmStatic
    fun cancelRecording() {
        if (recording.get() || busy.get()) {
            sessionGen.incrementAndGet()
            cancelled.set(true); manualStop.set(true); setUi(IDLE, "")
        }
        // Remove any interim composing text from the editor. Posted to
        // main, so a segment result racing the cancel either lands before
        // this (and is removed) or sees the bumped generation in
        // updateInterim and never reaches the editor.
        clearInterim()
        SMBoardVoiceBarHelper.dismiss()
    }

    /**
     * Shows the accumulated segment transcript in the voice bar and as
     * underlined composing text in the editor. The generation is rechecked
     * on the main thread so a result that raced a cancel/new session can
     * never resurrect interim text after it was cleared.
     */
    private fun updateInterim(gen: Int, preview: String) {
        if (preview.isEmpty()) return
        SMBoardVoiceBarHelper.updatePreviewText(preview)
        main.post {
            if (gen != sessionGen.get() || cancelled.get()) return@post
            imeRef?.get()?.setVoiceComposingText(preview)
        }
    }

    /** Removes interim composing text (cancel / error / no speech). */
    private fun clearInterim() {
        main.post { imeRef?.get()?.clearVoiceComposingText() }
    }

    @JvmStatic
    fun release() {
        cancelRecording()
        exec.execute { MyanmarVoiceEngine.release(); SMBoardLocalAiEngine.unload() }
    }

    @SuppressLint("MissingPermission")
    private fun start(ime: LatinIME) {
        val app = ime.applicationContext
        imeRef = WeakReference(ime)
        val gen = sessionGen.incrementAndGet()
        recording.set(true); manualStop.set(false); cancelled.set(false)
        // Drop any interim/orphan left by a previous session before this
        // session's first segment can set new composing text.
        clearInterim()
        setUi(REC, "● နားထောင်နေပါတယ်...")
        SMBoardVoiceBarHelper.showListeningBar(ime)
        val useGeminiAudio = SMBoardTranslateEngine.isGeminiAudioReady(app)
        if (!useGeminiAudio) preload(app)
        // Completed segment transcripts, in order. Written on [exec] only
        // (segment tasks + final assembly are serialized there).
        val segmentTexts = mutableListOf<String>()
        // Gemini segment results (raw + cleaned), in order, exec-only.
        val geminiRawTexts = mutableListOf<String>()
        val geminiCleanTexts = mutableListOf<String>()
        val segmentError = AtomicBoolean(false)

        // One Gemini segment: upload while recording continues, preview the
        // cleaned text, retry once on failure, then fall back to offline
        // ASR for just this segment so speech is never lost.
        fun transcribeGeminiSegment(audio: FloatArray): Pair<String, String> {
            val p = app.prefs()
            val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
            val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
            repeat(2) {
                val pair = SMBoardTranslateEngine.transcribeVoiceWithGemini(app, audio, basicOn, smartOn)
                if (pair != null && pair.second.isNotBlank()) {
                    val raw = SMBoardVoiceCleanup.fixBurmeseSpacing(pair.first.ifBlank { pair.second })
                    val clean = if (basicOn) SMBoardVoiceCleanup.cleanAfterGemini(app, pair.second) else raw
                    return raw to clean
                }
            }
            val raw = MyanmarVoiceEngine.transcribe(app, audio).trim()
            val clean = if (raw.isEmpty()) "" else if (basicOn) {
                SMBoardVoiceCleanup.cleanTextOffline(app, SMBoardVoiceCleanup.fixThoneVerbContext(raw))
            } else SMBoardVoiceCleanup.fixBurmeseSpacing(raw)
            return raw to clean
        }

        fun submitSegment(samples: FloatArray, seg: SMBoardVoiceSegmenter.Segment) {
            // Pad very short segments back into preceding audio so the
            // engine minimum length is met.
            val from = if (seg.end - seg.start < MIN_TRANSCRIBE_SAMPLES) {
                maxOf(0, seg.end - MIN_TRANSCRIBE_SAMPLES)
            } else seg.start
            val audio = samples.copyOfRange(from, seg.end)
            exec.execute {
                if (gen != sessionGen.get()) return@execute
                try {
                    if (useGeminiAudio) {
                        val (raw, clean) = transcribeGeminiSegment(audio)
                        if (gen != sessionGen.get()) return@execute
                        geminiRawTexts.add(raw); geminiCleanTexts.add(clean)
                        val preview = SMBoardVoiceCleanup.fixBurmeseSpacing(
                            geminiCleanTexts.filter { it.isNotEmpty() }.joinToString(" ")
                        )
                        updateInterim(gen, preview)
                        return@execute
                    }
                    val text = MyanmarVoiceEngine.transcribe(app, audio).trim()
                    if (gen != sessionGen.get()) return@execute
                    segmentTexts.add(text)
                    val preview = SMBoardVoiceCleanup.fixBurmeseSpacing(
                        segmentTexts.filter { it.isNotEmpty() }.joinToString(" ")
                    )
                    updateInterim(gen, preview)
                } catch (_: Throwable) {
                    segmentError.set(true)
                }
            }
        }

        Thread({
            val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) {
                recording.set(false)
                clearInterim()
                SMBoardVoiceBarHelper.dismiss()
                flash("Mic ဖွင့်၍ မရပါ")
                return@Thread
            }
            val bufBytes = maxOf(minBuf * 2, 4096)
            var rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufBytes)
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                rec = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufBytes)
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release(); recording.set(false)
                clearInterim()
                SMBoardVoiceBarHelper.dismiss()
                flash("Mic ဖွင့်၍ မရပါ")
                return@Thread
            }
            val maxSamples = if (useGeminiAudio) MAX_SAMPLES_GEMINI else MAX_SAMPLES_OFFLINE
            val samples = FloatArray(maxSamples)
            val chunk = ShortArray(1024)
            val segmenter = SMBoardVoiceSegmenter(RATE)
            var count = 0; var heard = false; var ticks = 0
            try {
                rec.startRecording()
                while (recording.get() && !manualStop.get() && !cancelled.get() && count < maxSamples) {
                    val n = rec.read(chunk, 0, min(chunk.size, maxSamples - count))
                    if (n <= 0) continue
                    var sum = 0.0
                    for (i in 0 until n) {
                        val f = chunk[i] / 32768f
                        samples[count + i] = f; sum += f * f
                    }
                    count += n; ticks++
                    val rms = sqrt(sum / n).toFloat()
                    // Both offline and Gemini use VAD segmentation:
                    // segments transcribe/upload while recording continues.
                    val update = segmenter.onChunk(rms, n, count)
                    heard = segmenter.heardSpeech
                    for (seg in update.flushed) submitSegment(samples, seg)
                    if (update.shouldAutoStop || update.noSpeechTimeout) break
                    if (ticks % 2 == 0) {
                        pulse(rms)
                        SMBoardVoiceBarHelper.updateWaveform(rms)
                    }
                }
            } finally {
                runCatching { rec.stop() }; runCatching { rec.release() }; recording.set(false)
            }
            if (cancelled.get() || gen != sessionGen.get()) {
                if (cancelled.get()) clearInterim()
                setUi(IDLE, "")
                SMBoardVoiceBarHelper.dismiss()
                return@Thread
            }
            if (!heard && !manualStop.get()) {
                clearInterim()
                SMBoardVoiceBarHelper.dismiss()
                flash("စကားသံ မကြားရပါ")
                return@Thread
            }
            val tail = segmenter.finish(count)
            if (useGeminiAudio && count < MIN_TRANSCRIBE_SAMPLES && geminiCleanTexts.isEmpty()) {
                clearInterim()
                SMBoardVoiceBarHelper.dismiss()
                flash("စကားသံ တိုလွန်းပါတယ်")
                return@Thread
            }
            busy.set(true)
            val workLabel = if (useGeminiAudio) "✦ Gemini AI..." else "စာပြောင်းနေပါတယ်..."
            setUi(WORK, workLabel)
            SMBoardVoiceBarHelper.showWorkingBar(workLabel)
            // Final assembly is queued on the same serial executor, so all
            // segment tasks submitted during recording finish first.
            exec.execute {
                try {
                    val p = app.prefs()
                    val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
                    val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
                    if (useGeminiAudio) {
                        // Only the tail segment is left; earlier segments
                        // were uploaded while recording.
                        if (tail != null) {
                            val from = if (tail.end - tail.start < MIN_TRANSCRIBE_SAMPLES) {
                                maxOf(0, tail.end - MIN_TRANSCRIBE_SAMPLES)
                            } else tail.start
                            try {
                                val (raw, clean) = transcribeGeminiSegment(samples.copyOfRange(from, tail.end))
                                geminiRawTexts.add(raw); geminiCleanTexts.add(clean)
                            } catch (t: Throwable) {
                                if (geminiCleanTexts.all { it.isEmpty() }) throw t
                                segmentError.set(true)
                            }
                        }
                        val rawText = SMBoardVoiceCleanup.fixBurmeseSpacing(
                            geminiRawTexts.filter { it.isNotEmpty() }.joinToString(" ")
                        )
                        val cleanedText = SMBoardVoiceCleanup.fixBurmeseSpacing(
                            geminiCleanTexts.filter { it.isNotEmpty() }.joinToString(" ")
                        )
                        insertResult(app, gen, rawText, cleanedText)
                        return@execute
                    }
                    // Offline: transcribe only the tail; earlier segments
                    // were already done while recording.
                    if (tail != null) {
                        val from = if (tail.end - tail.start < MIN_TRANSCRIBE_SAMPLES) {
                            maxOf(0, tail.end - MIN_TRANSCRIBE_SAMPLES)
                        } else tail.start
                        val tailAudio = samples.copyOfRange(from, tail.end)
                        val tailText = try {
                            MyanmarVoiceEngine.transcribe(app, tailAudio).trim()
                        } catch (t: Throwable) {
                            if (segmentTexts.all { it.isEmpty() }) throw t
                            segmentError.set(true)
                            ""
                        }
                        segmentTexts.add(tailText)
                    }
                    val rawText = SMBoardVoiceCleanup.fixBurmeseSpacing(
                        segmentTexts.filter { it.isNotEmpty() }.joinToString(" ")
                    )
                    if (rawText.isEmpty()) {
                        if (segmentError.get()) {
                            throw IllegalStateException("အသံစနစ် ဖွင့်မရပါ")
                        }
                        insertResult(app, gen, "", "")
                        return@execute
                    }
                    val preFixedRaw = SMBoardVoiceCleanup.fixThoneVerbContext(rawText)
                    // Basic (rule) cleanup is instant: insert now, never
                    // wait for Gemma.
                    // Clean up text off: raw transcript, no basic/smart.
                    val basicText = if (basicOn) {
                        SMBoardVoiceCleanup.cleanTextOffline(app, preFixedRaw)
                    } else rawText
                    insertResult(app, gen, rawText, basicText) { targetIme, showBar ->
                        if (basicOn && smartOn && basicText.isNotEmpty() &&
                            SMBoardLocalAiEngine.isReadyAndEnabled(app)
                        ) {
                            runSmartCleanupAsync(app, targetIme, rawText, preFixedRaw, basicText, showBar)
                        }
                    }
                } catch (t: Throwable) {
                    main.post {
                        busy.set(false)
                        if (gen == sessionGen.get() && !cancelled.get()) {
                            imeRef?.get()?.clearVoiceComposingText()
                            SMBoardVoiceBarHelper.dismiss()
                            // 90, not 44: the missing-model message must
                            // survive whole; the pill ellipsizes from the
                            // start, so its actionable tail stays visible.
                            flash(t.message?.take(90) ?: "အသံပြောင်းမရပါ")
                        }
                    }
                }
            }
        }, "smboard-mic").start()
    }

    /**
     * Inserts [text] on the main thread and shows the post-voice bar.
     * [afterInsert] runs right after insertion (used to kick off async
     * smart cleanup without blocking the insert).
     */
    private fun insertResult(
        app: Context,
        gen: Int,
        rawText: String,
        text: String,
        afterInsert: ((LatinIME, Boolean) -> Unit)? = null,
    ) {
        main.post {
            busy.set(false)
            if (gen != sessionGen.get() || cancelled.get()) return@post
            val targetIme = imeRef?.get()
            if (text.isEmpty()) {
                targetIme?.clearVoiceComposingText()
                SMBoardVoiceBarHelper.dismiss()
                flash("စကားသံ မကြားရပါ")
                return@post
            }
            // Replace the interim composing text with the final transcript
            // atomically; if interim was never shown (selection, password
            // field, cursor moved), fall back to the normal insertion.
            // Either way the final text is inserted exactly once, so the
            // post-voice undo stack and smart-cleanup suffix guard below
            // see the same editor state as before interim display existed.
            if (targetIme?.finishVoiceComposingText(text) != true) {
                targetIme?.onTextInput(text)
            }
            setUi(IDLE, "")
            val showBar = app.prefs()
                .getBoolean(Settings.PREF_VOICE_POST_BAR, Defaults.PREF_VOICE_POST_BAR)
            if (showBar && targetIme != null) {
                SMBoardVoiceBarHelper.showPostVoiceBar(targetIme, rawText, text)
            } else {
                SMBoardVoiceBarHelper.dismiss()
            }
            if (targetIme != null) afterInsert?.invoke(targetIme, showBar)
        }
    }

    /**
     * Gemma smart cleanup after insertion. Replaces the basic text only if
     * the editor still ends with exactly what we inserted (guard inside
     * [SMBoardVoiceBarHelper.applySmartReplacement]); slow or failed runs
     * silently keep the basic text.
     */
    private fun runSmartCleanupAsync(
        app: Context,
        ime: LatinIME,
        rawText: String,
        preFixedRaw: String,
        basicText: String,
        showBar: Boolean,
    ) {
        smartExec.execute {
            val startedMs = System.currentTimeMillis()
            val smartText = try {
                val gemmaOut = SMBoardLocalAiEngine.cleanWithGemma(app, preFixedRaw)
                if (gemmaOut.isNullOrBlank()) null
                else SMBoardVoiceCleanup.cleanAfterLocalAi(app, gemmaOut)
            } catch (_: Throwable) {
                null
            }
            if (smartText.isNullOrBlank() || smartText == basicText) return@execute
            if (System.currentTimeMillis() - startedMs > SMART_TIMEOUT_MS) return@execute
            main.post {
                SMBoardVoiceBarHelper.applySmartReplacement(
                    ime, basicText, smartText, rawText, showBar
                )
            }
        }
    }

    private fun pulse(rms: Float) = main.post {
        val m = micRef?.get() ?: return@post
        if (uiState != REC) return@post
        val s = 1f + min(0.26f, rms * 2.5f)
        m.scaleX = s; m.scaleY = s
    }

    private fun flash(msg: String) = main.post {
        setUi(IDLE, msg); main.removeCallbacks(clearTask); main.postDelayed(clearTask, 2300)
    }

    private fun setUi(state: Int, msg: String): Boolean = main.post {
        main.removeCallbacks(clearTask); uiState = state; uiMsg = msg; applyUi()
    }

    private fun applyUi() {
        val m = micRef?.get(); val t = txtRef?.get()
        val c = when (uiState) { REC -> 0xFFFF3B30.toInt(); WORK -> 0xFF0A84FF.toInt(); else -> baseColor }
        if (m != null) {
            m.imageTintList = ColorStateList.valueOf(c)
            m.alpha = if (uiState == IDLE) 0.85f else 1f
            if (uiState != REC) { m.scaleX = 1f; m.scaleY = 1f }
        }
        if (t != null) SMBoardUiHelper.applyVoicePill(t, IDLE, baseColor, if (uiState == IDLE) uiMsg else "")
    }
}

class VoicePermissionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 23) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 101)
        else finish()
    }
    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        val ok = res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED
        val msg = if (ok) "Microphone ရပါပြီ — 🎙️ ပြန်နှိပ်ပြီး ပြောပါ" else "Settings မှာ Microphone ခွင့်ပြုပေးပါ"
        Toast.makeText(this, msg, if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
        finish()
    }
}
