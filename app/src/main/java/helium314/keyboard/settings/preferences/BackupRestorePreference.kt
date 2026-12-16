// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.UserDictionary
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.dialogs.SMBoardDialogStyle
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * SM-Board backup / restore as a single human-readable JSON file, picked and
 * written through the Storage Access Framework (CreateDocument / OpenDocument),
 * so no storage permission is needed.
 *
 * Included: main + protected SharedPreferences (typed), Myanglish custom
 * shortcuts, Myanglish learning counts, and the Android user dictionary
 * (personal / learned words with shortcut, frequency and locale).
 *
 * Never included, on export AND on import (so a hand-edited file cannot inject
 * them either): the Gemini API key and any preference whose key looks like a
 * secret / token / credential, and anything clipboard-related. Clipboard
 * history itself lives in the app database, which is not backed up at all.
 * Restoring therefore keeps the API key already on this device.
 */
@Composable
fun BackupRestorePreference(setting: Setting) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSheet by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<ParsedBackup?>(null) }
    // (title, message) for the iOS-style result alert.
    var result by remember { mutableStateOf<Pair<String, String>?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { exportBackup(ctx, uri) }
            }
            busy = false
            result = outcome.fold(
                onSuccess = { summary ->
                    ctx.getString(R.string.backup_done_title) to
                        ctx.getString(R.string.backup_done_message, summary)
                },
                onFailure = { t ->
                    Log.w(TAG, "backup export failed", t)
                    ctx.getString(R.string.backup_failed_title) to
                        ctx.getString(R.string.backup_error, t.message ?: t.javaClass.simpleName)
                }
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            // Read + fully validate first; nothing is applied until the user
            // confirms the summary dialog below.
            val outcome = withContext(Dispatchers.IO) {
                runCatching { readAndValidateBackup(ctx, uri) }
            }
            busy = false
            outcome.fold(
                onSuccess = { pendingRestore = it },
                onFailure = { t ->
                    Log.w(TAG, "backup import validation failed", t)
                    result = ctx.getString(R.string.restore_failed_title) to
                        ctx.getString(R.string.restore_error, t.message ?: t.javaClass.simpleName)
                }
            )
        }
    }

    Preference(
        name = setting.title,
        description = stringResource(R.string.backup_restore_summary),
        onClick = { if (!busy) showSheet = true }
    )

    if (showSheet) {
        ThreeButtonAlertDialog(
            onDismissRequest = { showSheet = false },
            style = SMBoardDialogStyle.ActionSheet,
            title = { Text(stringResource(R.string.backup_restore_title)) },
            content = { Text(stringResource(R.string.backup_restore_message)) },
            confirmButtonText = stringResource(R.string.button_backup),
            neutralButtonText = stringResource(R.string.button_restore),
            onNeutral = {
                showSheet = false
                importLauncher.launch(
                    arrayOf("application/json", "text/plain", "application/octet-stream")
                )
            },
            onConfirmed = {
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportLauncher.launch("SM-Board_backup_$date.json")
            }
        )
    }

    pendingRestore?.let { backup ->
        ThreeButtonAlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            content = {
                Text(
                    stringResource(
                        R.string.restore_confirm_message,
                        backup.summary(ctx)
                    )
                )
            },
            confirmButtonText = stringResource(R.string.button_restore),
            onConfirmed = {
                pendingRestore = null
                busy = true
                scope.launch {
                    val outcome = withContext(Dispatchers.IO) {
                        runCatching { applyBackup(ctx, backup) }
                    }
                    busy = false
                    result = outcome.fold(
                        onSuccess = { summary ->
                            // Refresh settings UI / keyboard theme for the new prefs.
                            runCatching { helium314.keyboard.latin.checkVersionUpgrade(ctx) }
                            runCatching { SubtypeSettings.reloadEnabledSubtypes(ctx) }
                            runCatching { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
                            (ctx.getActivity() as? SettingsActivity)?.prefChanged()
                            ctx.getString(R.string.restore_done_title) to
                                ctx.getString(R.string.restore_done_message, summary)
                        },
                        onFailure = { t ->
                            Log.w(TAG, "backup restore failed", t)
                            ctx.getString(R.string.restore_failed_title) to
                                ctx.getString(R.string.restore_error, t.message ?: t.javaClass.simpleName)
                        }
                    )
                }
            }
        )
    }

    result?.let { (title, message) ->
        ThreeButtonAlertDialog(
            onDismissRequest = { result = null },
            title = { Text(title) },
            content = { Text(message) },
            confirmButtonText = null,
            cancelButtonText = stringResource(android.R.string.ok),
            onConfirmed = { }
        )
    }
}

