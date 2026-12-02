package com.winlator.cmod.pocketlator;

import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Collects frame events during an auto-tuner measurement.
 * Fed from the HUD's frame callbacks (single frames on the X11/Vulkan path, batches on the native path).
 */
public final class PocketFrameMeter {
    private PocketFrameMeter() {}

    private static volatile boolean running = false;
    private static long startNanos;
    private static long lastNanos;
    private static long frames;
    private static final List<Float> frameTimesMs = new ArrayList<>();
    private static final List<Float> intervalFps = new ArrayList<>();
    private static long intervalStartNanos;
    private static long intervalFrames;
    private static final List<Float> temperatures = new ArrayList<>();
    private static float maxTemp = 0f;

    public static boolean isRunning() { return running; }

    public static synchronized void start() {
        frameTimesMs.clear();
        intervalFps.clear();
        temperatures.clear();
        maxTemp = 0f;
        frames = 0;
        startNanos = lastNanos = intervalStartNanos = SystemClock.elapsedRealtimeNanos();
        intervalFrames = 0;
        running = true;
    }

    /** Called for every presented frame (or a batch of {@code count} frames). */
    public static void onFrames(long count) {
        if (!running || count <= 0) return;
        synchronized (PocketFrameMeter.class) {
            long now = SystemClock.elapsedRealtimeNanos();
            if (count == 1) frameTimesMs.add((now - lastNanos) / 1_000_000f);
            lastNanos = now;
            frames += count;
            intervalFrames += count;
            long elapsed = now - intervalStartNanos;
            if (elapsed >= 500_000_000L) {
                intervalFps.add(intervalFrames * 1e9f / elapsed);
                intervalStartNanos = now;
                intervalFrames = 0;
            }
        }
    }

    public static synchronized void addTemperature(float celsius) {
        if (!running || celsius <= 0) return;
        temperatures.add(celsius);
        maxTemp = Math.max(maxTemp, celsius);
    }

    public static synchronized long frames() { return frames; }

    public static synchronized float elapsedSeconds() {
        if (!running) return 0f;
        return (SystemClock.elapsedRealtimeNanos() - startNanos) / 1e9f;
    }

    public static synchronized Result stop() {
        running = false;
        long end = SystemClock.elapsedRealtimeNanos();
        float seconds = Math.max(0.001f, (end - startNanos) / 1e9f);
        Result r = new Result();
        r.seconds = seconds;
        r.frames = frames;
        r.avgFps = frames / seconds;
        if (frameTimesMs.size() >= 30) {
            float[] ft = new float[frameTimesMs.size()];
            for (int i = 0; i < ft.length; i++) ft[i] = frameTimesMs.get(i);
            Arrays.sort(ft);
            // 1 % low: average FPS of the slowest 1 % of frames.
            int n = Math.max(1, ft.length / 100);
            float sum = 0;
            for (int i = ft.length - n; i < ft.length; i++) sum += ft[i];
            r.low1Fps = 1000f / (sum / n);
            float mean = 0;
            for (float v : ft) mean += v;
            mean /= ft.length;
            float var = 0;
            for (float v : ft) var += (v - mean) * (v - mean);
            r.frameTimeStdDevMs = (float) Math.sqrt(var / ft.length);
        } else if (!intervalFps.isEmpty()) {
            // Batched counting: approximate from 0.5 s intervals.
            float[] f = new float[intervalFps.size()];
            for (int i = 0; i < f.length; i++) f[i] = intervalFps.get(i);
            Arrays.sort(f);
            int n = Math.max(1, f.length / 100);
            float sum = 0;
            for (int i = 0; i < n; i++) sum += f[i];
            r.low1Fps = sum / n;
            float mean = 0;
            for (float v : f) mean += v;
            mean /= f.length;
            float var = 0;
            for (float v : f) {
                float a = v > 0 ? 1000f / v : 0, b = mean > 0 ? 1000f / mean : 0;
                var += (a - b) * (a - b);
            }
            r.frameTimeStdDevMs = (float) Math.sqrt(var / f.length);
        } else {
            r.low1Fps = r.avgFps;
        }
        r.maxTempC = maxTemp;
        if (intervalFps.size() >= 8) {
            int q = intervalFps.size() / 4;
            float first = 0, last = 0;
            for (int i = 0; i < q; i++) first += intervalFps.get(i);
            for (int i = intervalFps.size() - q; i < intervalFps.size(); i++) last += intervalFps.get(i);
            first /= q; last /= q;
            r.dropPct = first > 0 ? Math.max(0f, (first - last) / first * 100f) : 0f;
        }
        if (temperatures.size() >= 4) {
            int q = temperatures.size() / 4;
            float first = 0, last = 0;
            for (int i = 0; i < q; i++) first += temperatures.get(i);
            for (int i = temperatures.size() - q; i < temperatures.size(); i++) last += temperatures.get(i);
            r.tempRiseC = (last - first) / q;
        }
        return r;
    }

    public static final class Result {
        public float seconds;
        public long frames;
        public float avgFps;
        public float low1Fps;
        public float frameTimeStdDevMs;
        public float maxTempC;
        public float tempRiseC;
        /** FPS loss between the first and last quarter of the run (thermal throttling hint). */
        public float dropPct;
    }
}
