package com.winlator.cmod.pocketlator;

import android.content.Context;
import android.view.KeyEvent;

import com.winlator.cmod.container.Shortcut;
import com.winlator.cmod.math.Mathf;

/**
 * PocketLator cursor sensitivity (Phase 1).
 *
 * Upstream already has a global cursor speed (Settings) and a per-controls-profile speed.
 * This class adds, on top of that and without changing the defaults:
 *  - per-game sensitivity (replaces the global value for that game),
 *  - separate Y ratio,
 *  - acceleration switches for touchpad and stick,
 *  - radial deadzone for "stick as mouse",
 *  - precision mode (hold a button for a slower cursor),
 *  - sub-pixel accumulation so slow stick movements are not lost.
 * Values are read live, so the in-game quick menu applies them immediately.
 */
public final class CursorTuning {
    private CursorTuning() {}

    // Live values.
    private static volatile float globalSpeed = 1f;    // upstream global cursor_speed
    private static volatile float speed = 1f;          // effective speed (game override or global)
    private static volatile float yRatio = 1f;
    private static volatile boolean touchAccel = true;
    private static volatile boolean stickAccel = false;
    private static volatile float stickDeadzone = 0f;
    private static volatile int precisionButton = 0;
    private static volatile float precisionFactor = 0.35f;
    private static volatile boolean precisionHeld = false;

    private static float stickRemX, stickRemY;
    private static float touchRemX, touchRemY;

    /** Loads global values and the game's overrides. Call when a session starts. */
    public static void load(Context context, Shortcut shortcut) {
        globalSpeed = PocketPrefs.globalCursorSpeed(context);
        int globalPercent = Math.round(globalSpeed * 100f);
        speed = PocketPrefs.gameInt(shortcut, PocketPrefs.G_CURSOR_SENS, globalPercent) / 100f;
        yRatio = PocketPrefs.gameInt(shortcut, PocketPrefs.G_CURSOR_Y_RATIO,
                PocketPrefs.globalInt(context, PocketPrefs.CURSOR_Y_RATIO, 100)) / 100f;
        touchAccel = PocketPrefs.gameBool(shortcut, PocketPrefs.G_TOUCH_ACCEL,
                PocketPrefs.globalBool(context, PocketPrefs.TOUCH_ACCEL, true));
        stickAccel = PocketPrefs.gameBool(shortcut, PocketPrefs.G_STICK_ACCEL,
                PocketPrefs.globalBool(context, PocketPrefs.STICK_ACCEL, false));
        stickDeadzone = PocketPrefs.gameInt(shortcut, PocketPrefs.G_STICK_DEADZONE,
                PocketPrefs.globalInt(context, PocketPrefs.STICK_DEADZONE, 0)) / 100f;
        precisionButton = PocketPrefs.gameInt(shortcut, PocketPrefs.G_PRECISION_BUTTON,
                PocketPrefs.globalInt(context, PocketPrefs.PRECISION_BUTTON, 0));
        precisionFactor = PocketPrefs.gameInt(shortcut, PocketPrefs.G_PRECISION_FACTOR,
                PocketPrefs.globalInt(context, PocketPrefs.PRECISION_FACTOR, 35)) / 100f;
        precisionHeld = false;
        resetRemainders();
    }

    // --- Setters for the quick menu ---
    public static void setSpeedPercent(int percent) { speed = clamp(percent, 10, 300) / 100f; }
    public static void setYRatioPercent(int percent) { yRatio = clamp(percent, 25, 400) / 100f; }
    public static void setTouchAccel(boolean value) { touchAccel = value; }
    public static void setStickAccel(boolean value) { stickAccel = value; }
    public static void setStickDeadzonePercent(int percent) { stickDeadzone = clamp(percent, 0, 50) / 100f; }
    public static void setPrecisionButton(int keyCode) { precisionButton = keyCode; precisionHeld = false; }
    public static void setPrecisionFactorPercent(int percent) { precisionFactor = clamp(percent, 5, 100) / 100f; }

