// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.CloseIcon
import helium314.keyboard.latin.utils.SearchIcon
import helium314.keyboard.settings.screens.SMBoardColors
import helium314.keyboard.settings.screens.SMBoardDimens
import helium314.keyboard.settings.screens.SMBoardInterFontFamily
import helium314.keyboard.settings.screens.rememberSMBoardColors

/** Marker for SearchSettingsScreen lists: items after it are folded under
 *  an expandable "More options" row (settings cleanup B). Search still
 *  finds them because their Setting definitions stay registered. */
object SettingsMoreSection

private fun buildSections(settings: List<Any?>): List<Pair<Int?, List<Any>>> {
    val sections = mutableListOf<Pair<Int?, MutableList<Any>>>()
    var currentHeader: Int? = null
    var currentList = mutableListOf<Any>()
    settings.forEach { item ->
        when (item) {
            is Int -> {
                if (currentList.isNotEmpty()) {
                    sections.add(currentHeader to currentList)
                    currentList = mutableListOf()
                }
                currentHeader = item
            }
            null -> {}
            else -> currentList.add(item)
        }
    }
    if (currentList.isNotEmpty()) sections.add(currentHeader to currentList)
    return sections
}

@Composable
private fun SettingsSectionCards(
    sections: List<Pair<Int?, List<Any>>>,
    colors: SMBoardColors,
    firstTopPadding: Dp = 4.dp,
) {
    sections.forEachIndexed { sIdx, (headerRes, keys) ->
        if (headerRes != null) {
            Text(
                text = stringResource(headerRes).uppercase(),
                color = colors.sectionHeader,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = SMBoardInterFontFamily,
                letterSpacing = 0.7.sp,
                modifier = Modifier.padding(
                    start = SMBoardDimens.sectionHeaderStartInset,
                    top = if (sIdx == 0) firstTopPadding else 18.dp,
                    bottom = 8.dp
                )
            )
        } else if (sIdx > 0) {
            Spacer(Modifier.height(14.dp))
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(SMBoardDimens.cardRadius),
            color = colors.card,
            border = BorderStroke(0.5.dp, colors.cardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                var shown = 0
                keys.forEach { key ->
                    val setting = SettingsActivity.settingsContainer[key]
                    if (setting != null) {
                        if (shown > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(
                                    start = SMBoardDimens.rowHorizontalPadding,
                                    end = SMBoardDimens.separatorEndInset,
                                ),
                                thickness = SMBoardDimens.separatorThickness,
                                color = colors.separator
                            )
                        }
                        setting.Preference()
                        shown++
                    }
                }
            }
        }
    }
}

