// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared list-row tokens for the sub-screens and picker dialogs, derived from
 * [SMBoardDimens] / [SMBoardColors] so Languages, Dictionary, Colors and
 * Personal Dictionary rows match the main settings cards and SearchScreen:
 * 64dp rows, 16dp horizontal padding, 17/22 title, 13/18 subtitle, hairline
 * separators, press highlight instead of a Material ripple.
 */

/** iOS destructive red; the design system has no token for it yet. */
val SMBoardColors.destructive: Color
    get() = if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)

/** Corner radius of iOS grouped text fields inside dialogs. */
val SMBoardFieldShape = RoundedCornerShape(10.dp)

/**
 * Row container metrics + press feedback. Apply to the row's root layout;
 * content (leading icon, texts, trailing control) stays with the caller.
 */
@Composable
fun Modifier.smBoardRow(
    colors: SMBoardColors,
    onClick: (() -> Unit)? = null,
    minHeight: Dp = SMBoardDimens.rowMinHeight,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var modifier = this
        .fillMaxWidth()
        .heightIn(min = minHeight)
        .background(if (pressed && onClick != null) colors.pressHighlight else Color.Transparent)
    if (onClick != null) {
        modifier = modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = onClick,
        )
    }
    return modifier.padding(
        horizontal = SMBoardDimens.rowHorizontalPadding,
        vertical = SMBoardDimens.rowVerticalPadding,
    )
}

@Composable
fun RowScope.SMBoardRowTexts(
    title: String,
    colors: SMBoardColors,
    subtitle: String? = null,
    titleMaxLines: Int = 1,
    subtitleMaxLines: Int = 2,
) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = title,
            color = colors.title,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Normal,
            fontFamily = SMBoardInterFontFamily,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                text = subtitle,
                color = colors.subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                fontFamily = SMBoardInterFontFamily,
                maxLines = subtitleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Subtitle under a SearchScreen large title. */
@Composable
fun SMBoardHeaderSubtitle(text: String, colors: SMBoardColors) {
    Text(
        text = text,
        color = colors.subtitle,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        fontFamily = SMBoardInterFontFamily,
        modifier = Modifier.padding(top = 2.dp),
    )
}

@Composable
fun SMBoardChevron(colors: SMBoardColors) {
    Spacer(Modifier.width(8.dp))
    SMBoardGlyphIcon(
        glyph = SMBoardGlyph.CHEVRON_RIGHT,
        tint = colors.chevron,
        size = 14.dp,
    )
}

/** Hairline separator; [startInset] aligns it with the row text. */
@Composable
fun SMBoardDivider(
    colors: SMBoardColors,
    startInset: Dp = SMBoardDimens.rowHorizontalPadding,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startInset, end = SMBoardDimens.separatorEndInset)
            .height(SMBoardDimens.separatorThickness)
            .background(colors.separator),
    )
}

/** The iOS toggle used by the other sub-screens, with switch semantics. */
@Composable
fun SMBoardSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    colors: SMBoardColors,
) {
    Box(
        modifier = Modifier.semantics(mergeDescendants = true) {
            role = Role.Switch
            toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            onClick { onCheckedChange(!checked); true }
        },
        contentAlignment = Alignment.Center,
    ) {
        IosToggle(checked, onCheckedChange, iosPalette(colors.isDark))
    }
}

/** Filled, indicator-free field colors matching the iOS search field. */
@Composable
fun smBoardTextFieldColors(
    colors: SMBoardColors,
    containerColor: Color = colors.searchBg,
): TextFieldColors =
    TextFieldDefaults.colors(
        focusedContainerColor = containerColor,
        unfocusedContainerColor = containerColor,
        disabledContainerColor = containerColor,
        errorContainerColor = containerColor,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedTextColor = colors.title,
        unfocusedTextColor = colors.title,
        errorTextColor = colors.title,
        cursorColor = colors.accentBlue,
        errorCursorColor = colors.destructive,
        focusedLabelColor = colors.subtitle,
        unfocusedLabelColor = colors.subtitle,
        errorLabelColor = colors.destructive,
        focusedSupportingTextColor = colors.subtitle,
        unfocusedSupportingTextColor = colors.subtitle,
        errorSupportingTextColor = colors.destructive,
        focusedTrailingIconColor = colors.subtitle,
        unfocusedTrailingIconColor = colors.subtitle,
        errorTrailingIconColor = colors.destructive,
    )
