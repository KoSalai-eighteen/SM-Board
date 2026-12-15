// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
import helium314.keyboard.settings.screens.GradientSquircleIcon
import helium314.keyboard.settings.screens.SMBoardAmbientBackground
import helium314.keyboard.settings.screens.SMBoardCardContainer
import helium314.keyboard.settings.screens.SMBoardColors
import helium314.keyboard.settings.screens.SMBoardDimens
import helium314.keyboard.settings.screens.SMBoardGlyph
import helium314.keyboard.settings.screens.SMBoardGlyphIcon
import helium314.keyboard.settings.screens.SMBoardUiBridge
import helium314.keyboard.settings.screens.rememberSMBoardColors
import kotlinx.coroutines.delay

private const val STEP_ENABLE = 1
private const val STEP_SWITCH = 2
private const val STEP_CONFIGURE = 3
private const val STEP_DONE = 4

@Composable
fun WelcomeWizard(
    close: () -> Unit,
    finish: () -> Unit,
) {
    val ctx = LocalContext.current
    val imm = remember(ctx) {
        ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    }

    fun detectLiveStep(currentStep: Int): Int {
        val enabled = runCatching { UncachedInputMethodManagerUtils.isThisImeEnabled(ctx, imm) }.getOrDefault(false)
        if (!enabled) return STEP_ENABLE
        val active = runCatching { UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, imm) }.getOrDefault(false)
        if (!active) return STEP_SWITCH
        // Already default: skip Configure, go straight to Done (close via Start typing).
        return if (currentStep == STEP_CONFIGURE) STEP_CONFIGURE else STEP_DONE
    }

    var step by rememberSaveable { mutableIntStateOf(detectLiveStep(STEP_ENABLE)) }
    val focusTick by SettingsActivity.windowFocusTick.collectAsState()
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(ctx) {
        val owner = ctx as? LifecycleOwner
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                step = detectLiveStep(step)
            }
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose { owner?.lifecycle?.removeObserver(obs) }
    }

    LaunchedEffect(focusTick, resumeTick) {
        step = detectLiveStep(step)
    }

    // Smooth auto-advance immediately after user selects SM-Board in system picker
    LaunchedEffect(step) {
        if (step == STEP_ENABLE || step == STEP_SWITCH) {
            // Bounded polling (~15s); resume/focus hooks handle later returns.
            repeat(68) {
                delay(220)
                val next = detectLiveStep(step)
                if (next != step) {
                    step = next
                    return@LaunchedEffect
                }
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        step = detectLiveStep(step)
    }

    WelcomeWizardContent(
        step = step,
        onOpenImeSettings = {
            val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
            }
            runCatching { launcher.launch(intent) }
        },
        onShowInputMethodPicker = {
            runCatching { imm.showInputMethodPicker() }
        },
        onOpenSettings = close,
        onMarkDone = { step = STEP_DONE },
        onStartTyping = {
            SMBoardUiBridge.requestFocusTryBar = true
            close()
        },
    )
}