// ---------------------------------------------------------------------------
// Backup format
// ---------------------------------------------------------------------------

private const val TAG = "SMBoardBackup"
private const val BACKUP_FORMAT = "smboard-backup"
private const val BACKUP_VERSION = 1
private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024
private const val MAX_PREF_ENTRIES = 5_000
private const val MAX_SHORTCUTS = 10_000
private const val MAX_LEARNING_ENTRIES = 50_000
private const val MAX_DICTIONARY_WORDS = 20_000
private const val MAX_STRING_LENGTH = 100_000

// Separate SharedPreferences files owned by SMBoardMyanglishEngine.
private const val MYANGLISH_LEARNING_PREFS = "smboard_myanglish_user"
private const val MYANGLISH_CUSTOM_PREFS = "smboard_myanglish_custom"

/** Keys that must never leave (or enter) the device through a backup file. */
private fun isExcludedKey(key: String): Boolean {
    if (key == Settings.PREF_TRANS_GEMINI_KEY) return true
    val k = key.lowercase(Locale.US)
    return k.contains("api_key") || k.contains("apikey") || k.contains("api-key") ||
        k.contains("secret") || k.contains("token") || k.contains("password") ||
        k.contains("credential") || k.contains("gemini_key") ||
        // Clipboard settings/history are device-local by design.
        k.contains("clipboard")
}

private data class DictionaryWord(
    val word: String,
    val shortcut: String?,
    val frequency: Int,
    val locale: String?
)

private class ParsedBackup(
    val preferences: Map<String, Any>,
    val protectedPreferences: Map<String, Any>,
    val myanglishShortcuts: Map<String, String>,
    val myanglishLearning: Map<String, Int>,
    val userDictionary: List<DictionaryWord>
) {
    fun summary(ctx: Context): String = ctx.getString(
        R.string.backup_summary,
        preferences.size + protectedPreferences.size,
        myanglishShortcuts.size,
        myanglishLearning.size,
        userDictionary.size
    )
}

// ---------------------------------------------------------------------------
// Export
// ---------------------------------------------------------------------------

private fun exportBackup(ctx: Context, uri: Uri): String {
    val backup = ParsedBackup(
        preferences = readPrefs(ctx.prefs()),
        protectedPreferences = readPrefs(ctx.protectedPrefs()),
        myanglishShortcuts = readStringPrefs(ctx, MYANGLISH_CUSTOM_PREFS),
        myanglishLearning = readIntPrefs(ctx, MYANGLISH_LEARNING_PREFS),
        userDictionary = readUserDictionary(ctx)
    )
    val root = JsonObject(
        linkedMapOf<String, JsonElement>(
            "format" to JsonPrimitive(BACKUP_FORMAT),
            "version" to JsonPrimitive(BACKUP_VERSION),
            "app" to JsonPrimitive("SM-Board"),
            "appVersion" to JsonPrimitive(BuildConfig.VERSION_NAME),
            "exportedAt" to JsonPrimitive(
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date())
            ),
            "preferences" to prefsToJson(backup.preferences),
            "protectedPreferences" to prefsToJson(backup.protectedPreferences),
            "myanglishShortcuts" to JsonObject(
                backup.myanglishShortcuts.mapValues { JsonPrimitive(it.value) }
            ),
            "myanglishLearning" to JsonObject(
                backup.myanglishLearning.mapValues { JsonPrimitive(it.value) }
            ),
            "userDictionary" to JsonArray(backup.userDictionary.map { w ->
                val fields = linkedMapOf<String, JsonElement>(
                    "word" to JsonPrimitive(w.word),
                    "frequency" to JsonPrimitive(w.frequency)
                )
                w.shortcut?.let { fields["shortcut"] = JsonPrimitive(it) }
                w.locale?.let { fields["locale"] = JsonPrimitive(it) }
                JsonObject(fields)
            })
        )
    )
    val text = Json { prettyPrint = true }
        .encodeToString(JsonObject.serializer(), root)
    val stream = ctx.contentResolver.openOutputStream(uri, "wt")
        ?: throw IllegalStateException("Could not open the chosen file for writing")
    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    return backup.summary(ctx)
}

