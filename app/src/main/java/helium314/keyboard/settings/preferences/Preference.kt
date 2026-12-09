// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.IconOrImage

@Composable
fun PreferenceCategory(
    title: String,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val subColor = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    Text(
        text = title.uppercase(),
        modifier = modifier.padding(top = 16.dp, start = 18.dp, end = 14.dp, bottom = 6.dp),
        color = subColor,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.7.sp
    )
}

@Composable
fun Preference(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    @DrawableRes icon: Int? = null,
    value: @Composable (RowScope.() -> Unit)? = null,
) {
    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color(0xFFFFFFFF) else Color(0xFF111114)
    val subColor = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .heightIn(min = 48.dp)
            .padding(vertical = 12.dp, horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null)
            IconOrImage(icon, name, 28)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = titleColor,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 20.sp
            )
            if (description != null) {
                CompositionLocalProvider(
                    LocalTextStyle provides MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                    LocalContentColor provides subColor
                ) {
                    Text(
                        text = description,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
        if (value != null) {
            CompositionLocalProvider(
                LocalTextStyle provides LocalTextStyle.current.copy(
                    textAlign = TextAlign.End,
                    hyphens = Hyphens.Auto,
                    fontSize = 14.sp
                ),
                LocalContentColor provides subColor
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(
                        space = 8.dp,
                        alignment = Alignment.End
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) { value() }
            }
        }
    }
}

@Preview
@Composable
private fun PreferencePreview() {
    Theme(previewDark) {
        Surface {
            Column {
                PreferenceCategory("Preference Category")
                Preference(name = "Preference", onClick = {})
                Preference(name = "Preference with icon", onClick = {}, icon = R.drawable.ic_settings_about)
                SwitchPreference(name = "SwitchPreference", key = "none", default = true)
                Preference(
                    name = "Preference",
                    onClick = {},
                    description = "Sample description text"
                ) {
                    Icon(painterResource(R.drawable.ic_arrow_left), null)
                }
            }
        }
    }
}
