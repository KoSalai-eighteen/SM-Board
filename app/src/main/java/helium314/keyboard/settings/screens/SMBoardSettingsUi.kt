// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.keyboard.SMBoardMotionHelper
import helium314.keyboard.latin.R
import kotlin.math.roundToInt

internal data class IosPalette(
    val dark: Boolean,
    val bgTop: Color, val bgMid: Color, val bgBot: Color,
    val card: Color, val cardBorder: Color, val divider: Color,
    val title: Color, val subtitle: Color, val section: Color,
    val accent: Color, val green: Color,
    val pillBg: Color, val pillActive: Color, val trackOff: Color,
)

internal fun iosPalette(dark: Boolean): IosPalette = if (dark) IosPalette(
    dark = true,
    bgTop = Color(0xFF0A0D16), bgMid = Color(0xFF06070B), bgBot = Color(0xFF000000),
    card = Color(0xD91C1C22), cardBorder = Color(0x28FFFFFF), divider = Color(0x1EFFFFFF),
    title = Color(0xFFF5F5F7), subtitle = Color(0xFF9898A2), section = Color(0xFF8E8E98),
    accent = Color(0xFF0A84FF), green = Color(0xFF30D158),
    pillBg = Color(0xFF2C2C32), pillActive = Color(0xFF484852), trackOff = Color(0xFF393940),
) else IosPalette(
    dark = false,
    bgTop = Color(0xFFE9EFF8), bgMid = Color(0xFFF2F2F7), bgBot = Color(0xFFF5F6FA),
    card = Color(0xE8FFFFFF), cardBorder = Color(0x16000000), divider = Color(0x16000000),
    title = Color(0xFF1C1C1E), subtitle = Color(0xFF6C6C72), section = Color(0xFF63636A),
    accent = Color(0xFF007AFF), green = Color(0xFF34C759),
    pillBg = Color(0xFFE5E5EC), pillActive = Color(0xFFFFFFFF), trackOff = Color(0xFFD4D4DC),
)

@Composable
internal fun IosSectionHeader(title: String, p: IosPalette) {
    Text(
        text = title,
        color = p.section,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 7.dp),
    )
}

@Composable
internal fun IosFrostedCard(
    p: IosPalette,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = p.card,
        border = BorderStroke(0.75.dp, p.cardBorder),
        shadowElevation = if (p.dark) 0.dp else 1.dp,
    ) {
        Column(content = content)
    }
}

@Composable
internal fun IosInsetDivider(p: IosPalette, inset: Dp = 58.dp) {
    HorizontalDivider(modifier = Modifier.padding(start = inset), thickness = 0.5.dp, color = p.divider)
}

