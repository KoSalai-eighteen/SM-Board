// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.suggestions.SMBoardMyanglishEngine
import helium314.keyboard.latin.SMBoardTapticHelper
import helium314.keyboard.latin.suggestions.MBoardSuggestionHelper
import helium314.keyboard.latin.suggestions.SMBoardTextExpansion
import helium314.keyboard.settings.preferences.Preference
import android.media.AudioManager
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.preferences.ListPreference
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.preferences.ReorderSwitchPreference
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.preferences.SliderPreference
import helium314.keyboard.settings.preferences.SwitchPreference
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.preferences.SwitchPreferenceWithEmojiDictWarning
import helium314.keyboard.latin.utils.previewDark

@Composable
fun PreferencesScreen(
    onClickBack: () -> Unit,
) {
    val prefs = LocalContext.current.prefs()
    val b = (LocalContext.current.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
    val clipboardHistoryEnabled = prefs.getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, Defaults.PREF_ENABLE_CLIPBOARD_HISTORY)
    val items = listOf(
        R.string.settings_category_input,
        Settings.PREF_SHOW_HINTS,
        Settings.PREF_SHOW_MYANMAR_HINTS,
        if (prefs.getBoolean(Settings.PREF_SHOW_HINTS, Defaults.PREF_SHOW_HINTS))
            Settings.PREF_POPUP_KEYS_HINT_ORDER else null,
        Settings.PREF_POPUP_KEYS_ORDER,
        Settings.PREF_SHOW_POPUP_HINTS,
        Settings.PREF_SHOW_TLD_POPUP_KEYS,
        Settings.PREF_POPUP_ON,
        if (AudioAndHapticFeedbackManager.getInstance().hasVibrator())
            Settings.PREF_VIBRATE_ON else null,
        if (prefs.getBoolean(Settings.PREF_VIBRATE_ON, Defaults.PREF_VIBRATE_ON))
            Settings.PREF_VIBRATION_DURATION_SETTINGS else null,
        if (prefs.getBoolean(Settings.PREF_VIBRATE_ON, Defaults.PREF_VIBRATE_ON))
            Settings.PREF_VIBRATE_IN_DND_MODE else null,
        Settings.PREF_SOUND_ON,
        if (prefs.getBoolean(Settings.PREF_SOUND_ON, Defaults.PREF_SOUND_ON))
            Settings.PREF_KEYPRESS_SOUND_VOLUME else null,
        Settings.PREF_SAVE_SUBTYPE_PER_APP,
        Settings.PREF_SHOW_EMOJI_DESCRIPTIONS,
        R.string.settings_category_additional_keys,
        Settings.PREF_IPHONE_LAYOUT,
        Settings.PREF_IPHONE_BOTTOM_BAR,
        Settings.PREF_MYANMAR_4ROW,
        Settings.PREF_MYANGLISH_SPACE_CONVERT,
        Settings.PREF_MYANGLISH_CUSTOM,
        Settings.PREF_TEXT_EXPANSION_ENABLED,
        Settings.PREF_TEXT_EXPANSION_DATA,
        Settings.PREF_SMART_OTP_CHIP,
        Settings.PREF_INLINE_MATH,
        Settings.PREF_IOS_TAPTIC,
        Settings.PREF_VOICE_CLEANUP,
        Settings.PREF_VOICE_SMART_CLEANUP,
        Settings.PREF_VOICE_POST_BAR,
        Settings.PREF_SHIFT_SPACE_SELECT,
        Settings.PREF_DELETE_SWIPE,
        Settings.PREF_MYANGLISH_RESET,
        Settings.PREF_SHOW_NUMBER_ROW,
        if (SubtypeSettings.getEnabledSubtypes(true).any { it.locale().language in localesWithLocalizedNumberRow })
            Settings.PREF_LOCALIZED_NUMBER_ROW else null,
        if (prefs.getBoolean(Settings.PREF_SHOW_HINTS, Defaults.PREF_SHOW_HINTS)
            && prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, Defaults.PREF_SHOW_NUMBER_ROW))
            Settings.PREF_SHOW_NUMBER_ROW_HINTS else null,
        if (!prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, Defaults.PREF_SHOW_NUMBER_ROW))
            Settings.PREF_SHOW_NUMBER_ROW_IN_SYMBOLS else null,
        Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY,
        Settings.PREF_LANGUAGE_SWITCH_KEY,
        Settings.PREF_SHOW_EMOJI_KEY,
        Settings.PREF_SHOW_DPAD_KEY,
        Settings.PREF_REMOVE_REDUNDANT_POPUPS,
        R.string.settings_category_clipboard_history,
        Settings.PREF_ENABLE_CLIPBOARD_HISTORY,
        if (clipboardHistoryEnabled) Settings.PREF_CLIPBOARD_HISTORY_RETENTION_TIME else null,
        if (clipboardHistoryEnabled) Settings.PREF_CLIPBOARD_HISTORY_PINNED_FIRST else null,
        if (clipboardHistoryEnabled) Settings.PREF_CLIPBOARD_USE_FILES else null,
        if (clipboardHistoryEnabled && prefs.getBoolean(Settings.PREF_CLIPBOARD_USE_FILES, Defaults.PREF_CLIPBOARD_USE_FILES))
            Settings.PREF_CLIPBOARD_FILES_SIZE_LIMIT else null,
    )
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.settings_screen_preferences),
        settings = items
    )
}

