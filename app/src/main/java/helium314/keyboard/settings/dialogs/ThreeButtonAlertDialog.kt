/*
 * Copyright (C) 2021 The Android Open Source Project
 * parts taken from Material3 AlertDialog.kt
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package helium314.keyboard.settings.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.screens.SMBoardColors
import helium314.keyboard.settings.screens.SMBoardDimens
import helium314.keyboard.settings.screens.SMBoardInterFontFamily
import helium314.keyboard.settings.screens.destructive
import helium314.keyboard.settings.screens.rememberSMBoardColors

/** Presentation of [ThreeButtonAlertDialog]. */
enum class SMBoardDialogStyle {
    /** Centered iOS alert; for confirmations and text input. */
    Alert,

    /**
     * Bottom-anchored iOS action sheet: content card with the confirm/neutral
     * actions as full-width rows and Cancel in its own card below. For
     * pickers (list, slider, color, reorder) where the content is a control
     * rather than a message.
     */
    ActionSheet,
}

/**
 * iOS-style alert / action sheet on the SM-Board design tokens (card radius,
 * card background and border, separator, accent, Inter): centered
 * title/message for alerts, left-aligned content for sheets, full-width
 * button rows separated by hairline dividers. Same API and callback
 * semantics as before: confirm runs [onConfirmed] then [onDismissRequest];
 * cancel dismisses; neutral only runs [onNeutral].
 */
