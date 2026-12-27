package com.mohar.app.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * Tactile haptic feedback engine tuned for modern linear-motor Android phones (including Xiaomi/HyperOS).
 * Provides distinct physical sensations for light taps, keypad presses, confirmations, and dismissals.
 */
@Immutable
class MoharHaptics(
    private val view: View,
    private val vibrator: Vibrator?
) {
    /** Crisp subtle tick for chips, tabs, toggles, cards, and navigation. */
    fun tap() {
        val performed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            view.performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        if (!performed) {
            vibrateEffect(VibrationEffect.EFFECT_TICK, fallbackMs = 10L, amplitude = 55)
        }
    }

    /** Crisp mechanical keyclick for numeric keypad digits & FABs. */
    fun keypad() {
        val performed = view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (!performed) {
            vibrateEffect(VibrationEffect.EFFECT_CLICK, fallbackMs = 14L, amplitude = 85)
        }
    }

    /** Satisfying confirmation pulse for Approve, Save, Import, and Reconcile. */
    fun confirm() {
        val performed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        if (!performed) {
            vibrateEffect(VibrationEffect.EFFECT_HEAVY_CLICK, fallbackMs = 22L, amplitude = 120)
        }
    }

    /** Distinct double-tap feel for Delete, Clear, or Dismiss. */
    fun reject() {
        val performed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        if (!performed) {
            vibrateEffect(VibrationEffect.EFFECT_DOUBLE_CLICK, fallbackMs = 25L, amplitude = 110)
        }
    }

    private fun vibrateEffect(predefinedId: Int, fallbackMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                v.vibrate(VibrationEffect.createPredefined(predefinedId))
            } else {
                v.vibrate(VibrationEffect.createOneShot(fallbackMs, amplitude))
            }
        }
    }
}

@Composable
fun rememberMoharHaptics(): MoharHaptics {
    val view = LocalView.current
    val context = LocalContext.current
    return remember(view, context) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        MoharHaptics(view, vibrator)
    }
}