@Composable
internal fun IosToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, p: IosPalette) {
    val track by animateColorAsState(if (checked) p.green else p.trackOff, label = "track")
    val thumbX by animateDpAsState(if (checked) 21.dp else 2.dp, label = "thumb")
    Box(
        modifier = Modifier
            .size(width = 49.dp, height = 29.dp)
            .clip(CircleShape)
            .background(track)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbX)
                .size(25.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
internal fun IosSegmentedPill(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    p: IosPalette,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(p.pillBg)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for ((label, value) in options) {
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(31.dp)
                    .then(if (active && !p.dark) Modifier.shadow(1.5.dp, RoundedCornerShape(8.5.dp)) else Modifier)
                    .clip(RoundedCornerShape(8.5.dp))
                    .background(if (active) p.pillActive else Color.Transparent)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (active) p.title else p.subtitle,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun IosDrawableBadge(color: Color, @DrawableRes resId: Int) {
    Box(
        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(resId), contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
    }
}

@Composable
internal fun IosBadge(color: Color, key: String) {
    Box(
        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val w = size.width; val h = size.height; val sw = w * 0.115f
            val st = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val c = Color.White
            when (key) {
                "auto" -> {
                    drawCircle(c, w * 0.37f, Offset(w / 2, h / 2), style = st)
                    drawArc(c, -90f, 180f, true, Offset(w * 0.13f, h * 0.13f), Size(w * 0.74f, h * 0.74f))
                }
                "layout" -> {
                    drawRoundRect(c, Offset(w * 0.1f, h * 0.18f), Size(w * 0.8f, h * 0.64f), CornerRadius(w * 0.14f), style = st)
                    drawLine(c, Offset(w * 0.28f, h * 0.42f), Offset(w * 0.72f, h * 0.42f), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.28f, h * 0.60f), Offset(w * 0.72f, h * 0.60f), sw, StrokeCap.Round)
                }
                "bar" -> {
                    drawRoundRect(c, Offset(w * 0.1f, h * 0.16f), Size(w * 0.8f, h * 0.68f), CornerRadius(w * 0.14f), style = st)
                    drawCircle(c, w * 0.08f, Offset(w * 0.28f, h * 0.68f))
                    drawCircle(c, w * 0.08f, Offset(w * 0.72f, h * 0.68f))
                }
                "corner" -> {
                    val path = Path().apply {
                        moveTo(w * 0.16f, h * 0.84f); lineTo(w * 0.16f, h * 0.48f)
                        quadraticTo(w * 0.16f, h * 0.16f, w * 0.48f, h * 0.16f); lineTo(w * 0.84f, h * 0.16f)
                    }
                    drawPath(path, c, style = Stroke(sw * 1.25f, cap = StrokeCap.Round))
                }
                "border" -> {
                    val s = w * 0.30f; val cr = CornerRadius(w * 0.08f)
                    drawRoundRect(c, Offset(w * 0.12f, h * 0.14f), Size(s, s), cr, style = st)
                    drawRoundRect(c, Offset(w * 0.56f, h * 0.14f), Size(s, s), cr, style = st)
                    drawRoundRect(c, Offset(w * 0.12f, h * 0.56f), Size(s, s), cr, style = st)
                    drawRoundRect(c, Offset(w * 0.56f, h * 0.56f), Size(s, s), cr, style = st)
                }
                "hint" -> {
                    drawRoundRect(c, Offset(w * 0.14f, h * 0.16f), Size(w * 0.72f, h * 0.68f), CornerRadius(w * 0.16f), style = st)
                    drawCircle(c, w * 0.09f, Offset(w * 0.66f, h * 0.34f))
                    drawLine(c, Offset(w * 0.34f, h * 0.62f), Offset(w * 0.58f, h * 0.62f), sw, StrokeCap.Round)
                }
                "num" -> {
                    drawLine(c, Offset(w * 0.36f, h * 0.16f), Offset(w * 0.28f, h * 0.84f), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.72f, h * 0.16f), Offset(w * 0.64f, h * 0.84f), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.16f, h * 0.36f), Offset(w * 0.84f, h * 0.36f), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.14f, h * 0.64f), Offset(w * 0.82f, h * 0.64f), sw, StrokeCap.Round)
                }
                "height" -> {
                    drawLine(c, Offset(w / 2, h * 0.14f), Offset(w / 2, h * 0.86f), sw, StrokeCap.Round)
                    val top = Path().apply { moveTo(w * 0.28f, h * 0.34f); lineTo(w / 2, h * 0.14f); lineTo(w * 0.72f, h * 0.34f) }
                    val bot = Path().apply { moveTo(w * 0.28f, h * 0.66f); lineTo(w / 2, h * 0.86f); lineTo(w * 0.72f, h * 0.66f) }
                    drawPath(top, c, style = st); drawPath(bot, c, style = st)
                }
                "font" -> {
                    val a = Path().apply { moveTo(w * 0.20f, h * 0.82f); lineTo(w * 0.50f, h * 0.18f); lineTo(w * 0.80f, h * 0.82f) }
                    drawPath(a, c, style = st)
                    drawLine(c, Offset(w * 0.32f, h * 0.60f), Offset(w * 0.68f, h * 0.60f), sw, StrokeCap.Round)
                }
                "vibrate" -> {
                    drawRoundRect(c, Offset(w * 0.30f, h * 0.16f), Size(w * 0.40f, h * 0.68f), CornerRadius(w * 0.10f), style = st)
                    drawLine(c, Offset(w * 0.14f, h * 0.34f), Offset(w * 0.14f, h * 0.66f), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.86f, h * 0.34f), Offset(w * 0.86f, h * 0.66f), sw, StrokeCap.Round)
                }
                "sound" -> {
                    val spk = Path().apply {
                        moveTo(w * 0.16f, h * 0.40f); lineTo(w * 0.34f, h * 0.40f)
                        lineTo(w * 0.54f, h * 0.22f); lineTo(w * 0.54f, h * 0.78f)
                        lineTo(w * 0.34f, h * 0.60f); lineTo(w * 0.16f, h * 0.60f); close()
                    }
                    drawPath(spk, c)
                    drawArc(c, -45f, 90f, false, Offset(w * 0.46f, h * 0.28f), Size(w * 0.38f, h * 0.44f), style = st)
                }
                "popup" -> {
                    drawRoundRect(c, Offset(w * 0.20f, h * 0.12f), Size(w * 0.60f, h * 0.46f), CornerRadius(w * 0.16f), style = st)
                    drawRoundRect(c, Offset(w * 0.30f, h * 0.68f), Size(w * 0.40f, h * 0.20f), CornerRadius(w * 0.08f))
                }
                "swipe" -> {
                    drawLine(c, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), sw, StrokeCap.Round)
                    val l = Path().apply { moveTo(w * 0.34f, h * 0.30f); lineTo(w * 0.16f, h * 0.50f); lineTo(w * 0.34f, h * 0.70f) }
                    val r = Path().apply { moveTo(w * 0.66f, h * 0.30f); lineTo(w * 0.84f, h * 0.50f); lineTo(w * 0.66f, h * 0.70f) }
                    drawPath(l, c, style = st); drawPath(r, c, style = st)
                }
                "suggest" -> {
                    drawRoundRect(c, Offset(w * 0.08f, h * 0.36f), Size(w * 0.24f, h * 0.28f), CornerRadius(w * 0.12f))
                    drawRoundRect(c, Offset(w * 0.38f, h * 0.30f), Size(w * 0.24f, h * 0.40f), CornerRadius(w * 0.12f))
                    drawRoundRect(c, Offset(w * 0.68f, h * 0.36f), Size(w * 0.24f, h * 0.28f), CornerRadius(w * 0.12f))
                }
                "toolbar" -> {
                    drawRoundRect(c, Offset(w * 0.10f, h * 0.28f), Size(w * 0.80f, h * 0.44f), CornerRadius(w * 0.18f), style = st)
                    drawCircle(c, w * 0.07f, Offset(w * 0.30f, h * 0.50f))
                    drawCircle(c, w * 0.07f, Offset(w * 0.50f, h * 0.50f))
                    drawCircle(c, w * 0.07f, Offset(w * 0.70f, h * 0.50f))
                }
                "motion_bar" -> {
                    drawRoundRect(c, Offset(w * 0.08f, h * 0.28f), Size(w * 0.84f, h * 0.44f), CornerRadius(w * 0.20f), style = st)
                    drawLine(c, Offset(w * 0.26f, h * 0.50f), Offset(w * 0.48f, h * 0.50f), sw, StrokeCap.Round)
                    drawCircle(c, w * 0.09f, Offset(w * 0.68f, h * 0.50f))
                }
                "motion_panel" -> {
                    drawRoundRect(c, Offset(w * 0.12f, h * 0.28f), Size(w * 0.58f, h * 0.56f), CornerRadius(w * 0.12f), style = st)
                    drawRoundRect(c, Offset(w * 0.32f, h * 0.14f), Size(w * 0.56f, h * 0.54f), CornerRadius(w * 0.12f), style = st)
                }
                "motion_key" -> {
                    drawRoundRect(c, Offset(w * 0.22f, h * 0.22f), Size(w * 0.56f, h * 0.56f), CornerRadius(w * 0.14f), style = st)
                    drawLine(c, Offset(w * 0.10f, h * 0.36f), Offset(w * 0.10f, h * 0.64f), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.90f, h * 0.36f), Offset(w * 0.90f, h * 0.64f), sw, StrokeCap.Round)
                }
                else -> { // clip
                    drawRoundRect(c, Offset(w * 0.20f, h * 0.22f), Size(w * 0.60f, h * 0.66f), CornerRadius(w * 0.12f), style = st)
                    drawRoundRect(c, Offset(w * 0.34f, h * 0.12f), Size(w * 0.32f, h * 0.18f), CornerRadius(w * 0.07f))
                }
            }
        }
    }
}

