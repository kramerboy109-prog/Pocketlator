package com.winlator.cmod.pocketlator;

import android.content.Context;

import com.winlator.cmod.container.Container;
import com.winlator.cmod.container.ContainerManager;
import com.winlator.cmod.container.Shortcut;
import com.winlator.cmod.container.ShortcutPresetManager;
import com.winlator.cmod.core.FileUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Helpers around game shortcuts used by profiles and the auto-tuner. */
public final class PocketShortcuts {
    private PocketShortcuts() {}

    /** Settings that make up a game profile (everything that changes how the game runs). */
    public static final List<String> PROFILE_KEYS = Arrays.asList(
            // Graphics / renderer
            "graphicsDriver", "graphicsDriverConfig", "renderer", "rendererNative", "rendererDriver",
            "rendererDriverId", "rendererPresentMode", "rendererFilterMode", "rendererSwapRB", "surfaceFormat",
            "useDisplayX", "trueDisplayX", "displayXPerformanceMode", "displayXPresentAtRefreshRate",
            "displayXPresentMode", "displayXDynamicRange", "displayXPrecisePresentation", "displayServer",
            "freedrenoVersion", "blacklistedExtensions",
            // DX wrappers
            "dxwrapper", "dxwrapperConfig", "wincomponents",
            // Emulation
            "emulator", "box64Version", "box64Preset", "fexcoreVersion", "fexcorePreset", "forceSsbs",
            "cpuList", "syncCpuTopology",
            // Wine
            "envVars", "lc_all", "autoMesaGlVersionOverride", "startupSelection", "audioDriver",
            "builtinDecoder", "softwareDecoding", "midiSoundFont", "alsaAudioApi", "alsaBufferSize", "pulseLatencyMs",
            // Display / FPS
            "screenSize", "fullscreenStretched", "nativeFpsLimit", "nativeFpsLimiterEnabled", "graphicsFpsPreset",
            "graphicsFilterMode", "graphicsSharpness", "graphicsPostFXMode", "graphicsColorMode",
            "frameGenEngine", "frameGen", "frameGenMultiplier", "frameGenTargetRate", "frameGenFlowScale",
            "sharpnessEffect", "sharpnessLevel", "sharpnessDenoise", "hudMode",
            // Input
            "controlsProfile", "inputType", "exclusiveXInput", "disableXinput", "enableRelativeMouse",
            "disableMouse", "hideCursor", "simTouchScreen",
            // PocketLator
            PocketPrefs.G_CURSOR_SENS, PocketPrefs.G_CURSOR_Y_RATIO, PocketPrefs.G_TOUCH_ACCEL,
            PocketPrefs.G_STICK_ACCEL, PocketPrefs.G_STICK_DEADZONE, PocketPrefs.G_PRECISION_BUTTON,
            PocketPrefs.G_PRECISION_FACTOR);

    public static boolean isProfileKey(String key) {
        return PROFILE_KEYS.contains(key) || key.startsWith(PocketPrefs.G_TWEAK_PREFIX);
    }

    /** All [Extra Data] keys of the shortcut file. */
    public static Set<String> extraKeys(Shortcut shortcut) {
        return readExtras(shortcut.file).keySet();
    }

    public static Map<String, String> readExtras(File file) {
        try (InputStream in = new FileInputStream(file)) {
            return ShortcutPresetManager.readExtra(in);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    /** Makes sure every inherited container value is stored in the game (upstream snapshot). */
    public static void ensureSnapshot(Shortcut shortcut) {
        try { shortcut.preserveGameSettings(); } catch (RuntimeException ignored) {}
    }

    /** Current profile values of a game (after snapshot), sorted like PROFILE_KEYS. */
    public static Map<String, String> profileOf(Shortcut shortcut) {
        ensureSnapshot(shortcut);
        Map<String, String> extras = readExtras(shortcut.file);
        Map<String, String> result = new LinkedHashMap<>();
        for (String key : PROFILE_KEYS) if (extras.containsKey(key)) result.put(key, extras.get(key));
        for (Map.Entry<String, String> e : extras.entrySet()) {
            if (e.getKey().startsWith(PocketPrefs.G_TWEAK_PREFIX)) result.put(e.getKey(), e.getValue());
        }
        return result;
    }

    /** Replaces the game's profile values with {@code values}. Profile keys missing in values are removed. */
    public static void applyProfile(Shortcut shortcut, Map<String, String> values, boolean removeMissing) {
        if (removeMissing) {
            for (String key : new ArrayList<>(extraKeys(shortcut))) {
                if (isProfileKey(key) && !values.containsKey(key)) shortcut.putExtra(key, null);
            }
        }
        for (Map.Entry<String, String> e : values.entrySet()) {
            if (isProfileKey(e.getKey())) shortcut.putExtra(e.getKey(), e.getValue());
        }
        shortcut.saveData();
    }

    /** Resets the game to the current container defaults. */
    public static void resetToContainer(Shortcut shortcut) {
        for (String key : new ArrayList<>(extraKeys(shortcut))) {
            if (isProfileKey(key)) shortcut.putExtra(key, null);
        }
        shortcut.putExtra("gameSettingsSnapshot", null);
        shortcut.saveData();
        ensureSnapshot(reload(shortcut));
    }

    public static Shortcut reload(Shortcut shortcut) {
        return new Shortcut(shortcut.container, shortcut.file);
    }

    public static Shortcut load(Context context, int containerId, String path) {
        ContainerManager manager = new ContainerManager(context);
        Container container = manager.getContainerById(containerId);
        if (container == null || path == null) return null;
        File file = new File(path);
        if (!file.isFile()) return null;
        return new Shortcut(container, file);
    }

    public static List<Shortcut> all(Context context) {
        try {
            return new ContainerManager(context).loadShortcuts();
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }

    /** Stable key for per-game PocketLator data (profiles, tuner history). */
    public static String gameKey(Shortcut shortcut) {
        String base = shortcut.container.id + "_" + shortcut.file.getName();
        return base.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    public static String readFile(File file) {
        return FileUtils.readString(file);
    }

    public static void writeFile(File file, String content) {
        FileUtils.writeString(file, content);
    }

    /** Keys that differ between two profiles (union of keys, sorted by PROFILE_KEYS order). */
    public static List<String> diffKeys(Map<String, String> a, Map<String, String> b) {
        Set<String> keys = new LinkedHashSet<>();
        for (String k : PROFILE_KEYS) if (a.containsKey(k) || b.containsKey(k)) keys.add(k);
        keys.addAll(a.keySet());
        keys.addAll(b.keySet());
        List<String> diff = new ArrayList<>();
        for (String k : keys) {
            String va = a.get(k), vb = b.get(k);
            if (va == null ? vb != null : !va.equals(vb)) diff.add(k);
        }
        return diff;
    }
}
