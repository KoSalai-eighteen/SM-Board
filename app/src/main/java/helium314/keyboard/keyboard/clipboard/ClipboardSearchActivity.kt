// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.clipboard

import android.R.string.cancel
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.keyboard.emoji.EmojiSearchActivity
import helium314.keyboard.latin.ClipboardHistoryEntry
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.CloseIcon
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.SearchIcon
import java.util.Locale as JavaLocale
import kotlin.properties.Delegates

private const val TAG = "clipboard-search"

/**
 * Clipboard search sheet displayed above the keyboard, like [EmojiSearchActivity]:
 * the keyboard types into this activity's search field, tapping a card broadcasts
 * the clip id back to the IME, which pastes it and returns to the clipboard panel.
 */
class ClipboardSearchActivity : ComponentActivity() {
    private val colors = Settings.getValues().mColors
    private var imeOpened = false
    private var screenHeight by Delegates.notNull<Int>()
    private var selectedClipId: Long? = null
    private var imeVisible = false
    private var imeClosed = false
    private var clips by mutableStateOf<List<ClipboardHistoryEntry>>(emptyList())

    private val closer = Runnable {
        if (!imeVisible) {
            Log.d(TAG, "IME closed")
            imeClosed = true
            cancel()
        }
    }

    @OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        init()
        enableEdgeToEdge()
        setContent {
            LocalContext.current.setTheme(KeyboardTheme.getKeyboardTheme(this).mStyleId)
            Surface(modifier = Modifier.fillMaxSize(), color = Color(0x80000000)) {
                var heightDp by remember { mutableStateOf(0.dp) }
                Column(modifier = Modifier.fillMaxSize().clickable(onClick = { cancel() })
                    .windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets(bottom = heightDp))),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    val localDensity = LocalDensity.current
                    var heightPx by remember { mutableIntStateOf(0) }
                    Column(modifier = Modifier.wrapContentHeight()
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .background(Color(colors.get(ColorType.MAIN_BACKGROUND)))
                        .clickable(false) {}.onGloballyPositioned {
                            val bottom = it.localToScreen(Offset(0f, it.size.height.toFloat())).y.toInt()
                            imeVisible = bottom < screenHeight - 100
                            if (imeOpened && !imeVisible) {
                                Handler(this@ClipboardSearchActivity.mainLooper).postDelayed(closer, 200)
                            }
                            if (imeOpened && !isAlphaKeyboard()) {
                                cancel()
                                return@onGloballyPositioned
                            }
                            if (imeVisible && isAlphaKeyboard()) {
                                imeOpened = true
                                Handler(this@ClipboardSearchActivity.mainLooper).removeCallbacks(closer)
                            }
                            heightPx = it.size.height
                            heightDp = with(localDensity) { it.size.height.toDp() }
                        }.padding(horizontal = 12.dp).padding(bottom = 10.dp)) {
                        val fontFamily = remember { KeyboardTypeface.customFontFamily() }
                        val haptics = LocalHapticFeedback.current
                        // iOS-style sheet grabber
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                            contentAlignment = Alignment.Center) {
                            Box(modifier = Modifier.size(width = 36.dp, height = 5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(colors.get(ColorType.EMOJI_KEY_TEXT)).copy(alpha = 0.25f)))
                        }
                        Row(modifier = Modifier.fillMaxWidth().height(36.dp)) {
                            IconButton(onClick = { cancel() }) {
                                Icon(painter = painterResource(R.drawable.ic_arrow_back),
                                    stringResource(R.string.spoken_description_action_previous),
                                    tint = Color(colors.get(ColorType.EMOJI_KEY_TEXT)))
                            }
                            Text(text = stringResource(R.string.clipboard_search_title), fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = fontFamily,
                                color = Color(colors.get(ColorType.EMOJI_KEY_TEXT)),
                                modifier = Modifier.fillMaxWidth().align(Alignment.CenterVertically))
                        }
                        Text(text = stringResource(R.string.clipboard_search_hint), fontSize = 12.sp,
                            fontFamily = fontFamily,
                            color = Color(colors.get(ColorType.EMOJI_KEY_TEXT)).copy(alpha = 0.55f),
                            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))

