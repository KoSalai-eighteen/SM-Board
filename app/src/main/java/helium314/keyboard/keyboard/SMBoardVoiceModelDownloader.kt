// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

data class VoiceModelDownloadState(
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloadedMb: Float = 0f,
    val totalMb: Float = 0f,
    val done: Boolean = false,
    val statusText: String = "",
    val errorText: String? = null,
)

/**
 * Downloads the offline Myanmar voice model (freococo.onnx) on first use.
 *
 * The model is not bundled in the APK / repo (gitignored asset), so a fresh
 * install has no offline voice until this one-time download finishes. After
 * that, voice typing works fully offline. Mirrors the Smart model download
 * in [SMBoardLocalAiEngine]: StateFlow progress, manual redirect following
 * (GitHub Releases redirect to signed storage URLs), .tmp file renamed into
 * place only once complete and verified.
 */
object SMBoardVoiceModelDownloader {
    private const val MODEL_URL =
        "https://github.com/KoSalai-eighteen/SM-Board/releases/download/v2.3.0/freococo.onnx"

    // TODO(Ethan): after uploading freococo.onnx to the v2.3.0 GitHub Release,
    // paste its SHA-256 hex digest here (lowercase). While this is empty the
    // checksum check is skipped and only the >1 MB size check runs; once set,
    // a mismatch deletes the download and shows an error instead of
    // installing a corrupt/wrong file.
    private const val EXPECTED_SHA256 = ""

    /** Same threshold [MyanmarVoiceEngine.ensureLoaded] treats as present. */
    private const val MIN_VALID_BYTES = 1_000_000L

    private val downloadingFlag = AtomicBoolean(false)

    private val _downloadState = MutableStateFlow(VoiceModelDownloadState())
    val downloadState: StateFlow<VoiceModelDownloadState> = _downloadState.asStateFlow()

    fun modelFile(ctx: Context): File {
        val dir = File(ctx.applicationContext.filesDir, "mspeech").apply { mkdirs() }
        return File(dir, "freococo.onnx")
    }

    fun isModelReady(ctx: Context): Boolean {
        val f = modelFile(ctx)
        return f.exists() && f.length() >= MIN_VALID_BYTES
    }

    fun modelSizeMb(ctx: Context): Float {
        val f = modelFile(ctx)
        return if (f.exists()) f.length() / (1024f * 1024f) else 0f
    }

    /** Retry after a failed download; same as [startDownload]. */
    fun retry(ctx: Context) = startDownload(ctx)

    fun startDownload(ctx: Context) {
        if (!downloadingFlag.compareAndSet(false, true)) return
        val app = ctx.applicationContext
        _downloadState.value = VoiceModelDownloadState(
            downloading = true,
            statusText = "ဒေါင်းနေပါတယ်...",
        )
        Thread({
            val target = modelFile(app)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            try {
                val conn = openFollowingRedirects(MODEL_URL)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IllegalStateException("Server error ($code) — အင်တာနက် စစ်ပြီး Retry နှိပ်ပါ")
                    }
                    val contentLen = conn.contentLengthLong.takeIf { it > 0L } ?: 0L
                    val totalMb = if (contentLen > 0L) contentLen / (1024f * 1024f) else 0f
                    val digest = MessageDigest.getInstance("SHA-256")

                    var downloaded = 0L
                    var lastEmit = 0L
                    conn.inputStream.use { inp ->
                        FileOutputStream(tmp).use { out ->
                            val buf = ByteArray(65536)
                            while (true) {
                                val n = inp.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                digest.update(buf, 0, n)
                                downloaded += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 200L) {
                                    lastEmit = now
                                    _downloadState.value = VoiceModelDownloadState(
                                        downloading = true,
                                        progress = if (contentLen > 0L) {
                                            (downloaded.toFloat() / contentLen.toFloat()).coerceIn(0f, 1f)
                                        } else 0f,
                                        downloadedMb = downloaded / (1024f * 1024f),
                                        totalMb = totalMb,
                                        statusText = "ဒေါင်းနေပါတယ်...",
                                    )
                                }
                            }
                        }
                    }

                    if (downloaded <= MIN_VALID_BYTES) {
                        throw IllegalStateException(
                            "ဖိုင်မပြည့်စုံပါ (${downloaded / 1048576} MB) — Retry နှိပ်ပါ"
                        )
                    }
                    if (EXPECTED_SHA256.isNotBlank()) {
                        val actual = digest.digest().joinToString("") { "%02x".format(it) }
                        if (!actual.equals(EXPECTED_SHA256.trim(), ignoreCase = true)) {
                            throw IllegalStateException(
                                "Model ဖိုင် စစ်ဆေးမှု မအောင်မြင်ပါ (checksum) — Retry နှိပ်ပါ"
                            )
                        }
                    }
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                    val sizeMb = downloaded / (1024f * 1024f)
                    _downloadState.value = VoiceModelDownloadState(
                        downloading = false,
                        progress = 1f,
                        downloadedMb = sizeMb,
                        totalMb = sizeMb,
                        done = true,
                        statusText = "ဒေါင်းပြီးပါပြီ — Offline Voice အသင့်ဖြစ်ပါပြီ",
                    )
                    // Warm the engine so the first mic tap is fast. Failure
                    // here is not fatal; voice will surface it on use.
                    runCatching { MyanmarVoiceEngine.ensureLoaded(app) }
                } finally {
                    conn.disconnect()
                }
            } catch (t: Throwable) {
                runCatching { tmp.delete() }
                _downloadState.value = VoiceModelDownloadState(
                    downloading = false,
                    errorText = t.message?.take(120) ?: "ဒေါင်းလုဒ် မအောင်မြင်ပါ — Retry နှိပ်ပါ",
                )
            } finally {
                downloadingFlag.set(false)
            }
        }, "smboard-voice-model-download").start()
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var current = startUrl
        for (hop in 0 until 8) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "SM-Board (Android)")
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
