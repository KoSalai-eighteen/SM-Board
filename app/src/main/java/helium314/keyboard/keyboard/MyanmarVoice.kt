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
            val dir = File(app.filesDir, "mspeech").apply { mkdirs() }
            val model = File(dir, "freococo.onnx")
            if (!model.exists() || model.length() < 1_000_000L) {
                val tmp = File(dir, "freococo.onnx.tmp")
                try {
                    app.assets.open("mspeech/freococo.onnx").use { inp ->
                        tmp.outputStream().use { out -> inp.copyTo(out, 65536) }
                    }
                } catch (_: Exception) {
                    tmp.delete()
                    throw IllegalStateException("freococo.onnx မတွေ့ပါ")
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
    private const val MAX_SAMPLES = RATE * 30
    private const val VOICE_RMS = 0.008f
    private const val IDLE = 0; private const val REC = 1; private const val WORK = 2

    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val recording = AtomicBoolean(false)
    private val manualStop = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)
    private val previewBusy = AtomicBoolean(false)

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
            cancelled.set(true); manualStop.set(true); setUi(IDLE, "")
        }
        SMBoardVoiceBarHelper.dismiss()
    }

    @JvmStatic
    fun release() { cancelRecording(); exec.execute { MyanmarVoiceEngine.release(); SMBoardLocalAiEngine.unload() } }

    @SuppressLint("MissingPermission")
    private fun start(ime: LatinIME) {
        val app = ime.applicationContext
        imeRef = WeakReference(ime)
        recording.set(true); manualStop.set(false); cancelled.set(false)
        setUi(REC, "● နားထောင်နေပါတယ်...")
        SMBoardVoiceBarHelper.showListeningBar(ime)
        val useGeminiAudio = SMBoardTranslateEngine.isGeminiAudioReady(app)
        val useLocalAi = !useGeminiAudio && SMBoardLocalAiEngine.isReadyAndEnabled(app)
        if (!useGeminiAudio) {
            exec.execute {
                runCatching { MyanmarVoiceEngine.ensureLoaded(app) }
                if (useLocalAi) runCatching { SMBoardLocalAiEngine.ensureLoaded(app) }
            }
        }
        Thread({
            val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) {
                recording.set(false)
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
                SMBoardVoiceBarHelper.dismiss()
                flash("Mic ဖွင့်၍ မရပါ")
                return@Thread
            }
            val samples = FloatArray(MAX_SAMPLES)
            val chunk = ShortArray(1024)
            var count = 0; var heard = false; var sil = 0; var wait = 0; var ticks = 0
            try {
                rec.startRecording()
                while (recording.get() && !manualStop.get() && !cancelled.get() && count < MAX_SAMPLES) {
                    val n = rec.read(chunk, 0, min(chunk.size, MAX_SAMPLES - count))
                    if (n <= 0) continue
                    var sum = 0.0
                    for (i in 0 until n) {
                        val f = chunk[i] / 32768f
                        samples[count + i] = f; sum += f * f
                    }
                    count += n; ticks++
                    val rms = sqrt(sum / n).toFloat()
                    if (rms > VOICE_RMS) { heard = true; sil = 0 }
                    else if (heard) { sil += n; if (sil >= (RATE * (if (useGeminiAudio) 1.75f else 2.0f)).toInt()) break }
                    else { wait += n; if (wait >= RATE * 7) break }
                    if (ticks % 2 == 0) {
                        pulse(rms)
                        SMBoardVoiceBarHelper.updateWaveform(rms)
                    }
                }
            } finally {
                runCatching { rec.stop() }; runCatching { rec.release() }; recording.set(false)
            }
            if (cancelled.get()) {
                setUi(IDLE, "")
                SMBoardVoiceBarHelper.dismiss()
                return@Thread
            }
            if (!heard && !manualStop.get()) {
                SMBoardVoiceBarHelper.dismiss()
                flash("စကားသံ မကြားရပါ")
                return@Thread
            }
            if (count < 7200) {
                SMBoardVoiceBarHelper.dismiss()
                flash("စကားသံ တိုလွန်းပါတယ်")
                return@Thread
            }
            busy.set(true)
            val workLabel = when {
                useGeminiAudio -> "✦ Gemini AI..."
                useLocalAi -> "✦ Offline AI..."
                else -> "✨ Cleaning up..."
            }
            setUi(WORK, workLabel)
            SMBoardVoiceBarHelper.showWorkingBar(workLabel)
            val audio = samples.copyOf(count)
            exec.execute {
                try {
                    val p = app.prefs()
                    val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
                    val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
                    var rawText = ""
                    var cleanedText = ""
                    if (useGeminiAudio) {
                        val aiPair = SMBoardTranslateEngine.transcribeVoiceWithGemini(app, audio, basicOn, smartOn)
                        if (aiPair != null && aiPair.second.isNotBlank()) {
                            rawText = SMBoardVoiceCleanup.fixBurmeseSpacing(aiPair.first.ifBlank { aiPair.second })
                            cleanedText = SMBoardVoiceCleanup.cleanAfterGemini(app, aiPair.second)
                        }
                    }
                    if (cleanedText.isEmpty()) {
                        rawText = MyanmarVoiceEngine.transcribe(app, audio).trim()
                        if (rawText.isNotEmpty()) {
                            val preFixedRaw = SMBoardVoiceCleanup.fixThoneVerbContext(rawText)
                            val gemmaOut = if (smartOn && SMBoardLocalAiEngine.isReadyAndEnabled(app)) {
                                SMBoardLocalAiEngine.cleanWithGemma(app, preFixedRaw)
                            } else null
                            cleanedText = if (!gemmaOut.isNullOrBlank()) {
                                SMBoardVoiceCleanup.cleanAfterLocalAi(app, gemmaOut)
                            } else {
                                SMBoardVoiceCleanup.cleanTextOffline(app, preFixedRaw)
                            }
                        }
                    }
                    main.post {
                        busy.set(false)
                        if (!cancelled.get() && cleanedText.isNotEmpty()) {
                            val targetIme = imeRef?.get()
                            targetIme?.onTextInput(cleanedText)
                            setUi(IDLE, "")
                            val showBar = app.prefs().getBoolean(Settings.PREF_VOICE_POST_BAR, Defaults.PREF_VOICE_POST_BAR)
                            if (showBar && targetIme != null) {
                                SMBoardVoiceBarHelper.showPostVoiceBar(targetIme, rawText, cleanedText)
                            } else {
                                SMBoardVoiceBarHelper.dismiss()
                            }
                        } else if (!cancelled.get()) {
                            SMBoardVoiceBarHelper.dismiss()
                            flash("စကားသံ မကြားရပါ")
                        }
                    }
                } catch (t: Throwable) {
                    main.post {
                        busy.set(false)
                        SMBoardVoiceBarHelper.dismiss()
                        flash(t.message?.take(44) ?: "အသံပြောင်းမရပါ")
                    }
                }
            }
        }, "smboard-mic").start()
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