    public static int getSpeedPercent() { return Math.round(speed * 100f); }
    public static int getYRatioPercent() { return Math.round(yRatio * 100f); }
    public static boolean isTouchAccel() { return touchAccel; }
    public static boolean isStickAccel() { return stickAccel; }
    public static int getStickDeadzonePercent() { return Math.round(stickDeadzone * 100f); }
    public static int getPrecisionButton() { return precisionButton; }
    public static int getPrecisionFactorPercent() { return Math.round(precisionFactor * 100f); }
    public static boolean isPrecisionHeld() { return precisionHeld; }

    /** Tracks the precision button. Never consumes the event. */
    public static void onKeyEvent(KeyEvent event) {
        if (precisionButton == 0 || event.getKeyCode() != precisionButton) return;
        if (event.getAction() == KeyEvent.ACTION_DOWN) precisionHeld = true;
        else if (event.getAction() == KeyEvent.ACTION_UP) precisionHeld = false;
    }

    /** Analog trigger as precision button (L2/R2 often only report an axis). */
    public static void onTriggerAxis(int keyCode, float value) {
        if (precisionButton != 0 && precisionButton == keyCode) precisionHeld = value > 0.5f;
    }

    /** Game speed relative to the global speed that upstream already multiplied in. */
    private static float touchScale() {
        return globalSpeed > 0f ? speed / globalSpeed : 1f;
    }

    /**
     * Touchpad delta. {@code sensitivity} is what upstream passed to TouchpadView (profile * global),
     * threshold/acceleration are TouchpadView's constants. With default settings the result equals
     * upstream exactly.
     */
    public static int touchDelta(float raw, float sensitivity, boolean vertical, float threshold, float acceleration) {
        float d = raw * sensitivity * touchScale();
        if (vertical) d *= yRatio;
        if (touchAccel && Math.abs(d) > threshold) d *= acceleration;
        if (!precisionHeld) return Mathf.roundPoint(d);
        d *= precisionFactor;
        synchronized (CursorTuning.class) {
            if (vertical) { d += touchRemY; int out = (int) d; touchRemY = d - out; return out; }
            d += touchRemX; int out = (int) d; touchRemX = d - out; return out;
        }
    }

    /**
     * Stick-as-mouse step for one timer tick (60 Hz). {@code offsetX/Y} are the stick values
     * (-1..1), {@code profileSpeed} the controls profile's cursor speed. Upstream moved
     * {@code (int)(offset * profileSpeed * 10)} pixels per tick.
     */
    public static synchronized int[] stickStep(float offsetX, float offsetY, float profileSpeed) {
        float magnitude = (float) Math.hypot(offsetX, offsetY);
        if (magnitude <= 0f) { stickRemX = stickRemY = 0; return new int[]{0, 0}; }
        float x = offsetX, y = offsetY;
        float dz = stickDeadzone;
        if (dz > 0f) {
            if (magnitude <= dz) { stickRemX = stickRemY = 0; return new int[]{0, 0}; }
            float scaled = Math.min(1f, (magnitude - dz) / (1f - dz));
            x = offsetX / magnitude * scaled;
            y = offsetY / magnitude * scaled;
            magnitude = scaled;
        }
        if (stickAccel) {
            // Quadratic response: fine control near the centre, full speed at the edge.
            float m = Math.min(1f, magnitude);
            float factor = m; // (m*m)/m
            x *= factor;
            y *= factor;
        }
        float base = profileSpeed * speed * 10f;
        if (precisionHeld) base *= precisionFactor;
        float dx = x * base + stickRemX;
        float dy = y * base * yRatio + stickRemY;
        int ix = (int) dx, iy = (int) dy;
        stickRemX = dx - ix;
        stickRemY = dy - iy;
        return new int[]{ix, iy};
    }

    public static synchronized void resetRemainders() {
        stickRemX = stickRemY = touchRemX = touchRemY = 0;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
