// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.text.method.LinkMovementMethod
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.net.toUri
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.DebugSettings
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.utils.IntentUtils
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.SpannableStringUtils
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsContainer
import helium314.keyboard.settings.SettingsWithoutKey
import helium314.keyboard.settings.painterResourceCompat
import helium314.keyboard.settings.preferences.Preference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// SM-Board's own project links (Links.* still points at upstream HeliBoard).
private const val SM_BOARD_GITHUB = "https://github.com/KoSalai-eighteen/SM-Board"
private const val SM_BOARD_LICENSE = "$SM_BOARD_GITHUB/blob/main/LICENSE"
private const val SM_BOARD_README = "$SM_BOARD_GITHUB#readme"
private const val SM_BOARD_ISSUES = "$SM_BOARD_GITHUB/issues"

private fun openAboutLink(context: Context, url: String) {
    val intent = Intent()
    intent.data = url.toUri()
    intent.action = Intent.ACTION_VIEW
    context.startActivity(intent)
}

@Composable
fun AboutScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val colors = rememberSMBoardColors()
    var versionTapCount by rememberSaveable { mutableIntStateOf(0) }

    val scope = rememberCoroutineScope()
    val saveLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            ctx.getActivity()?.contentResolver?.openOutputStream(uri)?.use { os ->
                os.writer().use { writer ->
                    val logcat = Runtime.getRuntime().exec("logcat -d -b all *:W").inputStream.use { it.reader().readText() }
                    val internal = Log.getLog().joinToString("\n")
                    writer.write(logcat + "\n\n" + internal)
                }
            }
        }
    }

    SMBoardAmbientBackground(colors = colors) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SMBoardDimens.screenHorizontal),
        ) {
            Spacer(Modifier.height(6.dp))

            // iOS back chevron, matching SearchSettingsScreen / AppearanceScreen.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClickBack),
                contentAlignment = Alignment.CenterStart,
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.65f, size.height * 0.14f)
                        lineTo(size.width * 0.25f, size.height * 0.50f)
                        lineTo(size.width * 0.65f, size.height * 0.86f)
                    }
                    drawPath(
                        path = path,
                        color = colors.accentBlue,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            // iOS large title
            Text(
                text = stringResource(R.string.settings_screen_about),
                color = colors.title,
                fontSize = 34.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = SMBoardInterFontFamily,
                letterSpacing = (-0.6).sp,
                modifier = Modifier.padding(start = 2.dp, bottom = 18.dp),
            )

            // App header
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val iconShape = RoundedCornerShape(22.dp)
                Image(
                    // painterResourceCompat: plain painterResource can't load the adaptive-icon XML.
                    painter = painterResourceCompat(R.mipmap.ic_launcher_round, sizeDp = 88),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(88.dp)
                        .shadow(
                            elevation = 12.dp,
                            shape = iconShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.10f),
                            spotColor = Color.Black.copy(alpha = 0.14f),
                        )
                        .clip(iconShape)
                        .border(
                            0.5.dp,
                            if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                            iconShape,
                        ),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "SM-Board",
                    color = colors.title,
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SMBoardInterFontFamily,
                    letterSpacing = (-0.4).sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME}",
                    color = colors.subtitle,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontFamily = SMBoardInterFontFamily,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "English · မြန်မာ · Myanglish keyboard — typing stays on your phone; cloud features only when you use them.",
                    color = colors.subtitle,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontFamily = SMBoardInterFontFamily,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }

            Spacer(Modifier.height(SMBoardDimens.sectionSpacing))

            SectionCard(title = "App", colors = colors) {
                AboutRow(
                    glyph = SMBoardGlyph.INFO,
                    gradientStart = Color(0xFF64D2FF),
                    gradientEnd = Color(0xFF0A84FF),
                    title = "Version",
                    subtitle = null,
                    trailingText = BuildConfig.VERSION_NAME,
                    showChevron = false,
                    colors = colors,
                    showDivider = true,
                    onClick = {
                        val prefs = ctx.prefs()
                        if (prefs.getBoolean(DebugSettings.PREF_SHOW_DEBUG_SETTINGS, Defaults.PREF_SHOW_DEBUG_SETTINGS) || BuildConfig.DEBUG)
                            return@AboutRow
                        versionTapCount++
                        if (versionTapCount < 5) return@AboutRow
                        prefs.edit { putBoolean(DebugSettings.PREF_SHOW_DEBUG_SETTINGS, true) }
                        Toast.makeText(ctx, R.string.prefs_debug_settings_enabled, Toast.LENGTH_LONG).show()
                    },
                )
                AboutRow(
                    glyph = SMBoardGlyph.LOCK,
                    gradientStart = Color(0xFF30D158),
                    gradientEnd = Color(0xFF16A34A),
                    title = "Open-source license",
                    subtitle = "GNU General Public License v3.0",
                    colors = colors,
                    showDivider = true,
                    onClick = { openAboutLink(ctx, SM_BOARD_LICENSE) },
                )
                AboutRow(
                    glyph = SMBoardGlyph.SEARCH,
                    gradientStart = Color(0xFFBF5AF2),
                    gradientEnd = Color(0xFF8944AB),
                    title = "Hidden features",
                    subtitle = "Features that may go unnoticed",
                    colors = colors,
                    showDivider = false,
                    onClick = {
                        // Compose dialogs are in a rather sad state. They don't understand HTML, and don't scroll without customization.
                        // this should be re-done in compose, but... bah
                        val link = ("<a href=\"https://developer.android.com/reference/android/content/Context#createDeviceProtectedStorageContext()\">"
                                + ctx.getString(R.string.hidden_features_text) + "</a>")
                        val message = ctx.getString(R.string.hidden_features_message, link)
                        val dialogMessage = SpannableStringUtils.fromHtml(message)
                        val builder = AlertDialog.Builder(ctx)
                            .setIcon(R.drawable.ic_settings_about_hidden_features)
                            .setTitle(R.string.hidden_features_title)
                            .setMessage(dialogMessage)
                            .setPositiveButton(R.string.dialog_close, null)
                            .create()
                        builder.show()
                        (builder.findViewById<View>(android.R.id.message) as TextView).movementMethod = LinkMovementMethod.getInstance()
                    },
                )
            }

            Spacer(Modifier.height(SMBoardDimens.sectionSpacing))

            SectionCard(title = "Project", colors = colors) {
                AboutRow(
                    glyph = SMBoardGlyph.CODE,
                    gradientStart = Color(0xFF48484A),
                    gradientEnd = Color(0xFF1C1C1E),
                    title = "GitHub",
                    subtitle = "KoSalai-eighteen/SM-Board",
                    colors = colors,
                    showDivider = true,
                    onClick = { openAboutLink(ctx, SM_BOARD_GITHUB) },
                )
                AboutRow(
                    glyph = SMBoardGlyph.GLOBE,
                    gradientStart = Color(0xFF32ADE6),
                    gradientEnd = Color(0xFF008CD2),
                    title = "Wiki / README",
                    subtitle = "Guides and documentation",
                    colors = colors,
                    showDivider = true,
                    onClick = { openAboutLink(ctx, SM_BOARD_README) },
                )
                AboutRow(
                    glyph = SMBoardGlyph.SQUIGGLE,
                    gradientStart = Color(0xFFFF9F0A),
                    gradientEnd = Color(0xFFFF7800),
                    title = "Community & Issues",
                    subtitle = "Report bugs · Request features",
                    colors = colors,
                    showDivider = false,
                    onClick = { openAboutLink(ctx, SM_BOARD_ISSUES) },
                )
            }

            Spacer(Modifier.height(SMBoardDimens.sectionSpacing))

            SectionCard(title = "Support", colors = colors) {
                AboutRow(
                    glyph = SMBoardGlyph.TEXT_CHECK,
                    gradientStart = Color(0xFF8E8E93),
                    gradientEnd = Color(0xFF636366),
                    title = "Save log",
                    subtitle = "Export a log file for bug reports",
                    colors = colors,
                    showDivider = false,
                    onClick = {
                        val date = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Calendar.getInstance().time)
                        val intent = IntentUtils.getResolvableTypeIntent(ctx, "text/plain")
                            .setAction(Intent.ACTION_CREATE_DOCUMENT)
                            .putExtra(
                                Intent.EXTRA_TITLE,
                                ctx.getString(R.string.english_ime_name)
                                    .replace(" ", "_") + "_log_$date.txt"
                            )
                        saveLogLauncher.launch(intent)
                    },
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = "Based on HeliBoard / AOSP keyboard · GPL-3.0",
                color = colors.subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = SMBoardInterFontFamily,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** iOS grouped-list row matching [SettingsRow], with optional trailing value / chevron. */
@Composable
private fun AboutRow(
    glyph: SMBoardGlyph,
    gradientStart: Color,
    gradientEnd: Color,
    title: String,
    subtitle: String?,
    colors: SMBoardColors,
    onClick: () -> Unit,
    trailingText: String? = null,
    showChevron: Boolean = true,
    showDivider: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SMBoardDimens.rowMinHeight)
                .background(if (pressed) colors.pressHighlight else Color.Transparent)
                .semantics(mergeDescendants = true) {
                    contentDescription = listOfNotNull(title, subtitle, trailingText).joinToString(", ")
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(
                    horizontal = SMBoardDimens.rowHorizontalPadding,
                    vertical = SMBoardDimens.rowVerticalPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GradientSquircleIcon(
                glyph = glyph,
                startColor = gradientStart,
                endColor = gradientEnd,
                size = SMBoardDimens.rowIconSize,
                cornerRadius = SMBoardDimens.rowIconRadius,
            )
            Spacer(Modifier.width(SMBoardDimens.iconTextGap))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title,
                    color = colors.title,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Normal,
                    fontFamily = SMBoardInterFontFamily,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        color = colors.subtitle,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = SMBoardInterFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 1.dp),
                    )
                }
            }
            if (!trailingText.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = trailingText,
                    color = colors.subtitle,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontFamily = SMBoardInterFontFamily,
                    maxLines = 1,
                )
            }
            if (showChevron) {
                Spacer(Modifier.width(8.dp))
                SMBoardGlyphIcon(
                    glyph = SMBoardGlyph.CHEVRON_RIGHT,
                    tint = colors.chevron,
                    size = 14.dp,
                )
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = SMBoardDimens.separatorStartInset,
                        end = SMBoardDimens.separatorEndInset,
                    )
                    .height(SMBoardDimens.separatorThickness)
                    .background(colors.separator),
            )
        }
    }
}

