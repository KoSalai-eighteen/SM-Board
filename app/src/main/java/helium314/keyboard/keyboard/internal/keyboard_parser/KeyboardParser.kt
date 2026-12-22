// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.internal.keyboard_parser

import android.content.Context
import android.content.res.Configuration
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.Key.KeyParams
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyData
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyLabel
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyType
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.SimplePopups
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.TextKeyData
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.toTextKey
import helium314.keyboard.latin.common.isEmoji
import helium314.keyboard.latin.define.DebugFlags
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.LayoutType
import helium314.keyboard.latin.utils.POPUP_KEYS_LAYOUT
import helium314.keyboard.latin.utils.POPUP_KEYS_NUMBER
import helium314.keyboard.latin.utils.replaceFirst
import helium314.keyboard.latin.utils.splitAt
import helium314.keyboard.latin.utils.sumOf
import kotlin.math.roundToInt

/**
 * Abstract parser class that handles creation of keyboard from [KeyData] arranged in rows,
 * provided by the extending class.
 *
 * Functional keys are pre-defined and can't be changed, with exception of comma, period and similar
 * keys in symbol layouts.
 * By default, all normal keys have the same width and flags, which may cause issues with the
 * requirements of certain non-latin languages.
 */
class KeyboardParser(private val params: KeyboardParams, private val context: Context) {
    private val isIphoneLayout = context.prefs().getBoolean(Settings.PREF_IPHONE_LAYOUT, Defaults.PREF_IPHONE_LAYOUT)
    // Myanmar TT Style layout: own bottom row (၁၂၃, ၊, ဝ/္, space, ရ/။, return)
    private val isMyanmarTtStyle = params.mId.element.isAlphabet &&
            params.mId.subtype.mainLayoutName == "myanmar_tt_style"
    private val defaultLabelFlags = when {
        params.mId.element.isAlphabet -> if (isMyanmarTtStyle || (isIphoneLayout && params.mId.locale.language != "my"))
            params.mLocaleKeyboardInfos.labelFlags or Key.LABEL_FLAGS_DISABLE_HINT_LABEL
        else
            params.mLocaleKeyboardInfos.labelFlags
        // reproduce the no-hints in symbol layouts
        // todo: add setting? or put it in TextKeyData to happen only if no label flags specified explicitly?
        params.mId.element.isAlphaOrSymbol -> Key.LABEL_FLAGS_DISABLE_HINT_LABEL
        else -> 0
    }

    fun parseLayout(): ArrayList<ArrayList<KeyParams>> {
        params.readAttributes(context, null)

        // todo: maybe determine layoutType earlier, and to less stuff based on elementId
        val layoutType = when (params.mId.element) {
            KeyboardElement.SYMBOLS -> LayoutType.SYMBOLS
            KeyboardElement.SYMBOLS_SHIFTED -> LayoutType.MORE_SYMBOLS
            KeyboardElement.PHONE -> LayoutType.PHONE
            KeyboardElement.PHONE_SYMBOLS -> LayoutType.PHONE_SYMBOLS
            KeyboardElement.NUMBER -> LayoutType.NUMBER
            KeyboardElement.NUMPAD -> if (Settings.getValues().mDisplayOrientation == Configuration.ORIENTATION_LANDSCAPE)
                LayoutType.NUMPAD_LANDSCAPE else LayoutType.NUMPAD
            KeyboardElement.DPAD -> LayoutType.DPAD
            KeyboardElement.EMOJI_BOTTOM_ROW -> LayoutType.EMOJI_BOTTOM
            KeyboardElement.CLIPBOARD_BOTTOM_ROW -> LayoutType.CLIPBOARD_BOTTOM
            else -> LayoutType.MAIN
        }
        val baseKeys = LayoutParser.parseLayout(layoutType, params, context)
        val keysInRows = createRows(baseKeys)
        val heightRescale: Float
        if (params.mId.element.isBottomRow) {
            heightRescale = 4f
            // to have same height as alpha keyboard we act as if we had the default number of rows
            val virtualRows = if (Settings.getValues().mShowsNumberRow) 5 else 4 // determine from Settings, because it's not actually in params for bottom rows
            // params rescale is not perfect, especially mTopPadding may cause 1 pixel offsets because it's already been converted to int once
            params.mOccupiedHeight /= virtualRows
            params.mBaseHeight /= virtualRows
            params.mTopPadding = (params.mTopPadding.toDouble() / virtualRows).roundToInt()
        } else {
            // rescale height if we have anything but the usual 4 rows
            heightRescale = if (keysInRows.size != 4) 4f / keysInRows.size else 1f
        }
        if (heightRescale != 1f) {
            keysInRows.forEach { row -> row.forEach { it.mHeight *= heightRescale } }
        }
        // rescale without changing keyboard height
        if (params.mId.element.takesFunctionalKeys) {
            val bottomRowScale = Settings.getValues().mBottomRowScale
            val otherRowScale = (keysInRows.size - bottomRowScale) / (keysInRows.size - 1)
            keysInRows.forEachIndexed { i, row ->
                row.forEach { it.mHeight *= if (i == keysInRows.lastIndex) bottomRowScale else otherRowScale }
            }
        }

        return keysInRows
    }

