package com.winlator.cmod.pocketlator.ui

import android.view.KeyEvent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableIntStateOf

/**
 * Base for PocketLator screens: makes them fully usable with the RP6 controller.
 * A = select, B = back, L1/R1 = previous/next tab. D-pad and sticks move the focus (Android default).
 */
abstract class PocketBaseActivity : AppCompatActivity() {
    val tabIndex = mutableIntStateOf(0)
    open val tabCount: Int get() = 1

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> return super.dispatchKeyEvent(
                KeyEvent(event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_DPAD_CENTER, event.repeatCount))
            KeyEvent.KEYCODE_BUTTON_B -> {
                if (event.action == KeyEvent.ACTION_UP) onBackPressedDispatcher.onBackPressed()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> {
                if (event.action == KeyEvent.ACTION_DOWN && tabCount > 1) {
                    val d = if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1) -1 else 1
                    tabIndex.intValue = (tabIndex.intValue + d + tabCount) % tabCount
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
