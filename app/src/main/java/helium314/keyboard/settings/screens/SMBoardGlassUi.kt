// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.SharedPreferences
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import helium314.keyboard.keyboard.SMBoardGlassHelper
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import kotlin.math.roundToInt

private data class GlassTintDot(val id: String, val label: String, val color: Color, val multi: Boolean = false)

private val GLASS_TINT_DOTS = listOf(
    GlassTintDot(SMBoardGlassHelper.TINT_ADAPTIVE, "Auto", Color(0xFF0A84FF), multi = true),
    GlassTintDot(SMBoardGlassHelper.TINT_OCEAN, "Ocean", Color(0xFF1A84FF)),
    GlassTintDot(SMBoardGlassHelper.TINT_AURORA, "Aurora", Color(0xFF8B5CF6)),
    GlassTintDot(SMBoardGlassHelper.TINT_ROSE, "Rose", Color(0xFFEC4899)),
    GlassTintDot(SMBoardGlassHelper.TINT_SAGE, "Sage", Color(0xFF10B981)),
    GlassTintDot(SMBoardGlassHelper.TINT_AMBER, "Amber", Color(0xFFF59E0B)),
)

@Composable
internal fun IosAutoPairGrid(
    selected: String,
    onSelect: (String) -> Unit,
    p: IosPalette,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IosSegmentedPill(
            options = listOf(
                "Liquid Clear" to "liquid_clear",
                "Liquid Tint" to "liquid_tint",
                "iOS 27" to "ios27",
            ),
            selected = selected,
            onSelect = onSelect,
            p = p,
        )
        IosSegmentedPill(
            options = listOf(
                "Ceramic/Tit." to "pro",
                "Classic" to "classic",
                "Glass" to "glass",
            ),
            selected = selected,
            onSelect = onSelect,
            p = p,
        )
    }
}