    private fun createRows(baseKeys: MutableList<MutableList<KeyData>>): ArrayList<ArrayList<KeyParams>> {
        // add padding for number layouts in landscape mode (maybe do it some other way later)
        val element = params.mId.element
        if (element.isNumberLayout && element != KeyboardElement.NUMPAD
                && context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            params.mLeftPadding = (params.mOccupiedWidth * 0.1f).toInt()
            params.mRightPadding = (params.mOccupiedWidth * 0.1f).toInt()
            params.mBaseWidth = params.mOccupiedWidth - params.mLeftPadding - params.mRightPadding
        }

        if (element == KeyboardElement.NUMPAD) {
            if (params.mId.locale.language == "my") {
                val localizedNumbers = params.mLocaleKeyboardInfos.localizedNumberKeys
                if (localizedNumbers?.size == 10) {
                    baseKeys.forEach { row ->
                        for (i in row.indices) {
                            val key = row[i]
                            val number = key.label.toIntOrNull() ?: continue
                            when (number) {
                                0 -> row[i] = key.copy(newLabel = localizedNumbers[9], newCode = KeyCode.UNSPECIFIED, newPopup = SimplePopups(listOf(key.label)).merge(key.popup))
                                in 1..9 -> row[i] = key.copy(newLabel = localizedNumbers[number - 1], newCode = KeyCode.UNSPECIFIED, newPopup = SimplePopups(listOf(key.label)).merge(key.popup))
                            }
                        }
                    }
                }
            }
            if (isIphoneLayout && baseKeys.isNotEmpty()) {
                baseKeys.last().removeAll { it.label == KeyLabel.COMMA }
            }
        }
        // iPhone Layout: iOS order on the ?123 page and #+= second page,
        // replacing the layout-file rows. The functional rows still provide
        // #+=/?123 (shift, relabeled below), delete, and ABC (symbol_alpha)
        // + space + action in the bottom row.
        val isIosSymbols = isIphoneLayout &&
                (element == KeyboardElement.SYMBOLS || element == KeyboardElement.SYMBOLS_SHIFTED)
        if (isIosSymbols) {
            baseKeys.clear()
            baseKeys.addAll(iosSymbolRows(element))
        }
        val numberRow = getNumberRow()
        // iOS symbols already start with the digit row; don't replace it with
        // the number row or add a duplicate one above it
        if (!isIosSymbols)
            addNumberRowOrPopupKeys(baseKeys, numberRow)
        if (element.isAlphabet)
            addSymbolPopupKeys(baseKeys)
        if (!isIosSymbols && element.isAlphaOrSymbol && params.mId.numberRowEnabled) {
            val newLabelFlags = defaultLabelFlags or
                    if (Settings.getValues().mShowNumberRowHints) 0 else Key.LABEL_FLAGS_DISABLE_HINT_LABEL
            baseKeys.add(0, numberRow.mapTo(mutableListOf()) { it.copy(newLabelFlags = newLabelFlags) })
        }
        if (!params.mAllowRedundantPopupKeys)
            params.baseKeys = baseKeys.flatMap { row -> row.map { it.toKeyParams(params) } }

        val allFunctionalKeys = LayoutParser.parseLayout(LayoutType.FUNCTIONAL, params, context)
        if (isIosSymbols) {
            // the shift key toggles SYMBOLS <-> SYMBOLS_SHIFTED; label it the
            // iOS way (#+= to reach page 2, ?123 back to page 1) while keeping
            // its shift code and functional background
            val toggleLabel = if (element == KeyboardElement.SYMBOLS) "#+=" else "?123"
            allFunctionalKeys.forEach { row ->
                for (i in row.indices) {
                    if (row[i].label == KeyLabel.SHIFT)
                        row[i] = row[i].copy(
                            newType = KeyType.FUNCTION,
                            newCode = KeyCode.SHIFT,
                            newLabel = toggleLabel,
                        )
                }
            }
        }
        adjustBottomFunctionalRowAndBaseKeys(allFunctionalKeys, baseKeys)

        if (allFunctionalKeys.none { it.singleOrNull()?.isKeyPlaceholder() == true })
            // add a placeholder so splitAt does what we really want
            allFunctionalKeys.add(0, mutableListOf(TextKeyData(type = KeyType.PLACEHOLDER)))

        val (functionalKeysTop, functionalKeysBottom) = allFunctionalKeys.splitAt { it.singleOrNull()?.isKeyPlaceholder() == true }

        // offset for bottom, relevant for getting correct functional key rows
        val bottomIndexOffset = baseKeys.size - functionalKeysBottom.size

        val functionalKeys = mutableListOf<Pair<List<KeyParams>, List<KeyParams>>>()
        val baseKeyParams = baseKeys.mapIndexed { i, it ->
            val row: List<KeyData> = if (element.isAlphaOrSymbol && i == baseKeys.lastIndex - 1 && params.setTabletExtraKeys) {
                // add bottom row extra keys
                val tabletExtraKeys = params.mLocaleKeyboardInfos.getTabletExtraKeys(element)
                tabletExtraKeys.first + it + tabletExtraKeys.second
            } else {
                it
            }

            // build list of functional keys of same size as baseKeys
            val functionalKeysFromTop = functionalKeysTop.getOrNull(i) ?: emptyList()
            val functionalKeysFromBottom = functionalKeysBottom.getOrNull(i - bottomIndexOffset) ?: emptyList()
            functionalKeys.add(getFunctionalKeysBySide(functionalKeysFromTop, functionalKeysFromBottom))

            row.map { key ->
                val extraFlags = if (key.label.length > 2 && key.label.codePointCount(0, key.label.length) > 2 && !isEmoji(key.label))
                        Key.LABEL_FLAGS_AUTO_X_SCALE
                    else 0
                if (DebugFlags.DEBUG_ENABLED)
                    Log.v(TAG, "adding key ${key.label}, ${key.code}")
                key.toKeyParams(params, defaultLabelFlags or extraFlags)
            }
        }
        return setReasonableWidths(baseKeyParams, functionalKeys)
    }

