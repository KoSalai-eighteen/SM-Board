// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.OpenableColumns
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.core.content.edit
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

object SMBoardFeedbackHelper {
    const val CAT_LETTERS = 0
    const val CAT_FUNCTION = 1
    const val CAT_TOOLBAR = 2
    const val CAT_SPACE = 3
    const val CAT_ENTER = 4
    const val CAT_DELETE = 5
    const val CAT_REPEAT_DELETE = 6
    const val CAT_SWIPE_DELETE = 7
    const val CAT_AUTOCORRECT = 8
    const val CAT_LONG_PRESS = 9

    const val SND_CLICK = "click"
    const val SND_TYPEWRITER = "typewriter"
    const val SND_BUBBLE = "bubble"
    const val SND_WOODEN = "wooden"
    const val SND_SYSTEM = "system"
    const val SND_IPHONE = "iphone"
    // Own generated ~11-13ms firm click (scripts/generate_firm_click_sounds.py)
    const val SND_FIRM = "firm"
    const val SND_CUSTOM = "custom"

    const val VIB_SYSTEM = "system"
    const val VIB_LIGHT = "light"
    const val VIB_NORMAL = "normal"
    const val VIB_STRONG = "strong"

    const val SLOT_NORMAL = 0
    const val SLOT_DELETE = 1
    const val SLOT_MOD = 2

    private const val MAX_CUSTOM_BYTES = 3 * 1024 * 1024

    @Volatile private var cachedSoundType: String = Defaults.PREF_SOUND_TYPE
    @Volatile private var cachedVibStrength: String = Defaults.PREF_VIBRATION_STRENGTH
    @Volatile private var cachedHapticLevel: Int = Defaults.PREF_HAPTIC_LEVEL
    @Volatile private var cachedSndMask: Int = Defaults.PREF_WHEN_SND_MASK
    @Volatile private var cachedVibMask: Int = Defaults.PREF_WHEN_VIB_MASK
    @Volatile private var cachedVolume: Float = Defaults.PREF_KEYPRESS_SOUND_VOLUME
    @Volatile private var lastSyncMs: Long = 0L

    private var soundPool: SoundPool? = null
    private val resSoundIds = ConcurrentHashMap<Int, Int>()
    private val customSoundIds = ConcurrentHashMap<Int, Int>()
    private val loadedIds = ConcurrentHashMap<Int, Boolean>()
    @Volatile private var pendingPreviewId: Int = -1
    @Volatile private var pendingPreviewVol: Float = 1f

    private fun syncPrefs(ctx: Context) {
        val now = SystemClock.uptimeMillis()
        if (lastSyncMs != 0L && now - lastSyncMs < 350L) return
        lastSyncMs = now
        val p = ctx.prefs()
        cachedSoundType = p.getString(Settings.PREF_SOUND_TYPE, Defaults.PREF_SOUND_TYPE) ?: Defaults.PREF_SOUND_TYPE
        cachedVibStrength = p.getString(Settings.PREF_VIBRATION_STRENGTH, Defaults.PREF_VIBRATION_STRENGTH) ?: Defaults.PREF_VIBRATION_STRENGTH
        cachedHapticLevel = p.getInt(Settings.PREF_HAPTIC_LEVEL, Defaults.PREF_HAPTIC_LEVEL)
        cachedSndMask = p.getInt(Settings.PREF_WHEN_SND_MASK, Defaults.PREF_WHEN_SND_MASK)
        cachedVibMask = p.getInt(Settings.PREF_WHEN_VIB_MASK, Defaults.PREF_WHEN_VIB_MASK)
        cachedVolume = p.getFloat(Settings.PREF_KEYPRESS_SOUND_VOLUME, Defaults.PREF_KEYPRESS_SOUND_VOLUME)
    }

    @JvmStatic
    fun invalidateCache() {
        lastSyncMs = 0L
    }

    fun labelForSound(type: String): String = when (type) {
        SND_CLICK -> "Click"
        SND_TYPEWRITER -> "Typewriter"
        SND_BUBBLE -> "Bubble"
        SND_WOODEN -> "Wooden"
        SND_SYSTEM -> "System"
        SND_FIRM -> "Firm Click"
        SND_CUSTOM -> "Custom"
        else -> "iPhone"
    }