@Composable
internal fun IosSwitchRow(
    badgeColor: Color, iconKey: String, title: String, subtitle: String,
    checked: Boolean, onToggle: (Boolean) -> Unit, p: IosPalette,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IosBadge(badgeColor, iconKey)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = p.subtitle, fontSize = 11.5.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        IosToggle(checked, onToggle, p)
    }
}

@Composable
internal fun IosSliderRow(
    badgeColor: Color, iconKey: String, title: String, subtitle: String,
    value: Float, range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit, onFinish: (Float) -> Unit, onReset: () -> Unit,
    p: IosPalette,
) {
    val pct = (value * 100f).roundToInt()
    Column(modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IosBadge(badgeColor, iconKey)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = p.subtitle, fontSize = 11.5.sp, lineHeight = 15.sp)
            }
            if (pct != 100) {
                Text(
                    "Reset",
                    color = p.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onReset() }.padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Box(
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(p.pillBg).padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text("$pct%", color = p.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { onChange((it * 20f).roundToInt() / 20f) },
            onValueChangeFinished = { onFinish((value * 20f).roundToInt() / 20f) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = p.accent,
                inactiveTrackColor = p.trackOff,
            ),
            modifier = Modifier.padding(start = 40.dp).height(32.dp),
        )
    }
}