private fun readPrefs(prefs: SharedPreferences): Map<String, Any> {
    val out = LinkedHashMap<String, Any>()
    for ((key, value) in prefs.all) {
        if (key == null || value == null || isExcludedKey(key)) continue
        when (value) {
            is Boolean, is Int, is Long, is Float, is String -> out[key] = value
            is Set<*> -> out[key] = value.filterIsInstance<String>().toSet()
            // Anything else is not a SharedPreferences type; skip it.
        }
    }
    return out
}

private fun readStringPrefs(ctx: Context, name: String): Map<String, String> =
    ctx.getSharedPreferences(name, Context.MODE_PRIVATE).all
        .filterKeys { it != null && !isExcludedKey(it) }
        .mapNotNull { (k, v) -> (v as? String)?.let { k!! to it } }
        .toMap()

private fun readIntPrefs(ctx: Context, name: String): Map<String, Int> =
    ctx.getSharedPreferences(name, Context.MODE_PRIVATE).all
        .filterKeys { it != null && !isExcludedKey(it) }
        .mapNotNull { (k, v) -> (v as? Int)?.let { k!! to it } }
        .toMap()

private fun readUserDictionary(ctx: Context): List<DictionaryWord> {
    val projection = arrayOf(
        UserDictionary.Words.WORD,
        UserDictionary.Words.SHORTCUT,
        UserDictionary.Words.FREQUENCY,
        UserDictionary.Words.LOCALE
    )
    val words = mutableListOf<DictionaryWord>()
    // The provider may be unavailable on some devices; a backup without the
    // dictionary is still useful, so don't fail the whole export for it.
    runCatching {
        ctx.contentResolver.query(
            UserDictionary.Words.CONTENT_URI, projection, null, null, null
        )?.use { cursor ->
            val wordIdx = cursor.getColumnIndex(UserDictionary.Words.WORD)
            val shortcutIdx = cursor.getColumnIndex(UserDictionary.Words.SHORTCUT)
            val freqIdx = cursor.getColumnIndex(UserDictionary.Words.FREQUENCY)
            val localeIdx = cursor.getColumnIndex(UserDictionary.Words.LOCALE)
            if (wordIdx < 0) return@use
            while (cursor.moveToNext() && words.size < MAX_DICTIONARY_WORDS) {
                val word = cursor.getString(wordIdx)?.takeIf { it.isNotBlank() } ?: continue
                words.add(
                    DictionaryWord(
                        word = word,
                        shortcut = if (shortcutIdx >= 0) cursor.getString(shortcutIdx)
                            ?.takeIf { it.isNotBlank() } else null,
                        frequency = if (freqIdx >= 0) cursor.getInt(freqIdx) else 250,
                        locale = if (localeIdx >= 0) cursor.getString(localeIdx)
                            ?.takeIf { it.isNotBlank() } else null
                    )
                )
            }
        }
    }.onFailure { Log.w(TAG, "could not read user dictionary for backup", it) }
    return words
}

private fun prefsToJson(prefs: Map<String, Any>): JsonObject =
    JsonObject(prefs.mapValues { (_, value) ->
        val (type, jsonValue) = when (value) {
            is Boolean -> "boolean" to JsonPrimitive(value)
            is Int -> "int" to JsonPrimitive(value)
            is Long -> "long" to JsonPrimitive(value)
            is Float -> "float" to JsonPrimitive(value)
            is String -> "string" to JsonPrimitive(value)
            is Set<*> -> "stringSet" to JsonArray(
                value.filterIsInstance<String>().sorted().map { JsonPrimitive(it) }
            )
            else -> "string" to JsonPrimitive(value.toString())
        }
        JsonObject(mapOf("type" to JsonPrimitive(type), "value" to jsonValue))
    })