    /** interprets key width -1, adjusts row size to nicely fit on screen, adds spacers if necessary */
    private fun setReasonableWidths(bassKeyParams: List<List<KeyParams>>, functionalKeys: List<Pair<List<KeyParams>, List<KeyParams>>>): ArrayList<ArrayList<KeyParams>> {
        val keysInRows = ArrayList<ArrayList<KeyParams>>()
        // expand width = -1 keys and make sure rows fit on screen, insert spacers if necessary
        bassKeyParams.forEachIndexed { i, keys ->
            val (functionalKeysLeft, functionalKeysRight) = functionalKeys[i]
            // sum up width, excluding -1 elements (put those in a separate list)
            val varWidthKeys = mutableListOf<KeyParams>()
            var totalWidth = 0f
            val allKeys = (functionalKeysLeft + keys + functionalKeysRight)
            allKeys.forEach {
                if (it.mWidth == -1f) varWidthKeys.add(it)
                else totalWidth += it.mWidth
            }

            // set width for varWidthKeys
            if (varWidthKeys.isNotEmpty()) {
                val width = if (totalWidth + varWidthKeys.size * params.mDefaultKeyWidth > 1)
                    params.mDefaultKeyWidth // never go below default width
                else (1f - totalWidth) / varWidthKeys.size // split remaining space evenly
                varWidthKeys.forEach { it.mWidth = width }

                // re-calculate total width
                totalWidth = allKeys.sumOf { it.mWidth }
            }

            // re-scale total width, or add spacers (or do nothing if totalWidth is near 1)
            if (totalWidth < 0.9999f) { // add spacers
                val spacerWidth = (1f - totalWidth) / 2
                val paramsRow = ArrayList<KeyParams>(functionalKeysLeft + KeyParams.newSpacer(params, spacerWidth) + keys +
                        KeyParams.newSpacer(params, spacerWidth) + functionalKeysRight)
                keysInRows.add(paramsRow)
            } else {
                if (totalWidth > 1.0001f) { // re-scale total width
                    val normalKeysWith = keys.sumOf { it.mWidth }
                    val functionalKeysWidth = totalWidth - normalKeysWith
                    val scaleFactor = (1f - functionalKeysWidth) / normalKeysWith
                    // re-scale normal  keys if factor is > 0.82, otherwise re-scale all keys
                    if (scaleFactor > 0.82f) keys.forEach { it.mWidth *= scaleFactor }
                    else allKeys.forEach { it.mWidth /= totalWidth }
                }
                keysInRows.add(ArrayList(allKeys))
            }
        }

        // adjust last normal row key widths to be aligned with row above, assuming a reasonably close-to-default alpha / symbol layout
        // like in original layouts, e.g. for nordic and swiss layouts
        val element = params.mId.element
        if (!element.takesFunctionalKeys || bassKeyParams.size < 3 || bassKeyParams.last().isNotEmpty())
            return keysInRows
        val lastNormalRow = bassKeyParams[bassKeyParams.lastIndex - 1]
        val rowAboveLast = bassKeyParams[bassKeyParams.lastIndex - 2]
        val lastNormalRowKeyWidth = lastNormalRow.first().mWidth
        val rowAboveLastNormalRowKeyWidth = rowAboveLast.first().mWidth
        if (lastNormalRowKeyWidth <= rowAboveLastNormalRowKeyWidth + 0.0001f // no need
            || lastNormalRowKeyWidth / rowAboveLastNormalRowKeyWidth > 1.1f // don't resize on large size difference
            || lastNormalRow.any { it.isSpacer } || rowAboveLast.any { it.isSpacer } // annoying to deal with, and probably no resize wanted anyway
            || lastNormalRow.any { it.mWidth != lastNormalRowKeyWidth } || rowAboveLast.any { it.mWidth != rowAboveLastNormalRowKeyWidth })
            return keysInRows
        val numberOfKeysInLast = lastNormalRow.count { it.mBackgroundType == Key.BACKGROUND_TYPE_NORMAL }
        val widthBefore = numberOfKeysInLast * lastNormalRowKeyWidth
        val widthAfter = numberOfKeysInLast * rowAboveLastNormalRowKeyWidth
        val spacerWidth = (widthBefore - widthAfter) / 2
        // resize keys
        lastNormalRow.forEach { if (it.mBackgroundType == Key.BACKGROUND_TYPE_NORMAL) it.mWidth = rowAboveLastNormalRowKeyWidth }
        // add spacers
        val lastNormalFullRow = keysInRows[keysInRows.lastIndex - 1]
        lastNormalFullRow.add(lastNormalFullRow.indexOfFirst { it == lastNormalRow.first() }, KeyParams.newSpacer(params, spacerWidth))
        lastNormalFullRow.add(lastNormalFullRow.indexOfLast { it == lastNormalRow.last() } + 1, KeyParams.newSpacer(params, spacerWidth))

        return keysInRows
    }

