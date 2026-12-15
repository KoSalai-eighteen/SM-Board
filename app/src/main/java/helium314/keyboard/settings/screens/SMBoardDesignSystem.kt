// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import helium314.keyboard.latin.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Bundled Inter (OFL, Latin subset); Myanmar glyphs fall back to the system font. */
val SMBoardInterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_semibold, FontWeight.Bold),
)

object SMBoardUiBridge {
    @Volatile
    var requestFocusTryBar: Boolean = false
}

object SMBoardDimens {
    val screenHorizontal = 16.dp
    val sectionSpacing = 24.dp
    val cardRadius = 16.dp
    val stepCardRadius = 20.dp
    val rowMinHeight = 64.dp
    val rowHorizontalPadding = 16.dp
    val rowVerticalPadding = 10.dp
    val rowIconSize = 32.dp
    val rowIconRadius = 8.dp
    val iconTextGap = 12.dp
    val separatorStartInset = 60.dp
    val separatorEndInset = 16.dp
    val separatorThickness = 0.5.dp
    val sectionHeaderStartInset = 6.dp
    val searchBarMinHeight = 38.dp
    val primaryButtonHeight = 56.dp
}

@Immutable
data class SMBoardColors(
    val isDark: Boolean,
    val background: Color,
    val glowTopPrimary: Color,
    val glowTopSecondary: Color,
    val glowBottomTeal: Color,
    val card: Color,
    val cardBorder: Color,
    val title: Color,
    val subtitle: Color,
    val sectionHeader: Color,
    val separator: Color,
    val chevron: Color,
    val searchBg: Color,
    val searchBorder: Color,
    val closeBtnBg: Color,
    val tryBarBg: Color,
    val tryBarBorder: Color,
    val pressHighlight: Color,
    val accentBlue: Color,
    val activeGreen: Color,
    val activeGreenBg: Color,
    val warningOrange: Color,
    val warningOrangeBg: Color,
    val cloudBadgeText: Color,
    val cloudBadgeBg: Color,
    val miniKbBg: Color,
    val miniKeyBg: Color,
    val miniKeyText: Color,
    val stepInactiveBg: Color,
    val stepInactiveText: Color,
    val sheetBg: Color,
)

@Composable
fun rememberSMBoardColors(): SMBoardColors {
    val bg = MaterialTheme.colorScheme.background
    val isDark = (bg.red * 0.299f + bg.green * 0.587f + bg.blue * 0.114f) < 0.5f
    return remember(isDark) {
        if (isDark) {
            SMBoardColors(
                isDark = true,
                background = Color(0xFF000000),
                glowTopPrimary = Color(0xFF3E3CE0).copy(alpha = 0.12f),
                glowTopSecondary = Color(0xFF8B35EA).copy(alpha = 0.08f),
                glowBottomTeal = Color(0xFF0E9AA7).copy(alpha = 0.10f),
                card = Color(0xFF1C1C1E).copy(alpha = 0.94f),
                cardBorder = Color.White.copy(alpha = 0.10f),
                title = Color(0xFFFFFFFF),
                subtitle = Color(0xFFAEAEB2),
                sectionHeader = Color(0xFF98989D),
                separator = Color(0xFF38383A),
                chevron = Color(0xFF636366),
                searchBg = Color(0xFF1C1C1E).copy(alpha = 0.92f),
                searchBorder = Color.White.copy(alpha = 0.08f),
                closeBtnBg = Color.White.copy(alpha = 0.14f),
                tryBarBg = Color(0xFF1C1C1E).copy(alpha = 0.96f),
                tryBarBorder = Color.White.copy(alpha = 0.12f),
                pressHighlight = Color.White.copy(alpha = 0.08f),
                accentBlue = Color(0xFF0A84FF),
                activeGreen = Color(0xFF30D158),
                activeGreenBg = Color(0xFF30D158).copy(alpha = 0.15f),
                warningOrange = Color(0xFFFF9F0A),
                warningOrangeBg = Color(0xFFFF9F0A).copy(alpha = 0.16f),
                cloudBadgeText = Color(0xFFAEAEB2),
                cloudBadgeBg = Color.White.copy(alpha = 0.12f),
                miniKbBg = Color(0xFF121215),
                miniKeyBg = Color(0xFF2C2C2E),
                miniKeyText = Color(0xFFE5E5EA),
                stepInactiveBg = Color(0xFF2C2C2E),
                stepInactiveText = Color(0xFF8E8E93),
                sheetBg = Color(0xFF121214),
            )
        } else {
            SMBoardColors(
                isDark = false,
                background = Color(0xFFF2F2F7),
                glowTopPrimary = Color(0xFF7FA8FF).copy(alpha = 0.10f),
                glowTopSecondary = Color(0xFFC4A0FF).copy(alpha = 0.07f),
                glowBottomTeal = Color(0xFF5AD6E8).copy(alpha = 0.08f),
                card = Color(0xFFFFFFFF),
                cardBorder = Color.Transparent,
                title = Color(0xFF000000),
                subtitle = Color(0xFF6E6E73),
                sectionHeader = Color(0xFF6E6E73),
                separator = Color(0xFFC6C6C8),
                chevron = Color(0xFFC7C7CC),
                searchBg = Color(0xFF767680).copy(alpha = 0.12f),
                searchBorder = Color.Transparent,
                closeBtnBg = Color(0xFF767680).copy(alpha = 0.15f),
                tryBarBg = Color(0xFFFFFFFF).copy(alpha = 0.96f),
                tryBarBorder = Color.Black.copy(alpha = 0.04f),
                pressHighlight = Color.Black.copy(alpha = 0.05f),
                accentBlue = Color(0xFF007AFF),
                activeGreen = Color(0xFF30D158),
                activeGreenBg = Color(0xFF30D158).copy(alpha = 0.15f),
                warningOrange = Color(0xFFFF9500),
                warningOrangeBg = Color(0xFFFF9500).copy(alpha = 0.15f),
                cloudBadgeText = Color(0xFF6E6E73),
                cloudBadgeBg = Color(0xFF767680).copy(alpha = 0.12f),
                miniKbBg = Color(0xFFE9E9EE),
                miniKeyBg = Color(0xFFFFFFFF),
                miniKeyText = Color(0xFF1C1C1E),
                stepInactiveBg = Color(0xFFE5E5EA),
                stepInactiveText = Color(0xFF8E8E93),
                sheetBg = Color(0xFFF2F2F7),
            )
        }
    }
}