// ---------------------------------------------------------------------------
// Import: read + validate everything before anything is applied
// ---------------------------------------------------------------------------

private fun readAndValidateBackup(ctx: Context, uri: Uri): ParsedBackup {
    val stream = ctx.contentResolver.openInputStream(uri)
        ?: throw IllegalArgumentException("Could not open the chosen file")
    val bytes = stream.use { input ->
        val buffer = ByteArray(64 * 1024)
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > MAX_BACKUP_BYTES)
                throw IllegalArgumentException("Backup file is too large")
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    }
    val root = try {
        Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
    } catch (t: Throwable) {
        throw IllegalArgumentException("This is not a valid SM-Board backup file (not JSON)")
    } ?: throw IllegalArgumentException("This is not a valid SM-Board backup file")

    val format = (root["format"] as? JsonPrimitive)?.contentOrNull
    if (format != BACKUP_FORMAT)
        throw IllegalArgumentException("This is not an SM-Board backup file")
    val version = (root["version"] as? JsonPrimitive)?.intOrNull
        ?: throw IllegalArgumentException("Backup file has no version")
    if (version < 1 || version > BACKUP_VERSION)
        throw IllegalArgumentException(
            "Backup version $version is not supported by this version of SM-Board"
        )

    return ParsedBackup(
        preferences = parsePrefs(root["preferences"], "preferences"),
        protectedPreferences = parsePrefs(root["protectedPreferences"], "protectedPreferences"),
        myanglishShortcuts = parseStringMap(root["myanglishShortcuts"], "myanglishShortcuts", MAX_SHORTCUTS),
        myanglishLearning = parseIntMap(root["myanglishLearning"], "myanglishLearning", MAX_LEARNING_ENTRIES),
        userDictionary = parseUserDictionary(root["userDictionary"])
    )
}