@Composable
fun SearchSettingsScreen(
    onClickBack: () -> Unit,
    title: String,
    settings: List<Any?>,
    content: @Composable (ColumnScope.() -> Unit)? = null
) {
    val colors = rememberSMBoardColors()
    var moreExpanded by remember { mutableStateOf(false) }

    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(title) },
        content = {
            if (content != null) {
                content()
            } else {
                val moreIndex = settings.indexOf(SettingsMoreSection)
                val mainItems = if (moreIndex >= 0) settings.subList(0, moreIndex) else settings
                val moreItems = if (moreIndex >= 0) settings.subList(moreIndex + 1, settings.size) else emptyList()
                val sections = buildSections(mainItems)
                val moreSections = buildSections(moreItems)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        .padding(horizontal = SMBoardDimens.screenHorizontal, vertical = 6.dp)
                ) {
                    SettingsSectionCards(sections, colors)
                    if (moreSections.isNotEmpty()) {
                        Spacer(Modifier.height(18.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { moreExpanded = !moreExpanded },
                            shape = RoundedCornerShape(SMBoardDimens.cardRadius),
                            color = colors.card,
                            border = BorderStroke(0.5.dp, colors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = SMBoardDimens.rowHorizontalPadding, vertical = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "More options · နောက်ထပ်",
                                    color = colors.title,
                                    fontSize = 16.sp,
                                    fontFamily = SMBoardInterFontFamily,
                                )
                                Text(
                                    text = if (moreExpanded) "⌄" else "›",
                                    color = colors.subtitle,
                                    fontSize = 20.sp,
                                    fontFamily = SMBoardInterFontFamily,
                                )
                            }
                        }
                        if (moreExpanded) {
                            SettingsSectionCards(moreSections, colors, firstTopPadding = 14.dp)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        },
        filteredItems = { SettingsActivity.settingsContainer.filter(it) },
        itemContent = { it.Preference() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any?> SearchScreen(
    onClickBack: () -> Unit,
    title: @Composable () -> Unit,
    filteredItems: (String) -> List<T>,
    itemContent: @Composable (T) -> Unit,
    icon: @Composable (() -> Unit)? = null,
    menu: List<Pair<String, () -> Unit>>? = null,
    // Inset of the hairline between list rows; aligns with the row text,
    // e.g. SMBoardDimens.separatorStartInset for rows with a leading icon.
    dividerStartInset: Dp = SMBoardDimens.rowHorizontalPadding,
    content: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val colors = rememberSMBoardColors()
    val bgColor = colors.background
    val titleColor = colors.title
    val accentBlue = colors.accentBlue

    var searchText by remember { mutableStateOf(TextFieldValue()) }

    BackHandler {
        if (searchText.text.isNotEmpty()) searchText = TextFieldValue()
        else onClickBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
    ) {
        // Clean iOS Navigation Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onClickBack() },
                contentAlignment = Alignment.CenterStart
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val p = Path().apply {
                        moveTo(size.width * 0.65f, size.height * 0.14f)
                        lineTo(size.width * 0.25f, size.height * 0.50f)
                        lineTo(size.width * 0.65f, size.height * 0.86f)
                    }
                    drawPath(
                        path = p,
                        color = accentBlue,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides accentBlue) {
                    if (icon != null) {
                        icon()
                    }
                    if (menu != null) {
                        Box {
                            var showMenu by remember { mutableStateOf(false) }
                            IconButton(onClick = { showMenu = true }) {
                                Icon(painterResource(R.drawable.ic_arrow_left), "menu", Modifier.rotate(-90f))
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                shape = RoundedCornerShape(SMBoardDimens.cardRadius),
                                containerColor = colors.card,
                            ) {
                                menu.forEach {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                it.first,
                                                color = colors.title,
                                                fontSize = 17.sp,
                                                lineHeight = 22.sp,
                                                fontFamily = SMBoardInterFontFamily,
                                            )
                                        },
                                        onClick = { showMenu = false; it.second() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // iOS Large Title
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, bottom = 10.dp)
        ) {
            CompositionLocalProvider(
                LocalTextStyle provides TextStyle(
                    color = titleColor,
                    fontSize = 34.sp,
                    lineHeight = 41.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SMBoardInterFontFamily,
                    letterSpacing = (-0.6).sp
                ),
                LocalContentColor provides titleColor
            ) {
                title()
            }
        }

        // iOS Rounded Search Field
        ExpandableSearchField(
            expanded = false,
            onDismiss = { searchText = TextFieldValue() },
            search = searchText,
            onSearchChange = { searchText = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.searchBg),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.searchBg,
                unfocusedContainerColor = colors.searchBg,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            )
        )

        CompositionLocalProvider(
            LocalTextStyle provides MaterialTheme.typography.bodyLarge.copy(color = titleColor),
            LocalContentColor provides titleColor
        ) {
            if (searchText.text.isBlank() && content != null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    content()
                }
            } else {
                val items = filteredItems(searchText.text)
                if (items.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SMBoardDimens.screenHorizontal, vertical = 8.dp),
                        shape = RoundedCornerShape(SMBoardDimens.cardRadius),
                        color = colors.card,
                        border = BorderStroke(0.5.dp, colors.cardBorder)
                    ) {
                        LazyColumn(
                            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        ) {
                            itemsIndexed(items) { index, item ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(
                                            start = dividerStartInset,
                                            end = SMBoardDimens.separatorEndInset,
                                        ),
                                        thickness = SMBoardDimens.separatorThickness,
                                        color = colors.separator
                                    )
                                }
                                itemContent(item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandableSearchField(
    expanded: Boolean,
    onDismiss: () -> Unit,
    search: TextFieldValue,
    onSearchChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    colors: TextFieldColors = TextFieldDefaults.colors(),
) {
    // iOS-style: search field is always visible; [expanded] only requests focus.
    val colors = rememberSMBoardColors()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(expanded) {
        if (expanded) focusRequester.requestFocus()
    }
    Row(
        modifier = modifier
            .height(SMBoardDimens.searchBarMinHeight)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchIcon()
        Spacer(Modifier.size(6.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (search.text.isEmpty()) {
                Text(
                    text = "Search",
                    color = colors.subtitle,
                    fontSize = 15.sp,
                    fontFamily = SMBoardInterFontFamily,
                )
            }
            androidx.compose.foundation.text.BasicTextField(
                value = search,
                onValueChange = onSearchChange,
                singleLine = true,
                textStyle = contentTextDirectionStyle.copy(
                    color = colors.title,
                    fontSize = 15.sp,
                    fontFamily = SMBoardInterFontFamily,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        if (search.text.isNotEmpty()) {
            IconButton(
                onClick = { onSearchChange(TextFieldValue()) },
                modifier = Modifier.size(40.dp),
            ) { CloseIcon(android.R.string.cancel) }
        }
    }
}
