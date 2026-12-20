// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.SubtypeLocaleUtils.displayName
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.initPreview
import kotlinx.coroutines.delay

private data class SettingsRowModel(
    val glyph: SMBoardGlyph,
    val gradStart: Color,
    val gradEnd: Color,
    val title: String,
    val subtitle: String,
    val badge: String? = null,
    val searchKeywords: String = "",
    val onClick: () -> Unit,
)

private data class SettingsSectionModel(
    val header: String,
    val rows: List<SettingsRowModel>,
)

private fun formatLanguageLabel(raw: String, compact: Boolean): String {
    val t = raw.trim()
    if (t.contains("Burmese", ignoreCase = true) || t.contains("Myanmar", ignoreCase = true) || t.contains("မြန်မာ")) {
        return "မြန်မာ"
    }
    if (compact && t.startsWith("English", ignoreCase = true)) {
        return "English"
    }
    return t
}

private fun formatThemeName(themeId: String): String {
    // Match the Appearance picker names; check specific ids before generic
    // substrings ("liquid_glass" must not fall into the "liquid" bucket).
    return when (themeId.lowercase()) {
        "xmas_glass_light", "xmas_glass_dark" -> "Christmas Glass"
        "liquid_glass_light", "liquid_glass_dark" -> "Liquid Glass"
        "liquid_clear_light" -> "Ultra-Clear"
        "liquid_clear_dark" -> "Obsidian"
        "liquid_tint_light", "liquid_tint_dark" -> "Liquid Tint"
        "ios27_light", "ios27_dark" -> "iOS 27 Glass"
        "ios_glass_light", "ios_glass_dark" -> "iOS Glass"
        "ios_light" -> "iOS Light"
        "ios_dark" -> "iOS Dark"
        "ios_ceramic_light" -> "iOS Ceramic"
        "ios_titanium_dark" -> "iOS Titanium"
        "xmas_snow_light" -> "Frosted Snow"
        "xmas_crimson_dark" -> "Festive Crimson"
        "holo_white" -> "Holo White"
        else -> themeId.replace('_', ' ').split(' ').filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainSettingsScreen(
    onClickAbout: () -> Unit,
    onClickTextCorrection: () -> Unit,
    onClickPreferences: () -> Unit,
    onClickToolbar: () -> Unit,
    onClickGestureTyping: () -> Unit,
    onClickDataGathering: () -> Unit,
    onClickAdvanced: () -> Unit,
    onClickAppearance: () -> Unit,
    onClickLanguage: () -> Unit,
    onClickLayouts: () -> Unit,
    onClickDictionaries: () -> Unit,
    onClickVibrationSound: () -> Unit = {},
    onClickBack: () -> Unit = {},
    onClickTranslate: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.prefs() }
    val colors = rememberSMBoardColors()

    var prefTick by remember { mutableIntStateOf(0) }
    var resumeTick by remember { mutableIntStateOf(0) }
    val focusTick by SettingsActivity.windowFocusTick.collectAsState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var testText by rememberSaveable { mutableStateOf("") }
    var activeSheet by remember { mutableStateOf<String?>(null) }
    val tryFocusRequester = remember { FocusRequester() }

    DisposableEffect(ctx, prefs) {
        val owner = ctx as? LifecycleOwner
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        owner?.lifecycle?.addObserver(obs)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> prefTick++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            owner?.lifecycle?.removeObserver(obs)
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    LaunchedEffect(Unit) {
        if (SMBoardUiBridge.requestFocusTryBar) {
            SMBoardUiBridge.requestFocusTryBar = false
            delay(160)
            runCatching { tryFocusRequester.requestFocus() }
        }
    }

    val imm = remember(ctx) {
        runCatching { ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager }.getOrNull()
    }
    val isEnabled = remember(resumeTick, focusTick) {
        imm?.let { runCatching { UncachedInputMethodManagerUtils.isThisImeEnabled(ctx, it) }.getOrDefault(true) } ?: true
    }
    val isCurrent = remember(resumeTick, focusTick) {
        imm?.let { runCatching { UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, it) }.getOrDefault(true) } ?: true
    }
    val isDefaultActive = isEnabled && isCurrent

    val enabledSubtypes = remember(resumeTick, focusTick, prefTick) {
        runCatching { SubtypeSettings.getEnabledSubtypes(true).map { it.displayName() } }.getOrDefault(emptyList())
    }
    val rowLangSubtitle = remember(enabledSubtypes) {
        if (enabledSubtypes.isEmpty()) {
            "English (US) · မြန်မာ"
        } else {
            enabledSubtypes.map { formatLanguageLabel(it, compact = false) }.distinct().take(3).joinToString(" · ")
        }
    }
    val statusLangSummary = remember(enabledSubtypes) {
        if (enabledSubtypes.isEmpty()) {
            "English + မြန်မာ"
        } else {
            enabledSubtypes.map { formatLanguageLabel(it, compact = true) }.distinct().take(3).joinToString(" + ")
        }
    }

    val appearanceSubtitle = remember(prefTick, colors.isDark) {
        val dayNight = prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT)
        val themeId = if (dayNight && colors.isDark) {
            prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT) ?: Defaults.PREF_THEME_COLORS_NIGHT
        } else {
            prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS) ?: Defaults.PREF_THEME_COLORS
        }
        "${formatThemeName(themeId)} · iPhone Layout"
    }

    // Badge is only shown when voice actually goes to the cloud: Gemini
    // engine selected AND an API key present. Offline modes get no badge.
    val (voiceSubtitle, voiceBadge) = remember(prefTick) {
        val transEngine = prefs.getString(Settings.PREF_TRANS_ENGINE, Defaults.PREF_TRANS_ENGINE) ?: Defaults.PREF_TRANS_ENGINE
        val hasGeminiKey = !prefs.getString(Settings.PREF_TRANS_GEMINI_KEY, Defaults.PREF_TRANS_GEMINI_KEY).isNullOrBlank()
        when {
            transEngine == "gemini" && hasGeminiKey ->
                "Gemini Voice · Translate MY·EN·TH·KO·JA" to "Cloud AI"
            helium314.keyboard.keyboard.SMBoardLocalAiEngine.isReadyAndEnabled(ctx) ->
                "Offline AI (Gemma) · Translate MY·EN·TH·KO·JA" to null
            else ->
                "Offline Voice · Translate MY·EN·TH·KO·JA" to null
        }
    }

    val sections = remember(rowLangSubtitle, appearanceSubtitle, voiceSubtitle, voiceBadge) {
        listOf(
            SettingsSectionModel(
                header = "GENERAL",
                rows = listOf(
                    SettingsRowModel(
                        glyph = SMBoardGlyph.GLOBE,
                        gradStart = Color(0xFF0A84FF),
                        gradEnd = Color(0xFF005CE6),
                        title = "Keyboards & Languages",
                        subtitle = rowLangSubtitle,
                        searchKeywords = "language burmese myanmar english subtype",
                        onClick = onClickLanguage,
                    ),
                    SettingsRowModel(
                        glyph = SMBoardGlyph.PALETTE,
                        gradStart = Color(0xFFBF5AF2),
                        gradEnd = Color(0xFFFF375F),
                        title = "Appearance",
                        subtitle = appearanceSubtitle,
                        searchKeywords = "theme dark light glass color icon",
                        onClick = onClickAppearance,
                    ),
                ),
            ),
            SettingsSectionModel(
                header = "TYPING",
                rows = listOf(
                    SettingsRowModel(
                        glyph = SMBoardGlyph.SLIDERS,
                        gradStart = Color(0xFF30D158),
                        gradEnd = Color(0xFF16A34A),
                        title = "Typing & Suggestions",
                        subtitle = "Myanglish · Space Convert",
                        searchKeywords = "suggestions cleanup voice shift spacebar taptic",
                        onClick = onClickPreferences,
                    ),
                    SettingsRowModel(
                        glyph = SMBoardGlyph.SQUIGGLE,
                        gradStart = Color(0xFF5E5CE6),
                        gradEnd = Color(0xFF4040C8),
                        title = "Gesture Typing",
                        subtitle = "English · မြန်မာ · Myanglish",
                        searchKeywords = "swipe glide trackpad cursor spacebar",
                        onClick = onClickGestureTyping,
                    ),
                    SettingsRowModel(
                        glyph = SMBoardGlyph.TEXT_CHECK,
                        gradStart = Color(0xFFFF9F0A),
                        gradEnd = Color(0xFFFF7800),
                        title = "Text Correction & Layouts",
                        subtitle = "Auto-Capitalization · Layouts",
                        searchKeywords = "dictionary spellcheck secondary numpad symbols",
                        onClick = { activeSheet = "correction" },
                    ),
                ),
            ),
            SettingsSectionModel(
                header = "INTELLIGENCE",
                rows = listOf(
                    SettingsRowModel(
                        glyph = SMBoardGlyph.MIC_SPARKLE,
                        gradStart = Color(0xFFFF375F),
                        gradEnd = Color(0xFFD6005A),
                        title = "Voice & Translate AI",
                        subtitle = voiceSubtitle,
                        badge = voiceBadge,
                        searchKeywords = "gemini api key translate thai english korean japanese myanglish tts speech",
                        onClick = onClickTranslate,
                    ),
                ),
            ),
            SettingsSectionModel(
                header = "MORE",
                rows = listOf(
                    SettingsRowModel(
                        glyph = SMBoardGlyph.CODE,
                        gradStart = Color(0xFF32ADE6),
                        gradEnd = Color(0xFF008CD2),
                        title = "Advanced Customization",
                        subtitle = "Toolbar · Keyboard Feel",
                        searchKeywords = "vibration backup restore icons advanced keyboard feel haptic compact",
                        onClick = { activeSheet = "advanced" },
                    ),
                    SettingsRowModel(
                        glyph = SMBoardGlyph.INFO,
                        gradStart = Color(0xFF8E8E93),
                        gradEnd = Color(0xFF636366),
                        title = "About",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} · Open Source · Privacy",
                        searchKeywords = "version info license privacy offline",
                        onClick = onClickAbout,
                    ),
                ),
            ),
        )
    }

    val trimmedQuery = searchQuery.trim()
    val filteredSections = remember(sections, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            sections
        } else {
            sections.mapNotNull { sec ->
                val matched = sec.rows.filter { row ->
                    row.title.contains(trimmedQuery, ignoreCase = true) ||
                        row.subtitle.contains(trimmedQuery, ignoreCase = true) ||
                        row.searchKeywords.contains(trimmedQuery, ignoreCase = true) ||
                        sec.header.contains(trimmedQuery, ignoreCase = true)
                }
                if (matched.isEmpty()) null else sec.copy(rows = matched)
            }
        }
    }

    val onActivateDefaultKeyboard: () -> Unit = {
        if (!isEnabled) {
            runCatching {
                ctx.startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        } else {
            runCatching { imm?.showInputMethodPicker() }
        }
    }

    SMBoardAmbientBackground(colors = colors) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            // Scrollable content area (weight 1f keeps sticky Try Bar from overlapping bottom card)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = SMBoardDimens.screenHorizontal),
            ) {
                Spacer(Modifier.height(14.dp))

                // 1. Large Title + Glass Close Button (32dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Settings",
                        color = colors.title,
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SMBoardInterFontFamily,
                        letterSpacing = (-0.6).sp,
                        modifier = Modifier.weight(1f),
                    )
                    val closeInteraction = remember { MutableInteractionSource() }
                    val closePressed by closeInteraction.collectIsPressedAsState()
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                                onClick = onClickBack,
                            ),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (closePressed) colors.pressHighlight else colors.closeBtnBg)
                                .then(
                                    if (colors.cardBorder != Color.Transparent) {
                                        Modifier.border(0.5.dp, colors.cardBorder, CircleShape)
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            SMBoardGlyphIcon(
                                glyph = SMBoardGlyph.CLOSE,
                                tint = colors.subtitle,
                                size = 14.dp,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 2. Frosted Pill Search Bar (38dp min height)
                SettingsSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    colors = colors,
                )

                Spacer(Modifier.height(14.dp))

                // 3. Dynamic Status Card (hidden only while searching with non-empty query)
                if (trimmedQuery.isEmpty()) {
                    StatusCard(
                        isDefaultActive = isDefaultActive,
                        langSummary = statusLangSummary,
                        colors = colors,
                        onClickNotDefault = onActivateDefaultKeyboard,
                    )
                    Spacer(Modifier.height(SMBoardDimens.sectionSpacing))
                }

                // 4. Sections & Rows
                if (filteredSections.isEmpty()) {
                    SMBoardCardContainer(colors = colors) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "No matching settings",
                                color = colors.title,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = SMBoardInterFontFamily,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Try a different keyword or clear search",
                                color = colors.subtitle,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    filteredSections.forEachIndexed { sIndex, section ->
                        SectionCard(
                            title = section.header,
                            colors = colors,
                        ) {
                            section.rows.forEachIndexed { rIndex, row ->
                                SettingsRow(
                                    glyph = row.glyph,
                                    gradientStart = row.gradStart,
                                    gradientEnd = row.gradEnd,
                                    title = row.title,
                                    subtitle = row.subtitle,
                                    badgeText = row.badge,
                                    colors = colors,
                                    onClick = row.onClick,
                                    showDivider = rIndex < section.rows.lastIndex,
                                )
                            }
                        }
                        if (sIndex < filteredSections.lastIndex) {
                            Spacer(Modifier.height(SMBoardDimens.sectionSpacing))
                        }
                    }
                }

                // Extra bottom breathing room above sticky Try Bar
                Spacer(Modifier.height(20.dp))
            }

            // 5. Sticky Glass Pill Try Bar
            StickyTryBar(
                text = testText,
                onTextChange = { testText = it },
                focusRequester = tryFocusRequester,
                colors = colors,
                onFocusGained = { resumeTick++ },
            )
        }
    }

    // Existing Bottom Sheet: Text Correction & Layouts
    if (activeSheet == "correction") {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            containerColor = colors.sheetBg,
            contentColor = colors.title,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
            ) {
                Text(
                    text = "Text Correction & Layouts",
                    color = colors.title,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = SMBoardInterFontFamily,
                    modifier = Modifier.padding(start = 6.dp, bottom = 14.dp),
                )
                SectionCard(title = null, colors = colors) {
                    SettingsRow(
                        glyph = SMBoardGlyph.TEXT_CHECK,
                        gradientStart = Color(0xFF30D158),
                        gradientEnd = Color(0xFF16A34A),
                        title = "Text Correction",
                        subtitle = "Auto-cap နှင့် စာလုံးပေါင်းပြင်စနစ်",
                        colors = colors,
                        onClick = { activeSheet = null; onClickTextCorrection() },
                        showDivider = true,
                    )
                    SettingsRow(
                        glyph = SMBoardGlyph.KEYBOARD,
                        gradientStart = Color(0xFF32ADE6),
                        gradientEnd = Color(0xFF008CD2),
                        title = "Secondary Layouts",
                        subtitle = "သင်္ကေတနှင့် ဂဏန်းအပြင်အဆင်",
                        colors = colors,
                        onClick = { activeSheet = null; onClickLayouts() },
                        showDivider = true,
                    )
                    SettingsRow(
                        glyph = SMBoardGlyph.GLOBE,
                        gradientStart = Color(0xFFFF9F0A),
                        gradientEnd = Color(0xFFFF7800),
                        title = "Personal Dictionary",
                        subtitle = "ကိုယ်ပိုင်စကားလုံးများ ထည့်သွင်းရန်",
                        colors = colors,
                        onClick = { activeSheet = null; onClickDictionaries() },
                        showDivider = false,
                    )
                }
            }
        }
    }

    // Existing Bottom Sheet: Advanced Customization
    if (activeSheet == "advanced") {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            containerColor = colors.sheetBg,
            contentColor = colors.title,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
            ) {
                Text(
                    text = "Advanced Customization",
                    color = colors.title,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = SMBoardInterFontFamily,
                    modifier = Modifier.padding(start = 6.dp, bottom = 14.dp),
                )
                SectionCard(title = null, colors = colors) {
                    SettingsRow(
                        glyph = SMBoardGlyph.SLIDERS,
                        gradientStart = Color(0xFF5E5CE6),
                        gradientEnd = Color(0xFF4040C8),
                        title = "Toolbar Icons",
                        subtitle = "ခလုတ်နေရာချိန်းရန် · ထည့်/ဖျောက်ရန်",
                        colors = colors,
                        onClick = { activeSheet = null; onClickToolbar() },
                        showDivider = true,
                    )
                    SettingsRow(
                        glyph = SMBoardGlyph.MIC_SPARKLE,
                        gradientStart = Color(0xFFFF375F),
                        gradientEnd = Color(0xFFD6005A),
                        title = "Keyboard Feel",
                        subtitle = "တုန်ခါမှု · ခလုတ်သံ · Compact · Long-press",
                        colors = colors,
                        onClick = { activeSheet = null; onClickVibrationSound() },
                        showDivider = true,
                    )
                    SettingsRow(
                        glyph = SMBoardGlyph.CODE,
                        gradientStart = Color(0xFF8E8E93),
                        gradientEnd = Color(0xFF636366),
                        title = "Backup & Advanced",
                        subtitle = "ဆက်တင်သိမ်းဆည်းခြင်းနှင့် အဆင့်မြင့်",
                        colors = colors,
                        onClick = { activeSheet = null; onClickAdvanced() },
                        showDivider = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    colors: SMBoardColors,
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SMBoardDimens.searchBarMinHeight)
            .clip(shape)
            .background(colors.searchBg)
            .then(
                if (colors.searchBorder != Color.Transparent) {
                    Modifier.border(0.5.dp, colors.searchBorder, shape)
                } else Modifier
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SMBoardGlyphIcon(
            glyph = SMBoardGlyph.SEARCH,
            tint = colors.subtitle,
            size = 16.dp,
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "Search settings",
                    color = colors.subtitle,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = colors.title,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                ),
                cursorBrush = SolidColor(colors.accentBlue),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            val clearInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = null,
                        onClick = { onQueryChange("") },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.closeBtnBg),
                    contentAlignment = Alignment.Center,
                ) {
                    SMBoardGlyphIcon(
                        glyph = SMBoardGlyph.CLOSE,
                        tint = colors.subtitle,
                        size = 11.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    isDefaultActive: Boolean,
    langSummary: String,
    colors: SMBoardColors,
    onClickNotDefault: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    SMBoardCardContainer(
        colors = colors,
        cornerRadius = SMBoardDimens.cardRadius,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (!isDefaultActive && pressed) colors.pressHighlight else Color.Transparent)
                .then(
                    if (!isDefaultActive) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClickNotDefault,
                        )
                    } else Modifier
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GradientSquircleIcon(
                glyph = SMBoardGlyph.KEYBOARD,
                startColor = Color(0xFF0A84FF),
                endColor = Color(0xFF5E5CE6),
                size = 44.dp,
                cornerRadius = 12.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "SM-Board",
                        color = colors.title,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = SMBoardInterFontFamily,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    val badgeColor = if (isDefaultActive) colors.activeGreen else colors.warningOrange
                    val badgeBg = if (isDefaultActive) colors.activeGreenBg else colors.warningOrangeBg
                    val badgeText = if (isDefaultActive) "Active" else "Not default"
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(badgeBg)
                            .then(
                                if (!isDefaultActive) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onClickNotDefault,
                                    )
                                } else Modifier
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(badgeColor),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SMBoardInterFontFamily,
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (isDefaultActive) {
                        "Default keyboard · $langSummary"
                    } else {
                        "Tap to switch · $langSummary"
                    },
                    color = colors.subtitle,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
        }
    }
}