    /**
     *  adds / removes keys to the bottom row
     *  assumes a close-to-default bottom row consisting only of functional keys
     *  does nothing if not isAlphaOrSymbolKeyboard or assumptions not met
     *  adds an empty row to baseKeys, to have a baseKey row for the bottom functional row
     */
    private fun adjustBottomFunctionalRowAndBaseKeys(allFunctionalKeys: MutableList<MutableList<KeyData>>, baseKeys: MutableList<MutableList<KeyData>>) {
        val functionalKeysBottom = allFunctionalKeys.lastOrNull() ?: return
        if (!params.mId.element.takesFunctionalKeys || functionalKeysBottom.isEmpty() || functionalKeysBottom.any { it.isKeyPlaceholder() })
            return
        // replace comma / period if 2 keys in normal bottom row
        if (baseKeys.last().size == 2) {
            val newComma = baseKeys.last()[0]
            functionalKeysBottom.replaceFirst(
                { it.label == KeyLabel.COMMA || it.groupId == KeyData.GROUP_COMMA},
                // TT Style ဝ/္ and ရ/။ are plain letter keys: no inherited
                // comma/period popup sets (huge punctuation grid on long-press),
                // only the popups defined in the layout itself
                { newComma.copy(newGroupId = if (isMyanmarTtStyle) KeyData.GROUP_NO_DEFAULT_POPUP else 1, newType = newComma.type, newLabelFlags = it.labelFlags or newComma.labelFlags) }
            )
            val newPeriod = baseKeys.last()[1]
            functionalKeysBottom.replaceFirst(
                { it.label == KeyLabel.PERIOD || it.groupId == KeyData.GROUP_PERIOD},
                { newPeriod.copy(newGroupId = if (isMyanmarTtStyle) KeyData.GROUP_NO_DEFAULT_POPUP else 2, newType = newPeriod.type, newLabelFlags = it.labelFlags or newPeriod.labelFlags) }
            )
            baseKeys.removeAt(baseKeys.lastIndex)
        }
        // iPhone Layout: clean bottom row on alphabet & symbol layouts.
        // Myanmar TT Style keeps its own bottom row instead: ၁၂၃, ၊, ဝ,
        // space, ရ, return (the ဝ/ရ keys come from the layout's last row
        // above, shifted: ္/။, and ၊ stays in shift too); emoji/dpad and
        // the duplicate globe/language-switch key are dropped there (the
        // system globe already sits in the bar below the keyboard).
        if (isMyanmarTtStyle) {
            functionalKeysBottom.removeAll {
                it.label == KeyLabel.DPAD || it.label == "emoji" ||
                it.label == KeyLabel.LANGUAGE_SWITCH
            }
            // label the symbol key with Myanmar digits, keeping its code
            functionalKeysBottom.replaceFirst(
                { it.label == KeyLabel.SYMBOL_ALPHA },
                { it.copy(newType = KeyType.FUNCTION, newCode = KeyCode.SYMBOL_ALPHA, newLabel = "၁၂၃") }
            )
            // ၊ key sits in the bottom row (after ၁၂၃, before ဝ/္),
            // with no inherited popup keys of its own
            if (functionalKeysBottom.none { it.label == "၊" }) {
                val waIdx = functionalKeysBottom.indexOfFirst {
                    it.label == "ဝ" || it.label == "္" ||
                    it.label == KeyLabel.COMMA || it.groupId == KeyData.GROUP_COMMA
                }
                val spaceIdx = functionalKeysBottom.indexOfFirst { it.label == KeyLabel.SPACE }
                val insertIdx = when {
                    waIdx >= 0 -> waIdx
                    spaceIdx >= 0 -> spaceIdx
                    else -> -1
                }
                if (insertIdx >= 0)
                    functionalKeysBottom.add(insertIdx, TextKeyData(
                        label = "၊",
                        groupId = KeyData.GROUP_NO_DEFAULT_POPUP,
                    ))
            }
        } else if (isIphoneLayout && params.mId.element.isAlphaOrSymbol) {
            functionalKeysBottom.removeAll {
                it.label == KeyLabel.COMMA ||
                it.label == KeyLabel.PERIOD ||
                it.label == KeyLabel.LANGUAGE_SWITCH ||
                it.label == KeyLabel.DPAD ||
                it.label == "emoji"
            }
        }
        // add zwnj key next to space if necessary
        val spaceIndex = functionalKeysBottom.indexOfFirst { it.label == KeyLabel.SPACE && it.width <= 0 } // width could be 0 or -1
        if (spaceIndex >= 0) {
            if (params.mLocaleKeyboardInfos.hasZwnjKey && params.mId.element.isAlphabet) {
                functionalKeysBottom.add(spaceIndex + 1, TextKeyData(label = KeyLabel.ZWNJ))
            }
        }
        baseKeys.add(mutableListOf())
    }

