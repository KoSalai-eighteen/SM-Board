// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.SMBoardGlassHelper
import helium314.keyboard.keyboard.SMBoardSnowHelper
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.SMBoardAppIconHelper
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsWithoutKey
import helium314.keyboard.settings.dialogs.ColorThemePickerDialog
import helium314.keyboard.settings.dialogs.CustomizeIconsDialog
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.preferences.BackgroundImagePref
import helium314.keyboard.settings.preferences.CustomFontPreference
import helium314.keyboard.settings.preferences.IosPillSwitch
import helium314.keyboard.settings.preferences.KeyboardScalePreference
import helium314.keyboard.settings.preferences.ListPreference
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SliderPreference
import helium314.keyboard.settings.preferences.SwitchPreference
import helium314.keyboard.settings.preferences.TextInputPreference

private data class VisualThemeCardData(
    val id: String,
    val title: String,
    val category: String,
    val isSplitAuto: Boolean,
    val leftBg: Color,
    val leftKey: Color,
    val leftFn: Color,
    val leftText: Color,
    val rightBg: Color = leftBg,
    val rightKey: Color = leftKey,
    val rightFn: Color = leftFn,
    val rightText: Color = leftText,
    val accent: Color = Color(0xFF0A84FF),
)

private val VISUAL_THEME_CARDS = listOf(
    VisualThemeCardData(
        id = "hyperos4_auto",
        title = "HyperOS 4",
        category = "HyperOS",
        isSplitAuto = true,
        leftBg = Color(0xFFF0F1F4),
        leftKey = Color(0xFFFFFFFF),
        leftFn = Color(0xFFE3E5EA),
        leftText = Color(0xFF1B1B1F),
        rightBg = Color(0xFF121214),
        rightKey = Color(0xFF2E2E33),
        rightFn = Color(0xFF232328),
        rightText = Color(0xFFF5F5F7),
        accent = Color(0xFFFF6900),
    ),
    VisualThemeCardData(
        id = "ios27_auto",
        title = "iOS 27 Auto",
        category = "iOS",
        isSplitAuto = true,
        leftBg = Color(0xFFE5E7EC),
        leftKey = Color(0xFFFFFFFF),
        leftFn = Color(0xFFC8CCD4),
        leftText = Color(0xFF0D0E12),
        rightBg = Color(0xFF1E1F23),
        rightKey = Color(0xFF43454B),
        rightFn = Color(0xFF2E3036),
        rightText = Color(0xFFFFFFFF),
        accent = Color(0xFF0A84FF),
    ),
    VisualThemeCardData(
        id = "liquid_glass_auto",
        title = "Liquid Glass",
        category = "Liquid Glass",
        isSplitAuto = true,
        leftBg = Color(0xFFD1D3D9),
        leftKey = Color(0xFFFFFFFF),
        leftFn = Color(0xFFABB0BA),
        leftText = Color(0xFF0D0E12),
        rightBg = Color(0xFF1C1C1E),
        rightKey = Color(0xFF3A3A3C),
        rightFn = Color(0xFF2C2C2E),
        rightText = Color(0xFFFFFFFF),
        accent = Color(0xFF0A84FF),
    ),
    VisualThemeCardData(
        id = "ultra_auto",
        title = "Ultra Auto",
        category = "Liquid Glass",
        isSplitAuto = true,
        leftBg = Color(0xFFD8E6FA),
        leftKey = Color(0xE8FFFFFF),
        leftFn = Color(0xFFC9D8EE),
        leftText = Color(0xFF0D111A),
        rightBg = Color(0xFF1E1F23),
        rightKey = Color(0xFF3A3A3C),
        rightFn = Color(0xFF2C2C2E),
        rightText = Color(0xFFFFFFFF),
        accent = Color(0xFF0A84FF),
    ),
    VisualThemeCardData(
        id = "xmas_auto",
        title = "Xmas Auto",
        category = "Christmas",
        isSplitAuto = true,
        leftBg = Color(0xFFE4EFE7),
        leftKey = Color(0xFFFFFEF9),
        leftFn = Color(0xFFCFE0D4),
        leftText = Color(0xFF14231C),
        rightBg = Color(0xFF4A0E1A),
        rightKey = Color(0xFF9A2A3C),
        rightFn = Color(0xFF701B29),
        rightText = Color(0xFFFFFFFF),
        accent = Color(0xFFC1272D),
    ),
    VisualThemeCardData(
        id = "xmas_glass_auto",
        title = "Christmas Glass",
        category = "Christmas",
        isSplitAuto = true,
        leftBg = Color(0xFFDCEEE2),
        leftKey = Color(0xFFFFFDF5),
        leftFn = Color(0xFFC4DCCB),
        leftText = Color(0xFF10231A),
        rightBg = Color(0xFF0B2E22),
        rightKey = Color(0xFF1B5440),
        rightFn = Color(0xFF113C2D),
        rightText = Color(0xFFF7F3E8),
        accent = Color(0xFFD9A441),
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.prefs() }
    val dark = isSystemInDarkTheme()
    var prefTick by remember { mutableIntStateOf(0) }
    var testText by remember { mutableStateOf("") }
    var showClassicAll by rememberSaveable { mutableStateOf(false) }
    var showDayPicker by remember { mutableStateOf(false) }
    var showNightPicker by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf<String?>(null) }
    var themeCategory by rememberSaveable { mutableStateOf("All") }
    var previewCard by remember { mutableStateOf<VisualThemeCardData?>(null) }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> prefTick++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")

    val canAutoDayNight = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    val dayNightMode = remember(prefTick) {
        canAutoDayNight && prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT)
    }

    if (showClassicAll) {
        val items = listOf(
            R.string.settings_screen_theme,
            if (canAutoDayNight) Settings.PREF_THEME_DAY_NIGHT else null,
            Settings.PREF_THEME_COLORS,
            if (dayNightMode) Settings.PREF_THEME_COLORS_NIGHT else null,
            SettingsWithoutKey.BACKGROUND_IMAGE,
            SettingsWithoutKey.BACKGROUND_IMAGE_LANDSCAPE,
            R.string.settings_category_miscellaneous,
            Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX,
            Settings.PREF_SPACE_BAR_TEXT,
            SettingsWithoutKey.CUSTOM_FONT,
            SettingsWithoutKey.CUSTOM_EMOJI_FONT,
            if (prefs.getInt(Settings.PREF_EMOJI_MAX_SDK, 0) >= 24)
                Settings.PREF_EMOJI_SKIN_TONE else null,
            helium314.keyboard.settings.SettingsMoreSection,
            Settings.PREF_THEME_STYLE,
            Settings.PREF_ICON_STYLE,
            Settings.PREF_THEME_KEY_BORDERS,
            Settings.PREF_ROUNDED_CORNERS,
            Settings.PREF_NAVBAR_COLOR,
            Settings.PREF_ENABLE_SPLIT_KEYBOARD,
            if (prefs.getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE, Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
                || prefs.getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD, Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
                || prefs.getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED, Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
                || prefs.getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED_LANDSCAPE, Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
            ) Settings.PREF_SPLIT_SPACER_SCALE_PREFIX else null,
            if (prefs.getBoolean(Settings.PREF_THEME_KEY_BORDERS, Defaults.PREF_THEME_KEY_BORDERS))
                Settings.PREF_KEY_GAP_SCALE_PREFIX else null,
            Settings.PREF_BOTTOM_ROW_SCALE_PREFIX,
            Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX,
            Settings.PREF_SIDE_PADDING_SCALE_PREFIX,
            Settings.PREF_FONT_SCALE,
            if (prefs.getBoolean(Settings.PREF_SHOW_HINTS, Defaults.PREF_SHOW_HINTS)) Settings.PREF_HINT_FONT_SCALE else null,
        )
        SearchSettingsScreen(
            onClickBack = { showClassicAll = false },
            title = "All Appearance Options",
            settings = items
        )
        return
    }

    val dayTheme = remember(prefTick) { prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS) ?: Defaults.PREF_THEME_COLORS }
    val nightTheme = remember(prefTick) { prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT) ?: Defaults.PREF_THEME_COLORS_NIGHT }
    val iphoneLayout = remember(prefTick) { prefs.getBoolean(Settings.PREF_IPHONE_LAYOUT, Defaults.PREF_IPHONE_LAYOUT) }
    val iphoneBottomBar = remember(prefTick) { prefs.getBoolean(Settings.PREF_IPHONE_BOTTOM_BAR, Defaults.PREF_IPHONE_BOTTOM_BAR) }
    val oneHandedOn = remember(prefTick) {
        (0 until 8).any { idx ->
            prefs.getBoolean(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, idx, 3), false)
        }
    }
    val roundedCorners = remember(prefTick) { prefs.getBoolean(Settings.PREF_ROUNDED_CORNERS, Defaults.PREF_ROUNDED_CORNERS) }
    val glassPopup = remember(prefTick) { prefs.getBoolean(Settings.PREF_LIQUID_GLASS_POPUP, Defaults.PREF_LIQUID_GLASS_POPUP) }
    val xmasSnowfall = remember(prefTick) { prefs.getBoolean(Settings.PREF_XMAS_SNOWFALL, Defaults.PREF_XMAS_SNOWFALL) }
    val keyBorders = remember(prefTick) { prefs.getBoolean(Settings.PREF_THEME_KEY_BORDERS, Defaults.PREF_THEME_KEY_BORDERS) }
    val fontScale = remember(prefTick) { prefs.getFloat(Settings.PREF_FONT_SCALE, Defaults.PREF_FONT_SCALE) }
    val emojiScale = remember(prefTick) { prefs.getFloat(Settings.PREF_EMOJI_FONT_SCALE, Defaults.PREF_EMOJI_FONT_SCALE) }
    val hasCustomFont = remember(prefTick) { Settings.getCustomFontFile(ctx).exists() }
    val selectedAppIcon = remember(prefTick) { SMBoardAppIconHelper.currentIcon(ctx) }

    val selectedCardId = when {
        dayNightMode && dayTheme == KeyboardTheme.THEME_HYPEROS4_LIGHT && nightTheme == KeyboardTheme.THEME_HYPEROS4_DARK -> "hyperos4_auto"
        dayNightMode && dayTheme == KeyboardTheme.THEME_IOS27_LIGHT && nightTheme == KeyboardTheme.THEME_IOS27_DARK -> "ios27_auto"
        dayNightMode && dayTheme == KeyboardTheme.THEME_LIQUID_GLASS_LIGHT && nightTheme == KeyboardTheme.THEME_LIQUID_GLASS_DARK -> "liquid_glass_auto"
        dayNightMode && dayTheme == KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT && nightTheme == KeyboardTheme.THEME_LIQUID_CLEAR_DARK -> "ultra_auto"
        dayNightMode && dayTheme == KeyboardTheme.THEME_XMAS_SNOW_LIGHT && nightTheme == KeyboardTheme.THEME_XMAS_CRIMSON_DARK -> "xmas_auto"
        dayNightMode && dayTheme == KeyboardTheme.THEME_XMAS_GLASS_LIGHT && nightTheme == KeyboardTheme.THEME_XMAS_GLASS_DARK -> "xmas_glass_auto"
        !dayNightMode -> dayTheme
        else -> ""
    }

    fun reloadKeyboardNow(rebuildLayout: Boolean = false) {
        runCatching { SMBoardGlassHelper.invalidateCache() }
        if (rebuildLayout) runCatching { KeyboardLayoutSet.onSystemLocaleChanged() }
        runCatching { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    }

    fun applyVisualCard(cardId: String) {
        prefs.edit {
            putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_ROUNDED)
            putBoolean(Settings.PREF_THEME_KEY_BORDERS, true)
            when (cardId) {
                "hyperos4_auto" -> {
                    putBoolean(Settings.PREF_THEME_DAY_NIGHT, true)
                    putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_HYPEROS4_LIGHT)
                    putString(Settings.PREF_THEME_COLORS_NIGHT, KeyboardTheme.THEME_HYPEROS4_DARK)
                }
                "ios27_auto" -> {
                    putBoolean(Settings.PREF_THEME_DAY_NIGHT, true)
                    putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_IOS27_LIGHT)
                    putString(Settings.PREF_THEME_COLORS_NIGHT, KeyboardTheme.THEME_IOS27_DARK)
                }
                "liquid_glass_auto" -> {
                    putBoolean(Settings.PREF_THEME_DAY_NIGHT, true)
                    putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_LIQUID_GLASS_LIGHT)
                    putString(Settings.PREF_THEME_COLORS_NIGHT, KeyboardTheme.THEME_LIQUID_GLASS_DARK)
                }
                "ultra_auto" -> {
                    putBoolean(Settings.PREF_THEME_DAY_NIGHT, true)
                    putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT)
                    putString(Settings.PREF_THEME_COLORS_NIGHT, KeyboardTheme.THEME_LIQUID_CLEAR_DARK)
                }
                "xmas_auto" -> {
                    putBoolean(Settings.PREF_THEME_DAY_NIGHT, true)
                    putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_XMAS_SNOW_LIGHT)
                    putString(Settings.PREF_THEME_COLORS_NIGHT, KeyboardTheme.THEME_XMAS_CRIMSON_DARK)
                }
                "xmas_glass_auto" -> {
                    putBoolean(Settings.PREF_THEME_DAY_NIGHT, true)
                    putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_XMAS_GLASS_LIGHT)
                    putString(Settings.PREF_THEME_COLORS_NIGHT, KeyboardTheme.THEME_XMAS_GLASS_DARK)
                }
                else -> {
                    putBoolean(Settings.PREF_THEME_DAY_NIGHT, false)
                    putString(Settings.PREF_THEME_COLORS, cardId)
                }
            }
        }
        reloadKeyboardNow()
    }

    val bgColor = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val cardColor = if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val cardBorder = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val titleColor = if (dark) Color(0xFFFFFFFF) else Color(0xFF111114)
    val subColor = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val divColor = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val accentBlue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)

    val emojiSizeLabel = when {
        emojiScale >= 1.15f -> "Large"
        emojiScale <= 0.85f -> "Small"
        else -> "${(emojiScale * 100).toInt()}%"
    }
    val fontLabel = if (hasCustomFont) "Custom · ${(fontScale * 100).toInt()}%" else "System · ${(fontScale * 100).toInt()}%"
    val themeSummary = if (dayNightMode) "Auto" else dayTheme.getStringResourceOrName("theme_name_", ctx)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
            ) {
                // iOS Back Chevron
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClickBack),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val p = Path().apply {
                            moveTo(size.width * 0.65f, size.height * 0.14f)
                            lineTo(size.width * 0.25f, size.height * 0.50f)
                            lineTo(size.width * 0.65f, size.height * 0.86f)
                        }
                        drawPath(
                            path = p,
                            color = accentBlue,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }

                // Large Title
                Text(
                    text = "Appearance",
                    color = titleColor,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                    modifier = Modifier.padding(start = 2.dp, bottom = 18.dp)
                )

                // Section Label
                Text(
                    text = "THEMES & VISUALS",
                    color = subColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                    modifier = Modifier.padding(start = 12.dp, bottom = 10.dp)
                )

                // Main Grouped Card (Preview Carousel + Core Appearance Controls)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = cardColor,
                    border = BorderStroke(0.6.dp, cardBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Theme gallery: Light/Dark auto families only.
                        // Fixed Light-only / Dark-only themes stay in "All Themes & Background".
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("All", "HyperOS", "iOS", "Liquid Glass", "Christmas").forEach { cat ->
                                val isOn = themeCategory == cat
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (isOn) accentBlue else if (dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EE))
                                        .clickable { themeCategory = cat }
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = cat,
                                        color = if (isOn) Color.White else subColor,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VISUAL_THEME_CARDS
                                .filter { themeCategory == "All" || it.category == themeCategory }
                                .chunked(3)
                                .forEach { rowCards ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowCards.forEach { card ->
                                            MiniKeyboardThemeCard(
                                                data = card,
                                                selected = selectedCardId == card.id,
                                                accentBlue = accentBlue,
                                                labelColor = titleColor,
                                                modifier = Modifier.weight(1f),
                                                onClick = { previewCard = card }
                                            )
                                        }
                                        repeat(3 - rowCards.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                        }

                        HorizontalDivider(color = divColor, thickness = 0.6.dp)

                        AppearanceNavRow(
                            title = "All Themes & Background",
                            valueText = themeSummary,
                            titleColor = titleColor,
                            subColor = subColor,
                            onClick = { activeSheet = "themes" }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceNavRow(
                            title = "Font & Key Text",
                            valueText = fontLabel,
                            titleColor = titleColor,
                            subColor = subColor,
                            onClick = { activeSheet = "font" }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceNavRow(
                            title = "Emoji Style & Size",
                            valueText = emojiSizeLabel,
                            titleColor = titleColor,
                            subColor = subColor,
                            onClick = { activeSheet = "emoji" }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceToggleRow(
                            title = "iPhone Layout",
                            subtitle = "123 · Space · Return ရှင်းလင်းသောပုံစံ",
                            checked = iphoneLayout,
                            titleColor = titleColor,
                            subColor = subColor,
                            onToggle = { next ->
                                prefs.edit {
                                    putBoolean(Settings.PREF_IPHONE_LAYOUT, next)
                                    if (next) {
                                        putBoolean(Settings.PREF_IPHONE_BOTTOM_BAR, true)
                                        putBoolean(Settings.PREF_ROUNDED_CORNERS, true)
                                    }
                                }
                                reloadKeyboardNow(rebuildLayout = true)
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceToggleRow(
                            title = "Premium Rounded Corners",
                            subtitle = null,
                            checked = roundedCorners,
                            titleColor = titleColor,
                            subColor = subColor,
                            onToggle = { next ->
                                prefs.edit { putBoolean(Settings.PREF_ROUNDED_CORNERS, next) }
                                reloadKeyboardNow()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceToggleRow(
                            title = "Liquid Glass Key Popup",
                            subtitle = "ခလုတ်နှိပ်ချိန် ဖန်သားပြင်ကြည် Popup",
                            checked = glassPopup,
                            titleColor = titleColor,
                            subColor = subColor,
                            onToggle = { next ->
                                prefs.edit { putBoolean(Settings.PREF_LIQUID_GLASS_POPUP, next) }
                                reloadKeyboardNow()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceToggleRow(
                            title = "Christmas Snowfall",
                            subtitle = "ခရစ္စမတ် Theme တွင် နှင်းပွင့်ကျ Animation",
                            checked = xmasSnowfall,
                            titleColor = titleColor,
                            subColor = subColor,
                            onToggle = { next ->
                                prefs.edit { putBoolean(Settings.PREF_XMAS_SNOWFALL, next) }
                                SMBoardSnowHelper.invalidateCache()
                                reloadKeyboardNow()
                            }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Second Compact Card for Extra Layout Switches & Classic Settings
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = cardColor,
                    border = BorderStroke(0.6.dp, cardBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AppearanceToggleRow(
                            title = "One-Handed Mode",
                            subtitle = "ကီးဘုတ်တစ်ခြမ်းကပ်ခြင်း (အပြည့်ပြန်ချဲ့ရန် ပိတ်ပါ)",
                            checked = oneHandedOn,
                            titleColor = titleColor,
                            subColor = subColor,
                            onToggle = { next ->
                                prefs.edit {
                                    if (next) {
                                        putBoolean(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, 0, 3), true)
                                    } else {
                                        for (idx in 0 until 8) {
                                            putBoolean(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, idx, 3), false)
                                        }
                                    }
                                }
                                runCatching { Settings.getInstance().writeOneHandedModeEnabled(next) }
                                runCatching { KeyboardSwitcher.getInstance().setOneHandedModeEnabled(next, true) }
                                reloadKeyboardNow()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceToggleRow(
                            title = "iPhone Bottom Bar",
                            subtitle = "အောက်ခြေ Globe 🌐 နှင့် Mic 🎙️ ဘား",
                            checked = iphoneBottomBar,
                            titleColor = titleColor,
                            subColor = subColor,
                            onToggle = { next ->
                                prefs.edit { putBoolean(Settings.PREF_IPHONE_BOTTOM_BAR, next) }
                                reloadKeyboardNow()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceToggleRow(
                            title = "Key Borders",
                            subtitle = "ခလုတ်အနားသတ်မျဉ်း",
                            checked = keyBorders,
                            titleColor = titleColor,
                            subColor = subColor,
                            onToggle = { next ->
                                prefs.edit { putBoolean(Settings.PREF_THEME_KEY_BORDERS, next) }
                                reloadKeyboardNow()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = divColor, thickness = 0.6.dp)

                        AppearanceNavRow(
                            title = "Height, Scale & More",
                            valueText = "Customize",
                            titleColor = titleColor,
                            subColor = subColor,
                            onClick = { showClassicAll = true }
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = "APP ICON",
                    color = subColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                    modifier = Modifier.padding(start = 12.dp, bottom = 10.dp)
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = cardColor,
                    border = BorderStroke(0.6.dp, cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val iconChoices = listOf(
                            Triple(SMBoardAppIconHelper.ICON_DEFAULT, "Default", Pair(Color(0xFF007AFF), Color(0xFFFFFFFF))),
                            Triple(SMBoardAppIconHelper.ICON_OBSIDIAN, "Obsidian", Pair(Color(0xFF0B0C10), Color(0xFF0A84FF))),
                            Triple(SMBoardAppIconHelper.ICON_GLASS, "Glass", Pair(Color(0xFFDCE9FA), Color(0xFF1E2532))),
                            Triple(SMBoardAppIconHelper.ICON_EMERALD, "Emerald", Pair(Color(0xFF34C759), Color(0xFFFFFFFF))),
                            Triple(SMBoardAppIconHelper.ICON_CHRISTMAS, "Holiday", Pair(Color(0xFFB71C1C), Color(0xFFFFD54F))),
                        )
                        iconChoices.forEach { (id, label, cols) ->
                            val isSel = selectedAppIcon == id
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { SMBoardAppIconHelper.applyIcon(ctx, id) }
                                    .padding(horizontal = 2.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(cols.first)
                                        .border(
                                            if (isSel) BorderStroke(2.2.dp, accentBlue) else BorderStroke(0.8.dp, cardBorder),
                                            RoundedCornerShape(14.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "SM",
                                        color = cols.second,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = label,
                                    color = if (isSel) accentBlue else subColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
            }

            // Pinned Floating Test Typing Bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                shape = RoundedCornerShape(24.dp),
                color = cardColor,
                border = BorderStroke(0.8.dp, cardBorder),
                shadowElevation = if (dark) 0.dp else 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = testText,
                        onValueChange = { testText = it },
                        textStyle = TextStyle(color = titleColor, fontSize = 15.sp),
                        cursorBrush = SolidColor(accentBlue),
                        maxLines = 2,
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (testText.isEmpty()) {
                                Text(
                                    text = "Tap to try your new theme...",
                                    color = subColor.copy(alpha = 0.78f),
                                    fontSize = 15.sp
                                )
                            }
                            inner()
                        }
                    )
                    if (testText.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_close_rounded),
                            contentDescription = "Clear",
                            tint = subColor,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { testText = "" }
                        )
                    }
                }
            }
        }
    }

    if (showDayPicker) {
        ColorThemePickerDialog(
            onDismissRequest = { showDayPicker = false },
            setting = Setting(ctx, Settings.PREF_THEME_COLORS, R.string.theme_colors) {},
            isNight = false,
            default = Defaults.PREF_THEME_COLORS
        )
    }
    if (showNightPicker) {
        ColorThemePickerDialog(
            onDismissRequest = { showNightPicker = false },
            setting = Setting(ctx, Settings.PREF_THEME_COLORS_NIGHT, R.string.theme_colors_night) {},
            isNight = true,
            default = Defaults.PREF_THEME_COLORS_NIGHT
        )
    }

    previewCard?.let { card ->
        ModalBottomSheet(
            onDismissRequest = { previewCard = null },
            containerColor = if (dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7),
            contentColor = titleColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
            ) {
                ThemePreviewKeyboard(data = card)
                Text(
                    text = card.title,
                    color = titleColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 16.dp)
                )
                Text(
                    text = "Light / Dark auto — follows your system setting",
                    color = subColor,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.6f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentBlue)
                            .clickable {
                                applyVisualCard(card.id)
                                previewCard = null
                            }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selectedCardId == card.id) "Applied" else "Apply",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EE))
                            .clickable { previewCard = null }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Close",
                            color = titleColor,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (activeSheet != null) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            containerColor = if (dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7),
            contentColor = titleColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
            ) {
                when (activeSheet) {
                    "themes" -> {
                        Text(
                            text = "Themes & Background",
                            color = titleColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp, bottom = 12.dp)
                        )
                        if (canAutoDayNight) {
                            SwitchPreference(
                                name = stringResource(R.string.day_night_mode),
                                description = stringResource(R.string.day_night_mode_summary),
                                key = Settings.PREF_THEME_DAY_NIGHT,
                                default = Defaults.PREF_THEME_DAY_NIGHT
                            ) { reloadKeyboardNow() }
                        }
                        Preference(
                            name = stringResource(R.string.theme_colors),
                            description = dayTheme.getStringResourceOrName("theme_name_", ctx),
                            onClick = { activeSheet = null; showDayPicker = true }
                        )
                        if (dayNightMode) {
                            Preference(
                                name = stringResource(R.string.theme_colors_night),
                                description = nightTheme.getStringResourceOrName("theme_name_", ctx),
                                onClick = { activeSheet = null; showNightPicker = true }
                            )
                        }
                        BackgroundImagePref(
                            Setting(ctx, SettingsWithoutKey.BACKGROUND_IMAGE, R.string.customize_background_image) {},
                            false
                        )
                        BackgroundImagePref(
                            Setting(ctx, SettingsWithoutKey.BACKGROUND_IMAGE_LANDSCAPE, R.string.customize_background_image_landscape) {},
                            true
                        )
                    }
                    "font" -> {
                        Text(
                            text = "Font & Key Text",
                            color = titleColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp, bottom = 12.dp)
                        )
                        CustomFontPreference(
                            Setting(ctx, SettingsWithoutKey.CUSTOM_FONT, R.string.custom_font) {},
                            Settings.getCustomFontFile(ctx),
                            R.string.custom_font
                        )
                        SliderPreference(
                            name = stringResource(R.string.prefs_font_scale),
                            key = Settings.PREF_FONT_SCALE,
                            default = Defaults.PREF_FONT_SCALE,
                            range = 0.5f..1.5f,
                            description = { "${(100 * it).toInt()}%" }
                        ) { reloadKeyboardNow() }
                    }
                    "emoji" -> {
                        Text(
                            text = "Emoji Style & Size",
                            color = titleColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp, bottom = 12.dp)
                        )
                        CustomFontPreference(
                            Setting(ctx, SettingsWithoutKey.CUSTOM_EMOJI_FONT, R.string.custom_emoji_font) {},
                            Settings.getCustomEmojiFontFile(ctx),
                            R.string.custom_emoji_font
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun ThemePreviewKeyboard(data: VisualThemeCardData) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
    ) {
        if (data.isSplitAuto) {
            Row(modifier = Modifier.matchParentSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(data.leftBg))
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(data.rightBg))
            }
        } else {
            Box(modifier = Modifier.matchParentSize().background(data.leftBg))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val rows = listOf(
                "1234567890",
                "qwertyuiop",
                "asdfghjkl",
                "zxcvbnm"
            )
            rows.forEach { rowChars ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowChars.forEachIndexed { idx, ch ->
                        val useRight = data.isSplitAuto && idx >= (rowChars.length + 1) / 2
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (useRight) data.rightKey else data.leftKey),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = ch.toString(),
                                color = if (useRight) data.rightText else data.leftText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.4f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(data.leftFn),
                    contentAlignment = Alignment.Center
                ) {
                    Text("123", color = data.leftText, fontSize = 13.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(3.4f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (data.isSplitAuto) data.rightKey else data.leftKey)
                )
                Box(
                    modifier = Modifier
                        .weight(1.6f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(data.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text("return", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MiniKeyboardThemeCard(
    data: VisualThemeCardData,
    selected: Boolean,
    accentBlue: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val borderStroke = if (selected) BorderStroke(2.2.dp, accentBlue) else BorderStroke(0.8.dp, Color.Gray.copy(alpha = 0.28f))
    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(shape)
                .border(borderStroke, shape)
        ) {
            if (data.isSplitAuto) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(data.leftBg))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(data.rightBg))
                }
            } else {
                Box(modifier = Modifier.fillMaxSize().background(data.leftBg))
            }

            // Miniature keyboard preview: flat keys, iOS proportions
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val rows = listOf(
                    listOf("q", "w", "e", "r", "t", "y", "u"),
                    listOf("a", "s", "d", "f", "g", "h", "j"),
                    listOf("z", "x", "c", "v", "b", "n", "m"),
                )
                rows.forEach { rowChars ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp)
                    ) {
                        rowChars.forEachIndexed { idx, ch ->
                            val useRight = data.isSplitAuto && idx >= 4
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(15.dp)
                                    .clip(RoundedCornerShape(2.5.dp))
                                    .background(if (useRight) data.rightKey else data.leftKey),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    ch,
                                    color = if (useRight) data.rightText else data.leftText,
                                    fontSize = 7.5.sp,
                                    lineHeight = 9.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp)
                ) {
                    Box(
                        modifier = Modifier.weight(1.3f).height(15.dp).clip(RoundedCornerShape(2.5.dp)).background(data.leftFn),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("123", color = data.leftText, fontSize = 6.sp, maxLines = 1)
                    }
                    Box(
                        modifier = Modifier.weight(3.2f).height(15.dp).clip(RoundedCornerShape(2.5.dp))
                            .background(if (data.isSplitAuto) data.rightKey else data.leftKey)
                    )
                    Box(
                        modifier = Modifier.weight(1.6f).height(15.dp).clip(RoundedCornerShape(2.5.dp))
                            .background(if (data.isSplitAuto) data.rightFn else data.leftFn)
                    )
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(accentBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(10.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.14f, size.height * 0.52f)
                            lineTo(size.width * 0.42f, size.height * 0.80f)
                            lineTo(size.width * 0.88f, size.height * 0.22f)
                        }
                        drawPath(
                            path = path,
                            color = Color.White,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }
        }
        Text(
            text = data.title,
            color = if (selected) accentBlue else labelColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun AppearanceNavRow(
    title: String,
    valueText: String,
    titleColor: Color,
    subColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = titleColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = valueText,
            color = subColor,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp)
        )
        Spacer(Modifier.width(6.dp))
        Canvas(modifier = Modifier.size(12.dp)) {
            val p = Path().apply {
                moveTo(size.width * 0.30f, size.height * 0.14f)
                lineTo(size.width * 0.72f, size.height * 0.50f)
                lineTo(size.width * 0.30f, size.height * 0.86f)
            }
            drawPath(
                path = p,
                color = subColor.copy(alpha = 0.65f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun AppearanceToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    titleColor: Color,
    subColor: Color,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = subColor,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        IosPillSwitch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

fun createAppearanceSettings(context: Context) = listOf(
    Setting(context, Settings.PREF_THEME_STYLE, R.string.theme_style) { setting ->
        val ctx = LocalContext.current
        val prefs = ctx.prefs()
        val items = KeyboardTheme.STYLES.map {
            it.getStringResourceOrName("style_name_", ctx) to it
        }
        ListPreference(
            setting,
            items,
            Defaults.PREF_THEME_STYLE
        ) {
            if (it != KeyboardTheme.STYLE_HOLO) {
                if (prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS) == KeyboardTheme.THEME_HOLO_WHITE)
                    prefs.edit { remove(Settings.PREF_THEME_COLORS) }
                if (prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT) == KeyboardTheme.THEME_HOLO_WHITE)
                    prefs.edit { remove(Settings.PREF_THEME_COLORS_NIGHT) }
            }
            KeyboardIconsSet.needsReload = true // only relevant for Settings.PREF_CUSTOM_ICON_NAMES
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        }
    },
    Setting(context, Settings.PREF_ICON_STYLE, R.string.icon_style) { setting ->
        val ctx = LocalContext.current
        val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
        if ((b?.value ?: 0) < 0)
            Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
        val items = KeyboardTheme.STYLES.map { it.getStringResourceOrName("style_name_", ctx) to it }
        ListPreference(
            setting,
            items,
            Defaults.PREF_ICON_STYLE(ctx.prefs()),
            { ctx.prefs().edit { remove(Settings.PREF_ICON_STYLE) } }
        ) {
            KeyboardIconsSet.needsReload = true // only relevant for Settings.PREF_CUSTOM_ICON_NAMES
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        }
    },
    Setting(context, Settings.PREF_THEME_COLORS, R.string.theme_colors) { setting ->
        val ctx = LocalContext.current
        val prefs = ctx.prefs()
        val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
        if ((b?.value ?: 0) < 0)
            Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
        var showDialog by rememberSaveable { mutableStateOf(false) }
        Preference(
            name = setting.title,
            description = prefs.getString(setting.key, Defaults.PREF_THEME_COLORS)!!.getStringResourceOrName("theme_name_", ctx),
            onClick = { showDialog = true }
        )
        if (showDialog)
            ColorThemePickerDialog(
                onDismissRequest = { showDialog = false },
                setting = setting,
                isNight = false,
                default = Defaults.PREF_THEME_COLORS
            )
    },
    Setting(context, Settings.PREF_THEME_COLORS_NIGHT, R.string.theme_colors_night) { setting ->
        val ctx = LocalContext.current
        val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
        val prefs = ctx.prefs()
        if ((b?.value ?: 0) < 0)
            Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
        var showDialog by rememberSaveable { mutableStateOf(false) }
        Preference(
            name = setting.title,
            description = prefs.getString(setting.key, Defaults.PREF_THEME_COLORS_NIGHT)!!.getStringResourceOrName("theme_name_", ctx),
            onClick = { showDialog = true }
        )
        if (showDialog)
            ColorThemePickerDialog(
                onDismissRequest = { showDialog = false },
                setting = setting,
                isNight = true,
                default = Defaults.PREF_THEME_COLORS_NIGHT
            )
    },
    Setting(context, Settings.PREF_THEME_KEY_BORDERS, R.string.key_borders) {
        SwitchPreference(it, Defaults.PREF_THEME_KEY_BORDERS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_THEME_DAY_NIGHT, R.string.day_night_mode, R.string.day_night_mode_summary) {
        SwitchPreference(it, Defaults.PREF_THEME_DAY_NIGHT) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_ROUNDED_CORNERS, R.string.smboard_rounded_corners, R.string.smboard_rounded_corners_summary) {
        SwitchPreference(it, Defaults.PREF_ROUNDED_CORNERS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_LIQUID_GLASS_POPUP, R.string.smboard_liquid_glass_popup, R.string.smboard_liquid_glass_popup_summary) {
        SwitchPreference(it, Defaults.PREF_LIQUID_GLASS_POPUP) {
            SMBoardGlassHelper.invalidateCache()
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        }
    },
    Setting(context, Settings.PREF_XMAS_SNOWFALL, R.string.smboard_xmas_snowfall, R.string.smboard_xmas_snowfall_summary) {
        SwitchPreference(it, Defaults.PREF_XMAS_SNOWFALL) {
            SMBoardSnowHelper.invalidateCache()
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        }
    },
    Setting(context, Settings.PREF_NAVBAR_COLOR, R.string.theme_navbar, R.string.day_night_mode_summary) {
        SwitchPreference(it, Defaults.PREF_NAVBAR_COLOR)
    },
    Setting(context, SettingsWithoutKey.BACKGROUND_IMAGE, R.string.customize_background_image) {
        BackgroundImagePref(it, false)
    },
    Setting(context, SettingsWithoutKey.BACKGROUND_IMAGE_LANDSCAPE,
        R.string.customize_background_image_landscape, R.string.summary_customize_background_image_landscape)
    {
        BackgroundImagePref(it, true)
    },
    Setting(context, Settings.PREF_ENABLE_SPLIT_KEYBOARD, R.string.enable_split_keyboard) {
        var show by remember { mutableStateOf(false) }
        val prefAndName = listOfNotNull(
            Settings.PREF_ENABLE_SPLIT_KEYBOARD to stringResource(R.string.button_default),
            Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE to stringResource(R.string.landscape),
            if (!FoldableUtils.isFoldable) null else
                Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED to stringResource(R.string.folded),
            if (!FoldableUtils.isFoldable) null else
                Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED_LANDSCAPE to stringResource(R.string.folded) + " / " + stringResource(R.string.landscape)
        )
        Preference(
            name = stringResource(R.string.enable_split_keyboard),
            onClick = { show = true },
            description = prefAndName.filter { LocalContext.current.prefs().getBoolean(it.first, Defaults.PREF_ENABLE_SPLIT_KEYBOARD) }
                .joinToString(", ") { it.second }.takeIf { it.isNotEmpty() }
        )
        if (show) {
            ThreeButtonAlertDialog(
                onDismissRequest = { show = false },
                onConfirmed = {},
                confirmButtonText = null,
                cancelButtonText = stringResource(R.string.dialog_close),
                content = {
                    Column {
                        prefAndName.forEach {
                            SwitchPreference(name = it.second, key = it.first, default = Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
                        }
                    }
                }
            )
        }
    },
    Setting(context, Settings.PREF_SPLIT_SPACER_SCALE_PREFIX, R.string.split_spacer_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_SPLIT_SPACER_SCALE,
            range = 0.5f..2f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_KEY_GAP_SCALE_PREFIX, R.string.prefs_key_gap_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_KEY_GAP_SCALE,
            range = 0.5f..2.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, R.string.prefs_keyboard_height_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_KEYBOARD_HEIGHT_SCALE,
            range = 0.3f..1.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_BOTTOM_ROW_SCALE_PREFIX, R.string.prefs_bottom_row_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_BOTTOM_ROW_SCALE,
            range = 0.5f..2f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX, R.string.prefs_bottom_padding_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_BOTTOM_PADDING_SCALE,
            range = 0f..5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SIDE_PADDING_SCALE_PREFIX, R.string.prefs_side_padding_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.split), stringResource(R.string.folded)),
            defaults = Defaults.PREF_SIDE_PADDING_SCALE,
            range = 0f..3f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SPACE_BAR_TEXT, R.string.prefs_space_bar_text) {
        TextInputPreference(it, Defaults.PREF_SPACE_BAR_TEXT)
    },
    Setting(context, SettingsWithoutKey.CUSTOM_FONT, R.string.custom_font) {
        CustomFontPreference(it, Settings.getCustomFontFile(LocalContext.current), R.string.custom_font)
    },
    Setting(context, Settings.PREF_FONT_SCALE, R.string.prefs_font_scale) { setting ->
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_FONT_SCALE,
            range = 0.5f..1.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_HINT_FONT_SCALE, R.string.prefs_hint_font_scale) { setting ->
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_HINT_FONT_SCALE,
            range = 0.5f..1.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, SettingsWithoutKey.CUSTOM_EMOJI_FONT, R.string.custom_emoji_font) {
        CustomFontPreference(it, Settings.getCustomEmojiFontFile(LocalContext.current), R.string.custom_emoji_font)
    },
    Setting(context, Settings.PREF_EMOJI_SKIN_TONE, R.string.prefs_emoji_skin_tone) { setting ->
        val items = listOf(
            stringResource(R.string.prefs_emoji_skin_tone_neutral) to "",
            "\uD83C\uDFFB" to "\uD83C\uDFFB",
            "\uD83C\uDFFC" to "\uD83C\uDFFC",
            "\uD83C\uDFFD" to "\uD83C\uDFFD",
            "\uD83C\uDFFE" to "\uD83C\uDFFE",
            "\uD83C\uDFFF" to "\uD83C\uDFFF"
        )
        ListPreference(setting, items, Defaults.PREF_EMOJI_SKIN_TONE) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
)

@Preview
@Composable
private fun Preview() {
    initPreview(LocalContext.current)
    Theme(previewDark) {
        Surface {
            AppearanceScreen { }
        }
    }
}