@Composable
private fun StickyTryBar(
    text: String,
    onTextChange: (String) -> Unit,
    focusRequester: FocusRequester,
    colors: SMBoardColors,
    onFocusGained: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val shadowMod = if (!colors.isDark) {
        Modifier.shadow(
            elevation = 12.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.06f),
            spotColor = Color.Black.copy(alpha = 0.09f),
        )
    } else Modifier

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SMBoardDimens.screenHorizontal, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .then(shadowMod)
                .clip(shape)
                .background(colors.tryBarBg)
                .border(0.5.dp, colors.tryBarBorder, shape)
                .padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (text.isEmpty()) {
                    Text(
                        text = "Tap to try your keyboard...",
                        color = colors.subtitle,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    maxLines = 2,
                    textStyle = TextStyle(
                        color = colors.title,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                    ),
                    cursorBrush = SolidColor(colors.accentBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { if (it.isFocused) onFocusGained() },
                )
            }
            if (text.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onTextChange("") },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(colors.closeBtnBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        SMBoardGlyphIcon(
                            glyph = SMBoardGlyph.CLOSE,
                            tint = colors.subtitle,
                            size = 12.dp,
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Settings Dark", widthDp = 390, heightDp = 844)
@Composable
private fun PreviewSettingsDark() {
    initPreview(LocalContext.current)
    Theme(dark = true) {
        Surface {
            MainSettingsScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}

@Preview(name = "Settings Light", widthDp = 390, heightDp = 844)
@Composable
private fun PreviewSettingsLight() {
    initPreview(LocalContext.current)
    Theme(dark = false) {
        Surface {
            MainSettingsScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}

@Preview(name = "Settings 360dp Font 1.3x", widthDp = 360, heightDp = 800, fontScale = 1.3f)
@Composable
private fun PreviewSettingsNarrowLargeFont() {
    initPreview(LocalContext.current)
    Theme(dark = true) {
        Surface {
            MainSettingsScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}