    fun labelForStrength(strength: String): String = when (strength) {
        VIB_LIGHT -> "Light"
        VIB_STRONG -> "Strong"
        VIB_SYSTEM -> "System"
        else -> "Normal"
    }

    /**
     * Effective 0..4 haptic slider step. An explicit level wins; while unset
     * (-1) the legacy strength maps light=1, normal=2, strong=3 and system
     * displays as 2 (see [isSystemHaptics]) so existing users feel no change.
     */
    fun effectiveHapticLevel(levelPref: Int, strength: String): Int =
        if (levelPref in 0..4) levelPref else when (strength) {
            VIB_LIGHT -> 1
            VIB_STRONG -> 3
            else -> 2
        }

    fun isSystemHaptics(levelPref: Int, strength: String): Boolean =
        levelPref !in 0..4 && strength == VIB_SYSTEM

    /** Legacy strength value kept in sync when the slider writes a level. */
    fun legacyStrengthForLevel(level: Int): String = when (level.coerceIn(0, 4)) {
        0, 1 -> VIB_LIGHT
        3, 4 -> VIB_STRONG
        else -> VIB_NORMAL
    }

    /** One-shot (duration ms, amplitude) per level. Feel v2: short + strong
     *  reads firm/tight; long + weak read soft/buzzy. */
    fun hapticLevelParams(level: Int): Pair<Long, Int> = when (level.coerceIn(0, 4)) {
        0 -> 8L to 80
        1 -> 10L to 130
        3 -> 14L to 235
        4 -> 16L to 255
        else -> 12L to 190
    }

    /** Taptic composition scale multiplier per level. Feel v2 base scales are
     *  already firm, so Normal (1.0) is the TT-like default feel. */
    fun hapticLevelMult(level: Int): Float = when (level.coerceIn(0, 4)) {
        0 -> 0.55f
        1 -> 0.75f
        3 -> 1.15f
        4 -> 1.30f
        else -> 1.0f
    }

    fun volumeFloat(raw: Float): Float = if (raw < 0f) 1.0f else raw.coerceIn(0f, 1f)

    fun volumePercent(raw: Float): Int = (volumeFloat(raw) * 100f).roundToInt().coerceIn(0, 100)

    fun isBitOn(mask: Int, category: Int): Boolean = ((mask ushr category) and 1) == 1

    fun toggleBit(mask: Int, category: Int): Int = mask xor (1 shl category)

    @JvmStatic
    fun classifyKey(code: Int, hapticEvent: HapticEvent, isRepeat: Boolean): Int {
        if (hapticEvent == HapticEvent.KEY_LONG_PRESS) return CAT_LONG_PRESS
        if (hapticEvent == HapticEvent.GESTURE_MOVE) return CAT_SWIPE_DELETE
        if (code == KeyCode.DELETE) {
            return if (isRepeat || hapticEvent == HapticEvent.KEY_REPEAT) CAT_REPEAT_DELETE else CAT_DELETE
        }
        if (code == Constants.CODE_SPACE) return CAT_SPACE
        if (code == Constants.CODE_ENTER) return CAT_ENTER
        if (code == KeyCode.NOT_SPECIFIED) return CAT_TOOLBAR
        if (code < 0 || code == 9) return CAT_FUNCTION
        return CAT_LETTERS
    }

    private fun slotFor(category: Int, code: Int): Int = when {
        category == CAT_DELETE || category == CAT_REPEAT_DELETE || category == CAT_SWIPE_DELETE || code == KeyCode.DELETE -> SLOT_DELETE
        category == CAT_SPACE || category == CAT_ENTER || category == CAT_FUNCTION || code == Constants.CODE_SPACE || code == Constants.CODE_ENTER -> SLOT_MOD
        else -> SLOT_NORMAL
    }

