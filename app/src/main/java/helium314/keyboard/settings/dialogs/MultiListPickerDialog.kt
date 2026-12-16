// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.dialogs

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.screens.SMBoardDivider
import helium314.keyboard.settings.screens.SMBoardInterFontFamily
import helium314.keyboard.settings.screens.SMBoardSwitch
import helium314.keyboard.settings.screens.rememberSMBoardColors
import helium314.keyboard.settings.screens.smBoardRow

// modified version of ListPickerDialog for selecting multiple items
@Composable
fun <T: Any> MultiListPickerDialog(
    onDismissRequest: () -> Unit,
    items: List<T>,
    onConfirmed: (Collection<T>) -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    initialSelection: List<T> = emptyList(),
    getItemName: (@Composable (T) -> String) = { it.toString() },
) {
    var selected by remember { mutableStateOf(initialSelection.toSet()) }
    val state = rememberLazyListState()
    val colors = rememberSMBoardColors()

    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        onConfirmed = { onConfirmed(selected) },
        confirmButtonText = stringResource(android.R.string.ok),
        modifier = modifier,
        title = title,
        style = SMBoardDialogStyle.ActionSheet,
        content = {
            LazyColumn(state = state) {
                itemsIndexed(items) { index, item ->
                    if (index > 0) SMBoardDivider(colors)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.smBoardRow(colors, onClick = {
                            selected = if (item in selected) selected - item else selected + item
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
                        Spacer(Modifier.width(12.dp))
                        SMBoardSwitch(
                            checked = item in selected,
                            onCheckedChange = {
                                selected = if (it) selected + item else selected - item
                            },
                            colors = colors,
                        )
                    }
                }
            }
        },
    )
}

@Preview
@Composable
private fun Preview() {
    val items = remember { (0..<5).toList() }
    Theme(previewDark) {
        MultiListPickerDialog(
            onDismissRequest = {},
            items = items,
            onConfirmed = {},
            title = { Text("Select something") },
            initialSelection = listOf(2, 4),
            getItemName = { "Item $it" },
        )
    }
}