fun createAboutSettings(context: Context) = listOf(
    Setting(context, SettingsWithoutKey.APP, R.string.english_ime_name, R.string.app_slogan) {
        Preference(
            name = it.title,
            description = it.description,
            onClick = { },
            icon = R.mipmap.ic_launcher_round
        )
    },
    Setting(context, SettingsWithoutKey.VERSION, R.string.version) {
        var count by rememberSaveable { mutableIntStateOf(0) }
        val ctx = LocalContext.current
        val prefs = ctx.prefs()
        Preference(
            name = it.title,
            description = stringResource(R.string.version_text, BuildConfig.VERSION_NAME),
            onClick = {
                if (prefs.getBoolean(DebugSettings.PREF_SHOW_DEBUG_SETTINGS, Defaults.PREF_SHOW_DEBUG_SETTINGS) || BuildConfig.DEBUG)
                    return@Preference
                count++
                if (count < 5) return@Preference
                prefs.edit { putBoolean(DebugSettings.PREF_SHOW_DEBUG_SETTINGS, true) }
                Toast.makeText(ctx, R.string.prefs_debug_settings_enabled, Toast.LENGTH_LONG).show()
            },
            icon = R.drawable.ic_settings_about_version
        )
    },
    Setting(context, SettingsWithoutKey.LICENSE, R.string.license, R.string.gnu_gpl) {
        val ctx = LocalContext.current
        Preference(
            name = it.title,
            description = it.description,
            onClick = {
                val intent = Intent()
                intent.data = "https://github.com/KoSalai-eighteen/SM-Board/blob/main/LICENSE".toUri()
                intent.action = Intent.ACTION_VIEW
                ctx.startActivity(intent)
            },
            icon = R.drawable.ic_settings_about_license
        )
    },
    Setting(context, SettingsWithoutKey.HIDDEN_FEATURES, R.string.hidden_features_title, R.string.hidden_features_summary) {
        val ctx = LocalContext.current
        Preference(
            name = it.title,
            description = it.description,
            onClick = {
                // Compose dialogs are in a rather sad state. They don't understand HTML, and don't scroll without customization.
                // this should be re-done in compose, but... bah
                val link = ("<a href=\"https://developer.android.com/reference/android/content/Context#createDeviceProtectedStorageContext()\">"
                        + ctx.getString(R.string.hidden_features_text) + "</a>")
                val message = ctx.getString(R.string.hidden_features_message, link)
                val dialogMessage = SpannableStringUtils.fromHtml(message)
                val builder = AlertDialog.Builder(ctx)
                    .setIcon(R.drawable.ic_settings_about_hidden_features)
                    .setTitle(R.string.hidden_features_title)
                    .setMessage(dialogMessage)
                    .setPositiveButton(R.string.dialog_close, null)
                    .create()
                builder.show()
                (builder.findViewById<View>(android.R.id.message) as TextView).movementMethod = LinkMovementMethod.getInstance()
            },
            icon = R.drawable.ic_settings_about_hidden_features
        )
    },
    Setting(context, SettingsWithoutKey.GITHUB_WIKI, R.string.about_wiki_link, R.string.about_wiki_link_description) {
        val ctx = LocalContext.current
        Preference(
            name = it.title,
            description = it.description,
            onClick = {
                val intent = Intent()
                intent.data = "https://github.com/KoSalai-eighteen/SM-Board#readme".toUri()
                intent.action = Intent.ACTION_VIEW
                ctx.startActivity(intent)
            },
            icon = R.drawable.ic_settings_about_wiki
        )
    },
    Setting(context, SettingsWithoutKey.COMMUNITY_LINKS, R.string.about_community_links, R.string.about_community_links_description) {
        val ctx = LocalContext.current
        Preference(
            name = it.title,
            description = it.description,
            onClick = {
                val intent = Intent()
                intent.data = "https://github.com/KoSalai-eighteen/SM-Board/issues".toUri()
                intent.action = Intent.ACTION_VIEW
                ctx.startActivity(intent)
            },
            icon = R.drawable.ic_settings_about_community
        )
     },
    Setting(context, SettingsWithoutKey.GITHUB, R.string.about_github_link) {
        val ctx = LocalContext.current
        Preference(
            name = it.title,
            description = it.description,
            onClick = {
                val intent = Intent()
                intent.data = "https://github.com/KoSalai-eighteen/SM-Board".toUri()
                intent.action = Intent.ACTION_VIEW
                ctx.startActivity(intent)
            },
            icon = R.drawable.ic_settings_about_github
        )
    },
    Setting(context, SettingsWithoutKey.SAVE_LOG, R.string.save_log) { setting ->
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
            val uri = result.data?.data ?: return@rememberLauncherForActivityResult
            scope.launch(Dispatchers.IO) {
                ctx.getActivity()?.contentResolver?.openOutputStream(uri)?.use { os ->
                    os.writer().use { writer ->
                        val logcat = Runtime.getRuntime().exec("logcat -d -b all *:W").inputStream.use { it.reader().readText() }
                        val internal = Log.getLog().joinToString("\n")
                        writer.write(logcat + "\n\n" + internal)
                    }
                }
            }
        }
        Preference(
            name = setting.title,
            description = setting.description,
            onClick = {
                val date = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Calendar.getInstance().time)
                val intent = IntentUtils.getResolvableTypeIntent(ctx, "text/plain")
                    .setAction(Intent.ACTION_CREATE_DOCUMENT)
                    .putExtra(
                        Intent.EXTRA_TITLE,
                        ctx.getString(R.string.english_ime_name)
                            .replace(" ", "_") + "_log_$date.txt"
                    )
                launcher.launch(intent)
            },
            icon = R.drawable.ic_settings_about_log
        )
    },
)

@Preview
@Composable
private fun Preview() {
    SettingsActivity.settingsContainer = SettingsContainer(LocalContext.current)
    Theme(previewDark) {
        Surface {
            AboutScreen {  }
        }
    }
}