                        val focusRequester = remember { FocusRequester() }
                        var text by remember { mutableStateOf(TextFieldValue()) }
                        val filtered = remember(text.text, clips) { filterClips(clips, text.text) }
                        val listHeight = if (LocalConfiguration.current.orientation ==
                            Configuration.ORIENTATION_LANDSCAPE) 170.dp else 300.dp
                        if (filtered.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().height(listHeight),
                                contentAlignment = Alignment.Center) {
                                Text(text = stringResource(
                                        if (clips.isEmpty()) R.string.clipboard_empty
                                        else R.string.clipboard_search_no_results),
                                    fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                                    fontFamily = fontFamily,
                                    color = Color(colors.get(ColorType.EMOJI_KEY_TEXT)).copy(alpha = 0.65f),
                                    modifier = Modifier.padding(horizontal = 32.dp))
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxWidth().height(listHeight),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)) {
                                items(filtered, key = { it.id }) { entry ->
                                    ClipCard(entry, fontFamily,
                                        onClick = {
                                            selectedClipId = entry.id
                                            finish()
                                        },
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            togglePinned(entry.id)
                                        })
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        val searchBg = Color(colors.get(ColorType.EMOJI_SEARCH_BACKGROUND))
                        val searchTextColor = Color(colors.get(ColorType.EMOJI_SEARCH_TEXT))
                        val placeholderColor = lerp(searchBg, searchTextColor, 0.5f)
                        val textFieldColors = TextFieldDefaults.colors().copy(
                            focusedContainerColor = searchBg,
                            unfocusedContainerColor = searchBg,
                            focusedTextColor = searchTextColor,
                            unfocusedTextColor = searchTextColor,
                            cursorColor = searchTextColor,
                            focusedLeadingIconColor = searchTextColor,
                            unfocusedLeadingIconColor = searchTextColor,
                            focusedTrailingIconColor = searchTextColor,
                            unfocusedTrailingIconColor = searchTextColor,
                            focusedPlaceholderColor = placeholderColor,
                            unfocusedPlaceholderColor = placeholderColor,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent)
                        CompositionLocalProvider(
                            LocalTextSelectionColors provides textFieldColors.textSelectionColors,
                            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = fontFamily),
                        ) {
                            BasicTextField(
                                value = text,
                                modifier = Modifier.fillMaxWidth().height(42.dp).focusRequester(focusRequester),
                                textStyle = TextStyle(fontFamily = fontFamily, textDirection = TextDirection.Content, color = textFieldColors.unfocusedTextColor),
                                onValueChange = { text = it },
                                enabled = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done,
                                    hintLocales = LocaleList(Locale(
                                        RichInputMethodManager.getInstance().currentSubtype.locale.toLanguageTag())),
                                    platformImeOptions = PlatformImeOptions(
                                        EmojiSearchActivity.encodePrivateImeOptions(
                                            EmojiSearchActivity.PrivateImeOptions(heightPx)))),
                                keyboardActions = KeyboardActions(onDone = {
                                    if (text.text.isNotBlank())
                                        filtered.firstOrNull()?.let { selectedClipId = it.id }
                                    finish()
                                }),
                                singleLine = true,
                                cursorBrush = SolidColor(textFieldColors.cursorColor)
                            ) {
                                TextFieldDefaults.DecorationBox(
                                    value = text.text,
                                    colors = textFieldColors,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(50), // pill, like settings search
                                    visualTransformation = VisualTransformation.None,
                                    innerTextField = it,
                                    placeholder = { Text(stringResource(R.string.clipboard_search_placeholder), fontFamily = fontFamily) },
                                    leadingIcon = { SearchIcon() },
                                    trailingIcon = {
                                        if (text.text.isEmpty()) {
                                            Spacer(modifier = Modifier.size(36.dp))
                                        } else {
                                            IconButton(onClick = { text = TextFieldValue() },
                                                modifier = Modifier.size(36.dp)) { CloseIcon(cancel) }
                                        }
                                    },
                                    singleLine = true,
                                    enabled = true,
                                    interactionSource = MutableInteractionSource(),
                                )
                            }
                        }
                        LaunchedEffect(Unit) { focusRequester.requestFocus() }
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @androidx.compose.runtime.Composable
    private fun ClipCard(
        entry: ClipboardHistoryEntry,
        fontFamily: androidx.compose.ui.text.font.FontFamily?,
        onClick: () -> Unit,
        onLongClick: () -> Unit
    ) {
        val accent = Color(colors.get(ColorType.CLIPBOARD_PIN))
        val textColor = Color(colors.get(ColorType.KEY_TEXT))
        Column(modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(colors.get(ColorType.KEY_BACKGROUND)))
            .border(if (entry.isPinned) 1.5.dp else 0.75.dp,
                if (entry.isPinned) accent else textColor.copy(alpha = 0.15f),
                RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (entry.isPinned) {
                    Row(modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.15f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(painter = painterResource(R.drawable.ic_clipboard_pin_rounded),
                            contentDescription = stringResource(R.string.clipboard_pinned_label),
                            tint = accent, modifier = Modifier.size(12.dp))
                        Text(text = stringResource(R.string.clipboard_pinned_label), fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, fontFamily = fontFamily, color = accent,
                            modifier = Modifier.padding(start = 4.dp))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(text = DateUtils.getRelativeTimeSpanString(entry.timeStamp,
                        System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                        DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                    fontSize = 11.sp, fontFamily = fontFamily, color = textColor.copy(alpha = 0.55f))
            }
            Text(text = entry.text?.take(1000)?.takeIf { it.isNotBlank() }
                    ?: entry.mimeTypes?.firstOrNull() ?: "",
                fontSize = 15.sp, lineHeight = 20.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                fontFamily = fontFamily, color = textColor,
                modifier = Modifier.padding(top = 4.dp))
        }
    }

    private fun filterClips(all: List<ClipboardHistoryEntry>, query: String): List<ClipboardHistoryEntry> {
        val tokens = query.trim().lowercase(JavaLocale.ROOT)
            .split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return all
        return all.filter { entry ->
            val haystack = ((entry.text ?: "") + " " + (entry.mimeTypes?.joinToString(" ") ?: ""))
                .lowercase(JavaLocale.ROOT)
            tokens.all { haystack.contains(it) }
        }
    }

    private fun togglePinned(id: Long) {
        val dao = ClipboardDao.getInstance(this) ?: return
        dao.togglePinned(id)
        clips = dao.getAll().toList()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        init()
        imeVisible = false
        imeOpened = false
    }

    override fun onStop() {
        Log.d(TAG, "search ending. Selected clip: $selectedClipId. imeClosed: $imeClosed")
        val intent = Intent(CLIPBOARD_SEARCH_DONE_ACTION).setPackage(packageName)
            .putExtra(EmojiSearchActivity.IME_CLOSED_KEY, imeClosed)
        selectedClipId?.let { intent.putExtra(CLIP_ID_KEY, it) }
        sendBroadcast(intent)
        super.onStop()
    }

    private fun init() {
        @Suppress("DEPRECATION")
        screenHeight = windowManager.defaultDisplay.height
        clips = ClipboardDao.getInstance(this)?.getAll()?.toList() ?: emptyList()
        KeyboardSwitcher.getInstance().resetKeyboardStateToAlphabet()
    }

    private fun isAlphaKeyboard() = KeyboardSwitcher.getInstance().keyboardSwitchState !in
        setOf(KeyboardSwitcher.KeyboardSwitchState.EMOJI, KeyboardSwitcher.KeyboardSwitchState.CLIPBOARD)

    private fun cancel() {
        finish()
    }

    companion object {
        const val CLIPBOARD_SEARCH_DONE_ACTION: String = "CLIPBOARD_SEARCH_DONE"
        const val CLIP_ID_KEY: String = "CLIP_ID"
    }
}