enum class SMBoardGlyph {
    KEYBOARD,
    GLOBE,
    PALETTE,
    SLIDERS,
    SQUIGGLE,
    TEXT_CHECK,
    MIC_SPARKLE,
    CODE,
    INFO,
    MIC_SIMPLE,
    SEARCH,
    CLOSE,
    CHEVRON_RIGHT,
    CHECK,
    LOCK,
    TARGET,
    SETTINGS_GEAR,
}

@Composable
fun SMBoardAmbientBackground(
    colors: SMBoardColors,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val maxDim = maxOf(size.width, size.height)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(colors.glowTopPrimary, Color.Transparent),
                    center = Offset(size.width * 0.05f, size.height * 0.02f),
                    radius = maxDim * 0.45f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(colors.glowTopSecondary, Color.Transparent),
                    center = Offset(size.width * 0.98f, size.height * 0.05f),
                    radius = maxDim * 0.40f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(colors.glowBottomTeal, Color.Transparent),
                    center = Offset(size.width * 0.98f, size.height * 0.98f),
                    radius = maxDim * 0.40f,
                ),
            )
        }
        content()
    }
}

@Composable
fun SMBoardCardContainer(
    colors: SMBoardColors,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = SMBoardDimens.cardRadius,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val shadowMod = if (!colors.isDark) {
        Modifier.shadow(
            elevation = 10.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.05f),
            spotColor = Color.Black.copy(alpha = 0.07f),
        )
    } else {
        Modifier
    }
    val borderMod = if (colors.cardBorder != Color.Transparent) {
        Modifier.border(0.5.dp, colors.cardBorder, shape)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(shadowMod)
            .clip(shape)
            .background(colors.card)
            .then(borderMod),
        content = content,
    )
}

@Composable
fun SectionCard(
    title: String?,
    colors: SMBoardColors,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title.uppercase(),
                color = colors.sectionHeader,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = SMBoardInterFontFamily,
                letterSpacing = 0.7.sp,
                modifier = Modifier.padding(
                    start = SMBoardDimens.sectionHeaderStartInset,
                    bottom = 8.dp,
                ),
            )
        }
        SMBoardCardContainer(colors = colors, content = content)
    }
}