    // ideally we would get all functional keys in a nice list of pairs from the start, but at least it works...
    private fun getFunctionalKeysBySide(functionalKeysFromTop: List<KeyData>, functionalKeysFromBottom: List<KeyData>): Pair<List<KeyParams>, List<KeyParams>> {
        val (functionalKeysFromTopLeft, functionalKeysFromTopRight) = functionalKeysFromTop.splitAt { it.isKeyPlaceholder() }
        val (functionalKeysFromBottomLeft, functionalKeysFromBottomRight) = functionalKeysFromBottom.splitAt { it.isKeyPlaceholder() }
        // functional keys from top rows are the outermost, if there are some in the same row
        functionalKeysFromTopLeft.addAll(functionalKeysFromBottomLeft)
        functionalKeysFromBottomRight.addAll(functionalKeysFromTopRight)
        val functionalKeysLeft = functionalKeysFromTopLeft.map { it.toKeyParams(params) }
        val functionalKeysRight = functionalKeysFromBottomRight.map { it.toKeyParams(params) }
        return functionalKeysLeft to functionalKeysRight
    }

    /**
     * iOS symbol pages. Row 3 sits between the functional #+=/?123 and delete
     * keys; its keys are widened to fill the row. For Myanmar, ။ and ၊ get
     * direct keys next to . and , (the iPhone bottom row drops comma/period,
     * so this keeps Myanmar punctuation one tap away), with . and , also on
     * their long-press popups. Locale popup keys (e.g. - -> – —) still apply
     * by label, and $$$ is the locale currency key as in the stock layouts.
     */
    private fun iosSymbolRows(element: KeyboardElement): MutableList<MutableList<KeyData>> {
        fun row(vararg labels: String): MutableList<KeyData> =
            labels.mapTo(mutableListOf()) { it.toTextKey() }
        val row3: MutableList<KeyData> = if (params.mId.locale.language == "my") {
            mutableListOf(
                ".".toTextKey(listOf("…")),
                ",".toTextKey(),
                "။".toTextKey(listOf(".", "…")),
                "၊".toTextKey(listOf(",")),
                "?".toTextKey(),
                "!".toTextKey(),
                "'".toTextKey(),
            )
        } else {
            listOf(".", ",", "?", "!", "'")
                .mapTo(mutableListOf()) { TextKeyData(label = it, width = 0.14f) }
        }
        return if (element == KeyboardElement.SYMBOLS) {
            mutableListOf(
                row("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                row("-", "/", ":", ";", "(", ")", "$$$", "&", "@", "\""),
                row3,
            )
        } else {
            mutableListOf(
                // * long-press also offers × (multiplication), which the iOS
                // symbol pages otherwise have no key for
                row("[", "]", "{", "}", "#", "%", "^").apply {
                    add("*".toTextKey(listOf("×")))
                    addAll(row("+", "="))
                },
                row("_", "\\", "|", "~", "<", ">", "$$$", "€", "£", "•"),
                row3,
            )
        }
    }

