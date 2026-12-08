    // SPDX-License-Identifier: GPL-3.0-only
    package helium314.keyboard.settings.screens

    import android.Manifest
    import android.content.Context
    import android.content.Intent
    import android.content.SharedPreferences
    import android.content.pm.PackageManager
    import android.net.Uri
    import android.os.Build
    import android.view.inputmethod.InputMethodManager
    import androidx.compose.animation.AnimatedVisibility
    import androidx.compose.foundation.BorderStroke
    import androidx.compose.foundation.background
    import androidx.compose.foundation.clickable
    import androidx.compose.foundation.isSystemInDarkTheme
    import androidx.compose.foundation.layout.Arrangement
    import androidx.compose.foundation.layout.Box
    import androidx.compose.foundation.layout.Column
    import androidx.compose.foundation.layout.Row
    import androidx.compose.foundation.layout.Spacer
    import androidx.compose.foundation.layout.WindowInsets
    import androidx.compose.foundation.layout.fillMaxSize
    import androidx.compose.foundation.layout.fillMaxWidth
    import androidx.compose.foundation.layout.height
    import androidx.compose.foundation.layout.imePadding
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
    import androidx.compose.material3.Icon
    import androidx.compose.material3.ModalBottomSheet
    import androidx.compose.material3.Surface
    import androidx.compose.material3.Text
    import androidx.compose.runtime.Composable
    import androidx.compose.runtime.DisposableEffect
    import androidx.compose.runtime.getValue
    import androidx.compose.runtime.mutableFloatStateOf
    import androidx.compose.runtime.mutableIntStateOf
    import androidx.compose.runtime.mutableStateOf
    import androidx.compose.runtime.remember
    import androidx.compose.runtime.setValue
    import androidx.compose.ui.Alignment
    import androidx.compose.ui.Modifier
    import androidx.compose.ui.draw.clip
    import androidx.compose.ui.focus.onFocusChanged
    import androidx.compose.ui.graphics.Brush
    import androidx.compose.ui.graphics.Color
    import androidx.compose.ui.graphics.SolidColor
    import androidx.compose.ui.platform.LocalContext
    import androidx.compose.ui.res.painterResource
    import androidx.compose.ui.text.TextStyle
    import androidx.compose.ui.text.font.FontWeight
    import androidx.compose.ui.text.style.TextAlign
    import androidx.compose.ui.tooling.preview.Preview
    import androidx.compose.ui.unit.dp
    import androidx.compose.ui.unit.sp
    import androidx.core.content.ContextCompat
    import androidx.core.content.edit
    import androidx.lifecycle.Lifecycle
    import androidx.lifecycle.LifecycleEventObserver
    import androidx.lifecycle.LifecycleOwner
    import helium314.keyboard.keyboard.KeyboardActionListener
    import helium314.keyboard.keyboard.KeyboardSwitcher
    import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.SMBoardGestureHelper
