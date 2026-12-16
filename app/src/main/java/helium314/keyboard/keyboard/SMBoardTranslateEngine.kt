// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.widget.Toast
import androidx.core.content.ContextCompat
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.sqrt

data class TranslatePair(
    val id: String,
    val srcCode: String,
    val tgtCode: String,
    val shortLabel: String,
    val fullLabel: String,
    val srcNameEn: String,
    val tgtNameEn: String,
)

data class TranslateResult(
    val sourceText: String,
    val translatedText: String,
    val targetLang: String,
    val engineTag: String,
)

object SMBoardTranslateEngine {
    const val ENGINE_FAST = "fast"
    const val ENGINE_GEMINI = "gemini"

    const val MODE_PREVIEW = "preview"
    const val MODE_AUTO = "auto"

    const val TONE_POLITE = "polite"
    const val TONE_CASUAL = "casual"

    const val MODEL_35_LITE = "gemini-3.5-flash-lite"
    const val MODEL_38_FLASH = "gemini-3.8-flash"
    const val MODEL_25_LITE = "gemini-2.5-flash-lite"

    val PAIRS = listOf(
        TranslatePair("my_th", "my", "th", "MY → TH", "မြန်မာ → ထိုင်း", "Burmese", "Thai"),
        TranslatePair("my_en", "my", "en", "MY → EN", "မြန်မာ → English", "Burmese", "English"),
        TranslatePair("my_ko", "my", "ko", "MY → KO", "မြန်မာ → ကိုရီးယား", "Burmese", "Korean"),
        TranslatePair("my_ja", "my", "ja", "MY → JA", "မြန်မာ → ဂျပန်", "Burmese", "Japanese"),
        TranslatePair("th_my", "th", "my", "TH → MY", "ထိုင်း → မြန်မာ", "Thai", "Burmese"),
        TranslatePair("en_my", "en", "my", "EN → MY", "English → မြန်မာ", "English", "Burmese"),
        TranslatePair("ko_my", "ko", "my", "KO → MY", "ကိုရီးယား → မြန်မာ", "Korean", "Burmese"),
        TranslatePair("ja_my", "ja", "my", "JA → MY", "ဂျပန် → မြန်မာ", "Japanese", "Burmese"),
        TranslatePair("my_zh", "my", "zh-CN", "MY → 中文", "မြန်မာ → တရုတ်", "Burmese", "Simplified Chinese"),
        TranslatePair("myanglish_my", "my-Latn", "my", "abc → မြန်မာ", "Myanglish → မြန်မာ (AI)", "Romanized Burmese (Myanglish)", "Burmese Unicode"),
        TranslatePair("myanglish_en", "my-Latn", "en", "abc → EN", "Myanglish → English", "Romanized Burmese (Myanglish)", "English"),
    )

    private const val RATE = 16000
    private const val MAX_SAMPLES = RATE * 18

    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val recording = AtomicBoolean(false)
    private val manualStop = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeakText: String? = null
    private var pendingSpeakLang: String? = null

    fun pairById(id: String?): TranslatePair =
        PAIRS.firstOrNull { it.id == id } ?: PAIRS[0]

    fun nextPair(currentId: String?): TranslatePair {
        val idx = PAIRS.indexOfFirst { it.id == currentId }
        return PAIRS[(idx + 1) % PAIRS.size]
    }

    fun reversePair(currentId: String?): TranslatePair = when (currentId) {
        "my_th" -> pairById("th_my")
        "th_my" -> pairById("my_th")
        "my_en" -> pairById("en_my")
        "en_my" -> pairById("my_en")
        "my_ko" -> pairById("ko_my")
        "ko_my" -> pairById("my_ko")
        "my_ja" -> pairById("ja_my")
        "ja_my" -> pairById("my_ja")
        // No EN → Myanglish pair exists, so swap stays on the Myanglish pair.
        "myanglish_my" -> pairById("myanglish_my")
        "myanglish_en" -> pairById("myanglish_en")
        else -> pairById("my_th")
    }

    fun isRecording(): Boolean = recording.get()
    fun isBusy(): Boolean = busy.get()

    fun stopOrCancel(cancel: Boolean) {
        if (cancel) cancelled.set(true)
        manualStop.set(true)
    }