@Composable
fun SettingsRow(
    glyph: SMBoardGlyph,
    gradientStart: Color,
    gradientEnd: Color,
    title: String,
    subtitle: String,
    colors: SMBoardColors,
    onClick: () -> Unit,
    badgeText: String? = null,
    showDivider: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SMBoardDimens.rowMinHeight)
                .background(if (pressed) colors.pressHighlight else Color.Transparent)
                .semantics(mergeDescendants = true) {
                    contentDescription = "$title, $subtitle"
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(
                    horizontal = SMBoardDimens.rowHorizontalPadding,
                    vertical = SMBoardDimens.rowVerticalPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GradientSquircleIcon(
                glyph = glyph,
                startColor = gradientStart,
                endColor = gradientEnd,
                size = SMBoardDimens.rowIconSize,
                cornerRadius = SMBoardDimens.rowIconRadius,
            )
            Spacer(Modifier.width(SMBoardDimens.iconTextGap))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = title,
                        color = colors.title,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Normal,
                        fontFamily = SMBoardInterFontFamily,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.cloudBadgeBg)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = badgeText,
                                color = colors.cloudBadgeText,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                fontFamily = SMBoardInterFontFamily,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = colors.subtitle,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                        fontFamily = SMBoardInterFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 1.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            SMBoardGlyphIcon(
                glyph = SMBoardGlyph.CHEVRON_RIGHT,
                tint = colors.chevron,
                size = 14.dp,
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = SMBoardDimens.separatorStartInset,
                        end = SMBoardDimens.separatorEndInset,
                    )
                    .height(SMBoardDimens.separatorThickness)
                    .background(colors.separator),
            )
        }
    }
}

@Composable
fun GradientSquircleIcon(
    glyph: SMBoardGlyph,
    startColor: Color,
    endColor: Color,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(startColor, endColor),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        SMBoardGlyphIcon(
            glyph = glyph,
            tint = Color.White,
            size = size * 0.62f,
        )
    }
}

@Composable
fun SMBoardGlyphIcon(
    glyph: SMBoardGlyph,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = (w * 0.088f).coerceAtLeast(1.4f)
        val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawGlyph(glyph, tint, w, h, stroke, strokeW)
    }
}

