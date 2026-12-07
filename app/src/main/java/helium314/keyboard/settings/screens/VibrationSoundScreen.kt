// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import helium314.keyboard.latin.SMBoardFeedbackHelper
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import kotlin.math.roundToInt

private data class SoundTypeItem(val id: String, val label: String, val note: String)

private val SOUND_TYPES = listOf(
    SoundTypeItem(SMBoardFeedbackHelper.SND_CLICK, "Click", "ခလုတ်သံ အပြတ်"),
    SoundTypeItem(SMBoardFeedbackHelper.SND_TYPEWRITER, "Typewriter", "လက်နှိပ်စက်သံ"),
    SoundTypeItem(SMBoardFeedbackHelper.SND_BUBBLE, "Bubble", "ရေပူဖောင်းသံ"),
    SoundTypeItem(SMBoardFeedbackHelper.SND_WOODEN, "Wooden", "သစ်သားခေါက်သံ"),
    SoundTypeItem(SMBoardFeedbackHelper.SND_SYSTEM, "System", "ဖုန်းမူလ Touch sound"),
    SoundTypeItem(SMBoardFeedbackHelper.SND_IPHONE, "iPhone", "iOS Tock (ပုံသေ)"),
    SoundTypeItem(SMBoardFeedbackHelper.SND_CUSTOM, "Custom", "စိတ်ကြိုက်အသံ (Normal / Delete / Space·Enter)"),
)

private data class WhenRowItem(val cat: Int, val label: String, val mm: String)

