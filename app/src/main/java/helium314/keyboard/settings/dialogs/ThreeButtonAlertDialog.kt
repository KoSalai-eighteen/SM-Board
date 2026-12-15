/*
 * Copyright (C) 2021 The Android Open Source Project
 * parts taken from Material3 AlertDialog.kt
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package helium314.keyboard.settings.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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

/**
 * iOS-style alert: centered title/message, full-width button rows separated
 * by hairline dividers. Same API and callback semantics as before:
 * confirm runs [onConfirmed] then [onDismissRequest]; cancel dismisses;
 * neutral only runs [onNeutral].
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
    properties: DialogProperties = DialogProperties()
) {
    val dark = isSystemInDarkTheme()
    val bg = if (dark) Color(0xFF1C1C1E).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)
    val titleColor = if (dark) Color.White else Color.Black
    val messageColor = if (dark) Color(0xFFAEAEB2) else Color(0xFF6E6E73)
    val accent = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val divider = if (dark) Color(0xFF38383A) else Color(0xFFC6C6C8)
    val destructive = confirmButtonText?.let {
        val t = it.lowercase()
        listOf("delete", "remove", "reset", "clear", "erase").any { word -> t.contains(word) }
    } == true

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties
    ) {
        Box(
            modifier = modifier.widthIn(min = 280.dp, max = 560.dp),
            propagateMinConstraints = true
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = bg,
                contentColor = titleColor,
            ) {
                Column {
                    Column(
                        modifier = Modifier.padding(
                            start = if (reducePadding) 8.dp else 16.dp,
                            end = if (reducePadding) 8.dp else 16.dp,
                            top = if (reducePadding) 10.dp else 18.dp,
                            bottom = if (reducePadding) 8.dp else 14.dp
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        title?.let {
                            CompositionLocalProvider(
                                LocalTextStyle provides TextStyle(
                                    color = titleColor,
                                    fontSize = 17.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                ),
                                LocalContentColor provides titleColor,
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = if (content != null) 4.dp else 0.dp),
                                    contentAlignment = Alignment.Center,
                                ) { title() }
                            }
                        }
                        content?.let {
                            CompositionLocalProvider(
                                LocalTextStyle provides TextStyle(
                                    color = messageColor,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center,
                                ),
                                LocalContentColor provides messageColor,
                            ) {
                                if (scrollContent) {
                                    val scrollState = rememberScrollState()
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 420.dp)
                                            .verticalScroll(scrollState)
                                    ) { content() }
                                } else {
                                    Box(Modifier.fillMaxWidth().heightIn(max = 520.dp)) { content() }
                                }
                            }
                        }
                    }
                    if (confirmButtonText != null) {
                        HorizontalDivider(thickness = 0.5.dp, color = divider)
                        IosAlertButton(
                            text = confirmButtonText,
                            color = if (destructive) Color(0xFFFF453A) else accent,
                            fontWeight = FontWeight.SemiBold,
                            enabled = checkOk(),
                            onClick = { onConfirmed(); onDismissRequest() },
                        )
                    }
                    if (neutralButtonText != null) {
                        HorizontalDivider(thickness = 0.5.dp, color = divider)
                        IosAlertButton(
                            text = neutralButtonText,
                            color = accent,
                            fontWeight = FontWeight.Normal,
                            enabled = true,
                            onClick = onNeutral,
                        )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = divider)
                    IosAlertButton(
                        text = cancelButtonText,
                        color = accent,
                        fontWeight = FontWeight.Normal,
                        enabled = true,
                        onClick = onDismissRequest,
                    )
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
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = fontWeight,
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
