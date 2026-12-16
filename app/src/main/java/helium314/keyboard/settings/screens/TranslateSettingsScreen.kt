// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.SharedPreferences
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import helium314.keyboard.keyboard.SMBoardLocalAiEngine
import helium314.keyboard.keyboard.SMBoardTranslateEngine
import helium314.keyboard.keyboard.SMBoardVoiceModelDownloader
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

@Composable
fun TranslateSettingsScreen(onClickBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.prefs() }
    val dark = isSystemInDarkTheme()
    val p = remember(dark) { iosPalette(dark) }
    val accentBlue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)

    var prefTick by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> prefTick++ }
        prefs.registerOnSharedPreferenceChangeListener(l)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(l) }
    }

    val engine = remember(prefTick) { prefs.getString(Settings.PREF_TRANS_ENGINE, Defaults.PREF_TRANS_ENGINE) ?: Defaults.PREF_TRANS_ENGINE }
    val pairId = remember(prefTick) { prefs.getString(Settings.PREF_TRANS_PAIR, Defaults.PREF_TRANS_PAIR) ?: Defaults.PREF_TRANS_PAIR }
    val outputMode = remember(prefTick) { prefs.getString(Settings.PREF_TRANS_OUTPUT_MODE, Defaults.PREF_TRANS_OUTPUT_MODE) ?: Defaults.PREF_TRANS_OUTPUT_MODE }
    val thaiTone = remember(prefTick) { prefs.getString(Settings.PREF_TRANS_THAI_TONE, Defaults.PREF_TRANS_THAI_TONE) ?: Defaults.PREF_TRANS_THAI_TONE }
    val autoSpeak = remember(prefTick) { prefs.getBoolean(Settings.PREF_TRANS_AUTO_SPEAK, Defaults.PREF_TRANS_AUTO_SPEAK) }
    val savedKey = remember(prefTick) { prefs.getString(Settings.PREF_TRANS_GEMINI_KEY, Defaults.PREF_TRANS_GEMINI_KEY) ?: "" }
    val model = remember(prefTick) { prefs.getString(Settings.PREF_TRANS_GEMINI_MODEL, Defaults.PREF_TRANS_GEMINI_MODEL) ?: Defaults.PREF_TRANS_GEMINI_MODEL }

    var keyInput by remember(savedKey) { mutableStateOf(savedKey) }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testMsg by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(true) }

    Surface(modifier = Modifier.fillMaxSize(), color = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (dark) Color(0xFF1F1F24) else Color(0xFFE5E5EA))
                        .border(0.75.dp, p.cardBorder, CircleShape)
                        .clickable(onClick = onClickBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(16.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.64f, size.height * 0.18f)
                            lineTo(size.width * 0.30f, size.height * 0.50f)
                            lineTo(size.width * 0.64f, size.height * 0.82f)
                        }
                        drawPath(path, p.title, style = Stroke(size.width * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Translate & Voice AI", color = p.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("စာနှင့် အသံ ဘာသာပြန်စနစ်", color = p.subtitle, fontSize = 11.5.sp)
                }
            }


            // 0a. Offline Voice Model (freococo.onnx, one-time download;
            // without it offline voice typing cannot run on a fresh install)
            val voiceDlState by SMBoardVoiceModelDownloader.downloadState.collectAsState()
            val voiceModelReady = remember(voiceDlState.downloading, voiceDlState.done, voiceDlState.errorText, prefTick) {
                SMBoardVoiceModelDownloader.isModelReady(ctx)
            }
            val voiceModelSizeMb = remember(voiceModelReady, voiceDlState.done) {
                SMBoardVoiceModelDownloader.modelSizeMb(ctx)
            }

            TrSectionTitle("Offline Voice Model · အင်တာနက်မလို အသံဖမ်းစနစ်", accentBlue, p)
            IosFrostedCard(p = p) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Myanmar Offline Voice Model",
                                color = p.title,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "ပထမအကြိမ် အင်တာနက်ဖြင့် တစ်ခါတည်း Download လုပ်ရမည်။ " +
                                    "ပြီးရင် အင်တာနက်မလို အသံဖြင့် စာရေးနိုင်သည်။",
                                color = p.subtitle,
                                fontSize = 11.5.sp,
                                lineHeight = 16.5.sp,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val voiceBadgeColor = when {
                            voiceDlState.downloading -> accentBlue
                            voiceModelReady -> Color(0xFF30D158)
                            voiceDlState.errorText != null -> Color(0xFFFF453A)
                            else -> p.subtitle
                        }
                        val voiceBadgeLabel = when {
                            voiceDlState.downloading -> "${(voiceDlState.progress * 100).toInt()}%"
                            voiceModelReady -> "Ready"
                            else -> "Not downloaded"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(voiceBadgeColor.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(voiceBadgeLabel, color = voiceBadgeColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (voiceDlState.downloading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(voiceDlState.progress.coerceIn(0.03f, 1f))
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(accentBlue),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (voiceDlState.totalMb > 0f) {
                                "${voiceDlState.statusText} (${voiceDlState.downloadedMb.toInt()} / ${voiceDlState.totalMb.toInt()} MB)"
                            } else {
                                "${voiceDlState.statusText} (${voiceDlState.downloadedMb.toInt()} MB)"
                            },
                            color = p.subtitle,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (voiceModelReady) {
                        Text(
                            text = "✓ Ready — Installed (${voiceModelSizeMb.toInt()} MB) · အင်တာနက်မလို သုံးနိုင်ပါပြီ",
                            color = Color(0xFF30D158),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    } else {
                        if (!voiceDlState.errorText.isNullOrBlank()) {
                            Text(
                                text = "Error: ${voiceDlState.errorText}",
                                color = Color(0xFFFF453A),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentBlue)
                                .clickable {
                                    if (voiceDlState.errorText != null) {
                                        SMBoardVoiceModelDownloader.retry(ctx)
                                    } else {
                                        SMBoardVoiceModelDownloader.startDownload(ctx)
                                    }
                                }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (voiceDlState.errorText != null) {
                                    "↻ Retry Download"
                                } else {
                                    "⬇ Download Offline Voice Model"
                                },
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 0. Offline Smart AI (Gemma-3 270M GGUF for Fast Free)
            val dlState by SMBoardLocalAiEngine.downloadState.collectAsState()
            val localAiDownloaded = remember(dlState.downloading, dlState.statusText, prefTick) {
                SMBoardLocalAiEngine.isModelDownloaded(ctx)
            }
            val localAiEnabled = remember(prefTick, dlState.statusText) {
                SMBoardLocalAiEngine.isEnabled(ctx)
            }
            val localAiNativeOk = remember { SMBoardLocalAiEngine.isNativeSupported() }
            val localAiSizeMb = remember(localAiDownloaded, dlState.statusText) {
                SMBoardLocalAiEngine.modelSizeMb(ctx)
            }

            TrSectionTitle("Offline Smart AI · Fast Free အဆင့်မြှင့်စနစ်", accentBlue, p)
            IosFrostedCard(p = p) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gemma-3 270M Burmese Fix",
                                color = p.title,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Fast Free အသံဖမ်း + Smart Cleanup · App/Tech English ပြောင်းပေး (Model Download ပြီးရင် အင်တာနက်မလို)",
                                color = p.subtitle,
                                fontSize = 11.5.sp,
                                lineHeight = 16.5.sp,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val badgeColor = when {
                            dlState.downloading -> accentBlue
                            localAiDownloaded && localAiEnabled -> Color(0xFF30D158)
                            localAiDownloaded -> Color(0xFFFF9F0A)
                            else -> p.subtitle
                        }
                        val badgeLabel = when {
                            dlState.downloading -> "${(dlState.progress * 100).toInt()}%"
                            localAiDownloaded && localAiEnabled -> "Ready"
                            localAiDownloaded -> "Paused"
                            else -> "~292 MB"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(badgeColor.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(badgeLabel, color = badgeColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (!localAiNativeOk) {
                        Text(
                            text = "ဤ Build တွင် ARM64 Offline AI Engine မပါဝင်သေးပါ",
                            color = Color(0xFFFF453A),
                            fontSize = 12.sp,
                        )
                    } else if (dlState.downloading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(dlState.progress.coerceIn(0.03f, 1f))
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(accentBlue),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${dlState.statusText} (${dlState.downloadedMb.toInt()} / ${dlState.totalMb.toInt()} MB)",
                                color = p.subtitle,
                                fontSize = 11.5.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFFF453A).copy(alpha = 0.15f))
                                    .clickable { SMBoardLocalAiEngine.cancelDownload() }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Cancel", color = Color(0xFFFF453A), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else if (localAiDownloaded) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Installed (${localAiSizeMb.toInt()} MB) · Auto-unload after 2m idle",
                                color = p.subtitle,
                                fontSize = 11.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (localAiEnabled) Color(0xFF30D158).copy(alpha = 0.18f) else accentBlue)
                                    .clickable { SMBoardLocalAiEngine.setEnabled(ctx, !localAiEnabled) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (localAiEnabled) "✓ Offline AI ဖွင့်ထားသည်" else "Offline AI ဖွင့်ရန်",
                                    color = if (localAiEnabled) Color(0xFF30D158) else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFFF453A).copy(alpha = 0.14f))
                                    .clickable { SMBoardLocalAiEngine.deleteModel(ctx) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("ဖျက်မည်", color = Color(0xFFFF453A), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        if (!dlState.errorText.isNullOrBlank()) {
                            Text(
                                text = "Error: ${dlState.errorText}",
                                color = Color(0xFFFF453A),
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentBlue)
                                .clickable { SMBoardLocalAiEngine.startDownload(ctx) }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "⬇ Download Offline AI (~292 MB)",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 0b. Clean up text (TT-style): toggle + Basic/Smart mode.
            // Maps onto the existing prefs: toggle off = both false (raw),
            // Basic = cleanup on/smart off, Smart = both on. Defaults are
            // both true, so existing users keep today's behavior.
            val cleanupBasic = remember(prefTick) {
                prefs.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
            }
            val cleanupSmart = remember(prefTick) {
                prefs.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
            }
            val cleanupOn = cleanupBasic || cleanupSmart
            val cleanupMode = if (cleanupSmart) "smart" else "basic"
            fun setCleanup(on: Boolean, smart: Boolean) {
                prefs.edit {
                    putBoolean(Settings.PREF_VOICE_CLEANUP, on)
                    putBoolean(Settings.PREF_VOICE_SMART_CLEANUP, on && smart)
                }
                if (on && smart) SMBoardLocalAiEngine.setEnabled(ctx, true)
            }
            TrSectionTitle("Clean up text · စာသန့်ရှင်းရေး", accentBlue, p)
            IosFrostedCard(p = p) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { setCleanup(!cleanupOn, cleanupSmart) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Clean up text", color = p.title, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Adds punctuation and writes numbers and English words properly. " +
                                "ပုဒ်မ၊ ဂဏန်းနှင့် English စကားလုံးများကို မှန်အောင်ရေးပေးသည်။",
                            color = p.subtitle,
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                        )
                    }
                    TrToggle(
                        checked = cleanupOn,
                        accent = accentBlue,
                        dark = dark,
                        onToggle = { setCleanup(it, cleanupSmart) },
                    )
                }
                AnimatedVisibility(visible = cleanupOn) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        IosInsetDivider(p, inset = 16.dp)
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
                            IosSegmentedPill(
                                options = listOf(
                                    "Basic" to "basic",
                                    "Smart ✦" to "smart",
                                ),
                                selected = cleanupMode,
                                onSelect = { setCleanup(true, it == "smart") },
                                p = p,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (cleanupMode == "smart")
                                    "Smart: Basic အရင်ထည့်ပြီး Gemma AI က နောက်မှ ပြင်ပေးသည် (Undo ရသည်)။ " +
                                        "One-time download of about 292 MB."
                                else
                                    "Basic: ပုဒ်မ/ဂဏန်း/English ပြောင်းခြင်းကို ချက်ချင်းလုပ်ပေးသည်။ Download မလိုပါ။",
                                color = p.subtitle,
                                fontSize = 11.5.sp,
                                lineHeight = 16.5.sp,
                            )
                            if (cleanupMode == "smart" && localAiNativeOk) {
                                Spacer(Modifier.height(10.dp))
                                when {
                                    dlState.downloading -> Text(
                                        text = "Downloading… ${(dlState.progress * 100).toInt()}% " +
                                            "(${dlState.downloadedMb.toInt()} / ${dlState.totalMb.toInt()} MB) · " +
                                            "ပြီးသည်အထိ Basic ဖြင့် အလုပ်လုပ်မည်",
                                        color = accentBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    localAiDownloaded && localAiEnabled -> Text(
                                        text = "✓ Smart model Ready (${localAiSizeMb.toInt()} MB)",
                                        color = Color(0xFF30D158),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    localAiDownloaded -> Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(accentBlue)
                                            .clickable { SMBoardLocalAiEngine.setEnabled(ctx, true) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("Smart model ဖွင့်ရန်", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    else -> Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(accentBlue)
                                            .clickable { SMBoardLocalAiEngine.startDownload(ctx) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "⬇ Download Smart model (~292 MB)",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 1. Default Language Pair & Output Mode
            TrSectionTitle("Language & Output · ဘာသာနှင့် စာထည့်ပုံစံ", accentBlue, p)
            IosFrostedCard(p = p) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text("Default Direction · ပုံသေ ဘာသာအတွဲ", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("Toolbar မှ 文/A နှိပ်လျှင်လည်း အလွယ်တကူ ပြောင်းနိုင်သည်", color = p.subtitle, fontSize = 11.5.sp)
                    Spacer(Modifier.height(10.dp))
                    IosSegmentedPill(
                        options = listOf("MY → TH" to "my_th", "MY → EN" to "my_en", "MY → 中文" to "my_zh"),
                        selected = pairId,
                        onSelect = { prefs.edit { putString(Settings.PREF_TRANS_PAIR, it) } },
                        p = p,
                    )
                    Spacer(Modifier.height(6.dp))
                    IosSegmentedPill(
                        options = listOf("MY → KO" to "my_ko", "MY → JA" to "my_ja", "abc → EN" to "myanglish_en"),
                        selected = pairId,
                        onSelect = { prefs.edit { putString(Settings.PREF_TRANS_PAIR, it) } },
                        p = p,
                    )
                    Spacer(Modifier.height(6.dp))
                    IosSegmentedPill(
                        options = listOf("TH → MY" to "th_my", "EN → MY" to "en_my", "KO → MY" to "ko_my"),
                        selected = pairId,
                        onSelect = { prefs.edit { putString(Settings.PREF_TRANS_PAIR, it) } },
                        p = p,
                    )
                    Spacer(Modifier.height(6.dp))
                    IosSegmentedPill(
                        options = listOf("JA → MY" to "ja_my", "abc → မြန်မာ" to "myanglish_my"),
                        selected = pairId,
                        onSelect = { prefs.edit { putString(Settings.PREF_TRANS_PAIR, it) } },
                        p = p,
                    )
                }
                IosInsetDivider(p, inset = 16.dp)
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text("Voice / Text Insert Mode · စာထည့်ပုံစံ", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("Preview မှာ စစ်ပြီးမှ ✓ နှိပ်ထည့်မလား · တန်းထည့်မလား", color = p.subtitle, fontSize = 11.5.sp)
                    Spacer(Modifier.height(10.dp))
                    IosSegmentedPill(
                        options = listOf(
                            "Preview & Confirm" to SMBoardTranslateEngine.MODE_PREVIEW,
                            "Auto-Insert (တန်းထည့်)" to SMBoardTranslateEngine.MODE_AUTO,
                        ),
                        selected = outputMode,
                        onSelect = { prefs.edit { putString(Settings.PREF_TRANS_OUTPUT_MODE, it) } },
                        p = p,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 2. Engine (Hybrid Fast Free + Gemini AI Pro)
            TrSectionTitle("Translation Engine · ဘာသာပြန်အင်ဂျင်", accentBlue, p)
            IosFrostedCard(p = p) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text("Engine Mode", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        if (engine == SMBoardTranslateEngine.ENGINE_GEMINI)
                            "Gemini AI: မြန်မာ+English ရောပြော Voice တိုက်ရိုက်နားထောင်ပြီး စာလုံး/ဂဏန်း/ပုဒ်မ ၁၀၀% မှန်အောင်ရေးပေး (အင်တာနက်မရှိရင် Offline ဆီ Auto Fallback)"
                        else
                            "Fast Free: API Key မလို · Offline မြန်မာ Mic + အမြန်ဆုံး အခမဲ့ဘာသာပြန်",
                        color = p.subtitle,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    IosSegmentedPill(
                        options = listOf(
                            "Fast Free (အခမဲ့)" to SMBoardTranslateEngine.ENGINE_FAST,
                            "Gemini AI Pro ✦" to SMBoardTranslateEngine.ENGINE_GEMINI,
                        ),
                        selected = engine,
                        onSelect = { prefs.edit { putString(Settings.PREF_TRANS_ENGINE, it) } },
                        p = p,
                    )
                }

                AnimatedVisibility(visible = engine == SMBoardTranslateEngine.ENGINE_GEMINI) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        IosInsetDivider(p, inset = 16.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(accentBlue.copy(alpha = if (dark) 0.08f else 0.05f))
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                        ) {
                            Text("Thai Speech Tone · ထိုင်းစကားပြောပုံစံ", color = p.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            IosSegmentedPill(
                                options = listOf(
                                    "Polite (ครับ · ယဉ်ကျေး)" to SMBoardTranslateEngine.TONE_POLITE,
                                    "Casual (ရင်းနှီး)" to SMBoardTranslateEngine.TONE_CASUAL,
                                ),
                                selected = thaiTone,
                                onSelect = { prefs.edit { putString(Settings.PREF_TRANS_THAI_TONE, it) } },
                                p = p,
                            )

                            Spacer(Modifier.height(12.dp))
                            Text("Gemini Model", color = p.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            IosSegmentedPill(
                                options = listOf(
                                    "3.5 Flash-Lite" to SMBoardTranslateEngine.MODEL_35_LITE,
                                    "3.8 Flash" to SMBoardTranslateEngine.MODEL_38_FLASH,
                                    "2.5 Lite" to SMBoardTranslateEngine.MODEL_25_LITE,
                                ),
                                selected = model,
                                onSelect = { prefs.edit { putString(Settings.PREF_TRANS_GEMINI_MODEL, it) } },
                                p = p,
                            )

                            Spacer(Modifier.height(12.dp))
                            Text("Gemini API Key (AI Studio)", color = p.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text("ဖုန်းထဲတွင်သာ လုံခြုံစွာ သိမ်းထားပါမည်", color = p.subtitle, fontSize = 11.sp)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (dark) Color(0xFF1C1C22) else Color.White)
                                    .border(0.75.dp, p.cardBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    if (keyInput.isEmpty()) {
                                        Text("AIzaSy...", color = p.subtitle.copy(alpha = 0.6f), fontSize = 13.5.sp)
                                    }
                                    BasicTextField(
                                        value = keyInput,
                                        onValueChange = { keyInput = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = p.title, fontSize = 13.5.sp),
                                        cursorBrush = SolidColor(accentBlue),
                                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (showKey) "Hide" else "Show",
                                    color = accentBlue,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { showKey = !showKey }.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(accentBlue)
                                        .clickable {
                                            prefs.edit { putString(Settings.PREF_TRANS_GEMINI_KEY, keyInput.trim()) }
                                            testOk = true
                                            testMsg = "✓ API Key သိမ်းပြီးပါပြီ"
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("Save Key", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(p.pillBg)
                                        .border(0.75.dp, p.cardBorder, RoundedCornerShape(11.dp))
                                        .clickable {
                                            if (testing) return@clickable
                                            val k = keyInput.trim()
                                            prefs.edit { putString(Settings.PREF_TRANS_GEMINI_KEY, k) }
                                            testing = true
                                            testMsg = "စမ်းသပ်နေပါတယ်..."
                                            testOk = true
                                            SMBoardTranslateEngine.testGeminiConnection(k, model, thaiTone) { ok, msg ->
                                                testing = false
                                                testOk = ok
                                                testMsg = msg
                                            }
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(if (testing) "Testing..." else "Test Thai AI", color = accentBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            testMsg?.let { msg ->
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    msg,
                                    color = if (testOk) Color(0xFF34C759) else Color(0xFFFF453A),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 3. Speech Output (TTS)
            TrSectionTitle("Speech Output · အသံထွက် ဖွင့်နားထောင်ခြင်း", accentBlue, p)
            IosFrostedCard(p = p) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { prefs.edit { putBoolean(Settings.PREF_TRANS_AUTO_SPEAK, !autoSpeak) } }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Auto-Speak Translation", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("ဘာသာပြန်ပြီးတာနဲ့ အသံထွက် အလိုအလျောက်ဖွင့်မည် (ထိုင်း/EN/KO/JA စသည်)", color = p.subtitle, fontSize = 11.5.sp)
                    }
                    TrToggle(
                        checked = autoSpeak,
                        accent = accentBlue,
                        dark = dark,
                        onToggle = { prefs.edit { putBoolean(Settings.PREF_TRANS_AUTO_SPEAK, it) } },
                    )
                }
                IosInsetDivider(p, inset = 16.dp)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.pillBg)
                            .border(0.75.dp, p.cardBorder, RoundedCornerShape(10.dp))
                            .clickable { SMBoardTranslateEngine.speak(ctx, "สวัสดีครับ ยินดีที่ได้รู้จักครับ", "th") }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("🔊 Test Thai", color = accentBlue, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.pillBg)
                            .border(0.75.dp, p.cardBorder, RoundedCornerShape(10.dp))
                            .clickable { SMBoardTranslateEngine.speak(ctx, "Hello, nice to meet you.", "en") }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("🔊 Test English", color = accentBlue, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun TrSectionTitle(title: String, accent: Color, p: IosPalette) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 14.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(accent),
        )
        Spacer(Modifier.width(8.dp))
        Text(title, color = p.subtitle, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TrToggle(checked: Boolean, accent: Color, dark: Boolean, onToggle: (Boolean) -> Unit) {
    val thumbOffset by animateDpAsState(if (checked) 22.dp else 2.dp, label = "tr_toggle")
    val track = if (checked) accent else if (dark) Color(0xFF39393F) else Color(0xFFD1D1D6)
    Box(
        modifier = Modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(track)
            .clickable { onToggle(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .padding(start = thumbOffset)
                .size(26.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Canvas(modifier = Modifier.size(12.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.16f, size.height * 0.52f)
                        lineTo(size.width * 0.42f, size.height * 0.78f)
                        lineTo(size.width * 0.85f, size.height * 0.24f)
                    }
                    drawPath(path, accent, style = Stroke(size.width * 0.20f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}