private val WHEN_ITEMS = listOf(
    WhenRowItem(SMBoardFeedbackHelper.CAT_LETTERS, "Letters & symbols", "စာလုံးနှင့် သင်္ကေတများ"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_FUNCTION, "Function keys", "Shift · ?123 · ဘာသာစကား"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_TOOLBAR, "Toolbar buttons", "အပေါ်တန်း ခလုတ်များ"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_SPACE, "Space", "ခြားခလုတ်"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_ENTER, "Enter", "စာကြောင်းချ / ပို့ခလုတ်"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_DELETE, "Delete", "ဖျက်ခလုတ်"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_REPEAT_DELETE, "Repeat delete on hold", "ဖိထားပြီး ဆက်တိုက်ဖျက်"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_SWIPE_DELETE, "Swipe to delete words", "Delete ပွတ်ပြီး စာလုံးဖျက်"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_AUTOCORRECT, "Autocorrect", "အလိုအလျောက် စာပြင်"),
    WhenRowItem(SMBoardFeedbackHelper.CAT_LONG_PRESS, "Long-press menu", "ဖိထားပြီး Popup ဖွင့်"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VibrationSoundScreen(onClickBack: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val prefs = remember(ctx) { ctx.prefs() }
    val dark = isSystemInDarkTheme()
    val p = remember(dark) { iosPalette(dark) }
    val accentBlue = if (dark) Color(0xFF4C7EFF) else Color(0xFF007AFF)

    var prefTick by remember { mutableIntStateOf(0) }
    var showSoundSheet by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var pickingSlot by remember { mutableIntStateOf(SMBoardFeedbackHelper.SLOT_NORMAL) }

    DisposableEffect(prefs) {
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> prefTick++ }
        prefs.registerOnSharedPreferenceChangeListener(l)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(l) }
    }

    val vibrateOn = remember(prefTick) { prefs.getBoolean(Settings.PREF_VIBRATE_ON, Defaults.PREF_VIBRATE_ON) }
    val vibrateDnd = remember(prefTick) { prefs.getBoolean(Settings.PREF_VIBRATE_IN_DND_MODE, Defaults.PREF_VIBRATE_IN_DND_MODE) }
    val vibStrength = remember(prefTick) { prefs.getString(Settings.PREF_VIBRATION_STRENGTH, Defaults.PREF_VIBRATION_STRENGTH) ?: Defaults.PREF_VIBRATION_STRENGTH }
    val soundOn = remember(prefTick) { prefs.getBoolean(Settings.PREF_SOUND_ON, Defaults.PREF_SOUND_ON) }
    val soundType = remember(prefTick) { prefs.getString(Settings.PREF_SOUND_TYPE, Defaults.PREF_SOUND_TYPE) ?: Defaults.PREF_SOUND_TYPE }
    val savedVol = remember(prefTick) { prefs.getFloat(Settings.PREF_KEYPRESS_SOUND_VOLUME, Defaults.PREF_KEYPRESS_SOUND_VOLUME) }
    val sndMask = remember(prefTick) { prefs.getInt(Settings.PREF_WHEN_SND_MASK, Defaults.PREF_WHEN_SND_MASK) }
    val vibMask = remember(prefTick) { prefs.getInt(Settings.PREF_WHEN_VIB_MASK, Defaults.PREF_WHEN_VIB_MASK) }
    val customNormalName = remember(prefTick) { prefs.getString(Settings.PREF_CUSTOM_SND_NORMAL_NAME, "") ?: "" }
    val customDeleteName = remember(prefTick) { prefs.getString(Settings.PREF_CUSTOM_SND_DELETE_NAME, "") ?: "" }
    val customModName = remember(prefTick) { prefs.getString(Settings.PREF_CUSTOM_SND_MOD_NAME, "") ?: "" }

    var volSlider by remember(savedVol) { mutableFloatStateOf(SMBoardFeedbackHelper.volumeFloat(savedVol)) }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val slot = pickingSlot
        val res = SMBoardFeedbackHelper.importCustomSound(ctx, slot, uri)
        res.onSuccess { name ->
            statusMsg = "✓ $name ထည့်ပြီးပါပြီ"
            prefTick++
            val played = SMBoardFeedbackHelper.previewSound(ctx, SMBoardFeedbackHelper.SND_CUSTOM, slot, volSlider)
            if (!played) statusMsg = "✓ $name ထည့်ပြီး (ဖုန်း Silent/Vibrate ဖြစ်နေပါသည်)"
        }.onFailure { err ->
            statusMsg = err.message ?: "အသံဖိုင် ထည့်မရပါ"
        }
    }

    fun playPreview(type: String, slot: Int, vol: Float) {
        val ok = SMBoardFeedbackHelper.previewSound(ctx, type, slot, vol)
        statusMsg = if (!ok) "ဖုန်း Silent / Vibrate ဖြစ်နေ၍ အသံမထွက်ပါ" else null
    }

    Surface(modifier = Modifier.fillMaxSize(), color = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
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
                    Text("Vibration & sound", color = p.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("တုန်ခါမှုနှင့် ခလုတ်နှိပ်သံ", color = p.subtitle, fontSize = 11.5.sp)
                }
            }

            // 1. Vibration section
            VsSectionTitle("Vibration", accentBlue, p)
            IosFrostedCard(p = p) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = !vibrateOn
                            prefs.edit { putBoolean(Settings.PREF_VIBRATE_ON, next) }
                            SMBoardFeedbackHelper.invalidateCache()
                            if (next) SMBoardFeedbackHelper.previewVibration(ctx, view, vibStrength)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vibration on keypress", color = p.title, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                        Text("ခလုတ်နှိပ်လျှင် တုန်ခါမှုပေးမည်", color = p.subtitle, fontSize = 11.5.sp)
                    }
                    VsToggle(
                        checked = vibrateOn,
                        accent = accentBlue,
                        dark = dark,
                        onToggle = { next ->
                            prefs.edit { putBoolean(Settings.PREF_VIBRATE_ON, next) }
                            SMBoardFeedbackHelper.invalidateCache()
                            if (next) SMBoardFeedbackHelper.previewVibration(ctx, view, vibStrength)
                        },
                    )
                }
                IosInsetDivider(p, inset = 16.dp)
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text("Vibration strength", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text("Light / Normal / Strong သို့မဟုတ် ဖုန်းမူလ System ရွေးပါ", color = p.subtitle, fontSize = 11.5.sp)
                    Spacer(Modifier.height(10.dp))
                    IosSegmentedPill(
                        options = listOf(
                            "Light" to SMBoardFeedbackHelper.VIB_LIGHT,
                            "Normal" to SMBoardFeedbackHelper.VIB_NORMAL,
                            "Strong" to SMBoardFeedbackHelper.VIB_STRONG,
                            "System" to SMBoardFeedbackHelper.VIB_SYSTEM,
                        ),
                        selected = vibStrength,
                        onSelect = { s ->
                            prefs.edit { putString(Settings.PREF_VIBRATION_STRENGTH, s) }
                            SMBoardFeedbackHelper.invalidateCache()
                            SMBoardFeedbackHelper.previewVibration(ctx, view, s)
                        },
                        p = p,
                    )
                }
                IosInsetDivider(p, inset = 16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { prefs.edit { putBoolean(Settings.PREF_VIBRATE_IN_DND_MODE, !vibrateDnd) } }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vibrate in Do Not Disturb", color = p.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        Text("DND ဖွင့်ထားချိန်မှာပါ တုန်ခါမည်", color = p.subtitle, fontSize = 11.sp)
                    }
                    VsToggle(
                        checked = vibrateDnd,
                        accent = accentBlue,
                        dark = dark,
                        onToggle = { prefs.edit { putBoolean(Settings.PREF_VIBRATE_IN_DND_MODE, it) } },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 2. Sound section
            VsSectionTitle("Sound", accentBlue, p)
            IosFrostedCard(p = p) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = !soundOn
                            prefs.edit { putBoolean(Settings.PREF_SOUND_ON, next) }
                            SMBoardFeedbackHelper.invalidateCache()
                            if (next) playPreview(soundType, SMBoardFeedbackHelper.SLOT_NORMAL, volSlider)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sound on keypress", color = p.title, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                        Text("ခလုတ်နှိပ်သံ ဖွင့်မည်", color = p.subtitle, fontSize = 11.5.sp)
                    }
                    VsToggle(
                        checked = soundOn,
                        accent = accentBlue,
                        dark = dark,
                        onToggle = { next ->
                            prefs.edit { putBoolean(Settings.PREF_SOUND_ON, next) }
                            SMBoardFeedbackHelper.invalidateCache()
                            if (next) playPreview(soundType, SMBoardFeedbackHelper.SLOT_NORMAL, volSlider)
                        },
                    )
                }
                IosInsetDivider(p, inset = 16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSoundSheet = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Sound type", color = p.title, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "\"System\" follows your phone's touch sounds setting",
                            color = p.subtitle,
                            fontSize = 11.5.sp,
                            lineHeight = 15.5.sp,
                        )
                    }
                    Text(
                        SMBoardFeedbackHelper.labelForSound(soundType),
                        color = p.title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Canvas(modifier = Modifier.size(12.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.16f, size.height * 0.34f)
                            lineTo(size.width * 0.50f, size.height * 0.68f)
                            lineTo(size.width * 0.84f, size.height * 0.34f)
                        }
                        drawPath(path, p.subtitle.copy(alpha = 0.8f), style = Stroke(size.width * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }

                // Custom 3-slot sound picker (Normal / Delete / Space·Enter)
                AnimatedVisibility(visible = soundType == SMBoardFeedbackHelper.SND_CUSTOM) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        IosInsetDivider(p, inset = 16.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(accentBlue.copy(alpha = if (dark) 0.08f else 0.05f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "CUSTOM AUDIO FILES · စိတ်ကြိုက်အသံဖိုင်များ (WAV / MP3 / OGG)",
                                color = accentBlue,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp,
                            )
                            CustomSoundSlotRow(
                                title = "Normal",
                                mm = "စာလုံးနှင့် ခလုတ်များ",
                                fileName = customNormalName,
                                fallbackHint = "ဖိုင်ရွေးရန် (မရွေးပါက iPhone သံ)",
                                accent = accentBlue,
                                p = p,
                                onPick = {
                                    pickingSlot = SMBoardFeedbackHelper.SLOT_NORMAL
                                    audioPicker.launch(arrayOf("audio/*"))
                                },
                                onPlay = { playPreview(SMBoardFeedbackHelper.SND_CUSTOM, SMBoardFeedbackHelper.SLOT_NORMAL, volSlider) },
                                onClear = {
                                    SMBoardFeedbackHelper.clearCustomSound(ctx, SMBoardFeedbackHelper.SLOT_NORMAL)
                                    statusMsg = "Normal အသံဖိုင် ဖျက်ပြီးပါပြီ"
                                    prefTick++
                                },
                            )
                            CustomSoundSlotRow(
                                title = "Delete",
                                mm = "ဖျက်ခလုတ် (⌫)",
                                fileName = customDeleteName,
                                fallbackHint = "Normal အတိုင်း သုံးမည်",
                                accent = accentBlue,
                                p = p,
                                onPick = {
                                    pickingSlot = SMBoardFeedbackHelper.SLOT_DELETE
                                    audioPicker.launch(arrayOf("audio/*"))
                                },
                                onPlay = { playPreview(SMBoardFeedbackHelper.SND_CUSTOM, SMBoardFeedbackHelper.SLOT_DELETE, volSlider) },
                                onClear = {
                                    SMBoardFeedbackHelper.clearCustomSound(ctx, SMBoardFeedbackHelper.SLOT_DELETE)
                                    statusMsg = "Delete အသံဖိုင် ဖျက်ပြီးပါပြီ"
                                    prefTick++
                                },
                            )
                            CustomSoundSlotRow(
                                title = "Space & Enter",
                                mm = "Space · Enter · Function",
                                fileName = customModName,
                                fallbackHint = "Normal အတိုင်း သုံးမည်",
                                accent = accentBlue,
                                p = p,
                                onPick = {
                                    pickingSlot = SMBoardFeedbackHelper.SLOT_MOD
                                    audioPicker.launch(arrayOf("audio/*"))
                                },
                                onPlay = { playPreview(SMBoardFeedbackHelper.SND_CUSTOM, SMBoardFeedbackHelper.SLOT_MOD, volSlider) },
                                onClear = {
                                    SMBoardFeedbackHelper.clearCustomSound(ctx, SMBoardFeedbackHelper.SLOT_MOD)
                                    statusMsg = "Space & Enter အသံဖိုင် ဖျက်ပြီးပါပြီ"
                                    prefTick++
                                },
                            )
                        }
                    }
                }

                IosInsetDivider(p, inset = 16.dp)
                // Volume slider + percentage pill
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Volume", color = p.title, fontSize = 15.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(accentBlue.copy(alpha = if (dark) 0.24f else 0.14f))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                "${(volSlider * 100f).roundToInt()}%",
                                color = if (dark) Color(0xFF9AB8FF) else accentBlue,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Slider(
                        value = volSlider,
                        onValueChange = { volSlider = it },
                        onValueChangeFinished = {
                            val snapped = ((volSlider * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
                            volSlider = snapped
                            prefs.edit { putFloat(Settings.PREF_KEYPRESS_SOUND_VOLUME, snapped) }
                            SMBoardFeedbackHelper.invalidateCache()
                            if (snapped > 0f) playPreview(soundType, SMBoardFeedbackHelper.SLOT_NORMAL, snapped)
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accentBlue,
                            inactiveTrackColor = if (dark) Color(0xFF33333A) else Color(0xFFD1D1D6),
                        ),
                    )
                    // Quick 3-tone test chips
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PreviewChip("Test Normal", p, accentBlue, Modifier.weight(1f)) {
                            playPreview(soundType, SMBoardFeedbackHelper.SLOT_NORMAL, volSlider)
                        }
                        PreviewChip("Test Delete", p, accentBlue, Modifier.weight(1f)) {
                            playPreview(soundType, SMBoardFeedbackHelper.SLOT_DELETE, volSlider)
                        }
                        PreviewChip("Space·Enter", p, accentBlue, Modifier.weight(1f)) {
                            playPreview(soundType, SMBoardFeedbackHelper.SLOT_MOD, volSlider)
                        }
                    }
                    statusMsg?.let { msg ->
                        Spacer(Modifier.height(8.dp))
                        Text(msg, color = accentBlue, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "No sound plays when the phone is on silent or vibrate.",
                        color = p.subtitle,
                        fontSize = 11.5.sp,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // 3. When Matrix (10 rows)
            VsSectionTitle("When", accentBlue, p)
            IosFrostedCard(p = p) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 13.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Sound",
                        color = p.subtitle,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(62.dp),
                    )
                    Text(
                        "Vibration",
                        color = p.subtitle,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(66.dp),
                    )
                }

                WHEN_ITEMS.forEachIndexed { idx, item ->
                    if (idx > 0) IosInsetDivider(p, inset = 16.dp)
                    val sOn = SMBoardFeedbackHelper.isBitOn(sndMask, item.cat)
                    val vOn = SMBoardFeedbackHelper.isBitOn(vibMask, item.cat)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(item.label, color = p.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text(item.mm, color = p.subtitle, fontSize = 10.5.sp)
                        }
                        Box(modifier = Modifier.width(62.dp), contentAlignment = Alignment.Center) {
                            VsCircleCheck(
                                checked = sOn,
                                enabled = soundOn,
                                accent = accentBlue,
                                dark = dark,
                                onClick = {
                                    val next = SMBoardFeedbackHelper.toggleBit(sndMask, item.cat)
                                    prefs.edit { putInt(Settings.PREF_WHEN_SND_MASK, next) }
                                    SMBoardFeedbackHelper.invalidateCache()
                                    if (soundOn && SMBoardFeedbackHelper.isBitOn(next, item.cat)) {
                                        val slot = when (item.cat) {
                                            SMBoardFeedbackHelper.CAT_DELETE, SMBoardFeedbackHelper.CAT_REPEAT_DELETE, SMBoardFeedbackHelper.CAT_SWIPE_DELETE -> SMBoardFeedbackHelper.SLOT_DELETE
                                            SMBoardFeedbackHelper.CAT_SPACE, SMBoardFeedbackHelper.CAT_ENTER, SMBoardFeedbackHelper.CAT_FUNCTION -> SMBoardFeedbackHelper.SLOT_MOD
                                            else -> SMBoardFeedbackHelper.SLOT_NORMAL
                                        }
                                        playPreview(soundType, slot, volSlider)
                                    }
                                },
                            )
                        }
                        Box(modifier = Modifier.width(66.dp), contentAlignment = Alignment.Center) {
                            VsCircleCheck(
                                checked = vOn,
                                enabled = vibrateOn,
                                accent = accentBlue,
                                dark = dark,
                                onClick = {
                                    val next = SMBoardFeedbackHelper.toggleBit(vibMask, item.cat)
                                    prefs.edit { putInt(Settings.PREF_WHEN_VIB_MASK, next) }
                                    SMBoardFeedbackHelper.invalidateCache()
                                    if (vibrateOn && SMBoardFeedbackHelper.isBitOn(next, item.cat)) {
                                        SMBoardFeedbackHelper.previewVibration(ctx, view, vibStrength)
                                    }
                                },
                            )
                        }
                    }
                }

                IosInsetDivider(p, inset = 16.dp)
                Text(
                    "Turn on sound or vibration above first, then choose when each one works.",
                    color = p.subtitle,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Reset defaults · မူလအတိုင်းပြန်ထားရန်",
                    color = p.subtitle,
                    fontSize = 12.5.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            prefs.edit {
                                putString(Settings.PREF_SOUND_TYPE, Defaults.PREF_SOUND_TYPE)
                                putString(Settings.PREF_VIBRATION_STRENGTH, Defaults.PREF_VIBRATION_STRENGTH)
                                putFloat(Settings.PREF_KEYPRESS_SOUND_VOLUME, 1.0f)
                                putInt(Settings.PREF_WHEN_SND_MASK, Defaults.PREF_WHEN_SND_MASK)
                                putInt(Settings.PREF_WHEN_VIB_MASK, Defaults.PREF_WHEN_VIB_MASK)
                            }
                            volSlider = 1.0f
                            SMBoardFeedbackHelper.invalidateCache()
                            statusMsg = "✓ မူလဆက်တင်အတိုင်း ပြန်ထားပြီးပါပြီ"
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    // Sound type picker modal sheet (matching reference design)
    if (showSoundSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSoundSheet = false },
            containerColor = if (dark) Color(0xFF141418) else Color(0xFFF6F6FA),
            contentColor = p.title,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, bottom = 28.dp),
            ) {
                Text("Sound type", color = p.title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "\"System\" follows your phone's touch sounds setting",
                    color = p.subtitle,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (item in SOUND_TYPES) {
                        val sel = item.id == soundType
                        val rowBg = if (sel) {
                            accentBlue.copy(alpha = if (dark) 0.24f else 0.14f)
                        } else Color.Transparent
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(rowBg)
                                .border(
                                    width = if (sel) 1.dp else 0.dp,
                                    color = if (sel) accentBlue.copy(alpha = 0.45f) else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable {
                                    prefs.edit { putString(Settings.PREF_SOUND_TYPE, item.id) }
                                    SMBoardFeedbackHelper.invalidateCache()
                                    SMBoardFeedbackHelper.preloadActive(ctx)
                                    playPreview(item.id, SMBoardFeedbackHelper.SLOT_NORMAL, volSlider)
                                    showSoundSheet = false
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VsCircleCheck(
                                checked = sel,
                                enabled = true,
                                accent = accentBlue,
                                dark = dark,
                                onClick = null,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.label,
                                    color = p.title,
                                    fontSize = 16.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                )
                                Text(item.note, color = p.subtitle, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VsSectionTitle(title: String, accent: Color, p: IosPalette) {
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
        Text(title, color = p.subtitle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun VsToggle(checked: Boolean, accent: Color, dark: Boolean, onToggle: (Boolean) -> Unit) {
    val thumbOffset by animateDpAsState(if (checked) 22.dp else 2.dp, label = "vs_toggle")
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

@Composable
private fun VsCircleCheck(
    checked: Boolean,
    enabled: Boolean,
    accent: Color,
    dark: Boolean,
    onClick: (() -> Unit)?,
) {
    val bg = if (checked) accent else if (dark) Color(0xFF2B2B31) else Color(0xFFDCDCE2)
    val mod = Modifier
        .size(26.dp)
        .alpha(if (enabled) 1f else 0.42f)
        .clip(CircleShape)
        .background(bg)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
    Box(modifier = mod, contentAlignment = Alignment.Center) {
        if (checked) {
            Canvas(modifier = Modifier.size(13.dp)) {
                val path = Path().apply {
                    moveTo(size.width * 0.16f, size.height * 0.52f)
                    lineTo(size.width * 0.42f, size.height * 0.78f)
                    lineTo(size.width * 0.85f, size.height * 0.24f)
                }
                drawPath(path, Color.White, style = Stroke(size.width * 0.20f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun PreviewChip(label: String, p: IosPalette, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(p.pillBg)
            .border(0.75.dp, p.cardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CustomSoundSlotRow(
    title: String,
    mm: String,
    fileName: String,
    fallbackHint: String,
    accent: Color,
    p: IosPalette,
    onPick: () -> Unit,
    onPlay: () -> Unit,
    onClear: () -> Unit,
) {
    val hasFile = fileName.isNotBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (p.dark) Color(0xFF1E1E24) else Color.White)
            .border(0.75.dp, if (hasFile) accent.copy(alpha = 0.5f) else p.cardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onPick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
            Text("$title · $mm", color = p.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (hasFile) fileName else fallbackHint,
                color = if (hasFile) accent else p.subtitle,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Play preview button
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = if (p.dark) 0.22f else 0.13f))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(11.dp)) {
                val path = Path().apply {
                    moveTo(size.width * 0.22f, size.height * 0.12f)
                    lineTo(size.width * 0.88f, size.height * 0.50f)
                    lineTo(size.width * 0.22f, size.height * 0.88f)
                    close()
                }
                drawPath(path, accent)
            }
        }
        if (hasFile) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (p.dark) Color(0xFF2E2E36) else Color(0xFFE5E5EA))
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    drawLine(p.subtitle, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = 1.8f * density, cap = StrokeCap.Round)
                    drawLine(p.subtitle, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = 1.8f * density, cap = StrokeCap.Round)
                }
            }
        }
    }
}
