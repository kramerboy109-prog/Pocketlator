package com.winlator.cmod.pocketlator;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import com.winlator.cmod.XServerDisplayActivity;
import com.winlator.cmod.container.Container;
import com.winlator.cmod.container.Shortcut;
import com.winlator.cmod.core.EnvVars;
import com.winlator.cmod.core.ProcessHelper;
import com.winlator.cmod.pocketlator.tuner.TunerManager;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;

/**
 * Glue between XServerDisplayActivity / MainActivity and the PocketLator features.
 * Upstream files only call the static methods here (each call marked "// PocketLator").
 */
public final class PocketSession {
    private PocketSession() {}

    private static WeakReference<XServerDisplayActivity> activityRef = new WeakReference<>(null);
    private static Shortcut shortcut;
    private static Container container;
    private static long startedAt;
    private static volatile boolean exitRequested;
    private static CrashReporter crashReporter;
    private static final Set<Integer> pressed = new HashSet<>();
    private static int consumeUpFor = -1;
    private static long lastNavTime;
    private static int lastNavKey;

    // ---------------- Game session ----------------

    /** Called in XServerDisplayActivity.onCreate once container and shortcut are known. */
    public static void start(XServerDisplayActivity activity, Container c, Shortcut s) {
        activityRef = new WeakReference<>(activity);
        container = c;
        shortcut = s;
        startedAt = SystemClock.elapsedRealtime();
        exitRequested = false;
        pressed.clear();
        consumeUpFor = -1;
        CursorTuning.load(activity, s);
        if (PocketPrefs.globalBool(activity, PocketPrefs.CRASH_HINTS, true)) {
            crashReporter = new CrashReporter();
            ProcessHelper.addDebugCallback(crashReporter);
        } else {
            crashReporter = null;
        }
        try {
            PocketOverlay.attach(activity, s);
        } catch (Throwable t) {
            android.util.Log.e("PocketSession", "Overlay unavailable", t);
        }
    }

    public static XServerDisplayActivity activity() { return activityRef.get(); }
    public static Shortcut shortcut() { return shortcut; }
    public static Container container() { return container; }

    /** Last step before the guest process gets its environment. */
    public static void applyEnv(Context context, Shortcut s, Container c, EnvVars envVars) {
        try {
            TweakEngine.applyToShortcut(context, s, envVars);
        } catch (Throwable t) {
            android.util.Log.e("PocketSession", "Cannot apply tweaks", t);
        }
    }

    public static void onExitRequested() {
        exitRequested = true;
    }

    /** Guest (Wine) process ended. Runs on a background thread. */
    public static void onGuestExit(int status) {
        XServerDisplayActivity activity = activityRef.get();
        if (activity == null || exitRequested) return;
        Context context = activity.getApplicationContext();
        long runtime = SystemClock.elapsedRealtime() - startedAt;
        // Auto-tuner: an unrated test run that ends by itself counts as crash.
        try {
            TunerManager.Session session = TunerManager.INSTANCE.activeFor(context, shortcut);
            if (session != null && session.getRunActive()) {
                TunerManager.INSTANCE.record(context, session, 0, 0, 0, 0, 0, 0, TunerManager.Rating.CRASH);
                session.setPendingLaunch(session.isRunning());
                TunerManager.INSTANCE.save(context, session);
                return;
            }
        } catch (Throwable ignored) {}
        if (crashReporter != null && shortcut != null && (status != 0 || runtime < 60_000)) {
            crashReporter.writeReport(context, shortcut.name, shortcut.file.getPath(), container != null ? container.id : 0,
                    runtime, status);
        }
    }

    public static long runtimeMs() {
        return SystemClock.elapsedRealtime() - startedAt;
    }

    // ---------------- Input ----------------

    private static int[] comboKeys(Context context) {
        String combo = PocketPrefs.prefs(context).getString(PocketPrefs.MENU_COMBO, "select_start");
        switch (combo) {
            case "off": return new int[0];
            case "l3_r3": return new int[]{KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR};
            case "select_l1": return new int[]{KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_L1};
            case "select_r1": return new int[]{KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_R1};
            case "l1_r1_start": return new int[]{KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_START};
            default: return new int[]{KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START};
        }
    }

