// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.TextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.CloseIcon
import helium314.keyboard.latin.utils.SearchIcon

@Composable
fun SearchSettingsScreen(
    onClickBack: () -> Unit,
    title: String,
    settings: List<Any?>,
    content: @Composable (ColumnScope.() -> Unit)? = null
) {
    val dark = isSystemInDarkTheme()
    val cardColor = if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val cardBorder = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val subColor = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val divColor = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)

    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(title) },
        content = {
            if (content != null) {
                content()
            } else {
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
                if (currentList.isNotEmpty()) {
                    sections.add(currentHeader to currentList)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    sections.forEachIndexed { sIdx, (headerRes, keys) ->
                        if (headerRes != null) {
                            Text(
                                text = stringResource(headerRes).uppercase(),
                                color = subColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.7.sp,
                                modifier = Modifier.padding(
                                    start = 14.dp,
                                    top = if (sIdx == 0) 4.dp else 18.dp,
                                    bottom = 8.dp
                                )
                            )
                        } else if (sIdx > 0) {
                            Spacer(Modifier.height(14.dp))
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = cardColor,
                            border = BorderStroke(0.6.dp, cardBorder)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                keys.forEachIndexed { kIdx, key ->
                                    val setting = SettingsActivity.settingsContainer[key]
                                    if (setting != null) {
                                        if (kIdx > 0) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(start = 16.dp),
                                                thickness = 0.6.dp,
                                                color = divColor
                                            )
                                        }
                                        setting.Preference()
                                    }
                                }
                            }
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
    content: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val dark = isSystemInDarkTheme()
    val bgColor = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val cardColor = if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val cardBorder = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val titleColor = if (dark) Color(0xFFFFFFFF) else Color(0xFF111114)
    val accentBlue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)

    var searchText by remember { mutableStateOf(TextFieldValue()) }
    var showSearch by remember { mutableStateOf(false) }

    fun setShowSearch(value: Boolean) {
        showSearch = value
        if (!value) searchText = TextFieldValue()
    }
    BackHandler {
        if (showSearch || searchText.text.isNotEmpty()) setShowSearch(false)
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
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (showSearch) setShowSearch(false)
                        else onClickBack()
                    },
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
                    if (icon == null) {
                        IconButton(onClick = { setShowSearch(!showSearch) }) { SearchIcon() }
                    } else {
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
                                onDismissRequest = { showMenu = false }
                            ) {
                                menu.forEach {
                                    DropdownMenuItem(
                                        text = { Text(it.first) },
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
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                ),
                LocalContentColor provides titleColor
            ) {
                title()
            }
        }

        // iOS Rounded Search Field
        ExpandableSearchField(
            expanded = showSearch,
            onDismiss = { setShowSearch(false) },
            search = searchText,
            onSearchChange = { searchText = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp)),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = cardColor,
                unfocusedContainerColor = cardColor,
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
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = cardColor,
                    border = BorderStroke(0.6.dp, cardBorder)
                ) {
                    LazyColumn(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    ) {
                        items(items) {
                            itemContent(it)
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
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(expanded) {
        if (expanded) focusRequester.requestFocus()
    }
    AnimatedVisibility(visible = expanded, modifier = Modifier.fillMaxWidth()) {
        TextField(
            value = search,
            onValueChange = onSearchChange,
            modifier = modifier.focusRequester(focusRequester),
            leadingIcon = { SearchIcon() },
            trailingIcon = {
                IconButton(onClick = {
                    if (search.text.isBlank()) onDismiss()
                    else onSearchChange(TextFieldValue())
                }) { CloseIcon(android.R.string.cancel) }
            },
            singleLine = true,
            colors = colors,
            textStyle = contentTextDirectionStyle,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
        )
    }
}
