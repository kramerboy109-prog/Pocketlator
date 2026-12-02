package com.winlator.cmod.pocketlator;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.winlator.cmod.container.Shortcut;

/**
 * All PocketLator setting keys in one place.
 * Global values live in the default SharedPreferences, per-game overrides in the shortcut's
 * [Extra Data] section. An empty/missing per-game value means "use the global value".
 */
public final class PocketPrefs {
    private PocketPrefs() {}

    // --- Global (SharedPreferences) ---
    /** Upstream global cursor speed (float, 1.0 = 100 %). Reused, not duplicated. */
    public static final String CURSOR_SPEED = "cursor_speed";
    public static final String CURSOR_Y_RATIO = "pl_cursor_y_ratio";          // int %, 100
    public static final String TOUCH_ACCEL = "pl_touch_accel";                // bool, true (upstream behaviour)
    public static final String STICK_ACCEL = "pl_stick_accel";                // bool, false (upstream behaviour)
    public static final String STICK_DEADZONE = "pl_stick_deadzone";          // int %, 0 = upstream deadzone only
    public static final String PRECISION_BUTTON = "pl_precision_button";      // int keycode, 0 = off
    public static final String PRECISION_FACTOR = "pl_precision_factor";      // int %, 35
    public static final String MENU_COMBO = "pl_menu_combo";                  // String, see PocketInput
    public static final String DEVICE_PRESET_ASKED = "pl_device_preset_asked";
    public static final String DEVICE_PRESET = "pl_device_preset";            // "" | "rp6"
    public static final String ACCENT_COLOR = "pl_accent_color";              // int ARGB, 0 = theme default
    public static final String CRASH_HINTS = "pl_crash_hints";                // bool, true
    public static final String TUNER_MEASURE_SECONDS = "pl_tuner_measure_seconds"; // int, 60

    // --- Per game (Shortcut extras) ---
    public static final String G_CURSOR_SENS = "plCursorSens";                // int % (absolute)
    public static final String G_CURSOR_Y_RATIO = "plCursorYRatio";
    public static final String G_TOUCH_ACCEL = "plTouchAccel";                // "1"/"0"
    public static final String G_STICK_ACCEL = "plStickAccel";
    public static final String G_STICK_DEADZONE = "plStickDeadzone";
    public static final String G_PRECISION_BUTTON = "plPrecisionButton";
    public static final String G_PRECISION_FACTOR = "plPrecisionFactor";
    public static final String G_TWEAK_PREFIX = "plTweak_";                   // plTweak_<id>=value
    public static final String G_PROFILE_NAME = "plProfileName";

    public static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    public static int globalInt(Context context, String key, int fallback) {
        try { return prefs(context).getInt(key, fallback); } catch (ClassCastException e) { return fallback; }
    }

    public static boolean globalBool(Context context, String key, boolean fallback) {
        try { return prefs(context).getBoolean(key, fallback); } catch (ClassCastException e) { return fallback; }
    }

    public static float globalCursorSpeed(Context context) {
        try { return prefs(context).getFloat(CURSOR_SPEED, 1.0f); } catch (ClassCastException e) { return 1.0f; }
    }

    /** Integer game value, or {@code fallback} if the game does not override it. */
    public static int gameInt(Shortcut shortcut, String key, int fallback) {
        if (shortcut == null) return fallback;
        String value = shortcut.getExtra(key, "");
        if (value.isEmpty()) return fallback;
        try { return Integer.parseInt(value.trim()); } catch (NumberFormatException e) { return fallback; }
    }

    public static boolean gameBool(Shortcut shortcut, String key, boolean fallback) {
        if (shortcut == null) return fallback;
        String value = shortcut.getExtra(key, "");
        if (value.isEmpty()) return fallback;
        return value.equals("1") || value.equalsIgnoreCase("true");
    }

    public static boolean gameHas(Shortcut shortcut, String key) {
        return shortcut != null && !shortcut.getExtra(key, "").isEmpty();
    }
}