    /** Returns true if PocketLator consumed the key event. */
    public static boolean dispatchKey(XServerDisplayActivity activity, KeyEvent event) {
        if (activity != activityRef.get()) return false;
        int code = event.getKeyCode();
        CursorTuning.onKeyEvent(event);

        if (PocketOverlay.isOpen()) {
            if (event.getAction() == KeyEvent.ACTION_UP) pressed.remove(code);
            if (event.getAction() == KeyEvent.ACTION_DOWN) pressed.add(code);
            // Combo closes the menu again.
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0 && comboComplete(activity, code)) {
                PocketOverlay.close();
                consumeUpFor = code;
                return true;
            }
            return PocketOverlay.dispatchKey(event);
        }

        if (event.getAction() == KeyEvent.ACTION_UP) {
            pressed.remove(code);
            if (code == consumeUpFor) { consumeUpFor = -1; return true; }
            return false;
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        pressed.add(code);
        if (event.getRepeatCount() == 0 && comboComplete(activity, code)) {
            consumeUpFor = code;
            PocketOverlay.open();
            return true;
        }
        return false;
    }

    private static boolean comboComplete(Context context, int code) {
        int[] keys = comboKeys(context);
        if (keys.length == 0) return false;
        boolean inCombo = false;
        for (int k : keys) {
            if (k == code) inCombo = true;
            if (!pressed.contains(k)) return false;
        }
        return inCombo;
    }

    /** Joystick / D-pad handling. Returns true if consumed (menu open). */
    public static boolean dispatchMotion(XServerDisplayActivity activity, MotionEvent event) {
        if (activity != activityRef.get()) return false;
        if ((event.getSource() & InputDevice.SOURCE_JOYSTICK) == 0 && (event.getSource() & InputDevice.SOURCE_GAMEPAD) == 0) return false;
        float lt = Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE));
        float rt = Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS));
        CursorTuning.onTriggerAxis(KeyEvent.KEYCODE_BUTTON_L2, lt);
        CursorTuning.onTriggerAxis(KeyEvent.KEYCODE_BUTTON_R2, rt);
        if (!PocketOverlay.isOpen()) return false;

        float x = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float y = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (Math.abs(x) < 0.5f && Math.abs(y) < 0.5f) {
            x = event.getAxisValue(MotionEvent.AXIS_X);
            y = event.getAxisValue(MotionEvent.AXIS_Y);
        }
        int key = 0;
        if (y <= -0.6f) key = KeyEvent.KEYCODE_DPAD_UP;
        else if (y >= 0.6f) key = KeyEvent.KEYCODE_DPAD_DOWN;
        else if (x <= -0.6f) key = KeyEvent.KEYCODE_DPAD_LEFT;
        else if (x >= 0.6f) key = KeyEvent.KEYCODE_DPAD_RIGHT;
        long now = SystemClock.uptimeMillis();
        if (key == 0) { lastNavKey = 0; return true; }
        if (key == lastNavKey && now - lastNavTime < 220) return true;
        lastNavKey = key;
        lastNavTime = now;
        PocketOverlay.dispatchKey(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0));
        PocketOverlay.dispatchKey(new KeyEvent(now, now, KeyEvent.ACTION_UP, key, 0));
        return true;
    }

    // ---------------- Main screen ----------------

    /** Called from MainActivity.onResume: pending tuner step, crash report, first-start preset. */
    public static void onMainResume(Activity activity) {
        try {
            for (TunerManager.Session s : TunerManager.INSTANCE.all(activity)) {
                if (s.isRunning() && s.getPendingLaunch()) {
                    s.setPendingLaunch(false);
                    TunerManager.INSTANCE.save(activity, s);
                    activity.startActivity(new Intent(activity, com.winlator.cmod.pocketlator.ui.PocketGameActivity.class)
                            .putExtra("container_id", s.getContainerId())
                            .putExtra("shortcut_path", s.getShortcutPath())
                            .putExtra("tab", "tuner")
                            .putExtra("autostart", true));
                    return;
                }
            }
            if (CrashReporter.reportFile(activity).isFile()
                    && PocketPrefs.globalBool(activity, PocketPrefs.CRASH_HINTS, true)) {
                activity.startActivity(new Intent(activity, com.winlator.cmod.pocketlator.ui.PocketCrashActivity.class));
                return;
            }
            DevicePreset.maybeAsk(activity);
        } catch (Throwable t) {
            android.util.Log.e("PocketSession", "onMainResume", t);
        }
    }
}