    private fun rawResFor(type: String, slot: Int): Int = when (type) {
        SND_CLICK -> when (slot) {
            SLOT_DELETE -> R.raw.sm_snd_click_delete
            SLOT_MOD -> R.raw.sm_snd_click_mod
            else -> R.raw.sm_snd_click_normal
        }
        SND_TYPEWRITER -> when (slot) {
            SLOT_DELETE -> R.raw.sm_snd_typewriter_delete
            SLOT_MOD -> R.raw.sm_snd_typewriter_mod
            else -> R.raw.sm_snd_typewriter_normal
        }
        SND_BUBBLE -> when (slot) {
            SLOT_DELETE -> R.raw.sm_snd_bubble_delete
            SLOT_MOD -> R.raw.sm_snd_bubble_mod
            else -> R.raw.sm_snd_bubble_normal
        }
        SND_WOODEN -> when (slot) {
            SLOT_DELETE -> R.raw.sm_snd_wooden_delete
            SLOT_MOD -> R.raw.sm_snd_wooden_mod
            else -> R.raw.sm_snd_wooden_normal
        }
        SND_FIRM -> when (slot) {
            SLOT_DELETE -> R.raw.sm_snd_firm_delete
            SLOT_MOD -> R.raw.sm_snd_firm_mod
            else -> R.raw.sm_snd_firm_normal
        }
        else -> when (slot) {
            SLOT_DELETE -> R.raw.sm_snd_iphone_delete
            SLOT_MOD -> R.raw.sm_snd_iphone_mod
            else -> R.raw.sm_snd_iphone_normal
        }
    }

    @Synchronized
    private fun ensurePool(): SoundPool {
        soundPool?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(attrs)
            .build()
        pool.setOnLoadCompleteListener { sp, sampleId, status ->
            if (status == 0) {
                loadedIds[sampleId] = true
                if (pendingPreviewId == sampleId) {
                    val v = pendingPreviewVol
                    pendingPreviewId = -1
                    sp.play(sampleId, v, v, 1, 0, 1f)
                }
            }
        }
        soundPool = pool
        return pool
    }

    private fun soundDir(ctx: Context): File {
        val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            if (ctx.isDeviceProtectedStorage) ctx.filesDir
            else runCatching { ctx.createDeviceProtectedStorageContext().filesDir }.getOrElse { ctx.filesDir }
        } else {
            ctx.filesDir
        }
        val dir = File(base, "smboard_sounds")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun slotPrefix(slot: Int): String = when (slot) {
        SLOT_DELETE -> "custom_delete."
        SLOT_MOD -> "custom_mod."
        else -> "custom_normal."
    }

    fun customNamePref(slot: Int): String = when (slot) {
        SLOT_DELETE -> Settings.PREF_CUSTOM_SND_DELETE_NAME
        SLOT_MOD -> Settings.PREF_CUSTOM_SND_MOD_NAME
        else -> Settings.PREF_CUSTOM_SND_NORMAL_NAME
    }

    fun findCustomFile(ctx: Context, slot: Int): File? {
        val dir = soundDir(ctx)
        val prefix = slotPrefix(slot)
        return dir.listFiles()?.firstOrNull { it.isFile && it.name.startsWith(prefix) && it.length() > 0L }
    }

