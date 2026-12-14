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
        var activeSheet by remember { mutableStateOf<String?>(null) }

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

        val imm = remember(ctx) {
            runCatching { ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager }.getOrNull()
        }
        val isEnabled = remember(resumeTick) {
            imm?.let { runCatching { UncachedInputMethodManagerUtils.isThisImeEnabled(ctx, it) }.getOrDefault(true) } ?: true
        }
        val isCurrent = remember(resumeTick) {
            imm?.let { runCatching { UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, it) }.getOrDefault(true) } ?: true
        }
        val langSummary = remember(resumeTick, prefTick) {
            runCatching { SubtypeSettings.getEnabledSubtypes(true).joinToString(" · ") { it.displayName() } }.getOrDefault("")
        }
        val transEngine = remember(prefTick) {
            prefs.getString(Settings.PREF_TRANS_ENGINE, Defaults.PREF_TRANS_ENGINE) ?: Defaults.PREF_TRANS_ENGINE
        }
        val hasGeminiKey = remember(prefTick) {
            !prefs.getString(Settings.PREF_TRANS_GEMINI_KEY, Defaults.PREF_TRANS_GEMINI_KEY).isNullOrBlank()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(p.bgTop, p.bgMid, p.bgBot)))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    // Minimalist iOS Large Title Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp, bottom = 18.dp, start = 4.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Settings",
                                color = p.title,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.6).sp,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "SM-Board · v${BuildConfig.VERSION_NAME}",
                                color = p.subtitle,
                                fontSize = 13.sp,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = p.card,
                            border = BorderStroke(0.75.dp, p.cardBorder),
                            modifier = Modifier
                                .size(34.dp)
                                .clickable(onClick = onClickBack),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close_rounded),
                                    contentDescription = "Close",
                                    tint = p.subtitle,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    // Setup Banner (only shown if SM-Board is not enabled or selected)
                    AnimatedVisibility(visible = !isEnabled || !isCurrent) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = p.accent.copy(alpha = if (dark) 0.22f else 0.11f),
                            border = BorderStroke(1.dp, p.accent.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (!isEnabled) "Enable SM-Board" else "Select SM-Board",
                                        color = p.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = if (!isEnabled) "ဖုန်း Settings မှာ ကီးဘုတ်ကို ဖွင့်ပေးပါ" else "လက်ရှိကီးဘုတ်အဖြစ် ရွေးပေးပါ",
                                        color = p.subtitle,
                                        fontSize = 12.sp,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(p.accent)
                                        .clickable {
                                            if (!isEnabled) {
                                                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                                            } else {
                                                runCatching { imm?.showInputMethodPicker() }
                                            }
                                        }
                                        .padding(horizontal = 15.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = if (!isEnabled) "ဖွင့်မည်" else "ရွေးမည်",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    // Single Clean Minimalist Settings Card
                    IosFrostedCard(p = p) {
                        IosNavRow(
                            Color(0xFF007AFF),
                            R.drawable.ic_settings_languages,
                            "Keyboards & languages",
                            langSummary.ifEmpty { "မြန်မာ · Myanglish · English" },
                            onClickLanguage,
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFFAF52DE),
                            R.drawable.ic_settings_appearance,
                            "Appearance",
                            "iOS 27 Glass · iPhone Layout · Themes",
                            onClickAppearance,
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFF34C759),
                            R.drawable.ic_settings_preferences,
                            "Typing & suggestions",
                            "Myanglish Shortcuts · Space-convert · 4-row",
                            onClickPreferences,
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFFFF2D55),
                            R.drawable.ic_sm_tb_translate,
                            "Voice & Translate AI",
                            if (transEngine == "gemini" && hasGeminiKey)
                                "Gemini Audio Voice ✦ · 18-Lang Translate"
                            else
                                "Voice AI · Gemini API Key · 18-Lang Translate",
                            onClickTranslate,
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFF5856D6),
                            R.drawable.ic_settings_gesture,
                            "Gesture Typing",
                            "လက်ဆွဲစာရိုက်စနစ် (EN · MY · Myanglish)",
                            onClickGestureTyping,
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFFFF9500),
                            R.drawable.ic_settings_correction,
                            "Text Correction & Layouts",
                            "Auto-cap · Secondary layouts · Dictionary",
                            { activeSheet = "correction" },
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFF30B0C7),
                            R.drawable.ic_settings_toolbar,
                            "Advanced Customization",
                            "Toolbar icons · Sound & vibration · Backup",
                            { activeSheet = "advanced" },
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFF8E8E93),
                            R.drawable.ic_settings_about,
                            "About",
                            "SM-Board v${BuildConfig.VERSION_NAME} · 100% Offline & Private",
                            onClickAbout,
                            p,
                        )
                    }

                    Spacer(Modifier.height(24.dp))
                }

                // Pinned Floating Keyboard Test Bar (just like clean iOS keyboard apps)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = p.card,
                    border = BorderStroke(0.8.dp, p.cardBorder),
                    shadowElevation = if (dark) 0.dp else 4.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = testText,
                            onValueChange = { testText = it },
                            textStyle = TextStyle(color = p.title, fontSize = 15.sp),
                            cursorBrush = SolidColor(p.accent),
                            maxLines = 2,
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { if (it.isFocused) resumeTick++ },
                            decorationBox = { inner ->
                                if (testText.isEmpty()) {
                                    Text(
                                        text = "Tap to try your keyboard...",
                                        color = p.subtitle.copy(alpha = 0.72f),
                                        fontSize = 15.sp,
                                    )
                                }
                                inner()
                            },
                        )
                        if (testText.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_close_rounded),
                                contentDescription = "Clear",
                                tint = p.subtitle,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { testText = "" },
                            )
                        }
                    }
                }
            }
        }

        if (activeSheet == "correction") {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = null },
                containerColor = if (dark) Color(0xFF141418) else Color(0xFFF2F2F7),
                contentColor = p.title,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, bottom = 28.dp),
                ) {
                    Text(
                        text = "Text Correction & Layouts",
                        color = p.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
                    )
                    IosFrostedCard(p = p) {
                        IosNavRow(
                            Color(0xFF34C759),
                            R.drawable.ic_settings_correction,
                            "Text Correction",
                            "Auto-cap နှင့် စာလုံးပေါင်းပြင်စနစ်",
                            { activeSheet = null; onClickTextCorrection() },
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFF30B0C7),
                            R.drawable.ic_settings_layout,
                            "Secondary Layouts",
                            "သင်္ကေတနှင့် ဂဏန်းအပြင်အဆင်",
                            { activeSheet = null; onClickLayouts() },
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFFFF9500),
                            R.drawable.ic_dictionary,
                            "Personal Dictionary",
                            "ကိုယ်ပိုင်စကားလုံးများ ထည့်သွင်းရန်",
                            { activeSheet = null; onClickDictionaries() },
                            p,
                        )
                    }
                }
            }
        }

        if (activeSheet == "advanced") {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = null },
                containerColor = if (dark) Color(0xFF141418) else Color(0xFFF2F2F7),
                contentColor = p.title,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, bottom = 28.dp),
                ) {
                    Text(
                        text = "Advanced Customization",
                        color = p.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
                    )
                    IosFrostedCard(p = p) {
                        IosNavRow(
                            Color(0xFF5856D6),
                            R.drawable.ic_settings_toolbar,
                            "Toolbar Icons",
                            "Icon ဖိထားပြီး နေရာချိန်းနိုင် · ခလုတ်ထည့်/ဖျောက်ရန်",
                            { activeSheet = null; onClickToolbar() },
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFFFF2D55),
                            R.drawable.ic_settings_preferences,
                            "Sound & Vibration",
                            "iPhone ကီးဘုတ်အသံနှင့် တုန်ခါမှု",
                            { activeSheet = null; onClickVibrationSound() },
                            p,
                        )
                        IosInsetDivider(p)
                        IosNavRow(
                            Color(0xFF636366),
                            R.drawable.ic_settings_advanced,
                            "Backup & Advanced",
                            "ဆက်တင်သိမ်းဆည်းခြင်းနှင့် အဆင့်မြင့်",
                            { activeSheet = null; onClickAdvanced() },
                            p,
                        )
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
