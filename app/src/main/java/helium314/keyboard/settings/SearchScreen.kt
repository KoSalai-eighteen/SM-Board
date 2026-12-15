// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.activity.compose.BackHandler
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
    val cardBorder = if (dark) Color.White.copy(alpha = 0.10f) else Color.Transparent
    val subColor = if (dark) Color(0xFF98989D) else Color(0xFF6E6E73)
    val divColor = if (dark) Color(0xFF38383A) else Color(0xFFC6C6C8)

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
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.7.sp,
                                modifier = Modifier.padding(
                                    start = 6.dp,
                                    top = if (sIdx == 0) 4.dp else 18.dp,
                                    bottom = 8.dp
                                )
                            )
                        } else if (sIdx > 0) {
                            Spacer(Modifier.height(14.dp))
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = cardColor,
                            border = BorderStroke(0.5.dp, cardBorder)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                keys.forEachIndexed { kIdx, key ->
                                    val setting = SettingsActivity.settingsContainer[key]
                                    if (setting != null) {
                                        if (kIdx > 0) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(start = 16.dp),
                                                thickness = 0.5.dp,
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
    val cardBorder = if (dark) Color.White.copy(alpha = 0.10f) else Color.Transparent
    val titleColor = if (dark) Color(0xFFFFFFFF) else Color(0xFF000000)
    val accentBlue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)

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
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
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
                .background(if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF767680).copy(alpha = 0.12f)),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF767680).copy(alpha = 0.12f),
                unfocusedContainerColor = if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF767680).copy(alpha = 0.12f),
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
                    shape = RoundedCornerShape(16.dp),
                    color = cardColor,
                    border = BorderStroke(0.5.dp, cardBorder)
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
    // iOS-style: search field is always visible; [expanded] only requests focus.
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(expanded) {
        if (expanded) focusRequester.requestFocus()
    }
    Row(
        modifier = modifier
            .height(38.dp)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchIcon()
        Spacer(Modifier.size(6.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (search.text.isEmpty()) {
                Text(
                    text = "Search",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp,
                )
            }
            androidx.compose.foundation.text.BasicTextField(
                value = search,
                onValueChange = onSearchChange,
                singleLine = true,
                textStyle = contentTextDirectionStyle.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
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
