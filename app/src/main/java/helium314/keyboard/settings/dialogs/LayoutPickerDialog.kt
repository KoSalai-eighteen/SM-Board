// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.dialogs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.Constants.Subtype.ExtraValue
import helium314.keyboard.latin.settings.Defaults.default
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.DeleteButton
import helium314.keyboard.latin.utils.EditButton
import helium314.keyboard.latin.utils.LayoutType
import helium314.keyboard.latin.utils.LayoutUtils
import helium314.keyboard.latin.utils.LayoutUtilsCustom
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.contentTextDirectionStyle
import helium314.keyboard.settings.layoutFilePicker
import helium314.keyboard.settings.layoutIntent
import helium314.keyboard.settings.screens.SMBoardDimens
import helium314.keyboard.settings.screens.SMBoardDivider
import helium314.keyboard.settings.screens.SMBoardFieldShape
import helium314.keyboard.settings.screens.SMBoardGlyph
import helium314.keyboard.settings.screens.SMBoardGlyphIcon
import helium314.keyboard.settings.screens.SMBoardInterFontFamily
import helium314.keyboard.settings.screens.rememberSMBoardColors
import helium314.keyboard.settings.screens.smBoardRow
import helium314.keyboard.settings.screens.smBoardTextFieldColors

@Composable
fun LayoutPickerDialog(
    onDismissRequest: () -> Unit,
    setting: Setting,
    layoutType: LayoutType,
) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")

    val currentLayout = Settings.readDefaultLayoutName(layoutType, prefs)
    val internalLayouts = LayoutUtils.getAvailableLayouts(layoutType, ctx)
    val customLayouts = LayoutUtilsCustom.getLayoutFiles(layoutType, ctx).map { it.name }.sorted()
    val layouts = internalLayouts + customLayouts + ""

    val state = rememberLazyListState()
    LaunchedEffect(currentLayout) {
        val index = layouts.indexOfFirst { it == currentLayout }
        if (index != -1) state.scrollToItem(index, -state.layoutInfo.viewportSize.height / 3)
    }
    var errorDialog by rememberSaveable { mutableStateOf(false) }
    val colors = rememberSMBoardColors()
    var newLayoutDialog: Pair<String, String?>? by rememberSaveable { mutableStateOf(null) }
    val picker = layoutFilePicker { content, name ->
        newLayoutDialog = (name ?: layoutType.default) to content
    }
    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        cancelButtonText = stringResource(R.string.dialog_close),
        onConfirmed = { },
        confirmButtonText = null,
        neutralButtonText = stringResource(R.string.button_load_custom),
        onNeutral = { picker.launch(layoutIntent) },
        title = { Text(setting.title) },
        style = SMBoardDialogStyle.ActionSheet,
        content = {
            LazyColumn(state = state) {
                itemsIndexed(layouts) { index, item ->
                    if (index > 0) SMBoardDivider(colors)
                    if (item == "") {
                        AddLayoutRow({ newLayoutDialog = it to "" }, layoutType, customLayouts)
                    } else {
                        LayoutItemRow(
                            onDismissRequest = onDismissRequest,
                            onClickEdit = { newLayoutDialog = it },
                            onDelete = { deletedLayout ->
                                LayoutUtilsCustom.deleteLayout(deletedLayout, layoutType, ctx)
                            },
                            layoutType = layoutType,
                            layoutName = item,
                            isSelected = item == currentLayout,
                            isCustom = item in customLayouts
                        )
                    }
                }
            }
        },
    )
    if (errorDialog)
        InfoDialog(stringResource(R.string.file_read_error)) { errorDialog = false }
    if (newLayoutDialog != null) {
        LayoutEditDialog(
            onDismissRequest = { newLayoutDialog = null },
            layoutType = layoutType,
            initialLayoutName = newLayoutDialog?.first ?: layoutType.default,
            startContent = newLayoutDialog?.second,
            isNameValid = { it.isNotBlank() && it !in customLayouts }
        )
    }
}

@Composable
private fun AddLayoutRow(onNewLayout: (String) -> Unit, layoutType: LayoutType, userLayouts: Collection<String>) {
    var textValue by remember { mutableStateOf(TextFieldValue()) }
    val colors = rememberSMBoardColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 52.dp)
            .padding(
                horizontal = SMBoardDimens.rowHorizontalPadding,
                vertical = SMBoardDimens.rowVerticalPadding,
            )
    ) {
        Icon(
            painterResource(R.drawable.ic_plus),
            stringResource(R.string.add),
            tint = colors.accentBlue,
        )
        Spacer(Modifier.width(SMBoardDimens.iconTextGap))
        TextField(
            value = textValue,
            onValueChange = { textValue = it },
            modifier = Modifier.weight(1f),
            singleLine = true,
            shape = SMBoardFieldShape,
            colors = smBoardTextFieldColors(colors),
            textStyle = contentTextDirectionStyle,
        )
        EditButton(textValue.text.isNotEmpty() && LayoutUtilsCustom.getLayoutName(textValue.text, layoutType) !in userLayouts) {
            onNewLayout(textValue.text)
        }
    }
}

@Composable
private fun LayoutItemRow(
    onDismissRequest: () -> Unit,
    onClickEdit: (Pair<String, String?>) -> Unit,
    onDelete: (String) -> Unit,
    layoutType: LayoutType,
    layoutName: String,
    isSelected: Boolean,
    isCustom: Boolean,
) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val colors = rememberSMBoardColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.smBoardRow(colors, onClick = {
            onDismissRequest()
            Settings.writeDefaultLayoutName(layoutName, layoutType, prefs)
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        }, minHeight = 52.dp)
    ) {
        Text(
            text = if (isCustom) LayoutUtilsCustom.getDisplayName(layoutName)
                else layoutName.getStringResourceOrName("layout_", ctx),
            color = colors.title,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontFamily = SMBoardInterFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(modifier = Modifier.size(20.dp)) {
            if (isSelected)
                SMBoardGlyphIcon(
                    glyph = SMBoardGlyph.CHECK,
                    tint = colors.accentBlue,
                    size = 20.dp,
                )
        }
        if (isCustom) {
            var showDeleteDialog by remember { mutableStateOf(false) }
            DeleteButton { showDeleteDialog = true }
            if (showDeleteDialog) {
                val inUse = SubtypeSettings.getAdditionalSubtypes().any { st ->
                    val map = LayoutType.getLayoutMap(st.getExtraValueOf(ExtraValue.KEYBOARD_LAYOUT_SET))
                    map[layoutType] == layoutName
                }
                ConfirmationDialog(
                    onDismissRequest = { showDeleteDialog = false },
                    title = { Text(stringResource(R.string.delete_layout, LayoutUtilsCustom.getDisplayName(layoutName))) },
                    content = { if (inUse) Text(stringResource(R.string.layout_in_use)) },
                    confirmButtonText = stringResource(R.string.delete),
                    onConfirmed = {
                        showDeleteDialog = false
                        onDelete(layoutName)
                        (ctx.getActivity() as? SettingsActivity)?.prefChanged()
                    }
                )
            }
        }
        EditButton { onClickEdit(layoutName to (if (isCustom) null else LayoutUtils.getContent(layoutType, layoutName, ctx))) }
    }
}

@Preview
@Composable
private fun Preview() {
    Theme(previewDark) {
        LayoutPickerDialog(
            onDismissRequest = {},
            setting = Setting(LocalContext.current, "", R.string.settings) {},
            layoutType = LayoutType.SYMBOLS
        )
    }
}
