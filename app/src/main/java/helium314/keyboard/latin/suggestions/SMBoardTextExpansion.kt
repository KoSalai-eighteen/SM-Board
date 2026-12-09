// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.json.JSONObject

object SMBoardTextExpansion {
    @Volatile private var cache: Map<String, String>? = null
    @Volatile private var cachedRaw: String? = null

    @JvmStatic
    fun isEnabled(ctx: Context): Boolean =
        ctx.prefs().getBoolean(Settings.PREF_TEXT_EXPANSION_ENABLED, Defaults.PREF_TEXT_EXPANSION_ENABLED)

    private fun loadMap(ctx: Context): Map<String, String> {
        val raw = ctx.prefs().getString(Settings.PREF_TEXT_EXPANSION_DATA, "") ?: ""
        val existing = cache
        if (existing != null && raw == cachedRaw) return existing
        val out = LinkedHashMap<String, String>()
        if (raw.isNotBlank()) {
            runCatching {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k, "")
                    if (k.length >= 2 && v.isNotEmpty()) {
                        out[k] = v
                    }
                }
            }
        }
        cachedRaw = raw
        cache = out
        return out
    }

    private fun saveMap(ctx: Context, map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        val raw = obj.toString()
        ctx.prefs().edit { putString(Settings.PREF_TEXT_EXPANSION_DATA, raw) }
        cachedRaw = raw
        cache = LinkedHashMap(map)
    }

    fun getAll(ctx: Context): List<Pair<String, String>> =
        loadMap(ctx).entries.map { it.key to it.value }.sortedBy { it.first.lowercase() }

    fun addOrUpdate(ctx: Context, triggerRaw: String, expansionRaw: String): Boolean {
        val trigger = triggerRaw.trim()
        val expansion = expansionRaw.trim()
        if (trigger.length < 2 || trigger.any { it.isWhitespace() } || expansion.isEmpty()) return false
        val updated = LinkedHashMap(loadMap(ctx))
        updated[trigger] = expansion
        saveMap(ctx, updated)
        return true
    }

    fun remove(ctx: Context, trigger: String) {
        val updated = LinkedHashMap(loadMap(ctx))
        if (updated.remove(trigger) != null) {
            saveMap(ctx, updated)
        }
    }

    @JvmStatic
    fun findMatch(ctx: Context, textBeforeCursor: CharSequence?): Pair<Int, String>? {
        if (!isEnabled(ctx)) return null
        if (textBeforeCursor.isNullOrEmpty()) return null
        val map = loadMap(ctx)
        if (map.isEmpty()) return null

        val str = textBeforeCursor.toString()
        var bestLen = 0
        var bestExpansion: String? = null

        for ((trigger, expansion) in map) {
            val tLen = trigger.length
            if (tLen <= bestLen || str.length < tLen) continue
            val start = str.length - tLen
            if (start > 0 && !str[start - 1].isWhitespace()) continue
            val tail = str.substring(start)
            if (tail.equals(trigger, ignoreCase = true)) {
                bestLen = tLen
                bestExpansion = expansion
            }
        }
        return if (bestExpansion != null) Pair(bestLen, bestExpansion) else null
    }
}
