// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

object SMBoardAppIconHelper {
    const val ICON_DEFAULT = "default"
    const val ICON_OBSIDIAN = "obsidian"
    const val ICON_GLASS = "glass"
    const val ICON_EMERALD = "emerald"
    const val ICON_CHRISTMAS = "christmas"

    private val ALIASES = listOf(
        ICON_DEFAULT to "helium314.keyboard.settings.LauncherDefault",
        ICON_OBSIDIAN to "helium314.keyboard.settings.LauncherObsidian",
        ICON_GLASS to "helium314.keyboard.settings.LauncherGlass",
        ICON_EMERALD to "helium314.keyboard.settings.LauncherEmerald",
        ICON_CHRISTMAS to "helium314.keyboard.settings.LauncherChristmas",
    )

    fun currentIcon(ctx: Context): String =
        ctx.prefs().getString(Settings.PREF_APP_ICON, Defaults.PREF_APP_ICON) ?: ICON_DEFAULT

    fun applyIcon(ctx: Context, iconId: String) {
        val targetAlias = ALIASES.firstOrNull { it.first == iconId }?.second ?: return
        val pm = ctx.packageManager
        val pkg = ctx.packageName
        runCatching {
            // Enable new alias FIRST so launcher always sees an active icon
            pm.setComponentEnabledSetting(
                ComponentName(pkg, targetAlias),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            ALIASES.forEach { (id, cls) ->
                if (id != iconId) {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, cls),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
            ctx.prefs().edit { putString(Settings.PREF_APP_ICON, iconId) }
            Toast.makeText(ctx, "App icon updated", Toast.LENGTH_SHORT).show()
        }
    }
}