@Composable
internal fun IosNavRow(
    badgeColor: Color, @DrawableRes resId: Int,
    title: String, subtitle: String, onClick: () -> Unit, p: IosPalette,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IosDrawableBadge(badgeColor, resId)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(subtitle, color = p.subtitle, fontSize = 11.5.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(
            painterResource(R.drawable.ic_settings_toolbar),

            contentDescription = null,
            tint = p.subtitle.copy(alpha = 0.55f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun ThemePresetCard(
    title: String, subtitle: String,
    selected: Boolean, isGlass: Boolean, isDarkPreset: Boolean,
    kbBg: Color, keyBg: Color, fnBg: Color, accent: Color,
    onClick: () -> Unit, p: IosPalette, modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) p.accent.copy(alpha = if (p.dark) 0.16f else 0.08f) else p.pillBg.copy(alpha = 0.45f))
            .border(if (selected) 2.dp else 0.75.dp, if (selected) p.accent else p.cardBorder, shape)
            .clickable(onClick = onClick)
            .padding(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (isGlass) Brush.linearGradient(
                        if (isDarkPreset) listOf(Color(0xFF1D3557), Color(0xFF3C1E6E), Color(0xFF134E5E))
                        else listOf(Color(0xFFBBD9FF), Color(0xFFE3D0FF), Color(0xFFC2F0E2))
                    ) else Brush.verticalGradient(listOf(p.pillBg, p.pillBg))
                ),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                val top = h * 0.16f
                val r = w * 0.09f
                drawRoundRect(kbBg, Offset(0f, top), Size(w, h - top + r), CornerRadius(r, r))
                // top hairline
                drawLine(
                    if (isDarkPreset) Color(0x38FFFFFF) else Color(0x55FFFFFF),
                    Offset(r * 0.6f, top + 1f), Offset(w - r * 0.6f, top + 1f), 1.5f
                )
                // toolbar dots
                val dotC = if (isDarkPreset) Color(0x88FFFFFF) else Color(0x66000000)
                for (i in 0..4) {
                    drawCircle(dotC, w * 0.017f, Offset(w * (0.14f + i * 0.18f), top + (h - top) * 0.15f))
                }
                val padX = w * 0.045f; val gap = w * 0.022f
                val kh = (h - top) * 0.16f; val kcr = CornerRadius(kh * 0.34f)
                fun drawRow(y: Float, count: Int, marginX: Float = padX) {
                    val kw = (w - marginX * 2 - gap * (count - 1)) / count
                    for (i in 0 until count) {
                        drawRoundRect(keyBg, Offset(marginX + i * (kw + gap), y), Size(kw, kh), kcr)
                    }
                }
                drawRow(top + (h - top) * 0.28f, 7)
                drawRow(top + (h - top) * 0.49f, 6, padX * 1.9f)
                // bottom row
                val by = top + (h - top) * 0.72f
                val fnW = w * 0.20f
                drawRoundRect(fnBg, Offset(padX, by), Size(fnW, kh), CornerRadius(kh * 0.5f))
                drawRoundRect(keyBg, Offset(padX + fnW + gap, by), Size(w - padX * 2 - fnW * 2 - gap * 2, kh), CornerRadius(kh * 0.5f))
                drawRoundRect(accent, Offset(w - padX - fnW, by), Size(fnW, kh), CornerRadius(kh * 0.5f))
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(p.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(10.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.15f, size.height * 0.52f)
                            lineTo(size.width * 0.42f, size.height * 0.78f)
                            lineTo(size.width * 0.86f, size.height * 0.24f)
                        }
                        drawPath(path, Color.White, style = Stroke(size.width * 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            title,
            color = if (selected) p.accent else p.title,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 3.dp),
        )
        Text(
            subtitle,
            color = p.subtitle,
            fontSize = 10.5.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 3.dp),
        )
    }
}
private data class MotionOption(val id: String, val label: String, val mm: String)

