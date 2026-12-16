// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.screens.SMBoardDimens
import helium314.keyboard.settings.screens.SMBoardDivider
import helium314.keyboard.settings.screens.SMBoardGlyph
import helium314.keyboard.settings.screens.SMBoardGlyphIcon
import helium314.keyboard.settings.screens.SMBoardInterFontFamily
import helium314.keyboard.settings.screens.rememberSMBoardColors
import helium314.keyboard.settings.screens.smBoardRow

// taken from StreetComplete
@Composable
fun <T: Any> ListPickerDialog(
    onDismissRequest: () -> Unit,
    items: List<T>,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    selectedItem: T? = null,
    getItemName: (@Composable (T) -> String) = { it.toString() },
    confirmImmediately: Boolean = true,
    showRadioButtons: Boolean = true,
    description: String? = null,
    onDefault: (() -> Unit)? = null,
) {
    var selected by remember { mutableStateOf(selectedItem) }
    val state = rememberLazyListState()
    val colors = rememberSMBoardColors()

    LaunchedEffect(selectedItem) {
        val index = items.indexOf(selectedItem)
        if (index != -1) state.scrollToItem(index, -state.layoutInfo.viewportSize.height / 3)
    }
    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        onConfirmed = { selected?.let { onItemSelected(it) } },
        confirmButtonText = if (confirmImmediately) null else stringResource(android.R.string.ok),
        checkOk = { selected != null },
        onNeutral = { onDefault?.invoke(); onDismissRequest(); },
        neutralButtonText = onDefault?.let { stringResource(R.string.button_default) },
        modifier = modifier,
        title = title,
        style = SMBoardDialogStyle.ActionSheet,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (description != null)
                    Text(
                        description,
                        color = colors.subtitle,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontFamily = SMBoardInterFontFamily,
                        modifier = Modifier.padding(horizontal = SMBoardDimens.rowHorizontalPadding),
                    )
                LazyColumn(state = state) {
                    itemsIndexed(items) { index, item ->
                        if (index > 0) SMBoardDivider(colors)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.smBoardRow(colors, onClick = {
                                if (confirmImmediately) {
                                    onDismissRequest()
                                    onItemSelected(item)
                                }
                                selected = item
                            }, minHeight = 52.dp)
                        ) {
                            Text(
                                text = getItemName(item),
                                color = colors.title,
                                fontSize = 17.sp,
                                lineHeight = 22.sp,
                                fontFamily = SMBoardInterFontFamily,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (showRadioButtons) {
                                Spacer(Modifier.width(12.dp))
                                // Reserve the checkmark slot so rows don't shift.
                                Box(modifier = Modifier.size(20.dp)) {
                                    if (selected == item)
                                        SMBoardGlyphIcon(
                                            glyph = SMBoardGlyph.CHECK,
                                            tint = colors.accentBlue,
                                            size = 20.dp,
                                        )
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

@Preview
@Composable
private fun PreviewListPickerDialog() {
    val items = remember { (0..<5).toList() }
    Theme(previewDark) {
        ListPickerDialog(
            onDismissRequest = {},
            items = items,
            onItemSelected = {},
            title = { Text("Select something") },
            selectedItem = 2,
            getItemName = { "Item $it" },
        )
    }
}