    fun importCustomSound(ctx: Context, slot: Int, uri: Uri): Result<String> = runCatching {
        val cr = ctx.contentResolver
        var displayName = "custom_sound.wav"
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) c.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                    val sz = c.getLong(sizeIdx)
                    if (sz > MAX_CUSTOM_BYTES) error("ဖိုင် 3MB ထက်မကျော်ရပါ (ခလုတ်သံ အတိုလေးရွေးပါ)")
                }
            }
        }
        val rawExt = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        val ext = if (rawExt in setOf("wav", "mp3", "ogg", "m4a", "flac", "aac", "opus")) rawExt else "wav"
        val dir = soundDir(ctx)
        val prefix = slotPrefix(slot)
        val tmpFile = File(dir, "${prefix}tmp")
        val input = cr.openInputStream(uri) ?: error("အသံဖိုင် ဖွင့်မရပါ")
        var total = 0L
        input.use { ins ->
            tmpFile.outputStream().use { outs ->
                val buf = ByteArray(8192)
                while (true) {
                    val r = ins.read(buf)
                    if (r <= 0) break
                    total += r
                    if (total > MAX_CUSTOM_BYTES) {
                        tmpFile.delete()
                        error("ဖိုင် 3MB ထက်မကျော်ရပါ (ခလုတ်သံ အတိုလေးရွေးပါ)")
                    }
                    outs.write(buf, 0, r)
                }
            }
        }
        if (total <= 0L) {
            tmpFile.delete()
            error("အသံဖိုင် အလွတ်ဖြစ်နေပါသည်")
        }
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith(prefix) && f != tmpFile) f.delete()
        }
        val dest = File(dir, "$prefix$ext")
        if (!tmpFile.renameTo(dest)) {
            tmpFile.copyTo(dest, overwrite = true)
            tmpFile.delete()
        }
        unloadCustomSlot(slot)
        ctx.prefs().edit {
            putString(customNamePref(slot), displayName)
            putString(Settings.PREF_SOUND_TYPE, SND_CUSTOM)
        }
        invalidateCache()
        loadCustomSlot(ctx, slot)
        displayName
    }

    fun clearCustomSound(ctx: Context, slot: Int) {
        val dir = soundDir(ctx)
        val prefix = slotPrefix(slot)
        dir.listFiles()?.forEach { f -> if (f.name.startsWith(prefix)) f.delete() }
        unloadCustomSlot(slot)
        ctx.prefs().edit { putString(customNamePref(slot), "") }
        invalidateCache()
    }

    @Synchronized
    private fun unloadCustomSlot(slot: Int) {
        val oldId = customSoundIds.remove(slot)
        if (oldId != null) {
            loadedIds.remove(oldId)
            runCatching { soundPool?.unload(oldId) }
        }
    }

    @Synchronized
    private fun loadCustomSlot(ctx: Context, slot: Int): Int? {
        customSoundIds[slot]?.let { return it }
        val file = findCustomFile(ctx, slot) ?: return null
        val pool = ensurePool()
        val id = runCatching { pool.load(file.absolutePath, 1) }.getOrNull() ?: return null
        if (id <= 0) return null
        customSoundIds[slot] = id
        return id
    }

    @Synchronized
    private fun loadRes(ctx: Context, resId: Int): Int {
        resSoundIds[resId]?.let { return it }
        val pool = ensurePool()
        val id = pool.load(ctx.applicationContext, resId, 1)
        if (id > 0) resSoundIds[resId] = id
        return id
    }

    @JvmStatic
    fun preloadActive(ctx: Context?) {
        if (ctx == null) return
        syncPrefs(ctx)
        val type = cachedSoundType
        if (type == SND_SYSTEM) return
        runCatching {
            if (type == SND_CUSTOM) {
                loadCustomSlot(ctx, SLOT_NORMAL)
                loadCustomSlot(ctx, SLOT_DELETE)
                loadCustomSlot(ctx, SLOT_MOD)
            }
            loadRes(ctx, rawResFor(type, SLOT_NORMAL))
            loadRes(ctx, rawResFor(type, SLOT_DELETE))
            loadRes(ctx, rawResFor(type, SLOT_MOD))
        }
    }

    @JvmStatic
    fun shouldPlaySound(ctx: Context?, category: Int): Boolean {
        if (ctx == null) return true
        syncPrefs(ctx)
        return isBitOn(cachedSndMask, category)
    }

    @JvmStatic
    fun shouldVibrate(ctx: Context?, category: Int): Boolean {
        if (ctx == null) return true
        syncPrefs(ctx)
        // Repeat delete follows the delete toggle: holding delete vibrates
        // like single deletes (the repeat bit was off in saved masks).
        val cat = if (category == CAT_REPEAT_DELETE) CAT_DELETE else category
        return isBitOn(cachedVibMask, cat)
    }

    private fun playPoolSound(ctx: Context, type: String, slot: Int, vol: Float, playWhenLoaded: Boolean) {
        if (vol <= 0.001f) return
        val id = if (type == SND_CUSTOM) {
            loadCustomSlot(ctx, slot)
                ?: (if (slot != SLOT_NORMAL) loadCustomSlot(ctx, SLOT_NORMAL) else null)
                ?: loadRes(ctx, rawResFor(SND_IPHONE, slot))
        } else {
            loadRes(ctx, rawResFor(type, slot))
        }
        if (id <= 0) return
        val pool = ensurePool()
        if (loadedIds[id] == true) {
            pool.play(id, vol, vol, 1, 0, 1f)
        } else if (playWhenLoaded) {
            pendingPreviewVol = vol
            pendingPreviewId = id
        }
    }

    @JvmStatic
    fun playSound(ctx: Context?, audioManager: AudioManager?, category: Int, code: Int, rawVolume: Float) {
        if (audioManager == null) return
        if (ctx == null) {
            audioManager.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, rawVolume)
            return
        }
        syncPrefs(ctx)
        if (!isBitOn(cachedSndMask, category)) return
        val type = cachedSoundType
        val effectiveRaw = if (cachedVolume >= 0f) cachedVolume else rawVolume
        val vol = volumeFloat(effectiveRaw)
        if (vol <= 0.001f) return
        val slot = slotFor(category, code)
        if (type == SND_SYSTEM) {
            val fx = when (slot) {
                SLOT_DELETE -> AudioManager.FX_KEYPRESS_DELETE
                SLOT_MOD -> if (code == Constants.CODE_ENTER || category == CAT_ENTER) AudioManager.FX_KEYPRESS_RETURN else AudioManager.FX_KEYPRESS_SPACEBAR
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            audioManager.playSoundEffect(fx, if (effectiveRaw < 0f) -1f else vol)
            return
        }
        runCatching { playPoolSound(ctx, type, slot, vol, false) }
    }

    /** Plays an immediate audition sample in Settings. Returns false if phone is Silent/Vibrate. */
    fun previewSound(ctx: Context, type: String, slot: Int, rawVolume: Float): Boolean {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        val vol = volumeFloat(rawVolume).coerceAtLeast(0.08f)
        if (type == SND_SYSTEM) {
            val fx = when (slot) {
                SLOT_DELETE -> AudioManager.FX_KEYPRESS_DELETE
                SLOT_MOD -> AudioManager.FX_KEYPRESS_SPACEBAR
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            am.playSoundEffect(fx, vol)
            return true
        }
        runCatching { playPoolSound(ctx, type, slot, vol, true) }
        return true
    }

    @Suppress("DEPRECATION")
    private fun vibrateOneShot(vibrator: Vibrator, ms: Long, amplitude: Int) {
        if (!vibrator.hasVibrator() || ms <= 0L) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (vibrator.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                vibrator.vibrate(VibrationEffect.createOneShot(ms, amp))
            } else {
                vibrator.vibrate(ms)
            }
        }
    }

    @JvmStatic
    fun performVibration(ctx: Context?, vibrator: Vibrator?, view: View?, hapticEvent: HapticEvent, customDurationMs: Int) {
        if (hapticEvent == HapticEvent.NO_HAPTICS) return
        val strength = if (ctx != null) {
            syncPrefs(ctx)
            cachedVibStrength
        } else VIB_SYSTEM
        val levelPref = if (ctx != null) cachedHapticLevel else Defaults.PREF_HAPTIC_LEVEL

        if (vibrator != null && !isSystemHaptics(levelPref, strength)) {
            val scale = when (hapticEvent) {
                HapticEvent.KEY_LONG_PRESS -> 1.35f
                HapticEvent.GESTURE_MOVE, HapticEvent.KEY_REPEAT -> 0.65f
                else -> 1f
            }
            val (baseMs, baseAmp) = hapticLevelParams(effectiveHapticLevel(levelPref, strength))
            vibrateOneShot(vibrator, (baseMs * scale).roundToInt().toLong().coerceAtLeast(6L), baseAmp)
            return
        }
        if (vibrator != null && hapticEvent.allowCustomDuration && customDurationMs >= 0) {
            vibrateOneShot(vibrator, customDurationMs.toLong(), VibrationEffect.DEFAULT_AMPLITUDE)
            return
        }
        view?.performHapticFeedback(
            hapticEvent.feedbackConstant,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
    }

    /** Slider audition for one 0..4 level (one-shot path). */
    fun previewHapticLevel(ctx: Context, view: View?, level: Int) {
        val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (vib != null) {
            val (ms, amp) = hapticLevelParams(level)
            vibrateOneShot(vib, ms, amp)
        } else {
            view?.performHapticFeedback(
                HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }
    }

    fun previewVibration(ctx: Context, view: View?, strength: String) {
        val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (vib != null && strength != VIB_SYSTEM) {
            val (ms, amp) = hapticLevelParams(effectiveHapticLevel(Defaults.PREF_HAPTIC_LEVEL, strength))
            vibrateOneShot(vib, ms, amp)
        } else {
            view?.performHapticFeedback(
                HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }
    }
}
