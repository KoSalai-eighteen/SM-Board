// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

internal object SMBoardLlamaBridge {
    @Volatile
    var libraryLoaded: Boolean = false
        private set

    init {
        libraryLoaded = runCatching {
            System.loadLibrary("smboard_llama")
            true
        }.getOrDefault(false)
    }

    external fun nativeLoadModel(modelPath: String, threads: Int): Boolean
    external fun nativeComplete(prompt: String, maxTokens: Int): String
    external fun nativeUnload()
}

data class LocalAiDownloadState(
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloadedMb: Float = 0f,
    val totalMb: Float = 292f,
    val statusText: String = "",
    val errorText: String? = null,
)

object SMBoardLocalAiEngine {
    const val PREF_LOCAL_AI_ENABLED = "smboard_voice_local_ai"
    const val DEFAULT_LOCAL_AI_ENABLED = true

    private const val HF_REPO = "saturngod/gemma-3-270m-burmese-fix-GGUF"
    private const val HF_API_URL = "https://huggingface.co/api/models/$HF_REPO?blobs=true"
    private const val FALLBACK_FILE = "gemma-3-270m-burmese-fix-Q8_0.gguf"
    private const val MIN_VALID_BYTES = 80_000_000L
    private const val IDLE_UNLOAD_MS = 120_000L

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cancelDownloadFlag = AtomicBoolean(false)

    @Volatile
    private var isLoaded = false

    private val _downloadState = MutableStateFlow(LocalAiDownloadState())
    val downloadState: StateFlow<LocalAiDownloadState> = _downloadState.asStateFlow()

    private val idleUnloadRunnable = Runnable {
        Thread({ unload() }, "smboard-ai-unload").start()
    }

    fun modelFile(ctx: Context): File {
        val dir = File(ctx.applicationContext.filesDir, "local_ai").apply { mkdirs() }
        return File(dir, "gemma-3-270m-burmese-fix.gguf")
    }

    fun isNativeSupported(): Boolean = SMBoardLlamaBridge.libraryLoaded

    fun isModelDownloaded(ctx: Context): Boolean {
        val f = modelFile(ctx)
        return f.exists() && f.length() >= MIN_VALID_BYTES
    }

    fun modelSizeMb(ctx: Context): Float {
        val f = modelFile(ctx)
        return if (f.exists()) f.length() / (1024f * 1024f) else 0f
    }

    fun isEnabled(ctx: Context): Boolean {
        return ctx.applicationContext.prefs().getBoolean(PREF_LOCAL_AI_ENABLED, DEFAULT_LOCAL_AI_ENABLED)
    }

    fun setEnabled(ctx: Context, enabled: Boolean) {
        ctx.applicationContext.prefs().edit { putBoolean(PREF_LOCAL_AI_ENABLED, enabled) }
        if (!enabled) {
            Thread({ unload() }, "smboard-ai-unload").start()
        }
    }

    fun isReadyAndEnabled(ctx: Context): Boolean {
        return isNativeSupported() && isEnabled(ctx) && isModelDownloaded(ctx)
    }

    fun ensureLoaded(ctx: Context): Boolean {
        if (!isReadyAndEnabled(ctx)) return false
        scheduleIdleUnload()
        if (isLoaded) return true
        synchronized(lock) {
            if (isLoaded) return true
            val path = modelFile(ctx).absolutePath
            val cores = Runtime.getRuntime().availableProcessors()
            val threads = if (cores >= 8) 4 else maxOf(2, cores / 2)
            val ok = runCatching { SMBoardLlamaBridge.nativeLoadModel(path, threads) }.getOrDefault(false)
            isLoaded = ok
            return ok
        }
    }