@Composable
private fun WelcomeWizardContent(
    step: Int,
    onOpenImeSettings: () -> Unit,
    onShowInputMethodPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onMarkDone: () -> Unit,
    onStartTyping: () -> Unit,
) {
    val colors = rememberSMBoardColors()

    SMBoardAmbientBackground(colors = colors) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))

                // 1. App Icon (72dp, radius 18dp, gradient #0A84FF -> #5E5CE6)
                GradientSquircleIcon(
                    glyph = SMBoardGlyph.KEYBOARD,
                    startColor = Color(0xFF0A84FF),
                    endColor = Color(0xFF5E5CE6),
                    size = 72.dp,
                    cornerRadius = 18.dp,
                )

                Spacer(Modifier.height(18.dp))

                // 2. Title & Subtitles
                Text(
                    text = "Set up SM-Board",
                    color = colors.title,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "English · မြန်မာ · Myanglish",
                    color = colors.subtitle,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Takes less than a minute",
                    color = colors.subtitle.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(26.dp))

                // 3. 3-Step Animated Progress Indicator
                SetupProgressSteps(step = step, colors = colors)

                Spacer(Modifier.height(24.dp))

                // 4. Step Card (20dp radius, 20dp padding)
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(250)) togetherWith fadeOut(animationSpec = tween(180))
                    },
                    label = "setup_step_card",
                ) { activeStep ->
                    SetupStepCard(step = activeStep, colors = colors)
                }

                Spacer(Modifier.height(18.dp))

                // 5. Primary Action Button (#0A84FF, 56dp min height, 16dp radius)
                val (primaryLabel, primaryGlyph, primaryAction) = when (step) {
                    STEP_ENABLE -> Triple("Open settings", SMBoardGlyph.SETTINGS_GEAR, onOpenImeSettings)
                    STEP_SWITCH -> Triple("Switch input methods", SMBoardGlyph.TARGET, onShowInputMethodPicker)
                    STEP_CONFIGURE -> Triple("Configure the keyboard", SMBoardGlyph.SLIDERS, onOpenSettings)
                    else -> Triple("Start typing", SMBoardGlyph.KEYBOARD, onStartTyping)
                }
                SetupPrimaryButton(
                    label = primaryLabel,
                    glyph = primaryGlyph,
                    colors = colors,
                    onClick = primaryAction,
                )

                Spacer(Modifier.height(14.dp))

                // 6. Secondary Card (distinct secondary hierarchy)
                if (step == STEP_CONFIGURE) {
                    SetupSecondaryCard(
                        glyph = SMBoardGlyph.CHECK,
                        gradStart = Color(0xFF30D158),
                        gradEnd = Color(0xFF16A34A),
                        title = "Finish setup",
                        subtitle = "Use default settings for now",
                        colors = colors,
                        onClick = onMarkDone,
                    )
                } else {
                    SetupSecondaryCard(
                        glyph = SMBoardGlyph.GLOBE,
                        gradStart = Color(0xFF0A84FF),
                        gradEnd = Color(0xFF005CE6),
                        title = "Configure the keyboard",
                        subtitle = "Languages, theme & typing",
                        colors = colors,
                        onClick = onOpenSettings,
                    )
                }

                Spacer(Modifier.height(20.dp))

                // 7. Privacy Note
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SMBoardGlyphIcon(
                        glyph = SMBoardGlyph.LOCK,
                        tint = colors.subtitle,
                        size = 14.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Private by design · Offline typing",
                        color = colors.subtitle,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SetupProgressSteps(step: Int, colors: SMBoardColors) {
    val line1Color by animateColorAsState(
        targetValue = if (step > STEP_ENABLE) colors.activeGreen else colors.separator,
        animationSpec = tween(250),
        label = "line1",
    )
    val line2Color by animateColorAsState(
        targetValue = if (step > STEP_SWITCH) colors.activeGreen else colors.separator,
        animationSpec = tween(250),
        label = "line2",
    )

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(0.5f))
            StepCircle(index = 1, currentStep = step, colors = colors)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(2.dp)
                    .background(line1Color),
            )
            StepCircle(index = 2, currentStep = step, colors = colors)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(2.dp)
                    .background(line2Color),
            )
            StepCircle(index = 3, currentStep = step, colors = colors)
            Spacer(Modifier.weight(0.5f))
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            StepLabel("Enable", active = step == STEP_ENABLE, colors = colors, modifier = Modifier.weight(1f))
            StepLabel("Switch", active = step == STEP_SWITCH, colors = colors, modifier = Modifier.weight(1f))
            StepLabel("Configure", active = step == STEP_CONFIGURE, colors = colors, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepCircle(index: Int, currentStep: Int, colors: SMBoardColors) {
    val isCompleted = currentStep > index
    val isCurrent = currentStep == index
    val bgColor by animateColorAsState(
        targetValue = when {
            isCompleted -> colors.activeGreen
            isCurrent -> colors.accentBlue
            else -> colors.stepInactiveBg
        },
        animationSpec = tween(250),
        label = "step_bg_$index",
    )
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        if (isCompleted) {
            SMBoardGlyphIcon(
                glyph = SMBoardGlyph.CHECK,
                tint = Color.White,
                size = 16.dp,
            )
        } else {
            Text(
                text = index.toString(),
                color = if (isCurrent) Color.White else colors.stepInactiveText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun StepLabel(
    text: String,
    active: Boolean,
    colors: SMBoardColors,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = if (active) colors.title else colors.subtitle,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
private fun SetupStepCard(step: Int, colors: SMBoardColors) {
    SMBoardCardContainer(
        colors = colors,
        cornerRadius = SMBoardDimens.stepCardRadius,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            if (step == STEP_DONE) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(colors.activeGreenBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(colors.activeGreen),
                            contentAlignment = Alignment.Center,
                        ) {
                            SMBoardGlyphIcon(
                                glyph = SMBoardGlyph.CHECK,
                                tint = Color.White,
                                size = 24.dp,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "You're all set",
                        color = colors.title,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "SM-Board is active and ready to use across all your apps.",
                        color = colors.subtitle,
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                val (eyebrow, heading, body) = when (step) {
                    STEP_ENABLE -> Triple(
                        "STEP 1 OF 3",
                        "Enable SM-Board",
                        "Turn on SM-Board in your system settings so it can appear as a keyboard option.",
                    )
                    STEP_SWITCH -> Triple(
                        "STEP 2 OF 3",
                        "Switch to SM-Board",
                        "Next, select “SM-Board” as your active text-input method.",
                    )
                    else -> Triple(
                        "STEP 3 OF 3",
                        "Make it yours",
                        "Choose your languages, theme and typing options.",
                    )
                }
                Text(
                    text = eyebrow,
                    color = colors.accentBlue,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = heading,
                    color = colors.title,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = body,
                    color = colors.subtitle,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                )
                Spacer(Modifier.height(16.dp))
                MiniKeyboardPreview(colors = colors)
            }
        }
    }
}

@Composable
private fun MiniKeyboardPreview(colors: SMBoardColors) {
    val keys = remember { listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .clip(RoundedCornerShape(14.dp))
            .background(colors.miniKbBg)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (k in keys) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.miniKeyBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = k,
                        color = colors.miniKeyText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.56f)
                .heightIn(min = 24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.miniKeyBg)
                .padding(horizontal = 10.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "EN · မြန်မာ",
                color = colors.subtitle,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun SetupPrimaryButton(
    label: String,
    glyph: SMBoardGlyph,
    colors: SMBoardColors,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SMBoardDimens.primaryButtonHeight)
            .clip(shape)
            .background(if (pressed) colors.accentBlue.copy(alpha = 0.84f) else colors.accentBlue)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SMBoardGlyphIcon(
            glyph = glyph,
            tint = Color.White,
            size = 19.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SetupSecondaryCard(
    glyph: SMBoardGlyph,
    gradStart: Color,
    gradEnd: Color,
    title: String,
    subtitle: String,
    colors: SMBoardColors,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    SMBoardCardContainer(
        colors = colors,
        cornerRadius = SMBoardDimens.cardRadius,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .background(if (pressed) colors.pressHighlight else Color.Transparent)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GradientSquircleIcon(
                glyph = glyph,
                startColor = gradStart,
                endColor = gradEnd,
                size = 40.dp,
                cornerRadius = 10.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.title,
                    fontSize = 17.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Normal,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.subtitle,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            SMBoardGlyphIcon(
                glyph = SMBoardGlyph.CHEVRON_RIGHT,
                tint = colors.chevron,
                size = 14.dp,
            )
        }
    }
}

@Preview(name = "Setup Dark - Step 2", widthDp = 390, heightDp = 844)
@Composable
private fun PreviewSetupDarkStep2() {
    Theme(dark = true) { Surface { WelcomeWizardContent(STEP_SWITCH, {}, {}, {}, {}, {}) } }
}

@Preview(name = "Setup Light - Step 2", widthDp = 390, heightDp = 844)
@Composable
private fun PreviewSetupLightStep2() {
    Theme(dark = false) { Surface { WelcomeWizardContent(STEP_SWITCH, {}, {}, {}, {}, {}) } }
}

@Preview(name = "Setup Step 1", widthDp = 360, heightDp = 800)
@Composable
private fun PreviewSetupStep1() {
    Theme(dark = true) { Surface { WelcomeWizardContent(STEP_ENABLE, {}, {}, {}, {}, {}) } }
}

@Preview(name = "Setup Step 3", widthDp = 360, heightDp = 800)
@Composable
private fun PreviewSetupStep3() {
    Theme(dark = true) { Surface { WelcomeWizardContent(STEP_CONFIGURE, {}, {}, {}, {}, {}) } }
}

@Preview(name = "Setup Done - Font 1.3x", widthDp = 360, heightDp = 800, fontScale = 1.3f)
@Composable
private fun PreviewSetupDoneLargeFont() {
    Theme(dark = false) { Surface { WelcomeWizardContent(STEP_DONE, {}, {}, {}, {}, {}) } }
}