private fun DrawScope.drawGlyph(
    glyph: SMBoardGlyph,
    tint: Color,
    w: Float,
    h: Float,
    stroke: Stroke,
    strokeW: Float,
) {
    when (glyph) {
        SMBoardGlyph.KEYBOARD -> {
            val rectLeft = w * 0.08f
            val rectTop = h * 0.20f
            val rectW = w * 0.84f
            val rectH = h * 0.60f
            drawRoundRect(
                color = tint,
                topLeft = Offset(rectLeft, rectTop),
                size = Size(rectW, rectH),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                style = stroke,
            )
            val dotR = (w * 0.042f).coerceAtLeast(1.2f)
            val topY = rectTop + rectH * 0.30f
            val midY = rectTop + rectH * 0.56f
            for (i in 0..4) {
                val cx = rectLeft + rectW * (0.18f + i * 0.16f)
                drawCircle(tint, radius = dotR, center = Offset(cx, topY))
            }
            for (i in 0..4) {
                val cx = rectLeft + rectW * (0.18f + i * 0.16f)
                drawCircle(tint, radius = dotR, center = Offset(cx, midY))
            }
            val barY = rectTop + rectH * 0.80f
            drawLine(
                color = tint,
                start = Offset(rectLeft + rectW * 0.28f, barY),
                end = Offset(rectLeft + rectW * 0.72f, barY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
        }

        SMBoardGlyph.GLOBE -> {
            val pad = w * 0.10f
            val r = (w - pad * 2f) * 0.5f
            val cx = w * 0.5f
            val cy = h * 0.5f
            drawCircle(tint, radius = r, center = Offset(cx, cy), style = stroke)
            drawLine(tint, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(tint, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = strokeW, cap = StrokeCap.Round)
            val ovalW = r * 1.05f
            drawOval(
                color = tint,
                topLeft = Offset(cx - ovalW * 0.5f, cy - r),
                size = Size(ovalW, r * 2f),
                style = stroke,
            )
        }

        SMBoardGlyph.PALETTE -> {
            val p = Path().apply {
                moveTo(w * 0.50f, h * 0.12f)
                cubicTo(w * 0.24f, h * 0.12f, w * 0.10f, h * 0.30f, w * 0.10f, h * 0.52f)
                cubicTo(w * 0.10f, h * 0.74f, w * 0.28f, h * 0.88f, w * 0.50f, h * 0.88f)
                cubicTo(w * 0.60f, h * 0.88f, w * 0.65f, h * 0.82f, w * 0.63f, h * 0.74f)
                cubicTo(w * 0.61f, h * 0.67f, w * 0.66f, h * 0.62f, w * 0.74f, h * 0.62f)
                lineTo(w * 0.80f, h * 0.62f)
                cubicTo(w * 0.88f, h * 0.62f, w * 0.90f, h * 0.55f, w * 0.90f, h * 0.46f)
                cubicTo(w * 0.90f, h * 0.26f, w * 0.72f, h * 0.12f, w * 0.50f, h * 0.12f)
                close()
            }
            drawPath(p, color = tint, style = stroke)
            val dotR = w * 0.058f
            drawCircle(tint, dotR, Offset(w * 0.32f, h * 0.42f))
            drawCircle(tint, dotR, Offset(w * 0.46f, h * 0.30f))
            drawCircle(tint, dotR, Offset(w * 0.64f, h * 0.34f))
            drawCircle(tint, dotR, Offset(w * 0.34f, h * 0.62f))
        }

        SMBoardGlyph.SLIDERS -> {
            val ys = floatArrayOf(h * 0.26f, h * 0.50f, h * 0.74f)
            val knobs = floatArrayOf(w * 0.35f, w * 0.68f, w * 0.44f)
            val knobR = w * 0.09f
            for (i in 0..2) {
                drawLine(tint, Offset(w * 0.12f, ys[i]), Offset(w * 0.88f, ys[i]), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawCircle(tint, radius = knobR, center = Offset(knobs[i], ys[i]))
            }
        }

        SMBoardGlyph.SQUIGGLE -> {
            val p = Path().apply {
                moveTo(w * 0.14f, h * 0.66f)
                cubicTo(w * 0.26f, h * 0.24f, w * 0.44f, h * 0.24f, w * 0.50f, h * 0.52f)
                cubicTo(w * 0.56f, h * 0.78f, w * 0.74f, h * 0.76f, w * 0.86f, h * 0.34f)
            }
            drawPath(p, color = tint, style = stroke)
            drawCircle(tint, radius = w * 0.085f, center = Offset(w * 0.14f, h * 0.66f))
            drawCircle(tint, radius = w * 0.085f, center = Offset(w * 0.86f, h * 0.34f))
        }

        SMBoardGlyph.TEXT_CHECK -> {
            val aPath = Path().apply {
                moveTo(w * 0.14f, h * 0.76f)
                lineTo(w * 0.36f, h * 0.20f)
                lineTo(w * 0.58f, h * 0.76f)
            }
            drawPath(aPath, color = tint, style = stroke)
            drawLine(tint, Offset(w * 0.22f, h * 0.58f), Offset(w * 0.50f, h * 0.58f), strokeWidth = strokeW, cap = StrokeCap.Round)
            val chk = Path().apply {
                moveTo(w * 0.58f, h * 0.64f)
                lineTo(w * 0.70f, h * 0.78f)
                lineTo(w * 0.90f, h * 0.48f)
            }
            drawPath(chk, color = tint, style = stroke)
        }

        SMBoardGlyph.MIC_SPARKLE -> {
            val micW = w * 0.28f
            val micH = h * 0.42f
            val micX = w * 0.44f - micW * 0.5f
            val micY = h * 0.14f
            drawRoundRect(
                color = tint,
                topLeft = Offset(micX, micY),
                size = Size(micW, micH),
                cornerRadius = CornerRadius(micW * 0.5f, micW * 0.5f),
            )
            drawArc(
                color = tint,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.18f, h * 0.28f),
                size = Size(w * 0.52f, h * 0.42f),
                style = stroke,
            )
            drawLine(tint, Offset(w * 0.44f, h * 0.70f), Offset(w * 0.44f, h * 0.86f), strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.30f, h * 0.86f), Offset(w * 0.58f, h * 0.86f), strokeWidth = strokeW, cap = StrokeCap.Round)
            // Small 4-point sparkle at top-right
            val sx = w * 0.78f
            val sy = h * 0.22f
            val sr = w * 0.12f
            val star = Path().apply {
                moveTo(sx, sy - sr)
                cubicTo(sx, sy, sx, sy, sx + sr, sy)
                cubicTo(sx, sy, sx, sy, sx, sy + sr)
                cubicTo(sx, sy, sx, sy, sx - sr, sy)
                cubicTo(sx, sy, sx, sy, sx, sy - sr)
                close()
            }
            drawPath(star, color = tint)
        }

        SMBoardGlyph.CODE -> {
            val left = Path().apply {
                moveTo(w * 0.32f, h * 0.30f)
                lineTo(w * 0.12f, h * 0.50f)
                lineTo(w * 0.32f, h * 0.70f)
            }
            val right = Path().apply {
                moveTo(w * 0.68f, h * 0.30f)
                lineTo(w * 0.88f, h * 0.50f)
                lineTo(w * 0.68f, h * 0.70f)
            }
            drawPath(left, color = tint, style = stroke)
            drawPath(right, color = tint, style = stroke)
            drawLine(tint, Offset(w * 0.56f, h * 0.22f), Offset(w * 0.44f, h * 0.78f), strokeWidth = strokeW, cap = StrokeCap.Round)
        }

        SMBoardGlyph.INFO -> {
            val r = w * 0.40f
            val cx = w * 0.5f
            val cy = h * 0.5f
            drawCircle(tint, radius = r, center = Offset(cx, cy), style = stroke)
            drawCircle(tint, radius = strokeW * 0.62f, center = Offset(cx, h * 0.33f))
            drawLine(tint, Offset(cx, h * 0.46f), Offset(cx, h * 0.69f), strokeWidth = strokeW, cap = StrokeCap.Round)
        }

        SMBoardGlyph.MIC_SIMPLE -> {
            val micW = w * 0.28f
            val micH = h * 0.44f
            val micX = w * 0.50f - micW * 0.5f
            val micY = h * 0.10f
            drawRoundRect(
                color = tint,
                topLeft = Offset(micX, micY),
                size = Size(micW, micH),
                cornerRadius = CornerRadius(micW * 0.5f, micW * 0.5f),
            )
            drawArc(
                color = tint,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.22f, h * 0.24f),
                size = Size(w * 0.56f, h * 0.44f),
                style = stroke,
            )
            drawLine(tint, Offset(w * 0.50f, h * 0.68f), Offset(w * 0.50f, h * 0.86f), strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.34f, h * 0.86f), Offset(w * 0.66f, h * 0.86f), strokeWidth = strokeW, cap = StrokeCap.Round)
        }

        SMBoardGlyph.SEARCH -> {
            val r = w * 0.29f
            val cx = w * 0.43f
            val cy = h * 0.43f
            drawCircle(tint, radius = r, center = Offset(cx, cy), style = stroke)
            drawLine(
                color = tint,
                start = Offset(cx + r * 0.72f, cy + r * 0.72f),
                end = Offset(w * 0.86f, h * 0.86f),
                strokeWidth = strokeW * 1.1f,
                cap = StrokeCap.Round,
            )
        }

        SMBoardGlyph.CLOSE -> {
            val p = w * 0.24f
            drawLine(tint, Offset(p, p), Offset(w - p, h - p), strokeWidth = strokeW * 1.1f, cap = StrokeCap.Round)
            drawLine(tint, Offset(w - p, p), Offset(p, h - p), strokeWidth = strokeW * 1.1f, cap = StrokeCap.Round)
        }

        SMBoardGlyph.CHEVRON_RIGHT -> {
            val path = Path().apply {
                moveTo(w * 0.34f, h * 0.18f)
                lineTo(w * 0.68f, h * 0.50f)
                lineTo(w * 0.34f, h * 0.82f)
            }
            drawPath(path, color = tint, style = Stroke(width = strokeW * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        SMBoardGlyph.CHECK -> {
            val path = Path().apply {
                moveTo(w * 0.18f, h * 0.52f)
                lineTo(w * 0.41f, h * 0.75f)
                lineTo(w * 0.82f, h * 0.27f)
            }
            drawPath(path, color = tint, style = Stroke(width = strokeW * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        SMBoardGlyph.LOCK -> {
            drawArc(
                color = tint,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.28f, h * 0.12f),
                size = Size(w * 0.44f, h * 0.42f),
                style = stroke,
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.18f, h * 0.42f),
                size = Size(w * 0.64f, h * 0.46f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                style = stroke,
            )
            drawCircle(tint, radius = strokeW * 0.7f, center = Offset(w * 0.50f, h * 0.64f))
        }

        SMBoardGlyph.TARGET -> {
            val cx = w * 0.5f
            val cy = h * 0.5f
            drawCircle(tint, radius = w * 0.38f, center = Offset(cx, cy), style = stroke)
            drawCircle(tint, radius = w * 0.16f, center = Offset(cx, cy))
        }

        SMBoardGlyph.SETTINGS_GEAR -> {
            val cx = w * 0.5f
            val cy = h * 0.5f
            drawCircle(tint, radius = w * 0.16f, center = Offset(cx, cy), style = stroke)
            drawCircle(tint, radius = w * 0.33f, center = Offset(cx, cy), style = stroke)
            val ticks = listOf(
                Offset(0f, -1f), Offset(0f, 1f), Offset(-1f, 0f), Offset(1f, 0f),
                Offset(0.7f, -0.7f), Offset(-0.7f, 0.7f), Offset(-0.7f, -0.7f), Offset(0.7f, 0.7f),
            )
            for (t in ticks) {
                drawLine(
                    tint,
                    Offset(cx + t.x * w * 0.34f, cy + t.y * h * 0.34f),
                    Offset(cx + t.x * w * 0.44f, cy + t.y * h * 0.44f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