import helium314.keyboard.keyboard.SMBoardMotionHelper
import helium314.keyboard.latin.SMBoardFeedbackHelper
    import helium314.keyboard.keyboard.VoicePermissionActivity
    import helium314.keyboard.latin.BuildConfig
    import helium314.keyboard.latin.R
    import helium314.keyboard.latin.settings.Defaults
    import helium314.keyboard.latin.settings.Settings
    import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
    import helium314.keyboard.latin.utils.JniUtils
    import helium314.keyboard.latin.utils.SubtypeLocaleUtils.displayName
    import helium314.keyboard.latin.utils.SubtypeSettings
    import helium314.keyboard.latin.utils.Theme
    import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
    import helium314.keyboard.latin.utils.prefs
    import helium314.keyboard.latin.utils.previewDark
    import helium314.keyboard.settings.initPreview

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
        val dark = isSystemInDarkTheme()
        val p = remember(dark) { iosPalette(dark) }

        var prefTick by remember { mutableIntStateOf(0) }
        var resumeTick by remember { mutableIntStateOf(0) }
        var testText by remember { mutableStateOf("") }
        var showMoreSheet by remember { mutableStateOf(false) }
    var swipePickerDir by remember { mutableStateOf<String?>(null) }

        DisposableEffect(ctx, prefs) {
            val owner = ctx as? LifecycleOwner
            val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumeTick++ }
            owner?.lifecycle?.addObserver(obs)
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> prefTick++ }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose {
                owner?.lifecycle?.removeObserver(obs)
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
            }
        }

        fun reloadKb() { runCatching { KeyboardSwitcher.getInstance().setThemeNeedsReload() } }
        fun setBool(key: String, value: Boolean, reload: Boolean = false) {
            prefs.edit { putBoolean(key, value) }
            if (reload) reloadKb()
        }

        val imm = remember(ctx) { runCatching { ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager }.getOrNull() }
        val isEnabled = remember(resumeTick) { imm?.let { runCatching { UncachedInputMethodManagerUtils.isThisImeEnabled(ctx, it) }.getOrDefault(true) } ?: true }
        val isCurrent = remember(resumeTick) { imm?.let { runCatching { UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, it) }.getOrDefault(true) } ?: true }
        val micGranted = remember(resumeTick) {
            runCatching { ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        }
        val langSummary = remember(resumeTick, prefTick) {
            runCatching { SubtypeSettings.getEnabledSubtypes(true).joinToString(" · ") { it.displayName() } }.getOrDefault("")
        }

        val canAutoDayNight = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        val autoDayNight = remember(prefTick) { canAutoDayNight && prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT) }
        val dayTheme = remember(prefTick) { prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS) ?: Defaults.PREF_THEME_COLORS }
        val nightTheme = remember(prefTick) { prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT) ?: Defaults.PREF_THEME_COLORS_NIGHT }
        val activeTheme = if (autoDayNight && dark) nightTheme else dayTheme
        val activeAutoPair = when {
        dayTheme == KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT || nightTheme == KeyboardTheme.THEME_LIQUID_CLEAR_DARK -> "liquid_clear"
        dayTheme == KeyboardTheme.THEME_LIQUID_TINT_LIGHT || nightTheme == KeyboardTheme.THEME_LIQUID_TINT_DARK -> "liquid_tint"
        dayTheme == KeyboardTheme.THEME_IOS_CERAMIC_LIGHT || nightTheme == KeyboardTheme.THEME_IOS_TITANIUM_DARK -> "pro"
        dayTheme == KeyboardTheme.THEME_IOS27_LIGHT || nightTheme == KeyboardTheme.THEME_IOS27_DARK -> "ios27"
        dayTheme == KeyboardTheme.THEME_IOS_GLASS_LIGHT || nightTheme == KeyboardTheme.THEME_IOS_GLASS_DARK -> "glass"
        else -> "classic"
    }

        val is4Row = remember(prefTick) { prefs.getBoolean(Settings.PREF_MYANMAR_4ROW, Defaults.PREF_MYANMAR_4ROW) }
        val bottomBar = remember(prefTick) { prefs.getBoolean(Settings.PREF_IPHONE_BOTTOM_BAR, Defaults.PREF_IPHONE_BOTTOM_BAR) }
        val roundedTop = remember(prefTick) { prefs.getBoolean(Settings.PREF_ROUNDED_CORNERS, Defaults.PREF_ROUNDED_CORNERS) }
        val keyBorders = remember(prefTick) { prefs.getBoolean(Settings.PREF_THEME_KEY_BORDERS, Defaults.PREF_THEME_KEY_BORDERS) }
        val showHints = remember(prefTick) { prefs.getBoolean(Settings.PREF_SHOW_HINTS, Defaults.PREF_SHOW_HINTS) }
        val numberRow = remember(prefTick) { prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, Defaults.PREF_SHOW_NUMBER_ROW) }

        val heightKey = remember { createPrefKeyForBooleanSettings(Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, 0, 2) }
        var heightVal by remember(prefTick) { mutableFloatStateOf(prefs.getFloat(heightKey, Defaults.PREF_KEYBOARD_HEIGHT_SCALE[0])) }
        var fontVal by remember(prefTick) { mutableFloatStateOf(prefs.getFloat(Settings.PREF_FONT_SCALE, Defaults.PREF_FONT_SCALE)) }

        val vibrateOn = remember(prefTick) { prefs.getBoolean(Settings.PREF_VIBRATE_ON, Defaults.PREF_VIBRATE_ON) }
        val soundOn = remember(prefTick) { prefs.getBoolean(Settings.PREF_SOUND_ON, Defaults.PREF_SOUND_ON) }
        val popupOn = remember(prefTick) { prefs.getBoolean(Settings.PREF_POPUP_ON, Defaults.PREF_POPUP_ON) }
        val spaceSwipe = remember(prefTick) { prefs.getString(Settings.PREF_SPACE_HORIZONTAL_SWIPE, Defaults.PREF_SPACE_HORIZONTAL_SWIPE) ?: Defaults.PREF_SPACE_HORIZONTAL_SWIPE }
        val suggestionsOn = remember(prefTick) { prefs.getBoolean(Settings.PREF_SHOW_SUGGESTIONS, Defaults.PREF_SHOW_SUGGESTIONS) }
        val autoToolbar = remember(prefTick) { prefs.getBoolean(Settings.PREF_AUTO_SHOW_TOOLBAR, Defaults.PREF_AUTO_SHOW_TOOLBAR) }
        val clipHistory = remember(prefTick) { prefs.getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, Defaults.PREF_ENABLE_CLIPBOARD_HISTORY) }
        val keyMotion = remember(prefTick) { prefs.getString(Settings.PREF_KEY_PRESS_MOTION, Defaults.PREF_KEY_PRESS_MOTION) ?: Defaults.PREF_KEY_PRESS_MOTION }
        val shortcutBarAnim = remember(prefTick) { prefs.getBoolean(Settings.PREF_SHORTCUT_BAR_ANIM, Defaults.PREF_SHORTCUT_BAR_ANIM) }
        val panelAnim = remember(prefTick) { prefs.getBoolean(Settings.PREF_PANEL_ANIM, Defaults.PREF_PANEL_ANIM) }
        val twoFingerUp = remember(prefTick) { prefs.getString(Settings.PREF_TWO_FINGER_SWIPE_UP, Defaults.PREF_TWO_FINGER_SWIPE_UP) ?: Defaults.PREF_TWO_FINGER_SWIPE_UP }
        val twoFingerDown = remember(prefTick) { prefs.getString(Settings.PREF_TWO_FINGER_SWIPE_DOWN, Defaults.PREF_TWO_FINGER_SWIPE_DOWN) ?: Defaults.PREF_TWO_FINGER_SWIPE_DOWN }

        fun pickTheme(id: String) {
            prefs.edit {
                putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_ROUNDED)
                putBoolean(Settings.PREF_THEME_DAY_NIGHT, false)
                putString(Settings.PREF_THEME_COLORS, id)
            }
            reloadKb()
        }

        fun applyAutoPair(pair: String) {
        val dayId = when (pair) { "ios27" -> KeyboardTheme.THEME_IOS27_LIGHT; "glass" -> KeyboardTheme.THEME_IOS_GLASS_LIGHT; else -> KeyboardTheme.THEME_IOS_LIGHT }
        val nightId = when (pair) { "ios27" -> KeyboardTheme.THEME_IOS27_DARK; "glass" -> KeyboardTheme.THEME_IOS_GLASS_DARK; else -> KeyboardTheme.THEME_IOS_DARK }
        prefs.edit {
            putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_ROUNDED)
            putBoolean(Settings.PREF_THEME_DAY_NIGHT, true)
            putString(Settings.PREF_THEME_COLORS, dayId)
            putString(Settings.PREF_THEME_COLORS_NIGHT, nightId)
        }
        reloadKb()
    }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(p.bgTop, p.bgMid, p.bgBot)))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp, start = 2.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF007AFF), Color(0xFF5856D6)))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("SM", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SM-Board", color = p.title, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isEnabled && isCurrent) p.green else Color(0xFFFF9500))
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = (if (isEnabled && isCurrent) "Active · အသုံးပြုနေသည်" else "Setup လိုအပ်သည်") + " · v${BuildConfig.VERSION_NAME}",
                                color = p.subtitle,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = p.card,
                        border = BorderStroke(0.75.dp, p.cardBorder),
                        modifier = Modifier.size(34.dp).clickable(onClick = onClickBack),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_close_rounded), contentDescription = "Close", tint = p.subtitle, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Setup Card (only shown when SM-Board is not active)
                AnimatedVisibility(visible = !isEnabled || !isCurrent) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = p.accent.copy(alpha = if (dark) 0.22f else 0.12f),
                        border = BorderStroke(1.dp, p.accent.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (!isEnabled) "Enable SM-Board" else "Select SM-Board",
                                    color = p.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    if (!isEnabled) "ဖုန်း Settings မှာ ကီးဘုတ်ကို အရင်ဖွင့်ပေးပါ" else "လက်ရှိကီးဘုတ်အဖြစ် SM-Board ကို ရွေးပေးပါ",
                                    color = p.subtitle, fontSize = 11.5.sp,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(p.accent)
                                    .clickable {
                                        if (!isEnabled) runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                                        else runCatching { imm?.showInputMethodPicker() }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(if (!isEnabled) "ဖွင့်မည်" else "ရွေးမည်", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Live Test Box
                IosFrostedCard(p = p) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = testText,
                            onValueChange = { testText = it },
                            textStyle = TextStyle(color = p.title, fontSize = 15.sp),
                            cursorBrush = SolidColor(p.accent),
                            maxLines = 3,
                            modifier = Modifier.weight(1f).onFocusChanged { if (it.isFocused) resumeTick++ },
                            decorationBox = { inner ->
                                if (testText.isEmpty()) {
                                    Text("Type here to try it... (ဒီမှာရိုက်စမ်းပါ)", color = p.subtitle.copy(alpha = 0.72f), fontSize = 14.sp)
                                }
                                inner()
                            }
                        )
                        if (testText.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier.size(24.dp).clip(CircleShape).background(p.pillBg).clickable { testText = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(painterResource(R.drawable.ic_close_rounded), contentDescription = "Clear", tint = p.subtitle, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // 1. Themes
                IosSectionHeader("THEMES · အရောင်နှင့်ဒီဇိုင်း", p)
                IosFrostedCard(p = p) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePresetCard(
                                "Liquid Clear Light", "iOS 27 မှန်ကြည်", activeTheme == KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT,
                                isGlass = true, isDarkPreset = false,
                                kbBg = Color(0x9CEEF2F8), keyBg = Color(0xE0FFFFFF), fnBg = Color(0xB8D8E0EC), accent = Color(0xFF007AFF),
                                onClick = { pickTheme(KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT) }, p = p, modifier = Modifier.weight(1f),
                            )
                            ThemePresetCard(
                                "Liquid Clear Dark", "iOS 27 မှန်ကြည်နက်", activeTheme == KeyboardTheme.THEME_LIQUID_CLEAR_DARK,
                                isGlass = true, isDarkPreset = true,
                                kbBg = Color(0x9C10131A), keyBg = Color(0xCA3A3F4B), fnBg = Color(0xBC252933), accent = Color(0xFF0A84FF),
                                onClick = { pickTheme(KeyboardTheme.THEME_LIQUID_CLEAR_DARK) }, p = p, modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePresetCard(
                                "Liquid Tint Light", "အရောင်စွက် မှန်", activeTheme == KeyboardTheme.THEME_LIQUID_TINT_LIGHT,
                                isGlass = true, isDarkPreset = false,
                                kbBg = Color(0xB8DCE9FA), keyBg = Color(0xEBFAFCFF), fnBg = Color(0xC8C4D8F2), accent = Color(0xFF0A66E0),
                                onClick = { pickTheme(KeyboardTheme.THEME_LIQUID_TINT_LIGHT) }, p = p, modifier = Modifier.weight(1f),
                            )
                            ThemePresetCard(
                                "Liquid Tint Dark", "အရောင်စွက် မှန်နက်", activeTheme == KeyboardTheme.THEME_LIQUID_TINT_DARK,
                                isGlass = true, isDarkPreset = true,
                                kbBg = Color(0xB8142138), keyBg = Color(0xD02B3D5E), fnBg = Color(0xC81D2B45), accent = Color(0xFF389BFF),
                                onClick = { pickTheme(KeyboardTheme.THEME_LIQUID_TINT_DARK) }, p = p, modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePresetCard(
                                "Ceramic Pearl", "ကြွေဖြူ အလင်း", activeTheme == KeyboardTheme.THEME_IOS_CERAMIC_LIGHT,
                                isGlass = false, isDarkPreset = false,
                                kbBg = Color(0xFFECEAE4), keyBg = Color(0xFFFFFEFB), fnBg = Color(0xFFDDD9D0), accent = Color(0xFF007AFF),
                                onClick = { pickTheme(KeyboardTheme.THEME_IOS_CERAMIC_LIGHT) }, p = p, modifier = Modifier.weight(1f),
                            )
                            ThemePresetCard(
                                "Titanium Dark", "တိုက်တေနီယမ် အမှောင်", activeTheme == KeyboardTheme.THEME_IOS_TITANIUM_DARK,
                                isGlass = false, isDarkPreset = true,
                                kbBg = Color(0xFF181715), keyBg = Color(0xFF373531), fnBg = Color(0xFF2B2926), accent = Color(0xFF5A5650),
                                onClick = { pickTheme(KeyboardTheme.THEME_IOS_TITANIUM_DARK) }, p = p, modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePresetCard(
                                "iOS 27 Light", "မော်ဒန် အလင်း", activeTheme == KeyboardTheme.THEME_IOS27_LIGHT,
                                isGlass = false, isDarkPreset = false,
                                kbBg = Color(0xFFE4E6EB), keyBg = Color(0xFFFFFFFF), fnBg = Color(0xFFD4D7DE), accent = Color(0xFF007AFF),
                                onClick = { pickTheme(KeyboardTheme.THEME_IOS27_LIGHT) }, p = p, modifier = Modifier.weight(1f),
                            )
                            ThemePresetCard(
                                "iOS 27 Dark", "မော်ဒန် အမှောင်", activeTheme == KeyboardTheme.THEME_IOS27_DARK,
                                isGlass = false, isDarkPreset = true,
                                kbBg = Color(0xFF161618), keyBg = Color(0xFF3A3A3D), fnBg = Color(0xFF333336), accent = Color(0xFF48484D),
                                onClick = { pickTheme(KeyboardTheme.THEME_IOS27_DARK) }, p = p, modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePresetCard(
                                "iOS Light", "အဖြူရောင်", activeTheme == KeyboardTheme.THEME_IOS_LIGHT,
                                isGlass = false, isDarkPreset = false,
                                kbBg = Color(0xFFD1D3D9), keyBg = Color(0xFFFFFFFF), fnBg = Color(0xFFADB3BC), accent = Color(0xFF007AFF),
                                onClick = { pickTheme(KeyboardTheme.THEME_IOS_LIGHT) }, p = p, modifier = Modifier.weight(1f),
                            )
                            ThemePresetCard(
                                "iOS Dark", "အနက်ရောင်", activeTheme == KeyboardTheme.THEME_IOS_DARK,
                                isGlass = false, isDarkPreset = true,
                                kbBg = Color(0xFF1C1C1E), keyBg = Color(0xFF5A5A5E), fnBg = Color(0xFF3A3A3C), accent = Color(0xFF0A84FF),
                                onClick = { pickTheme(KeyboardTheme.THEME_IOS_DARK) }, p = p, modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePresetCard(
                                "Glass Light", "မှန်ကြည် အလင်း", activeTheme == KeyboardTheme.THEME_IOS_GLASS_LIGHT,
                                isGlass = true, isDarkPreset = false,
                                kbBg = Color(0xB8E5E9F0), keyBg = Color(0xD8FFFFFF), fnBg = Color(0xB0C7D0DC), accent = Color(0xFF007AFF),
                                onClick = { pickTheme(KeyboardTheme.THEME_IOS_GLASS_LIGHT) }, p = p, modifier = Modifier.weight(1f),
                            )
                            ThemePresetCard(
                                "Glass Dark", "မှန်ကြည် အမှောင်", activeTheme == KeyboardTheme.THEME_IOS_GLASS_DARK,
                                isGlass = true, isDarkPreset = true,
                                kbBg = Color(0xB812141A), keyBg = Color(0xC42C303A), fnBg = Color(0xC01E2129), accent = Color(0xFF0A84FF),
                                onClick = { pickTheme(KeyboardTheme.THEME_IOS_GLASS_DARK) }, p = p, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (canAutoDayNight) {
                        IosInsetDivider(p, inset = 14.dp)
                        IosSwitchRow(
                            Color(0xFF5856D6), "auto", "Auto Light / Dark",
                            "ဖုန်းအလင်း/အမှောင်အလိုက် အလိုအလျောက်ပြောင်းမည်",
                            autoDayNight,
                            { on -> if (on) applyAutoPair(activeAutoPair) else setBool(Settings.PREF_THEME_DAY_NIGHT, false, true) },
                            p,
                        )
                        AnimatedVisibility(visible = autoDayNight) {
                            IosAutoPairGrid(
                                selected = activeAutoPair,
                                onSelect = { applyAutoPair(it) },
                                p = p,
                            )
                        }
                    }
                    IosGlassStudioControls(
                        prefs = prefs,
                        activeTheme = activeTheme,
                        prefTick = prefTick,
                        p = p,
                        onReload = { reloadKb() },
                    )
                }

                // 2. Layout & Display
                IosSectionHeader("LAYOUT & DISPLAY · အပြင်အဆင်", p)
                IosFrostedCard(p = p) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IosBadge(Color(0xFF007AFF), "layout")
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("Myanmar Layout", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("မြန်မာကီးဘုတ် ခလုတ်တန်း အပြင်အဆင် ရွေးပါ", color = p.subtitle, fontSize = 11.5.sp)
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        IosSegmentedPill(
                            options = listOf("3-Row (ပုံမှန်)" to "3", "4-Row (Gboard)" to "4"),
                            selected = if (is4Row) "4" else "3",
                            onSelect = { setBool(Settings.PREF_MYANMAR_4ROW, it == "4", true) },
                            p = p,
                            modifier = Modifier.padding(start = 44.dp),
                        )
                    }
                    IosInsetDivider(p)
                    IosSwitchRow(Color(0xFF34C759), "bar", "iPhone Bottom Bar", "အောက်ခြေ Globe နှင့် Mic ခလုတ်တန်း ပြမည်", bottomBar, { setBool(Settings.PREF_IPHONE_BOTTOM_BAR, it, true) }, p)
                    IosInsetDivider(p)
                    IosSwitchRow(Color(0xFFAF52DE), "corner", "Rounded Top Corners", "ကီးဘုတ်အပေါ် ၂ ထောင့်ကို iOS လို ဝိုင်းပေးမည်", roundedTop, { setBool(Settings.PREF_ROUNDED_CORNERS, it, true) }, p)
                    IosInsetDivider(p)
                    IosSwitchRow(Color(0xFF30B0C7), "border", "Key Borders", "ခလုတ်တစ်ခုချင်းစီ ဘောင်အကွက် ပြမည်", keyBorders, { setBool(Settings.PREF_THEME_KEY_BORDERS, it, true) }, p)
                    IosInsetDivider(p)
                    IosSwitchRow(Color(0xFFFF9500), "hint", "Key Hints", "ခလုတ်ပေါ် ဂဏန်းနှင့် Shift စာလုံးငယ်များ ပြမည်", showHints, { setBool(Settings.PREF_SHOW_HINTS, it, true) }, p)
                    IosInsetDivider(p)
                    IosSwitchRow(Color(0xFF5856D6), "num", "Number Row", "အပေါ်ဆုံးတွင် ဂဏန်းတန်း သီးသန့်ထည့်မည်", numberRow, { setBool(Settings.PREF_SHOW_NUMBER_ROW, it, true) }, p)
                    IosInsetDivider(p)
                    IosSliderRow(
                        Color(0xFF007AFF), "height", "Keyboard Height", "ကီးဘုတ်အမြင့် ချိန်ညှိရန်",
                        heightVal, 0.75f..1.35f,
                        onChange = { heightVal = it },
                        onFinish = { v -> prefs.edit { putFloat(heightKey, v) }; reloadKb() },
                        onReset = { heightVal = 1f; prefs.edit { putFloat(heightKey, 1f) }; reloadKb() },
                        p = p,
                    )
                    IosInsetDivider(p)
                    IosSliderRow(
                        Color(0xFFFF2D55), "font", "Font Size", "ခလုတ်စာလုံး အရွယ်အစား ချိန်ညှိရန်",
                        fontVal, 0.75f..1.35f,
                        onChange = { fontVal = it },
                        onFinish = { v -> prefs.edit { putFloat(Settings.PREF_FONT_SCALE, v) }; reloadKb() },
                        onReset = { fontVal = 1f; prefs.edit { putFloat(Settings.PREF_FONT_SCALE, 1f) }; reloadKb() },
                        p = p,
                    )
                }

                // 3. Typing & Feedback
                IosSectionHeader("TYPING & FEEDBACK · စာရိုက်စနစ်", p)
                IosFrostedCard(p = p) {
                    val sndLbl = SMBoardFeedbackHelper.labelForSound(prefs.getString(Settings.PREF_SOUND_TYPE, Defaults.PREF_SOUND_TYPE) ?: Defaults.PREF_SOUND_TYPE)
                    val sndPct = SMBoardFeedbackHelper.volumePercent(prefs.getFloat(Settings.PREF_KEYPRESS_SOUND_VOLUME, Defaults.PREF_KEYPRESS_SOUND_VOLUME))
                    val vibLbl = SMBoardFeedbackHelper.labelForStrength(prefs.getString(Settings.PREF_VIBRATION_STRENGTH, Defaults.PREF_VIBRATION_STRENGTH) ?: Defaults.PREF_VIBRATION_STRENGTH)
                    val vsSub = (if (soundOn) "$sndLbl ($sndPct%)" else "Sound Off") + " · " + (if (vibrateOn) "Vib: $vibLbl" else "Vib Off")
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onClickVibrationSound).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IosBadge(Color(0xFFFF9500), "sound")
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vibration & sound", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(vsSub, color = p.subtitle, fontSize = 11.5.sp)
                        }
                        Icon(
                            painterResource(R.drawable.ic_settings_toolbar),
                            contentDescription = null,
                            tint = p.subtitle.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IosInsetDivider(p)
                    val trPair = helium314.keyboard.keyboard.SMBoardTranslateEngine.pairById(prefs.getString(Settings.PREF_TRANS_PAIR, Defaults.PREF_TRANS_PAIR)).shortLabel
                    val trEng = if ((prefs.getString(Settings.PREF_TRANS_ENGINE, Defaults.PREF_TRANS_ENGINE) ?: "fast") == "gemini") "Gemini AI" else "Fast Free"
                    val trMode = if ((prefs.getString(Settings.PREF_TRANS_OUTPUT_MODE, Defaults.PREF_TRANS_OUTPUT_MODE) ?: "preview") == "auto") "Auto" else "Preview"
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onClickTranslate).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF007AFF)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("文A", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Translate & Voice AI", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("$trPair · $trEng · $trMode", color = p.subtitle, fontSize = 11.5.sp)
                        }
                        Icon(
                            painterResource(R.drawable.ic_settings_toolbar),
                            contentDescription = null,
                            tint = p.subtitle.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IosInsetDivider(p)
                    IosSwitchRow(Color(0xFF30B0C7), "popup", "Key Popup Preview", "ခလုတ်နှိပ်ချိန် စာလုံးကြီး ဖော်ပြမည်", popupOn, { setBool(Settings.PREF_POPUP_ON, it) }, p)
                    IosInsetDivider(p)
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IosBadge(Color(0xFF007AFF), "swipe")
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("Spacebar Swipe", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("Space ကို ဘယ်/ညာပွတ်လျှင် လုပ်ဆောင်ချက်", color = p.subtitle, fontSize = 11.5.sp)
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        IosSegmentedPill(
                            options = listOf(
                                "Language" to KeyboardActionListener.SwipeAction.SWITCH_LANGUAGE.name,
                                "Cursor" to KeyboardActionListener.SwipeAction.MOVE_CURSOR.name,
                                "Off" to KeyboardActionListener.SwipeAction.NONE.name,
                            ),
                            selected = spaceSwipe,
                            onSelect = { prefs.edit { putString(Settings.PREF_SPACE_HORIZONTAL_SWIPE, it) } },
                            p = p,
                            modifier = Modifier.padding(start = 44.dp),
                        )
                    }
                    IosInsetDivider(p)
                    IosSwitchRow(Color(0xFF34C759), "suggest", "Word Suggestions", "စာလုံးအကြံပြုချက်နှင့် Calculator ပြမည်", suggestionsOn, { on -> prefs.edit { putBoolean(Settings.PREF_SHOW_SUGGESTIONS, on); if (on) { val tm = prefs.getString(Settings.PREF_TOOLBAR_MODE, Defaults.PREF_TOOLBAR_MODE); if (tm == "HIDDEN" || tm == "TOOLBAR_KEYS") putString(Settings.PREF_TOOLBAR_MODE, "EXPANDABLE") } }; reloadKb() }, p)
                    IosInsetDivider(p)
                    IosSwitchRow(
                        Color(0xFF5856D6), "toolbar", "Auto iOS Toolbar",
                        "စာမရိုက်ခင် Toolbar ပြ · ရိုက်ချိန် အလိုအလျောက်ဖျောက်",
                        autoToolbar,
                        { on -> prefs.edit { putBoolean(Settings.PREF_AUTO_SHOW_TOOLBAR, on); putBoolean(Settings.PREF_AUTO_HIDE_TOOLBAR, on); if (on) putString(Settings.PREF_TOOLBAR_MODE, "EXPANDABLE") }; reloadKb() },
                        p,
                    )
                    IosInsetDivider(p)
                    IosSwitchRow(Color(0xFF636366), "clip", "Clipboard History", "Copy ကူးထားသော စာများကို မှတ်ထားမည်", clipHistory, { setBool(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, it) }, p)
                }

                // 3B. Motion & Animations
                IosSectionHeader("MOTION & ANIMATIONS · လှုပ်ရှားမှုစနစ်", p)
                IosFrostedCard(p = p) {
                    IosSwitchRow(
                        Color(0xFF007AFF), "motion_bar", "Shortcut Bar Animation",
                        "Toolbar နှင့် အကြံပြုစာလုံးတန်း ပြောင်းချိန် Fade/Slide ပြမည်",
                        shortcutBarAnim,
                        { on -> prefs.edit { putBoolean(Settings.PREF_SHORTCUT_BAR_ANIM, on) }; SMBoardMotionHelper.setShortcutBarAnim(on) },
                        p,
                    )
                    IosInsetDivider(p)
                    IosSwitchRow(
                        Color(0xFF5856D6), "motion_panel", "Keyboard Panel Animations",
                        "စာလုံး/သင်္ကေတ၊ Emoji နှင့် Clipboard ပြောင်းချိန် ချောမွေ့စွာဖွင့်မည်",
                        panelAnim,
                        { on -> prefs.edit { putBoolean(Settings.PREF_PANEL_ANIM, on) }; SMBoardMotionHelper.setPanelAnim(on) },
                        p,
                    )
                }
                Spacer(Modifier.height(10.dp))
                IosFrostedCard(p = p) {
                    IosKeyPressMotionGrid(
                        selected = keyMotion,
                        onSelect = { m -> prefs.edit { putString(Settings.PREF_KEY_PRESS_MOTION, m) }; SMBoardMotionHelper.setMode(m) },
                        p = p,
                    )
                }

                // 3C. Two-finger Swipe
                IosSectionHeader("TWO-FINGER SWIPE · လက်နှစ်ချောင်းပွတ်စနစ်", p)
                IosFrostedCard(p = p) {
                    IosSwipePickerRow(
                        title = "Up ↑",
                        subtitle = "လက်နှစ်ချောင်းဖြင့် အပေါ်သို့ဆွဲတင်လျှင်",
                        selectedId = twoFingerUp,
                        onClick = { swipePickerDir = "up" },
                        p = p,
                    )
                    IosInsetDivider(p, inset = 16.dp)
                    IosSwipePickerRow(
                        title = "Down ↓",
                        subtitle = "လက်နှစ်ချောင်းဖြင့် အောက်သို့ဆွဲချလျှင်",
                        selectedId = twoFingerDown,
                        onClick = { swipePickerDir = "down" },
                        p = p,
                    )
                }

                // 4. Offline Voice Typing
                IosSectionHeader("VOICE TYPING · အော့ဖ်လိုင်းအသံစနစ်", p)
                IosFrostedCard(p = p) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IosDrawableBadge(Color(0xFFFF3B30), R.drawable.sym_keyboard_voice_rounded)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Myanmar Offline Voice", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("Freococo ASR · အင်တာနက်မလို 100% Offline", color = p.subtitle, fontSize = 11.5.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        if (micGranted) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(p.green.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("အသင့်", color = p.green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(p.accent)
                                    .clickable {
                                        runCatching { ctx.startActivity(Intent(ctx, VoicePermissionActivity::class.java)) }
                                            .onFailure {
                                                runCatching {
                                                    ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))
                                                }
                                            }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Allow Mic", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    IosInsetDivider(p, inset = 58.dp)
                    Text(
                        "🎙️ ၁ ချက်နှိပ် — မြန်မာအသံဖမ်း (၁.၈ စက္ကန့်ငြိမ်လျှင် စာဝင်)\n🎙️ ဖိထား — ပြင်ပ Voice Typing ပြောင်းသုံး",

                        color = p.subtitle,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(start = 58.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
                    )
                }

                // 5. Customize
                IosSectionHeader("CUSTOMIZE · စိတ်ကြိုက်ပြင်ဆင်ရန်", p)
                IosFrostedCard(p = p) {
                    IosNavRow(Color(0xFF007AFF), R.drawable.ic_settings_languages, "Languages", langSummary.ifEmpty { "ဘာသာစကားများ ရွေးချယ်ရန်" }, onClickLanguage, p)
                    IosInsetDivider(p)
                    IosNavRow(Color(0xFF5856D6), R.drawable.ic_settings_toolbar, "Toolbar Icons", "Icon ဖိထားပြီး နေရာချိန်းနိုင် · ခလုတ်ထည့်/ဖျောက်ရန်", onClickToolbar, p)
                    IosInsetDivider(p)
                    IosNavRow(Color(0xFF34C759), R.drawable.ic_dictionary, "Personal Dictionary", "ကိုယ်ပိုင်စကားလုံးများ ထည့်သွင်းရန်", onClickDictionaries, p)
                }

                // Footer
                Spacer(Modifier.height(22.dp))
                Text(
                    "SM-Board · 100% Offline & Private",
                    color = p.subtitle.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        "More Options · အခြားဆက်တင်များ",
                        color = p.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showMoreSheet = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(26.dp))
            }
        }

        swipePickerDir?.let { dir ->
        val isUp = dir == "up"
        val currentId = if (isUp) twoFingerUp else twoFingerDown
        ModalBottomSheet(
            onDismissRequest = { swipePickerDir = null },
            containerColor = if (dark) Color(0xFF141418) else Color(0xFFF2F2F7),
            contentColor = p.title,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
                Text(
                    if (isUp) "Two-finger Swipe Up ↑" else "Two-finger Swipe Down ↓",
                    color = p.title, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
                )
                IosFrostedCard(p = p) {
                    TWO_FINGER_SWIPE_OPTIONS.forEachIndexed { idx, opt ->
                        if (idx > 0) IosInsetDivider(p, inset = 16.dp)
                        val sel = opt.id == currentId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isUp) {
                                        prefs.edit { putString(Settings.PREF_TWO_FINGER_SWIPE_UP, opt.id) }
                                        SMBoardGestureHelper.setUpAction(opt.id)
                                    } else {
                                        prefs.edit { putString(Settings.PREF_TWO_FINGER_SWIPE_DOWN, opt.id) }
                                        SMBoardGestureHelper.setDownAction(opt.id)
                                    }
                                    swipePickerDir = null
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(opt.label, color = if (sel) p.accent else p.title, fontSize = 15.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium)
                                Text(opt.mm, color = p.subtitle, fontSize = 11.5.sp)
                            }
                            if (sel) IosCheckmarkIcon(p.accent)
                        }
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                containerColor = if (dark) Color(0xFF141418) else Color(0xFFF2F2F7),
                contentColor = p.title,
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
                    Text("More Options · အခြားဆက်တင်များ", color = p.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
                    IosFrostedCard(p = p) {
                        IosNavRow(Color(0xFFAF52DE), R.drawable.ic_settings_appearance, "Background & Appearance", "နောက်ခံပုံနှင့် အသေးစိတ်အရောင်များ", { showMoreSheet = false; onClickAppearance() }, p)
                        IosInsetDivider(p)
                        IosNavRow(Color(0xFF34C759), R.drawable.ic_settings_correction, "Text Correction", "Auto-cap နှင့် စာလုံးပေါင်းပြင်စနစ်", { showMoreSheet = false; onClickTextCorrection() }, p)
                        IosInsetDivider(p)
                        IosNavRow(Color(0xFF30B0C7), R.drawable.ic_settings_layout, "Secondary Layouts", "သင်္ကေတနှင့် ဂဏန်းအပြင်အဆင်", { showMoreSheet = false; onClickLayouts() }, p)
                        IosInsetDivider(p)
                        IosNavRow(Color(0xFFFF9500), R.drawable.ic_settings_preferences, "All Typing Preferences", "အသေးစိတ် စာရိုက်ဆက်တင်များ", { showMoreSheet = false; onClickPreferences() }, p)
                        if (JniUtils.sHaveGestureLib) {
                            IosInsetDivider(p)
                            IosNavRow(Color(0xFF5856D6), R.drawable.ic_settings_gesture, "Gesture Typing", "လက်ဆွဲစာရိုက်စနစ်", { showMoreSheet = false; onClickGestureTyping() }, p)
                        }
                        IosInsetDivider(p)
                        IosNavRow(Color(0xFF636366), R.drawable.ic_settings_advanced, "Backup & Advanced", "ဆက်တင်သိမ်းဆည်းခြင်းနှင့် အဆင့်မြင့်", { showMoreSheet = false; onClickAdvanced() }, p)
                        IosInsetDivider(p)
                        IosNavRow(Color(0xFF007AFF), R.drawable.ic_settings_about, "About & Licenses", "ဗားရှင်းနှင့် လိုင်စင်အချက်အလက်", { showMoreSheet = false; onClickAbout() }, p)
                    }
                }
            }
        }
    }

    @Preview
    @Composable
    private fun PreviewScreen() {
        initPreview(LocalContext.current)
        Theme(previewDark) {
            Surface {
                MainSettingsScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
            }
        }
    }