    private fun addNumberRowOrPopupKeys(baseKeys: MutableList<MutableList<KeyData>>, numberRow: MutableList<KeyData>) {
        if (!params.mId.numberRowEnabled && params.mId.numberRowInSymbols && params.mId.element == KeyboardElement.SYMBOLS) {
            // replace first symbols row with number row, but use the labels as popupKeys
            val numberRowCopy = numberRow.toMutableList()
            numberRowCopy.forEachIndexed { index, keyData -> keyData.popup.symbol = baseKeys[0].getOrNull(index)?.label }
            baseKeys[0] = numberRowCopy
        } else if (!params.mId.numberRowEnabled && params.mId.element.isAlphabet && !hasBuiltInNumbers()) {
            if (baseKeys[0].any { it.popup.main != null || !it.popup.relevant.isNullOrEmpty() } // first row of baseKeys has any layout popup key
                && params.mPopupKeyHintOrder.let {
                    val layout = it.indexOf(POPUP_KEYS_LAYOUT)
                    val number = it.indexOf(POPUP_KEYS_NUMBER)
                    layout != -1 && layout < number // layout before number label
                }
            ) {
                // remove number from labels, to avoid awkward mix of numbers and others caused by layout popup keys
                params.mPopupKeyHintOrder.remove(POPUP_KEYS_NUMBER)
            }
            // add number to the first row
            baseKeys.first().forEachIndexed { index, keyData -> keyData.popup.numberLabel = numberRow.getOrNull(index)?.label }
        }
    }

