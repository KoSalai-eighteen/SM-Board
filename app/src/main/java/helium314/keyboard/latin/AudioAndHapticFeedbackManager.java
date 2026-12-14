/*
 * Copyright (C) 2012 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */

package helium314.keyboard.latin;

import android.content.Context;
import android.media.AudioManager;
import android.os.Vibrator;
import android.view.HapticFeedbackConstants;
import android.view.View;

import helium314.keyboard.event.HapticEvent;
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode;
import helium314.keyboard.latin.common.Constants;
import helium314.keyboard.latin.settings.SettingsValues;

/**
 * This class gathers audio feedback and haptic feedback functions.
 * <p>
 * It offers a consistent and simple interface that allows LatinIME to forget about the
 * complexity of settings and the like.
 */
public final class AudioAndHapticFeedbackManager {
    private Context mContext;
    private AudioManager mAudioManager;
    private Vibrator mVibrator;

    private SettingsValues mSettingsValues;
    private boolean mSoundOn;
    private boolean mDoNotDisturb;

    private static final AudioAndHapticFeedbackManager sInstance =
            new AudioAndHapticFeedbackManager();

    public static AudioAndHapticFeedbackManager getInstance() {
        return sInstance;
    }

    private AudioAndHapticFeedbackManager() {
        // Intentional empty constructor for singleton.
    }

    public static void init(final Context context) {
        sInstance.initInternal(context);
    }

    private void initInternal(final Context context) {
        mContext = context.getApplicationContext();
        mAudioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        mVibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        SMBoardFeedbackHelper.preloadActive(mContext);
    }

    public void performHapticAndAudioFeedback(
        final int code,
        final View viewToPerformHapticFeedbackOn,
        final HapticEvent hapticEvent
    ) {
        performKeyFeedback(code, viewToPerformHapticFeedbackOn, hapticEvent, hapticEvent == HapticEvent.KEY_REPEAT);
    }

    public void performKeyFeedback(
        final int code,
        final View view,
        final HapticEvent hapticEvent,
        final boolean isRepeat
    ) {
        final int cat = SMBoardFeedbackHelper.classifyKey(code, hapticEvent, isRepeat);
        performCategoryHaptic(cat, view, hapticEvent);
        performCategoryAudio(cat, code, hapticEvent);
    }

    public void performCategoryFeedback(final int category, final View view) {
        final HapticEvent ev = (category == SMBoardFeedbackHelper.CAT_LONG_PRESS)
                ? HapticEvent.KEY_LONG_PRESS
                : (category == SMBoardFeedbackHelper.CAT_SWIPE_DELETE ? HapticEvent.GESTURE_MOVE : HapticEvent.KEY_PRESS);
        performCategoryHaptic(category, view, ev);
        performCategoryAudio(category, KeyCode.NOT_SPECIFIED, ev);
    }

    private void performCategoryAudio(final int category, final int code, final HapticEvent hapticEvent) {
        if (mAudioManager == null || mSettingsValues == null || !mSettingsValues.mSoundOn || mDoNotDisturb) return;
        if (hapticEvent == HapticEvent.NO_HAPTICS) return;
        if (mAudioManager.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
        SMBoardFeedbackHelper.playSound(mContext, mAudioManager, category, code, mSettingsValues.mKeypressSoundVolume);
    }

    private void performCategoryHaptic(final int category, final View view, final HapticEvent hapticEvent) {
        if (mSettingsValues == null || !mSettingsValues.mVibrateOn || (mDoNotDisturb && !mSettingsValues.mVibrateInDndMode)) return;
        if (hapticEvent == HapticEvent.NO_HAPTICS) return;
        if (!SMBoardFeedbackHelper.shouldVibrate(mContext, category)) return;
        if (SMBoardTapticHelper.performIfEnabled(mContext, mVibrator, view, category, hapticEvent)) return;
        SMBoardFeedbackHelper.performVibration(mContext, mVibrator, view, hapticEvent, mSettingsValues.mKeypressVibrationDuration);
    }

    public boolean hasVibrator() {
        return mVibrator != null && mVibrator.hasVibrator();
    }

    public void vibrate(final long milliseconds) {
        if (mVibrator == null || milliseconds <= 0) {
            return;
        }
        mVibrator.vibrate(milliseconds);
    }

    private boolean reevaluateIfSoundIsOn() {
        if (mSettingsValues == null || !mSettingsValues.mSoundOn || mAudioManager == null || mDoNotDisturb) {
            return false;
        }
        return mAudioManager.getRingerMode() == AudioManager.RINGER_MODE_NORMAL;
    }

    public void performAudioFeedback(final int code, final HapticEvent hapticEvent) {
        // if mAudioManager is null, we can't play a sound anyway, so return
        if (mAudioManager == null) {
            return;
        }
        if (!mSoundOn) {
            return;
        }
        if (hapticEvent != HapticEvent.KEY_PRESS) {
            return;
        }
        final int sound = switch (code) {
            case KeyCode.DELETE -> AudioManager.FX_KEYPRESS_DELETE;
            case Constants.CODE_ENTER -> AudioManager.FX_KEYPRESS_RETURN;
            case Constants.CODE_SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR;
            default -> AudioManager.FX_KEYPRESS_STANDARD;
        };
        mAudioManager.playSoundEffect(sound, mSettingsValues.mKeypressSoundVolume);
    }

    public void performHapticFeedback(final View viewToPerformHapticFeedbackOn, final HapticEvent hapticEvent) {
        final int cat = SMBoardFeedbackHelper.classifyKey(KeyCode.NOT_SPECIFIED, hapticEvent, hapticEvent == HapticEvent.KEY_REPEAT);
        performCategoryHaptic(cat, viewToPerformHapticFeedbackOn, hapticEvent);
    }

    public void onSettingsChanged(final SettingsValues settingsValues) {
        mSettingsValues = settingsValues;
        mSoundOn = reevaluateIfSoundIsOn();
        SMBoardFeedbackHelper.invalidateCache();
        SMBoardFeedbackHelper.preloadActive(mContext);
    }

    public void onRingerModeChanged(boolean doNotDisturb) {
        mDoNotDisturb = doNotDisturb;
        mSoundOn = reevaluateIfSoundIsOn();
    }
}