@Composable
internal fun IosGlassStudioControls(
    prefs: SharedPreferences,
    activeTheme: String,
    prefTick: Int,
    p: IosPalette,
    onReload: () -> Unit,
) {
    val ctx = LocalContext.current
    val savedOpacity = remember(prefTick) {
        prefs.getFloat(Settings.PREF_GLASS_OPACITY, Defaults.PREF_GLASS_OPACITY).coerceIn(0.25f, 0.96f)
    }
    val savedBlur = remember(prefTick) {
        prefs.getFloat(Settings.PREF_GLASS_BLUR, Defaults.PREF_GLASS_BLUR).coerceIn(0f, 1f)
    }
    val savedTint = remember(prefTick) {
        prefs.getString(Settings.PREF_GLASS_TINT, Defaults.PREF_GLASS_TINT) ?: Defaults.PREF_GLASS_TINT
    }
    val specularOn = remember(prefTick) {
        prefs.getBoolean(Settings.PREF_GLASS_SPECULAR, Defaults.PREF_GLASS_SPECULAR)
    }
    val touchGlowOn = remember(prefTick) {
        prefs.getBoolean(Settings.PREF_GLASS_TOUCH_GLOW, Defaults.PREF_GLASS_TOUCH_GLOW)
    }
    val blurSupported = remember(ctx) { SMBoardGlassHelper.isCrossWindowBlurSupported(ctx) }

    var opacitySlider by remember(savedOpacity) { mutableFloatStateOf(savedOpacity) }
    var blurSlider by remember(savedBlur) { mutableFloatStateOf(savedBlur) }

    val isLiquid = SMBoardGlassHelper.isAnyLiquidGlass(activeTheme)
    val isTinted = SMBoardGlassHelper.isLiquidTinted(activeTheme)
    val isBlurTheme = SMBoardGlassHelper.isBlurTheme(activeTheme)

    AnimatedVisibility(visible = isBlurTheme) {
        Column(modifier = Modifier.fillMaxWidth()) {
            IosInsetDivider(p, inset = 14.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.accent.copy(alpha = if (p.dark) 0.08f else 0.05f))
                    .padding(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 10.dp),
            ) {
                Text(
                    "LIQUID GLASS STUDIO · မှန်သားချိန်ညှိမှု",
                    color = p.accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                )
                if (isLiquid) {
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Glass Opacity", color = p.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Clear (အကြည်) ↔ Frosted (အနှောက်)", color = p.subtitle, fontSize = 11.sp)
                        }
                        GlassValuePill("${(opacitySlider * 100f).roundToInt()}%", p)
                    }
                    Slider(
                        value = opacitySlider,
                        onValueChange = { opacitySlider = it },
                        onValueChangeFinished = {
                            val v = opacitySlider.coerceIn(0.25f, 0.96f)
                            prefs.edit { putFloat(Settings.PREF_GLASS_OPACITY, v) }
                            SMBoardGlassHelper.invalidateCache()
                            onReload()
                        },
                        valueRange = 0.25f..0.96f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = p.accent,
                            inactiveTrackColor = if (p.dark) Color(0xFF33333A) else Color(0xFFD1D1D6),
                        ),
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Real Window Blur", color = p.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (blurSupported) "ကီးဘုတ်နောက်ခံ မှန်ဝါးနှုန်း (Android 12+)"
                            else "ဖုန်း Blur ပိတ်နေ၍ Frosted Glass ဖြင့်ပြမည်",
                            color = p.subtitle,
                            fontSize = 11.sp,
                        )
                    }
                    GlassValuePill("${(blurSlider * 100f).roundToInt()}%", p)
                }
                Slider(
                    value = blurSlider,
                    onValueChange = { blurSlider = it },
                    onValueChangeFinished = {
                        val v = blurSlider.coerceIn(0f, 1f)
                        prefs.edit { putFloat(Settings.PREF_GLASS_BLUR, v) }
                        SMBoardGlassHelper.invalidateCache()
                        onReload()
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = p.accent,
                        inactiveTrackColor = if (p.dark) Color(0xFF33333A) else Color(0xFFD1D1D6),
                    ),
                )

                AnimatedVisibility(visible = isTinted) {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
                        Text("Glass Tint Color · မှန်အရောင်စွက်", color = p.title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (dot in GLASS_TINT_DOTS) {
                                val sel = savedTint == dot.id
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) p.accent.copy(alpha = if (p.dark) 0.20f else 0.12f) else Color.Transparent)
                                        .clickable {
                                            prefs.edit { putString(Settings.PREF_GLASS_TINT, dot.id) }
                                            SMBoardGlassHelper.invalidateCache()
                                            onReload()
                                        }
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    val dotMod = if (dot.multi) {
                                        Modifier.background(
                                            Brush.sweepGradient(listOf(Color(0xFF0A84FF), Color(0xFFAF52DE), Color(0xFFFF375F), Color(0xFF34C759), Color(0xFF0A84FF)))
                                        )
                                    } else {
                                        Modifier.background(dot.color)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .then(dotMod)
                                            .border(if (sel) 2.dp else 0.75.dp, if (sel) Color.White else p.cardBorder, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (sel) {
                                            Canvas(modifier = Modifier.size(11.dp)) {
                                                val path = Path().apply {
                                                    moveTo(size.width * 0.16f, size.height * 0.52f)
                                                    lineTo(size.width * 0.42f, size.height * 0.78f)
                                                    lineTo(size.width * 0.85f, size.height * 0.24f)
                                                }
                                                drawPath(path, Color.White, style = Stroke(size.width * 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        dot.label,
                                        color = if (sel) p.accent else p.subtitle,
                                        fontSize = 10.sp,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    IosInsetDivider(p, inset = 14.dp)
    IosSwitchRow(
        Color(0xFF32ADE6), "corner", "Specular Glass Keycaps",
        "ခလုတ်အပေါ်အနား မှန်အလင်းပြန်မျဉ်းနှင့် အနက်ထည့်မည်",
        specularOn,
        { on ->
            prefs.edit { putBoolean(Settings.PREF_GLASS_SPECULAR, on) }
            SMBoardGlassHelper.invalidateCache()
        },
        p,
    )
    IosInsetDivider(p, inset = 14.dp)
    IosSwitchRow(
        Color(0xFF0A84FF), "motion_key", "Liquid Touch Glow",
        "ခလုတ်နှိပ်လိုက်ချိန် မှန်သားလင်းလက်မှု ပြမည်",
        touchGlowOn,
        { on ->
            prefs.edit { putBoolean(Settings.PREF_GLASS_TOUCH_GLOW, on) }
            SMBoardGlassHelper.invalidateCache()
        },
        p,
    )
}

@Composable
private fun GlassValuePill(text: String, p: IosPalette) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(p.accent.copy(alpha = if (p.dark) 0.22f else 0.13f))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Text(text, color = p.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