fun createPreferencesSettings(context: Context) = listOf(
    Setting(context, Settings.PREF_SAVE_SUBTYPE_PER_APP, R.string.save_subtype_per_app) {
        SwitchPreference(it, Defaults.PREF_SAVE_SUBTYPE_PER_APP)
    },
    Setting(context, Settings.PREF_SHOW_HINTS, R.string.show_hints, R.string.show_hints_summary) {
        SwitchPreference(it, Defaults.PREF_SHOW_HINTS) { KeyboardSwitcher.getInstance().reloadKeyboard() }
    },
    Setting(context, Settings.PREF_SHOW_MYANMAR_HINTS, R.string.show_myanmar_hints, R.string.show_myanmar_hints_summary) {
        SwitchPreference(it, Defaults.PREF_SHOW_MYANMAR_HINTS) { KeyboardSwitcher.getInstance().reloadKeyboard() }
    },
    Setting(context, Settings.PREF_POPUP_KEYS_HINT_ORDER, R.string.hint_source) {
        ReorderSwitchPreference(it, Defaults.PREF_POPUP_KEYS_HINT_ORDER)
    },
    Setting(context, Settings.PREF_POPUP_KEYS_ORDER, R.string.popup_order) {
        ReorderSwitchPreference(it, Defaults.PREF_POPUP_KEYS_ORDER)
    },
    Setting(
        context, Settings.PREF_SHOW_TLD_POPUP_KEYS, R.string.show_tld_popup_keys,
        R.string.show_tld_popup_keys_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SHOW_TLD_POPUP_KEYS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SHOW_POPUP_HINTS, R.string.show_popup_hints, R.string.show_popup_hints_summary) {
        SwitchPreference(it, Defaults.PREF_SHOW_POPUP_HINTS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_POPUP_ON, R.string.popup_on_keypress) {
        SwitchPreference(it, Defaults.PREF_POPUP_ON) { KeyboardSwitcher.getInstance().reloadKeyboard() }
    },
    Setting(context, Settings.PREF_VIBRATE_ON, R.string.vibrate_on_keypress) {
        SwitchPreference(it, Defaults.PREF_VIBRATE_ON)
    },
    Setting(context, Settings.PREF_VIBRATE_IN_DND_MODE, R.string.vibrate_in_dnd_mode) {
        SwitchPreference(it, Defaults.PREF_VIBRATE_IN_DND_MODE)
    },
    Setting(context, Settings.PREF_SOUND_ON, R.string.sound_on_keypress) {
        SwitchPreference(it, Defaults.PREF_SOUND_ON)
    },
    Setting(context, Settings.PREF_SHOW_EMOJI_DESCRIPTIONS, R.string.show_emoji_descriptions) {
        SwitchPreferenceWithEmojiDictWarning(it, Defaults.PREF_SHOW_EMOJI_DESCRIPTIONS)
    },
    Setting(context, Settings.PREF_IPHONE_LAYOUT, R.string.smboard_iphone_layout, R.string.smboard_iphone_layout_summary) {
        SwitchPreference(it, Defaults.PREF_IPHONE_LAYOUT) {
            KeyboardLayoutSet.onSystemLocaleChanged()
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        }
    },
    Setting(context, Settings.PREF_IPHONE_BOTTOM_BAR, R.string.smboard_iphone_bottom_bar, R.string.smboard_iphone_bottom_bar_summary) {
        SwitchPreference(it, Defaults.PREF_IPHONE_BOTTOM_BAR) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_MYANMAR_4ROW, R.string.smboard_myanmar_4row, R.string.smboard_myanmar_4row_summary) {
        SwitchPreference(it, Defaults.PREF_MYANMAR_4ROW) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_TEXT_EXPANSION_ENABLED, R.string.smboard_text_expansion, R.string.smboard_text_expansion_summary) {
        SwitchPreference(it, Defaults.PREF_TEXT_EXPANSION_ENABLED)
    },
    Setting(context, Settings.PREF_TEXT_EXPANSION_DATA, R.string.smboard_text_expansion_manage, R.string.smboard_text_expansion_manage_summary) {
        val ctx = LocalContext.current
        var showDialog by remember { mutableStateOf(false) }
        var items by remember { mutableStateOf(SMBoardTextExpansion.getAll(ctx)) }
        Preference(
            name = stringResource(R.string.smboard_text_expansion_manage),
            description = "${stringResource(R.string.smboard_text_expansion_manage_summary)} (${items.size})",
            onClick = {
                items = SMBoardTextExpansion.getAll(ctx)
                showDialog = true
            }
        )
        if (showDialog) {
            var trigInput by remember { mutableStateOf("") }
            var expInput by remember { mutableStateOf("") }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showDialog = false },
                title = { androidx.compose.material3.Text(stringResource(R.string.smboard_text_expansion_manage)) },
                text = {
                    androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxWidth()) {
                        androidx.compose.material3.OutlinedTextField(
                            value = trigInput,
                            onValueChange = { trigInput = it },
                            label = { androidx.compose.material3.Text("Trigger (e.g. ;;addr, ;;pay)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
                        androidx.compose.material3.OutlinedTextField(
                            value = expInput,
                            onValueChange = { expInput = it },
                            label = { androidx.compose.material3.Text("Expanded text") },
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
                        androidx.compose.material3.TextButton(
                            onClick = {
                                if (SMBoardTextExpansion.addOrUpdate(ctx, trigInput, expInput)) {
                                    trigInput = ""
                                    expInput = ""
                                    items = SMBoardTextExpansion.getAll(ctx)
                                }
                            }
                        ) {
                            androidx.compose.material3.Text("+ Add Snippet")
                        }
                        androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            items.forEach { (k, v) ->
                                androidx.compose.foundation.layout.Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    androidx.compose.material3.Text(
                                        "$k → $v",
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2
                                    )
                                    androidx.compose.material3.TextButton(
                                        onClick = {
                                            SMBoardTextExpansion.remove(ctx, k)
                                            items = SMBoardTextExpansion.getAll(ctx)
                                        }
                                    ) {
                                        androidx.compose.material3.Text("×")
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { showDialog = false }) {
                        androidx.compose.material3.Text("Done")
                    }
                }
            )
        }
    },
    Setting(context, Settings.PREF_SMART_OTP_CHIP, R.string.smboard_smart_otp_chip, R.string.smboard_smart_otp_chip_summary) {
        SwitchPreference(it, Defaults.PREF_SMART_OTP_CHIP)
    },
    Setting(context, Settings.PREF_INLINE_MATH, R.string.smboard_inline_math, R.string.smboard_inline_math_summary) {
        SwitchPreference(it, Defaults.PREF_INLINE_MATH) {
            MBoardSuggestionHelper.setInlineMathEnabled(it)
        }
    },
    Setting(context, Settings.PREF_IOS_TAPTIC, R.string.smboard_ios_taptic, R.string.smboard_ios_taptic_summary) {
        SwitchPreference(it, Defaults.PREF_IOS_TAPTIC) {
            SMBoardTapticHelper.invalidateCache()
        }
    },
    Setting(context, Settings.PREF_VOICE_CLEANUP, R.string.smboard_voice_cleanup, R.string.smboard_voice_cleanup_summary) {
        SwitchPreference(it, Defaults.PREF_VOICE_CLEANUP)
    },
    Setting(context, Settings.PREF_VOICE_SMART_CLEANUP, R.string.smboard_voice_smart_cleanup, R.string.smboard_voice_smart_cleanup_summary) {
        SwitchPreference(it, Defaults.PREF_VOICE_SMART_CLEANUP)
    },
    Setting(context, Settings.PREF_VOICE_POST_BAR, R.string.smboard_voice_post_bar, R.string.smboard_voice_post_bar_summary) {
        SwitchPreference(it, Defaults.PREF_VOICE_POST_BAR)
    },
    Setting(context, Settings.PREF_SHIFT_SPACE_SELECT, R.string.smboard_shift_space_select, R.string.smboard_shift_space_select_summary) {
        SwitchPreference(it, Defaults.PREF_SHIFT_SPACE_SELECT)
    },
    Setting(context, Settings.PREF_MYANGLISH_SPACE_CONVERT, R.string.smboard_myanglish_space_convert, R.string.smboard_myanglish_space_convert_summary) {
        SwitchPreference(it, Defaults.PREF_MYANGLISH_SPACE_CONVERT)
    },
    Setting(context, Settings.PREF_MYANGLISH_CUSTOM, R.string.smboard_myanglish_custom, R.string.smboard_myanglish_custom_summary) {
        val ctx = LocalContext.current
        var showDialog by remember { mutableStateOf(false) }
        var shortcuts by remember { mutableStateOf(SMBoardMyanglishEngine.getCustomShortcuts(ctx)) }
        Preference(
            name = stringResource(R.string.smboard_myanglish_custom),
            description = "${stringResource(R.string.smboard_myanglish_custom_summary)} (${shortcuts.size})",
            onClick = {
                shortcuts = SMBoardMyanglishEngine.getCustomShortcuts(ctx)
                showDialog = true
            }
        )
        if (showDialog) {
            var keyInput by remember { mutableStateOf("") }
            var valInput by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showDialog = false },
                title = { Text(stringResource(R.string.smboard_myanglish_custom)) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            label = { Text("Myanglish (e.g. mgb)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = valInput,
                            onValueChange = { valInput = it },
                            label = { Text("မြန်မာစာ (e.g. မင်္ဂလာပါ)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = {
                                if (SMBoardMyanglishEngine.addCustomShortcut(ctx, keyInput, valInput)) {
                                    keyInput = ""
                                    valInput = ""
                                    shortcuts = SMBoardMyanglishEngine.getCustomShortcuts(ctx)
                                }
                            }
                        ) { Text("+ Add Shortcut") }
                        if (shortcuts.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                shortcuts.forEach { (k, v) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("$k → $v")
                                        TextButton(onClick = {
                                            SMBoardMyanglishEngine.removeCustomShortcut(ctx, k)
                                            shortcuts = SMBoardMyanglishEngine.getCustomShortcuts(ctx)
                                        }) { Text("✕") }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDialog = false }) { Text("Done") }
                }
            )
        }
    },
    Setting(context, Settings.PREF_MYANGLISH_RESET, R.string.smboard_myanglish_reset, R.string.smboard_myanglish_reset_summary) {
        val ctx = LocalContext.current
        var showConfirm by remember { mutableStateOf(false) }
        var learnedCount by remember { mutableIntStateOf(SMBoardMyanglishEngine.getLearnedCount(ctx)) }
        Preference(
            name = stringResource(R.string.smboard_myanglish_reset),
            description = "${stringResource(R.string.smboard_myanglish_reset_summary)} ($learnedCount saved)",
            onClick = {
                learnedCount = SMBoardMyanglishEngine.getLearnedCount(ctx)
                showConfirm = true
            }
        )
        if (showConfirm) {
            AlertDialog(
                onDismissRequest = { showConfirm = false },
                title = { Text(stringResource(R.string.smboard_myanglish_reset)) },
                text = { Text("မှတ်သားထားသော Myanglish စာလုံး ($learnedCount) ခုကို ဖျက်ရှင်းမည်လား? (Custom Shortcuts များ မပျောက်ပါ)") },
                confirmButton = {
                    TextButton(onClick = {
                        SMBoardMyanglishEngine.clearUserLearning(ctx)
                        learnedCount = 0
                        showConfirm = false
                        Toast.makeText(ctx, "Myanglish learning ရှင်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                    }) { Text("Reset") }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirm = false }) { Text("Cancel") }
                }
            )
        }
    },
    Setting(context, Settings.PREF_SHOW_NUMBER_ROW, R.string.number_row, R.string.number_row_summary) {
        SwitchPreference(it, Defaults.PREF_SHOW_NUMBER_ROW) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SHOW_NUMBER_ROW_IN_SYMBOLS, R.string.number_row_in_symbols) {
        SwitchPreference(it, Defaults.PREF_SHOW_NUMBER_ROW_IN_SYMBOLS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_LOCALIZED_NUMBER_ROW, R.string.localized_number_row, R.string.localized_number_row_summary) {
        SwitchPreference(it, Defaults.PREF_LOCALIZED_NUMBER_ROW) {
            KeyboardLayoutSet.onSystemLocaleChanged()
            KeyboardSwitcher.getInstance().reloadKeyboard()
        }
    },
    Setting(context, Settings.PREF_SHOW_NUMBER_ROW_HINTS, R.string.number_row_hints) {
        SwitchPreference(it, Defaults.PREF_SHOW_NUMBER_ROW_HINTS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, R.string.show_language_switch_key) {
        SwitchPreference(it, Defaults.PREF_SHOW_LANGUAGE_SWITCH_KEY) { KeyboardSwitcher.getInstance().reloadKeyboard() }
    },
    Setting(context, Settings.PREF_LANGUAGE_SWITCH_KEY, R.string.language_switch_key_behavior) {
        ListPreference(
            it,
            listOf(
                stringResource(R.string.switch_language) to "internal",
                stringResource(R.string.language_switch_key_switch_input_method) to "input_method",
                stringResource(R.string.language_switch_key_switch_both) to "both"
            ),
            Defaults.PREF_LANGUAGE_SWITCH_KEY
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SHOW_EMOJI_KEY, R.string.show_emoji_key) {
        SwitchPreference(it, Defaults.PREF_SHOW_EMOJI_KEY) { KeyboardSwitcher.getInstance().reloadKeyboard() }
    },
    Setting(context, Settings.PREF_SHOW_DPAD_KEY, R.string.show_dpad_key) {
        SwitchPreference(it, Defaults.PREF_SHOW_DPAD_KEY) { KeyboardSwitcher.getInstance().reloadKeyboard() }
    },
    Setting(context, Settings.PREF_REMOVE_REDUNDANT_POPUPS,
        R.string.remove_redundant_popups, R.string.remove_redundant_popups_summary)
    {
        SwitchPreference(it, Defaults.PREF_REMOVE_REDUNDANT_POPUPS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_ENABLE_CLIPBOARD_HISTORY,
        R.string.enable_clipboard_history, R.string.enable_clipboard_history_summary)
    {
        val ctx = LocalContext.current
        SwitchPreference(it, Defaults.PREF_ENABLE_CLIPBOARD_HISTORY) { ClipboardDao.getInstance(ctx)?.clearNonPinned() }
    },
    Setting(context, Settings.PREF_CLIPBOARD_HISTORY_RETENTION_TIME, R.string.clipboard_history_retention_time) { setting ->
        val ctx = LocalContext.current
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_CLIPBOARD_HISTORY_RETENTION_TIME,
            description = {
                if (it > 120) stringResource(R.string.settings_no_limit)
                else stringResource(R.string.abbreviation_unit_minutes, it.toString())
            },
            range = 1f..121f,
        ) { ClipboardDao.getInstance(ctx)?.clearOldClips(true) }
    },
    Setting(context, Settings.PREF_CLIPBOARD_HISTORY_PINNED_FIRST, R.string.clipboard_history_pinned_first) {
        SwitchPreference(it, Defaults.PREF_CLIPBOARD_HISTORY_PINNED_FIRST)
    },
    Setting(context, Settings.PREF_CLIPBOARD_USE_FILES, R.string.clipboard_history_files) {
        val ctx = LocalContext.current
        SwitchPreference(it, Defaults.PREF_CLIPBOARD_USE_FILES) {
            ClipboardDao.getInstance(ctx)?.cleanupFiles(ctx.prefs())
        }
    },
    Setting(context, Settings.PREF_CLIPBOARD_FILES_SIZE_LIMIT, R.string.clipboard_history_max_file_size) { setting ->
        val ctx = LocalContext.current
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_CLIPBOARD_FILES_SIZE_LIMIT,
            description = {
                if (it > 1000) stringResource(R.string.settings_no_limit)
                else stringResource(R.string.abbreviation_unit_mb, it.toString())
            },
            range = 1f..1001f,
        ) { ClipboardDao.getInstance(ctx)?.cleanupFiles(ctx.prefs()) }
    },
    Setting(context, Settings.PREF_VIBRATION_DURATION_SETTINGS, R.string.prefs_keypress_vibration_duration_settings) { setting ->
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_VIBRATION_DURATION_SETTINGS,
            description = {
                if (it < 0) stringResource(R.string.settings_system_default)
                else stringResource(R.string.abbreviation_unit_milliseconds, it.toString())
            },
            range = -1f..100f,
            onValueChanged = { it?.let { AudioAndHapticFeedbackManager.getInstance().vibrate(it.toLong()) } }
        )
    },
    Setting(context, Settings.PREF_KEYPRESS_SOUND_VOLUME, R.string.prefs_keypress_sound_volume_settings) { setting ->
        val audioManager = LocalContext.current.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_KEYPRESS_SOUND_VOLUME,
            description = {
                if (it < 0) stringResource(R.string.settings_system_default)
                else (it * 100).toInt().toString()
            },
            range = -0.01f..1f,
            onValueChanged = { it?.let { audioManager.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, it) } }
        )
    },
)

private val localesWithLocalizedNumberRow = listOf("ar", "bn", "ckb", "fa", "gu", "hi", "kn", "mr", "ne", "th", "ur")

@Preview
@Composable
private fun Preview() {
    initPreview(LocalContext.current)
    Theme(previewDark) {
        Surface {
            PreferencesScreen { }
        }
    }
}