    fun isMyanmarText(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u1000'..'\u109F') return true
        }
        return false
    }

    fun isThaiText(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u0E00'..'\u0E7F') return true
        }
        return false
    }

    private fun currentConfig(ctx: Context): Triple<String, String, String> {
        val p = ctx.prefs()
        val eng = p.getString(Settings.PREF_TRANS_ENGINE, Defaults.PREF_TRANS_ENGINE) ?: Defaults.PREF_TRANS_ENGINE
        val key = (p.getString(Settings.PREF_TRANS_GEMINI_KEY, Defaults.PREF_TRANS_GEMINI_KEY) ?: "").trim()
        val model = p.getString(Settings.PREF_TRANS_GEMINI_MODEL, Defaults.PREF_TRANS_GEMINI_MODEL) ?: Defaults.PREF_TRANS_GEMINI_MODEL
        return Triple(eng, key, model)
    }

    private fun thaiTone(ctx: Context): String =
        ctx.prefs().getString(Settings.PREF_TRANS_THAI_TONE, Defaults.PREF_TRANS_THAI_TONE) ?: Defaults.PREF_TRANS_THAI_TONE

    fun translateTextAsync(
        ctx: Context,
        text: String,
        srcCode: String,
        tgtCode: String,
        srcNameEn: String,
        tgtNameEn: String,
        onSuccess: (TranslateResult) -> Unit,
        onError: (String) -> Unit,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            main.post { onError("ဘာသာပြန်ရန် စာသားမရှိပါ") }
            return
        }
        val app = ctx.applicationContext
        val (eng, apiKey, model) = currentConfig(app)
        val tone = thaiTone(app)
        busy.set(true)
        exec.execute {
            try {
                val res = if (srcCode == "my-Latn") {
                    if (eng == ENGINE_GEMINI && apiKey.isNotEmpty()) {
                        try {
                            val out = callGeminiText(apiKey, model, clean, srcNameEn, tgtNameEn, tgtCode, tone)
                            TranslateResult(clean, out, tgtCode, "AI")
                        } catch (_: Throwable) {
                            myanglishOfflineResult(app, clean, tgtCode)
                        }
                    } else {
                        myanglishOfflineResult(app, clean, tgtCode)
                    }
                } else if (eng == ENGINE_GEMINI && apiKey.isNotEmpty()) {
                    try {
                        val out = callGeminiText(apiKey, model, clean, srcNameEn, tgtNameEn, tgtCode, tone)
                        TranslateResult(clean, out, tgtCode, "AI")
                    } catch (_: Throwable) {
                        val out = callFastTranslate(clean, srcCode, tgtCode)
                        TranslateResult(clean, out, tgtCode, "Fast")
                    }
                } else {
                    val out = callFastTranslate(clean, srcCode, tgtCode)
                    TranslateResult(clean, out, tgtCode, "Fast")
                }
                main.post { busy.set(false); onSuccess(res) }
            } catch (t: Throwable) {
                main.post { busy.set(false); onError(friendlyErr(t)) }
            }
        }
    }

    /**
     * Myanglish without Gemini: convert to Burmese Unicode offline first,
     * then (for Myanglish → EN) run the fast engine my → target. The
     * Burmese target stays fully offline as before.
     */
    private fun myanglishOfflineResult(ctx: Context, text: String, tgtCode: String): TranslateResult {
        val burmese = helium314.keyboard.latin.suggestions.SMBoardMyanglishEngine.convertSentence(ctx, text)
        return if (tgtCode == "my") {
            TranslateResult(text, burmese, tgtCode, "Offline")
        } else {
            TranslateResult(text, callFastTranslate(burmese, "my", tgtCode), tgtCode, "Fast")
        }
    }

    fun testGeminiConnection(
        apiKey: String,
        model: String,
        tone: String,
        onDone: (Boolean, String) -> Unit,
    ) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            main.post { onDone(false, "API Key အရင်ထည့်ပါ") }
            return
        }
        exec.execute {
            val t0 = System.currentTimeMillis()
            try {
                val out = callGeminiText(key, model, "မင်္ဂလာပါ၊ ဒီနေ့ အလုပ်အဆင်ပြေလား", "Burmese", "Thai", "th", tone)
                val sec = (System.currentTimeMillis() - t0) / 1000.0
                val msg = String.format(Locale.US, "✓ %s (%.1fs)", out, sec)
                main.post { onDone(true, msg) }
            } catch (t: Throwable) {
                main.post { onDone(false, friendlyErr(t)) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startVoiceTranslate(
        ctx: Context,
        pair: TranslatePair,
        onState: (Int, String) -> Unit, // 1=REC, 2=WORK
        onRms: (Float) -> Unit,
        onResult: (TranslateResult) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (recording.get()) {
            manualStop.set(true)
            return
        }
        if (busy.get()) return
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            runCatching {
                ctx.startActivity(Intent(ctx, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                Toast.makeText(ctx, "Settings မှာ Microphone ခွင့်ပြုပေးပါ", Toast.LENGTH_LONG).show()
            }
            return
        }
        MyanmarVoiceController.cancelRecording()

        val app = ctx.applicationContext
        val (eng, apiKey, model) = currentConfig(app)
        val useGeminiAudio = eng == ENGINE_GEMINI && apiKey.isNotEmpty()
        val tone = thaiTone(app)

        recording.set(true)
        manualStop.set(false)
        cancelled.set(false)
        main.post { onState(1, "● ${pair.shortLabel} ပြောပါ... (ရပ်ရန် 🎤 နှိပ်)") }

        if (!useGeminiAudio && pair.srcCode == "my") {
            exec.execute { runCatching { MyanmarVoiceEngine.ensureLoaded(app) } }
        }

        Thread({
            val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) {
                recording.set(false)
                main.post { onError("Mic ဖွင့်၍ မရပါ") }
                return@Thread
            }
            val bufBytes = maxOf(minBuf * 2, 4096)
            var rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufBytes)
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                rec = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufBytes)
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                recording.set(false)
                main.post { onError("Mic ဖွင့်၍ မရပါ") }
                return@Thread
            }

            val samples = FloatArray(MAX_SAMPLES)
            val chunk = ShortArray(1024)
            var count = 0
            var heard = false
            var sil = 0
            var wait = 0
            var ticks = 0
            var noiseSum = 0f
            var noiseTicks = 0
            var dynThresh = 0.012f

            try {
                rec.startRecording()
                while (recording.get() && !manualStop.get() && !cancelled.get() && count < MAX_SAMPLES) {
                    val n = rec.read(chunk, 0, min(chunk.size, MAX_SAMPLES - count))
                    if (n <= 0) continue
                    var sum = 0.0
                    for (i in 0 until n) {
                        val f = chunk[i] / 32768f
                        samples[count + i] = f
                        sum += f * f
                    }
                    count += n
                    ticks++
                    val rms = sqrt(sum / n).toFloat()

                    // Adaptive ambient noise calibration (helps in fan/room noise)
                    if (noiseTicks < 4) {
                        noiseSum += rms
                        noiseTicks++
                        val floor = noiseSum / noiseTicks
                        dynThresh = (floor * 2.15f).coerceIn(0.010f, 0.055f)
                    } else if (!heard && rms < dynThresh) {
                        dynThresh = (dynThresh * 0.92f + (rms * 2.15f) * 0.08f).coerceIn(0.010f, 0.055f)
                    }

                    if (rms > dynThresh) {
                        heard = true
                        sil = 0
                    } else if (heard) {
                        sil += n
                        if (sil >= (RATE * 1.35f).toInt()) break
                    } else {
                        wait += n
                        if (wait >= RATE * 6) break
                    }
                    if (ticks % 2 == 0) {
                        main.post { onRms(rms) }
                    }
                }
            } finally {
                runCatching { rec.stop() }
                runCatching { rec.release() }
                recording.set(false)
            }

            if (cancelled.get()) return@Thread
            if (!heard && !manualStop.get()) {
                main.post { onError("စကားသံ မကြားရပါ") }
                return@Thread
            }
            if (count < 6400) {
                main.post { onError("စကားသံ တိုလွန်းပါတယ်") }
                return@Thread
            }

            busy.set(true)
            main.post {
                onState(2, if (useGeminiAudio) "✦ Gemini AI ဘာသာပြန်နေပါတယ်..." else "⚡ ဘာသာပြန်နေပါတယ်...")
            }
            val audio = samples.copyOf(count)
            exec.execute {
                try {
                    val result = if (useGeminiAudio) {
                        try {
                            callGeminiAudioTranslate(apiKey, model, audio, pair, tone)
                        } catch (gemErr: Throwable) {
                            if (pair.srcCode == "my") {
                                val src = MyanmarVoiceEngine.transcribe(app, audio).trim()
                                if (src.isEmpty()) throw gemErr
                                val out = callFastTranslate(src, pair.srcCode, pair.tgtCode)
                                TranslateResult(src, out, pair.tgtCode, "Fast")
                            } else {
                                throw gemErr
                            }
                        }
                    } else {
                        if (pair.srcCode != "my") {
                            throw IllegalStateException("${pair.srcNameEn} အသံဖမ်းရန် Gemini AI Pro ဖွင့်ပါ")
                        }
                        val src = MyanmarVoiceEngine.transcribe(app, audio).trim()
                        if (src.isEmpty()) throw IllegalStateException("စကားသံ မဖမ်းမိပါ")
                        val out = callFastTranslate(src, pair.srcCode, pair.tgtCode)
                        TranslateResult(src, out, pair.tgtCode, "Fast")
                    }
                    main.post {
                        busy.set(false)
                        if (!cancelled.get()) onResult(result)
                    }
                } catch (t: Throwable) {
                    main.post {
                        busy.set(false)
                        if (!cancelled.get()) onError(friendlyErr(t))
                    }
                }
            }
        }, "smboard-voice-trans").start()
    }

    fun isGeminiAudioReady(ctx: Context): Boolean {
        val (eng, key, _) = currentConfig(ctx.applicationContext)
        return eng == ENGINE_GEMINI && key.isNotEmpty()
    }

    fun transcribeVoiceWithGemini(
        ctx: Context,
        samples: FloatArray,
        basicCleanup: Boolean,
        smartCleanup: Boolean,
    ): Pair<String, String>? {
        val (eng, apiKey, model) = currentConfig(ctx.applicationContext)
        if (eng != ENGINE_GEMINI || apiKey.isEmpty()) return null
        return runCatching {
            val trimmed = trimSilenceForUpload(samples)
            val wavBytes = encodeWav16k(trimmed)
            val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
            val prompt = buildString {
                append("You are an expert Burmese + English voice dictation editor.\n")
                append("Do TWO steps and return ONLY a JSON object with keys \"raw\" and \"clean\":\n")
                append("STEP 1 (\"raw\"): Transcribe literally what was spoken in Burmese Unicode (with English words in English spelling).\n")
                append("STEP 2 (\"clean\"): Edit \"raw\" into the exact final message the speaker intended to type:\n")
                append("- Write Burmese continuously with NO spaces between Burmese words (e.g. 'အကုန်အဆင်ပြေပါတယ်'). Put single spaces only around English words and digits.\n")
                if (basicCleanup) {
                    append("- Write spoken English words/apps/tech terms in proper English spelling.\n")
                    append("- Convert spoken Burmese numbers/times/quantities to Burmese digits (e.g. 'ငါးနာရီ' -> '၅ နာရီ', 'နှစ်ဆယ့်ငါးခု' -> '၂၅ ခု'). NEVER convert the Burmese verb 'သုံး' (to use) into digit '၃' (e.g. keep 'သုံးချင်တယ်', 'သုံးနေတယ်', 'သုံးလိုက်' as 'သုံး').\n")
                    append("- Add natural Burmese punctuation ('။' for statements, '?' for questions).\n")
                }
                if (smartCleanup) {
                    append("- SELF-CORRECTION RULE: Whenever the speaker corrects themselves using phrases like 'မဟုတ်ဘူး', 'မဟုတ်ပါဘူး', 'ဆောရီး', 'မှားလို့', 'မှားသွားတယ်', 'ပြန်ပြောမယ်', DELETE the mistaken part AND the trigger phrase, and replace ONLY the mistaken part.\n")
                    append("- IMPORTANT: ALWAYS KEEP unchanged leading context/subject/time-of-day from before the mistake (such as 'သူ', 'ကျွန်တော်', 'မနက်', 'မနက်ဖြန်', 'ဒီနေ့') unless the speaker explicitly replaces it with a new one.\n")
                    append("Examples:\n")
                    append("1) raw: 'မနက် ၅ နာရီကျရင်သွားမယ် မဟုတ်ဘူး ၈ နာရီကျရင်သွားမယ်' -> clean: 'မနက် ၈ နာရီကျရင်သွားမယ်။'\n")
                    append("2) raw: 'သူအပြင်သွားနေတယ် မဟုတ်ဘူး အပြင်သွားတယ်' -> clean: 'သူအပြင်သွားတယ်။'\n")
                    append("3) raw: 'ကော်ဖီဆိုင်မှာ ဆောရီး စားသောက်ဆိုင်မှာ စောင့်နေမယ်' -> clean: 'စားသောက်ဆိုင်မှာစောင့်နေမယ်။'\n")
                    append("4) raw: 'ဒီဗီဒီယိုလေး ကွန်းမန့် နှစ်ဆယ့်ငါးခု ရပြီ' -> clean: 'ဒီ video လေး comment ၂၅ ခု ရပြီ။'\n")
                    append("5) raw: 'မနက် ၅ နာရီတွေ့မယ် မဟုတ်ဘူး ညနေ ၆ နာရီတွေ့မယ်' -> clean: 'ညနေ ၆ နာရီတွေ့မယ်။'\n")
                } else {
                    append("- Keep the exact wording from \"raw\" without removing words.\n")
                }
                append("Return ONLY valid JSON: {\"raw\":\"...\",\"clean\":\"...\"}. If there is no intelligible speech, return {\"raw\":\"\",\"clean\":\"\"}.")
            }
            val parts = JSONArray().apply {
                put(JSONObject().put("text", prompt))
                put(JSONObject().put("inline_data", JSONObject().apply {
                    put("mime_type", "audio/wav")
                    put("data", b64)
                }))
            }
            val resp = postGemini(apiKey, model, parts, wantJson = true, temperature = 0.0)
            parseJsonRawClean(resp)
                .takeIf { it.second.isNotBlank() || it.first.isNotBlank() }
        }.getOrNull()
    }

    private fun parseJsonRawClean(rawResp: String): Pair<String, String> {
        var s = rawResp.trim()
        if (s.startsWith("```")) {
            s = s.substringAfter('\n', s).substringBeforeLast("```", s).trim()
        }
        val braceStart = s.indexOf('{')
        val braceEnd = s.lastIndexOf('}')
        if (braceStart >= 0 && braceEnd > braceStart) {
            val sub = s.substring(braceStart, braceEnd + 1)
            val parsed = runCatching {
                val obj = JSONObject(sub)
                val r = obj.optString("raw", "").trim { it.isWhitespace() || it == '"' || it == '“' || it == '”' }
                val c = obj.optString("clean", "").trim { it.isWhitespace() || it == '"' || it == '“' || it == '”' }
                r to c
            }.getOrNull()
            if (parsed != null && (parsed.second.isNotEmpty() || parsed.first.isNotEmpty())) {
                return parsed.first to parsed.second.ifEmpty { parsed.first }
            }
        }
        val plain = s.trim { it.isWhitespace() || it == '"' || it == '“' || it == '”' }
        return plain to plain
    }

    private fun trimSilenceForUpload(samples: FloatArray): FloatArray {
        if (samples.size <= RATE) return samples
        val threshold = 0.004f
        var start = 0
        while (start < samples.size) {
            val v = samples[start]
            if ((if (v < 0f) -v else v) > threshold) break
            start++
        }
        var end = samples.size - 1
        while (end > start) {
            val v = samples[end]
            if ((if (v < 0f) -v else v) > threshold) break
            end--
        }
        if (end <= start) return samples
        val pad = RATE / 3
        val s = (start - pad).coerceAtLeast(0)
        val e = (end + pad).coerceAtMost(samples.size)
        return if (e - s >= 4000 && e - s < samples.size) samples.copyOfRange(s, e) else samples
    }

    private fun encodeWav16k(samples: FloatArray): ByteArray {
        val dataSize = samples.size * 2
        val totalSize = 36 + dataSize
        val out = ByteArrayOutputStream(44 + dataSize)
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeIntLE(totalSize)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeIntLE(16)
        writeShortLE(1)
        writeShortLE(1)
        writeIntLE(RATE)
        writeIntLE(RATE * 2)
        writeShortLE(2)
        writeShortLE(16)
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeIntLE(dataSize)
        for (f in samples) {
            val s = (f.coerceIn(-1f, 1f) * 32767f).toInt()
            writeShortLE(s)
        }
        return out.toByteArray()
    }

    private fun toneInstruction(tgtCode: String, tone: String): String {
        if (tgtCode != "th") return "Use natural everyday phrasing."
        return if (tone == TONE_CASUAL) {
            "Use natural casual everyday spoken Thai."
        } else {
            "Use natural polite male spoken Thai (include ครับ naturally where appropriate)."
        }
    }

    private fun callGeminiAudioTranslate(
        apiKey: String,
        model: String,
        samples: FloatArray,
        pair: TranslatePair,
        tone: String,
    ): TranslateResult {
        val wavBytes = encodeWav16k(samples)
        val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
        val prompt = "Listen carefully to this spoken ${pair.srcNameEn} audio. " +
            "1) Transcribe what was spoken accurately in ${pair.srcNameEn} as \"src\". " +
            "2) Translate it accurately and naturally into ${pair.tgtNameEn} as \"out\". " +
            toneInstruction(pair.tgtCode, tone) + " " +
            "Return ONLY a JSON object with keys \"src\" and \"out\", no extra text."

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            put(JSONObject().put("inline_data", JSONObject().apply {
                put("mime_type", "audio/wav")
                put("data", b64)
            }))
        }
        val raw = postGemini(apiKey, model, parts, wantJson = true)
        val (src, out) = parseJsonSrcOut(raw)
        if (out.isBlank()) throw IllegalStateException("Gemini ပြန်စာ အလွတ်ဖြစ်နေပါသည်")
        return TranslateResult(src.ifBlank { "..." }, out, pair.tgtCode, "AI")
    }

    private fun callGeminiText(
        apiKey: String,
        model: String,
        text: String,
        srcNameEn: String,
        tgtNameEn: String,
        tgtCode: String,
        tone: String,
    ): String {
        val prompt = if (srcNameEn.contains("Myanglish") && tgtCode == "my") {
            "Convert the following Romanized Burmese (Myanglish / informal Myanmar chat slang written in English letters) into natural, accurate Burmese Unicode script. " +
                "Preserve the exact meaning and casual/polite tone. Return ONLY the Burmese Unicode text with no quotes, explanation, or markdown.\n\n$text"
        } else if (srcNameEn.contains("Myanglish")) {
            "The following text is Romanized Burmese (Myanglish / informal Myanmar chat slang written in English letters). " +
                "Understand its exact meaning and translate it into natural $tgtNameEn. " +
                "Preserve the casual/polite tone. Return ONLY the $tgtNameEn translation with no quotes, explanation, or markdown.\n\n$text"
        } else {
            "Translate the following $srcNameEn text into $tgtNameEn. " +
                toneInstruction(tgtCode, tone) + " " +
                "Return ONLY the translated text with no quotes, explanation, or markdown.\n\n$text"
        }
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        val out = postGemini(apiKey, model, parts, wantJson = false).trim()
        if (out.isEmpty()) throw IllegalStateException("Gemini ပြန်စာ အလွတ်ဖြစ်နေပါသည်")
        return out
    }

    private fun postGemini(apiKey: String, model: String, parts: JSONArray, wantJson: Boolean, temperature: Double = 0.2): String {
        val safeModel = model.ifBlank { MODEL_35_LITE }
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 9000
            readTimeout = 16000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        val genCfg = JSONObject().apply {
            put("temperature", temperature)
            if (wantJson) put("responseMimeType", "application/json")
        }
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            put("generationConfig", genCfg)
        }
        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (code !in 200..299) {
                val errMsg = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IllegalStateException(errMsg?.take(60) ?: "Gemini HTTP $code")
            }
            val root = JSONObject(body)
            val cands = root.optJSONArray("candidates") ?: throw IllegalStateException("Gemini empty response")
            val first = cands.optJSONObject(0) ?: throw IllegalStateException("Gemini empty candidate")
            val content = first.optJSONObject("content") ?: throw IllegalStateException("Gemini no content")
            val outParts = content.optJSONArray("parts") ?: throw IllegalStateException("Gemini no parts")
            val sb = StringBuilder()
            for (i in 0 until outParts.length()) {
                val t = outParts.optJSONObject(i)?.optString("text", "") ?: ""
                sb.append(t)
            }
            return sb.toString().trim()
        } finally {
            conn.disconnect()
        }
    }

    private fun parseJsonSrcOut(raw: String): Pair<String, String> {
        var s = raw.trim()
        if (s.startsWith("```")) {
            s = s.substringAfter('\n', s).substringBeforeLast("```", s).trim()
        }
        val braceStart = s.indexOf('{')
        val braceEnd = s.lastIndexOf('}')
        if (braceStart >= 0 && braceEnd > braceStart) {
            val sub = s.substring(braceStart, braceEnd + 1)
            val parsed = runCatching {
                val obj = JSONObject(sub)
                obj.optString("src", "").trim() to obj.optString("out", "").trim()
            }.getOrNull()
            if (parsed != null && parsed.second.isNotEmpty()) return parsed
        }
        return "" to s
    }

    private fun callFastTranslate(text: String, srcCode: String, tgtCode: String): String {
        val sl = if (srcCode.isBlank()) "auto" else srcCode
        val q = URLEncoder.encode(text, "UTF-8")
        val primaryErr: Throwable? = try {
            val url = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$tgtCode&dt=t&q=$q")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val arr = JSONArray(body)
                val segs = arr.optJSONArray(0) ?: throw IllegalStateException("Empty translate")
                val sb = StringBuilder()
                for (i in 0 until segs.length()) {
                    val part = segs.optJSONArray(i)?.optString(0, "") ?: ""
                    sb.append(part)
                }
                val res = sb.toString().trim()
                if (res.isNotEmpty()) return res
                throw IllegalStateException("Empty translate")
            } finally {
                conn.disconnect()
            }
        } catch (t: Throwable) {
            t
        }

        // Fallback to MyMemory if explicit source lang
        if (sl != "auto") {
            runCatching {
                val url = URL("https://api.mymemory.translated.net/get?q=$q&langpair=$sl|$tgtCode")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 8000
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val out = JSONObject(body).optJSONObject("responseData")?.optString("translatedText", "")?.trim()
                        if (!out.isNullOrEmpty()) return out
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }
        throw primaryErr ?: IllegalStateException("အင်တာနက် ချိတ်ဆက်မရပါ")
    }

    fun speak(ctx: Context, text: String, langCode: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val app = ctx.applicationContext
        val engine = tts
        if (engine == null) {
            pendingSpeakText = clean
            pendingSpeakLang = langCode
            tts = TextToSpeech(app) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
                if (ttsReady) {
                    val pt = pendingSpeakText
                    val pl = pendingSpeakLang
                    pendingSpeakText = null
                    pendingSpeakLang = null
                    if (!pt.isNullOrEmpty() && !pl.isNullOrEmpty()) {
                        main.post { doSpeak(pt, pl) }
                    }
                }
            }
        } else if (ttsReady) {
            doSpeak(clean, langCode)
        } else {
            pendingSpeakText = clean
            pendingSpeakLang = langCode
        }
    }

    private fun doSpeak(text: String, langCode: String) {
        val engine = tts ?: return
        val locale = when {
            langCode.startsWith("th") -> Locale("th", "TH")
            langCode.startsWith("en") -> Locale.US
            langCode.startsWith("zh") -> Locale.SIMPLIFIED_CHINESE
            langCode.startsWith("ko") -> Locale.KOREAN
            langCode.startsWith("ja") -> Locale.JAPANESE
            langCode.startsWith("my") -> Locale("my", "MM")
            else -> Locale.US
        }
        runCatching {
            engine.language = locale
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sm_trans_tts")
        }
    }

    private fun friendlyErr(t: Throwable): String {
        val m = t.message.orEmpty()
        return when {
            m.contains("UnknownHost", true) || m.contains("Unable to resolve", true) -> "အင်တာနက် ဖွင့်ထားပါ"
            m.contains("timeout", true) || m.contains("timed out", true) -> "လိုင်းနှေးနေပါသည် — ထပ်စမ်းပါ"
            m.contains("API key", true) || m.contains("HTTP 400", true) || m.contains("HTTP 403", true) -> "Gemini API Key စစ်ပေးပါ"
            m.isNotBlank() -> m.take(48)
            else -> "ဘာသာပြန်မရပါ"
        }
    }
}