private fun parsePrefs(element: JsonElement?, section: String): Map<String, Any> {
    if (element == null) return emptyMap()
    val obj = element as? JsonObject
        ?: throw IllegalArgumentException("Backup section \"$section\" is damaged")
    if (obj.size > MAX_PREF_ENTRIES)
        throw IllegalArgumentException("Backup section \"$section\" has too many entries")
    val out = LinkedHashMap<String, Any>()
    for ((key, entry) in obj) {
        // Silently drop secrets/clipboard even if a file tries to smuggle them in.
        if (key.isBlank() || isExcludedKey(key)) continue
        val entryObj = entry as? JsonObject
            ?: throw IllegalArgumentException("Backup entry \"$key\" is damaged")
        val type = (entryObj["type"] as? JsonPrimitive)?.contentOrNull
            ?: throw IllegalArgumentException("Backup entry \"$key\" has no type")
        val value = entryObj["value"]
            ?: throw IllegalArgumentException("Backup entry \"$key\" has no value")
        out[key] = when (type) {
            "boolean" -> (value as? JsonPrimitive)?.booleanOrNull
                ?: throw IllegalArgumentException("Backup entry \"$key\" is not a boolean")
            "int" -> (value as? JsonPrimitive)?.intOrNull
                ?: throw IllegalArgumentException("Backup entry \"$key\" is not an integer")
            "long" -> (value as? JsonPrimitive)?.longOrNull
                ?: throw IllegalArgumentException("Backup entry \"$key\" is not a long")
            "float" -> (value as? JsonPrimitive)?.doubleOrNull?.toFloat()
                ?: throw IllegalArgumentException("Backup entry \"$key\" is not a number")
            "string" -> ((value as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull)
                ?.also { checkStringLength(key, it) }
                ?: throw IllegalArgumentException("Backup entry \"$key\" is not a string")
            "stringSet" -> {
                val array = value as? JsonArray
                    ?: throw IllegalArgumentException("Backup entry \"$key\" is not a string set")
                if (array.size > MAX_PREF_ENTRIES)
                    throw IllegalArgumentException("Backup entry \"$key\" is too large")
                array.map { item ->
                    ((item as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull)
                        ?.also { checkStringLength(key, it) }
                        ?: throw IllegalArgumentException("Backup entry \"$key\" is not a string set")
                }.toSet()
            }
            else -> throw IllegalArgumentException("Backup entry \"$key\" has unknown type \"$type\"")
        }
    }
    return out
}

private fun checkStringLength(key: String, value: String) {
    if (value.length > MAX_STRING_LENGTH)
        throw IllegalArgumentException("Backup entry \"$key\" is too large")
}

private fun parseStringMap(element: JsonElement?, section: String, max: Int): Map<String, String> {
    if (element == null) return emptyMap()
    val obj = element as? JsonObject
        ?: throw IllegalArgumentException("Backup section \"$section\" is damaged")
    if (obj.size > max)
        throw IllegalArgumentException("Backup section \"$section\" has too many entries")
    val out = LinkedHashMap<String, String>()
    for ((key, value) in obj) {
        if (key.isBlank() || isExcludedKey(key)) continue
        val text = ((value as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull)
            ?: throw IllegalArgumentException("Backup entry \"$key\" in \"$section\" is not a string")
        checkStringLength(key, text)
        if (text.isNotBlank()) out[key] = text
    }
    return out
}

private fun parseIntMap(element: JsonElement?, section: String, max: Int): Map<String, Int> {
    if (element == null) return emptyMap()
    val obj = element as? JsonObject
        ?: throw IllegalArgumentException("Backup section \"$section\" is damaged")
    if (obj.size > max)
        throw IllegalArgumentException("Backup section \"$section\" has too many entries")
    val out = LinkedHashMap<String, Int>()
    for ((key, value) in obj) {
        if (key.isBlank() || isExcludedKey(key)) continue
        out[key] = (value as? JsonPrimitive)?.intOrNull
            ?: throw IllegalArgumentException("Backup entry \"$key\" in \"$section\" is not an integer")
    }
    return out
}

private fun parseUserDictionary(element: JsonElement?): List<DictionaryWord> {
    if (element == null) return emptyList()
    val array = element as? JsonArray
        ?: throw IllegalArgumentException("Backup section \"userDictionary\" is damaged")
    if (array.size > MAX_DICTIONARY_WORDS)
        throw IllegalArgumentException("Backup has too many dictionary words")
    return array.map { item ->
        val obj = item as? JsonObject
            ?: throw IllegalArgumentException("A dictionary word in the backup is damaged")
        val word = ((obj["word"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull)
            ?.takeIf { it.isNotBlank() && it.length <= 200 }
            ?: throw IllegalArgumentException("A dictionary word in the backup is damaged")
        DictionaryWord(
            word = word,
            shortcut = ((obj["shortcut"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull)
                ?.takeIf { it.isNotBlank() && it.length <= 200 },
            frequency = ((obj["frequency"] as? JsonPrimitive)?.intOrNull ?: 250)
                .coerceIn(1, 255),
            locale = ((obj["locale"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull)
                ?.takeIf { it.isNotBlank() && it.length <= 35 }
        )
    }
}

// ---------------------------------------------------------------------------
// Import: apply (with rollback of the preference files on failure)
// ---------------------------------------------------------------------------

private fun applyBackup(ctx: Context, backup: ParsedBackup): String {
    val prefs = ctx.prefs()
    val protectedPrefs = ctx.protectedPrefs()
    val customPrefs = ctx.getSharedPreferences(MYANGLISH_CUSTOM_PREFS, Context.MODE_PRIVATE)
    val learningPrefs = ctx.getSharedPreferences(MYANGLISH_LEARNING_PREFS, Context.MODE_PRIVATE)

    // Snapshots for rollback; excluded entries (Gemini key, clipboard) are
    // preserved across the restore because they are never in the backup.
    val snapshots = listOf(prefs, protectedPrefs, customPrefs, learningPrefs)
        .map { it to HashMap(it.all) }

    Settings.getInstance().stopListener()
    try {
        replacePrefs(prefs, backup.preferences)
        replacePrefs(protectedPrefs, backup.protectedPreferences)
        replaceStringPrefs(customPrefs, backup.myanglishShortcuts)
        replaceIntPrefs(learningPrefs, backup.myanglishLearning)
    } catch (t: Throwable) {
        snapshots.forEach { (target, snapshot) -> runCatching { writeSnapshot(target, snapshot) } }
        throw t
    } finally {
        Settings.getInstance().startListener()
    }

    // Dictionary words are merged (existing words are kept), so this step is
    // best-effort and does not roll back the settings above.
    val added = mergeUserDictionary(ctx, backup.userDictionary)
    Log.i(TAG, "backup restored, $added dictionary words added")
    return backup.summary(ctx)
}

/** Clears [prefs] and writes [values], keeping this device's excluded entries. */
private fun replacePrefs(prefs: SharedPreferences, values: Map<String, Any>) {
    val preserved = prefs.all.filterKeys { it != null && isExcludedKey(it) }
    val editor = prefs.edit().clear()
    values.forEach { (key, value) -> putValue(editor, key, value) }
    preserved.forEach { (key, value) -> if (key != null && value != null) putValue(editor, key, value) }
    if (!editor.commit()) throw IllegalStateException("Could not save restored settings")
}

private fun replaceStringPrefs(prefs: SharedPreferences, values: Map<String, String>) {
    val editor = prefs.edit().clear()
    values.forEach { (key, value) -> editor.putString(key, value) }
    if (!editor.commit()) throw IllegalStateException("Could not save restored Myanglish shortcuts")
}

private fun replaceIntPrefs(prefs: SharedPreferences, values: Map<String, Int>) {
    val editor = prefs.edit().clear()
    values.forEach { (key, value) -> editor.putInt(key, value) }
    if (!editor.commit()) throw IllegalStateException("Could not save restored Myanglish learning")
}

private fun writeSnapshot(prefs: SharedPreferences, snapshot: Map<String?, Any?>) {
    val editor = prefs.edit().clear()
    snapshot.forEach { (key, value) ->
        if (key != null && value != null) putValue(editor, key, value)
    }
    editor.commit()
}

private fun putValue(editor: SharedPreferences.Editor, key: String, value: Any) {
    when (value) {
        is Boolean -> editor.putBoolean(key, value)
        is Int -> editor.putInt(key, value)
        is Long -> editor.putLong(key, value)
        is Float -> editor.putFloat(key, value)
        is String -> editor.putString(key, value)
        is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
    }
}

private fun mergeUserDictionary(ctx: Context, words: List<DictionaryWord>): Int {
    if (words.isEmpty()) return 0
    val existing = HashSet<String>()
    runCatching {
        ctx.contentResolver.query(
            UserDictionary.Words.CONTENT_URI,
            arrayOf(UserDictionary.Words.WORD, UserDictionary.Words.LOCALE),
            null, null, null
        )?.use { cursor ->
            val wordIdx = cursor.getColumnIndex(UserDictionary.Words.WORD)
            val localeIdx = cursor.getColumnIndex(UserDictionary.Words.LOCALE)
            while (wordIdx >= 0 && cursor.moveToNext()) {
                val locale = if (localeIdx >= 0) cursor.getString(localeIdx) ?: "" else ""
                existing.add(cursor.getString(wordIdx) + "\u0000" + locale)
            }
        }
    }
    var added = 0
    for (word in words) {
        if ((word.word + "\u0000" + (word.locale ?: "")) in existing) continue
        val locale = word.locale?.let {
            // Provider stores Locale.toString() form (en_US); addWord wants a Locale.
            Locale.forLanguageTag(it.replace('_', '-'))
                .takeIf { parsed -> parsed.language.isNotBlank() }
        }
        val ok = runCatching {
            UserDictionary.Words.addWord(ctx, word.word, word.frequency, word.shortcut, locale)
        }.isSuccess
        if (ok) added++
    }
    return added
}