@Composable
fun ThreeButtonAlertDialog(
    onDismissRequest: () -> Unit,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    title: @Composable (() -> Unit)? = null,
    content: @Composable (() -> Unit)? = null,
    scrollContent: Boolean = false,
    onNeutral: () -> Unit = { },
    checkOk: () -> Boolean = { true },
    confirmButtonText: String? = stringResource(android.R.string.ok),
    cancelButtonText: String = stringResource(android.R.string.cancel),
    neutralButtonText: String? = null,
    reducePadding: Boolean = false,
    style: SMBoardDialogStyle = SMBoardDialogStyle.Alert,
    properties: DialogProperties = DialogProperties()
) {
    val colors = rememberSMBoardColors()
    val sheet = style == SMBoardDialogStyle.ActionSheet
    fun isDestructive(text: String?): Boolean = text?.let {
        val t = it.lowercase()
        listOf("delete", "remove", "reset", "clear", "erase").any { word -> t.contains(word) }
    } == true

    @Composable
    fun headerAndContent() {
        // Sheet content is full-bleed so picker rows/divider/press highlight
        // span the card; sheet callers pad their own non-row content.
        val horizontalPadding = if (reducePadding) 8.dp else SMBoardDimens.rowHorizontalPadding
        Column(
            modifier = Modifier.padding(
                top = if (reducePadding) 10.dp else 18.dp,
                bottom = if (reducePadding) 8.dp else 14.dp
            ),
            horizontalAlignment = if (sheet) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            title?.let {
                CompositionLocalProvider(
                    LocalTextStyle provides TextStyle(
                        color = colors.title,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = SMBoardInterFontFamily,
                        textAlign = TextAlign.Center,
                    ),
                    LocalContentColor provides colors.title,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                start = horizontalPadding,
                                end = horizontalPadding,
                                bottom = if (content != null) 4.dp else 0.dp,
                            ),
                        contentAlignment = Alignment.Center,
                    ) { title() }
                }
            }
            content?.let {
                CompositionLocalProvider(
                    LocalTextStyle provides TextStyle(
                        color = if (sheet) colors.title else colors.subtitle,
                        fontSize = if (sheet) 15.sp else 13.sp,
                        lineHeight = if (sheet) 20.sp else 18.sp,
                        fontFamily = SMBoardInterFontFamily,
                        textAlign = if (sheet) TextAlign.Start else TextAlign.Center,
                    ),
                    LocalContentColor provides if (sheet) colors.title else colors.subtitle,
                ) {
                    val maxHeight = if (sheet) 560.dp else 520.dp
                    val contentModifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight)
                        .then(
                            if (sheet) Modifier
                            else Modifier.padding(horizontal = horizontalPadding)
                        )
                    if (scrollContent) {
                        val scrollState = rememberScrollState()
                        Box(contentModifier.verticalScroll(scrollState)) { content() }
                    } else {
                        Box(contentModifier) { content() }
                    }
                }
            }
        }
    }

    @Composable
    fun actionButtons(includeCancel: Boolean) {
        if (confirmButtonText != null) {
            HorizontalDivider(
                thickness = SMBoardDimens.separatorThickness,
                color = colors.separator,
            )
            IosAlertButton(
                text = confirmButtonText,
                color = if (isDestructive(confirmButtonText)) colors.destructive else colors.accentBlue,
                fontWeight = FontWeight.SemiBold,
                enabled = checkOk(),
                colors = colors,
                sheet = sheet,
                onClick = { onConfirmed(); onDismissRequest() },
            )
        }
        if (neutralButtonText != null) {
            HorizontalDivider(
                thickness = SMBoardDimens.separatorThickness,
                color = colors.separator,
            )
            IosAlertButton(
                text = neutralButtonText,
                color = if (isDestructive(neutralButtonText)) colors.destructive else colors.accentBlue,
                fontWeight = FontWeight.Normal,
                enabled = true,
                colors = colors,
                sheet = sheet,
                onClick = onNeutral,
            )
        }
        if (includeCancel) {
            HorizontalDivider(
                thickness = SMBoardDimens.separatorThickness,
                color = colors.separator,
            )
            IosAlertButton(
                text = cancelButtonText,
                color = colors.accentBlue,
                fontWeight = FontWeight.Normal,
                enabled = true,
                colors = colors,
                sheet = sheet,
                onClick = onDismissRequest,
            )
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = if (sheet) DialogProperties(
            dismissOnBackPress = properties.dismissOnBackPress,
            dismissOnClickOutside = properties.dismissOnClickOutside,
            securePolicy = properties.securePolicy,
            usePlatformDefaultWidth = false,
        ) else properties
    ) {
        if (sheet) {
            // The sheet window fills the screen for bottom anchoring, so
            // tap-outside-to-dismiss is handled by the scrim box itself;
            // the sheet column consumes clicks so taps on the card don't dismiss.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(
                    modifier = modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(SMBoardDimens.stepCardRadius),
                        color = colors.card,
                        contentColor = colors.title,
                        border = BorderStroke(0.5.dp, colors.cardBorder),
                    ) {
                        Column {
                            headerAndContent()
                            actionButtons(includeCancel = false)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(SMBoardDimens.stepCardRadius),
                        color = colors.card,
                        contentColor = colors.title,
                        border = BorderStroke(0.5.dp, colors.cardBorder),
                    ) {
                        IosAlertButton(
                            text = cancelButtonText,
                            color = colors.accentBlue,
                            fontWeight = FontWeight.SemiBold,
                            enabled = true,
                            colors = colors,
                            sheet = true,
                            onClick = onDismissRequest,
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = modifier.widthIn(min = 280.dp, max = 560.dp),
                propagateMinConstraints = true
            ) {
                Surface(
                    shape = RoundedCornerShape(SMBoardDimens.cardRadius),
                    color = colors.card,
                    contentColor = colors.title,
                    border = BorderStroke(0.5.dp, colors.cardBorder),
                ) {
                    Column {
                        headerAndContent()
                        actionButtons(includeCancel = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun IosAlertButton(
    text: String,
    color: Color,
    fontWeight: FontWeight,
    enabled: Boolean,
    colors: SMBoardColors,
    sheet: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (sheet) 54.dp else 44.dp)
            .background(if (pressed && enabled) colors.pressHighlight else Color.Transparent)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = fontWeight,
            fontFamily = SMBoardInterFontFamily,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview
@Composable
private fun Preview() {
    Theme(previewDark) {
        ThreeButtonAlertDialog(
            onDismissRequest = {},
            onConfirmed = { },
            content = { Text("hello") },
            title = { Text("title") },
            neutralButtonText = "Default"
        )
    }
}

@Preview
@Composable
private fun PreviewActionSheet() {
    Theme(previewDark) {
        ThreeButtonAlertDialog(
            onDismissRequest = {},
            onConfirmed = { },
            content = { Text("picker content") },
            title = { Text("title") },
            neutralButtonText = "Default",
            style = SMBoardDialogStyle.ActionSheet,
        )
    }
}