    private fun addSymbolPopupKeys(baseKeys: MutableList<MutableList<KeyData>>) {
        val layout = LayoutParser.parseLayout(LayoutType.SYMBOLS, params, context)
        layout.forEachIndexed { i, row ->
            val baseRow = baseKeys.getOrNull(i) ?: return@forEachIndexed
            row.forEachIndexed { j, key ->
                baseRow.getOrNull(j)?.popup?.symbol = key.label
            }
        }
    }

    private fun getNumberRow(): MutableList<KeyData> {
        val row = LayoutParser.parseLayout(LayoutType.NUMBER_ROW, params, context).first()
        val localizedNumbers = params.mLocaleKeyboardInfos.localizedNumberKeys
        if (localizedNumbers?.size != 10) return row
        if (Settings.getValues().mLocalizedNumberRow || params.mId.locale.language == "my") {
            // replace 0-9 with localized numbers, and move latin number into popup
            for (i in row.indices) {
                val key = row[i]
                val number = key.label.toIntOrNull() ?: continue
                when (number) {
                    0 -> row[i] = key.copy(newLabel = localizedNumbers[9], newCode = KeyCode.UNSPECIFIED, newPopup = SimplePopups(listOf(key.label)).merge(key.popup))
                    in 1..9 -> row[i] = key.copy(newLabel = localizedNumbers[number - 1], newCode = KeyCode.UNSPECIFIED, newPopup = SimplePopups(listOf(key.label)).merge(key.popup))
                }
            }
        } else {
            // add localized numbers to popups on 0-9
            for (i in row.indices) {
                val key = row[i]
                val number = key.label.toIntOrNull() ?: continue
                when (number) {
                    0 -> row[i] = key.copy(newPopup = SimplePopups(listOf(localizedNumbers[9])).merge(key.popup))
                    in 1..9 -> row[i] = key.copy(newPopup = SimplePopups(listOf(localizedNumbers[number - 1])).merge(key.popup))
                }
            }
        }
        return row
    }

    // some layouts have numbers hardcoded in the main layout (pcqwerty as keys, and others as popups)
    private fun hasBuiltInNumbers() = when (params.mId.subtype.mainLayoutName) {
        "pcqwerty" -> true
        "lao", "thai", "myanmar_gboard", "myanmar_gboard_4row", "myanmar_tt_style", "korean_sebeolsik_390", "korean_sebeolsik_final" -> params.mPopupKeyOrder.contains(POPUP_KEYS_LAYOUT)
        else -> false
    }

    companion object {
        private const val TAG = "KeyboardParser"
    }

}