    fun cleanWithGemma(ctx: Context, rawText: String): String? {
        val input = rawText.trim()
        if (input.length < 2 || !isReadyAndEnabled(ctx)) return null
        if (!ensureLoaded(ctx)) return null
        scheduleIdleUnload()

        val prompt = "<start_of_turn>user\n$input<end_of_turn>\n<start_of_turn>model\n"
        // Cleanup output is about the same length as the input; a tighter
        // cap bounds worst-case latency on slow phones.
        val maxTokens = (input.length * 3 / 2 + 16).coerceIn(40, 224)

        val rawOut = synchronized(lock) {
            if (!isLoaded) return null
            runCatching { SMBoardLlamaBridge.nativeComplete(prompt, maxTokens) }.getOrNull()
        }?.trim() ?: return null

        if (rawOut.isEmpty()) return null
        val cleaned = rawOut
            .removePrefix("<start_of_turn>model")
            .substringBefore("<end_of_turn>")
            .trim()

        if (cleaned.isEmpty()) return null
        if (!passesSafetyGuard(input, cleaned)) return null
        return cleaned
    }

    /** AI Rewrite with offline Gemma. Blocking; call off-main. */
    fun rewriteWithGemma(ctx: Context, instruction: String, inputText: String): String? {
        val input = inputText.trim()
        if (input.length < 2 || !isReadyAndEnabled(ctx)) return null
        if (!ensureLoaded(ctx)) return null
        scheduleIdleUnload()
        val prompt = "<start_of_turn>user\n$instruction\n\n$input<end_of_turn>\n<start_of_turn>model\n"
        val maxTokens = (input.length * 2 + 48).coerceIn(64, 384)
        val rawOut = synchronized(lock) {
            if (!isLoaded) return null
            runCatching { SMBoardLlamaBridge.nativeComplete(prompt, maxTokens) }.getOrNull()
        }?.trim() ?: return null
        val cleaned = rawOut.removePrefix("<start_of_turn>model").substringBefore("<end_of_turn>").trim()
        return cleaned.ifEmpty { null }
    }

    private fun passesSafetyGuard(raw: String, out: String): Boolean {
        // Legitimate cleanup may grow the text: English loanwords spelled
        // out ("video", "comment"), digits, punctuation and spacing. Allow
        // generous growth, but still reject runaway/hallucinated output.
        if (out.length > raw.length * 2 + 48) return false
        val compactOut = out.replace(" ", "")
        if (Regex("(.{4,20})\\1\\1").containsMatchIn(compactOut)) return false
        val rawMy = raw.count { it in '\u1000'..'\u109F' }
        val outMy = out.count { it in '\u1000'..'\u109F' }
        // Burmese count normally stays similar or drops (loanwords become
        // Latin). Only reject large Burmese growth, scaled with input size
        // so longer dictation is not penalized.
        val allowedGrowth = maxOf(24, rawMy * 3 / 4)
        if (rawMy >= 6 && outMy > rawMy + allowedGrowth) return false
        return true
    }

    private fun scheduleIdleUnload() {
        mainHandler.removeCallbacks(idleUnloadRunnable)
        mainHandler.postDelayed(idleUnloadRunnable, IDLE_UNLOAD_MS)
    }

    fun unload() {
        mainHandler.removeCallbacks(idleUnloadRunnable)
        synchronized(lock) {
            if (isLoaded && SMBoardLlamaBridge.libraryLoaded) {
                runCatching { SMBoardLlamaBridge.nativeUnload() }
            }
            isLoaded = false
        }
    }

    fun deleteModel(ctx: Context) {
        cancelDownload()
        unload()
        runCatching {
            modelFile(ctx).delete()
            File(modelFile(ctx).parentFile, "gemma-3-270m-burmese-fix.gguf.tmp").delete()
        }
        _downloadState.value = LocalAiDownloadState(statusText = "ဖျက်ပြီးပါပြီ")
    }

    fun cancelDownload() {
        cancelDownloadFlag.set(true)
    }

