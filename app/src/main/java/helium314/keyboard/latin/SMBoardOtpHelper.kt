// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

object SMBoardOtpHelper {
    private val PURE_OTP_REGEX = Regex("^\d{4,8}$")
    private val SPLIT_6_REGEX = Regex("^(\d{3})[-\s](\d{3})$")
    private val G_CODE_REGEX = Regex("(?i)\bG[-\s]?(\d{4,8})\b")
    private val KEYWORD_REGEX = Regex(
        "(?i)(otp|verification|verify|code|passcode|pin|auth|login|confirm|security|one[-\s]?time|2fa|รหัส|ยืนยัน|ကုဒ်|လျှို့ဝှက်|အတည်ပြု)"
    )
    private val CANDIDATE_REGEX = Regex("(?<![\d.,+$฿€£¥])(\d{4,8}|\d{3}-\d{3})(?![\d.,%฿:])")

    fun isEnabled(ctx: Context): Boolean =
        ctx.prefs().getBoolean(Settings.PREF_SMART_OTP_CHIP, Defaults.PREF_SMART_OTP_CHIP)

    fun extractOtp(raw: String?): String? {
        if (raw.isNullOrBlank() || raw.length > 500) return null
        val trimmed = raw.trim()
        if (PURE_OTP_REGEX.matches(trimmed)) return trimmed
        SPLIT_6_REGEX.matchEntire(trimmed)?.let {
            return it.groupValues[1] + it.groupValues[2]
        }
        G_CODE_REGEX.find(trimmed)?.let {
            return it.groupValues[1]
        }
        if (!KEYWORD_REGEX.containsMatchIn(trimmed)) return null

        val candidates = CANDIDATE_REGEX.findAll(trimmed)
            .map { it.groupValues[1].replace("-", "") }
            .filter { it.length in 4..8 }
            .toList()
        if (candidates.isEmpty()) return null
        // Prefer 6-digit OTPs, then 5/4/7/8-digit
        return candidates.firstOrNull { it.length == 6 }
            ?: candidates.firstOrNull { it.length == 4 || it.length == 5 }
            ?: candidates.first()
    }
}