private val MOTION_OPTIONS = listOf(
    MotionOption(SMBoardMotionHelper.NONE, "None", "ပိတ်"),
    MotionOption(SMBoardMotionHelper.SHAKE, "Shake", "တုန်"),
    MotionOption(SMBoardMotionHelper.TILT, "Tilt", "စောင်း"),
    MotionOption(SMBoardMotionHelper.BOUNCE, "Bounce", "ခုန်"),
    MotionOption(SMBoardMotionHelper.POP, "Pop", "ဖောင်း"),
    MotionOption(SMBoardMotionHelper.SQUISH, "Squish", "ညှစ်"),
    MotionOption(SMBoardMotionHelper.JELLY, "Jelly", "ဂျယ်လီ"),
    MotionOption(SMBoardMotionHelper.SPIN, "Spin", "လည်"),
    MotionOption(SMBoardMotionHelper.SINK, "Sink", "နစ်"),
)

@Composable
internal fun IosKeyPressMotionGrid(
    selected: String,
    onSelect: (String) -> Unit,
    p: IosPalette,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
        ) {
            IosBadge(Color(0xFF007AFF), "motion_key")
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Key Press Motion", color = p.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("ခလုတ်နှိပ်ချိန် လှုပ်ရှားမှုပုံစံ (နှိပ်စမ်းကြည့်ပါ)", color = p.subtitle, fontSize = 11.5.sp)
            }
        }
        Spacer(Modifier.height(1.dp))
        for (row in MOTION_OPTIONS.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                for (opt in row) {
                    MotionPreviewTile(
                        option = opt,
                        selected = selected == opt.id,
                        onClick = { onSelect(opt.id) },
                        p = p,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Text(
            "ခလုတ်နှိပ်လိုက်သည်နှင့် လှုပ်ရှားမည် · 'None' ဖြင့် ပိတ်နိုင်သည်",
            color = p.subtitle,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun MotionPreviewTile(
    option: MotionOption,
    selected: Boolean,
    onClick: () -> Unit,
    p: IosPalette,
    modifier: Modifier = Modifier,
) {
    val d = LocalDensity.current.density
    val progress = remember { Animatable(1f) }
    val out = remember { FloatArray(5) }
    var playTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(playTick) {
        if (playTick == 0 || option.id == SMBoardMotionHelper.NONE) return@LaunchedEffect
        val dur = SMBoardMotionHelper.durationMs(option.id).toInt().coerceAtLeast(1)
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(durationMillis = dur, easing = LinearEasing))
    }

    val shape = RoundedCornerShape(14.dp)
    val tileBg = if (selected) {
        p.accent.copy(alpha = if (p.dark) 0.22f else 0.13f)
    } else {
        p.pillBg.copy(alpha = if (p.dark) 0.62f else 0.58f)
    }
    val keyBg = if (selected) p.accent else if (p.dark) Color(0xFF42424A) else Color(0xFFC8C8D0)

    Column(
        modifier = modifier
            .clip(shape)
            .background(tileBg)
            .border(if (selected) 1.75.dp else 0.75.dp, if (selected) p.accent else p.cardBorder, shape)
            .clickable {
                onClick()
                playTick++
            }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 41.dp)
                .graphicsLayer {
                    val pr = progress.value
                    if (pr < 1f && option.id != SMBoardMotionHelper.NONE) {
                        SMBoardMotionHelper.compute(option.id, pr, d, false, out)
                        translationX = out[0]
                        translationY = out[1]
                        scaleX = out[2]
                        scaleY = out[3]
                        rotationZ = out[4]
                    }
                }
                .clip(RoundedCornerShape(9.dp))
                .background(keyBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "A",
                color = if (selected) Color.White else p.title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            option.label,
            color = if (selected) p.accent else p.title,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
        Text(
            option.mm,
            color = p.subtitle,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}
internal data class SwipeActionOption(val id: String, val label: String, val mm: String)

internal val TWO_FINGER_SWIPE_OPTIONS = listOf(
    SwipeActionOption("select_all", "Select all", "စာအားလုံးရွေး"),
    SwipeActionOption("copy_all", "Copy all", "စာအားလုံးကူးယူ"),
    SwipeActionOption("copy", "Copy", "ရွေးထားသောစာ ကူးယူ"),
    SwipeActionOption("paste", "Paste", "ကပ်ထည့်"),
    SwipeActionOption("cut", "Cut", "ဖြတ်ယူ"),
    SwipeActionOption("undo", "Undo", "နောက်ပြန်"),
    SwipeActionOption("redo", "Redo", "ပြန်လုပ်"),
    SwipeActionOption("hide", "Hide keyboard", "ကီးဘုတ်ချ"),
    SwipeActionOption("none", "Off", "ပိတ်ထား"),
)

@Composable
internal fun IosSwipePickerRow(
    title: String,
    subtitle: String,
    selectedId: String,
    onClick: () -> Unit,
    p: IosPalette,
) {
    val label = TWO_FINGER_SWIPE_OPTIONS.firstOrNull { it.id == selectedId }?.label ?: "Off"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.title, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = p.subtitle, fontSize = 11.5.sp)
        }
        Text(
            label,
            color = if (selectedId == "none") p.subtitle else p.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(6.dp))
        Canvas(modifier = Modifier.size(12.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.16f, size.height * 0.34f)
                lineTo(size.width * 0.50f, size.height * 0.68f)
                lineTo(size.width * 0.84f, size.height * 0.34f)
            }
            drawPath(
                path,
                color = p.subtitle.copy(alpha = 0.72f),
                style = Stroke(size.width * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

@Composable
internal fun IosCheckmarkIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.52f)
            lineTo(size.width * 0.42f, size.height * 0.78f)
            lineTo(size.width * 0.85f, size.height * 0.24f)
        }
        drawPath(path, color, style = Stroke(size.width * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