    fun startDownload(ctx: Context) {
        if (_downloadState.value.downloading) return
        val app = ctx.applicationContext
        cancelDownloadFlag.set(false)
        _downloadState.value = LocalAiDownloadState(
            downloading = true,
            progress = 0f,
            statusText = "Hugging Face မှ Model ဖိုင် ရှာနေပါတယ်...",
        )

        Thread({
            val target = modelFile(app)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            try {
                val (filename, expectedSize) = resolveGgufFromHuggingFace()
                val downloadUrl = "https://huggingface.co/$HF_REPO/resolve/main/$filename"
                val totalMbEst = if (expectedSize > 0L) expectedSize / (1024f * 1024f) else 292f

                _downloadState.value = _downloadState.value.copy(
                    totalMb = totalMbEst,
                    statusText = "ဒေါင်းနေပါတယ် ($filename)...",
                )

                val conn = openFollowingRedirects(downloadUrl)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IllegalStateException("Server error ($code)")
                    }
                    val contentLen = conn.contentLengthLong.takeIf { it > 0L } ?: expectedSize
                    val totalMb = if (contentLen > 0L) contentLen / (1024f * 1024f) else totalMbEst

                    var downloaded = 0L
                    var lastEmit = 0L
                    conn.inputStream.use { inp ->
                        FileOutputStream(tmp).use { out ->
                            val buf = ByteArray(65536)
                            while (true) {
                                if (cancelDownloadFlag.get()) {
                                    throw InterruptedException("CANCELLED")
                                }
                                val n = inp.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                downloaded += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 200L) {
                                    lastEmit = now
                                    val dlMb = downloaded / (1024f * 1024f)
                                    val pct = if (contentLen > 0L) (downloaded.toFloat() / contentLen.toFloat()).coerceIn(0f, 1f) else 0f
                                    _downloadState.value = LocalAiDownloadState(
                                        downloading = true,
                                        progress = pct,
                                        downloadedMb = dlMb,
                                        totalMb = totalMb,
                                        statusText = "ဒေါင်းနေပါတယ်...",
                                    )
                                }
                            }
                        }
                    }

                    if (downloaded < MIN_VALID_BYTES) {
                        throw IllegalStateException("ဖိုင်မပြည့်စုံပါ (${downloaded / 1048576} MB)")
                    }
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                    setEnabled(app, true)
                    _downloadState.value = LocalAiDownloadState(
                        downloading = false,
                        progress = 1f,
                        downloadedMb = downloaded / (1024f * 1024f),
                        totalMb = downloaded / (1024f * 1024f),
                        statusText = "ဒေါင်းပြီးပါပြီ — Offline Smart AI အသင့်ဖြစ်ပါပြီ",
                    )
                } finally {
                    conn.disconnect()
                }
            } catch (e: InterruptedException) {
                runCatching { tmp.delete() }
                _downloadState.value = LocalAiDownloadState(
                    downloading = false,
                    statusText = "ဒေါင်းလုဒ် ရပ်လိုက်ပါပြီ",
                )
            } catch (t: Throwable) {
                runCatching { tmp.delete() }
                _downloadState.value = LocalAiDownloadState(
                    downloading = false,
                    errorText = t.message?.take(80) ?: "ဒေါင်းလုဒ် မအောင်မြင်ပါ",
                )
            }
        }, "smboard-ai-download").start()
    }

    private fun resolveGgufFromHuggingFace(): Pair<String, Long> {
        return runCatching {
            val conn = openFollowingRedirects(HF_API_URL)
            try {
                if (conn.responseCode !in 200..299) return@runCatching FALLBACK_FILE to 0L
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                val siblings = json.optJSONArray("siblings") ?: return@runCatching FALLBACK_FILE to 0L
                var bestName: String? = null
                var bestSize = 0L
                for (i in 0 until siblings.length()) {
                    val item = siblings.optJSONObject(i) ?: continue
                    val fn = item.optString("rfilename", "")
                    if (!fn.endsWith(".gguf", ignoreCase = true)) continue
                    val sz = item.optLong("size", 0L)
                    if (bestName == null || fn.contains("Q8_0", ignoreCase = true)) {
                        bestName = fn
                        bestSize = sz
                        if (fn.contains("Q8_0", ignoreCase = true)) break
                    }
                }
                (bestName ?: FALLBACK_FILE) to bestSize
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(FALLBACK_FILE to 0L)
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var current = startUrl
        for (hop in 0 until 8) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "SM-Board/2.2.0 (Android)")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing Location")
                current = URL(URL(current), loc).toString()
                continue
            }
            return conn
        }
        throw IllegalStateException("Too many redirects")
    }
}
