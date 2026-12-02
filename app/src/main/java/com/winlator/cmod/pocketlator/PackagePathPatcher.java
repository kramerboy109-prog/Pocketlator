package com.winlator.cmod.pocketlator;

import android.content.Context;
import android.util.Log;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * PocketLator: lets the app run under its own package name, side by side with Ludashi.
 *
 * Many prebuilt binaries and config files in ImageFS, Box64, PulseAudio and the Vulkan
 * wrapper contain the absolute path "/data/data/com.winlator.cmod/...". PocketLator uses an
 * application ID with exactly the same length, so every occurrence can be rewritten byte for
 * byte while archives are extracted. File sizes and ELF offsets stay unchanged.
 *
 * If the package name is the upstream one (or has a different length) the patcher is inactive
 * and extraction behaves exactly like upstream.
 */
public final class PackagePathPatcher {
    private static final String TAG = "PackagePathPatcher";
    public static final String UPSTREAM_PACKAGE = "com.winlator.cmod";
    private static final String[] PREFIXES = {"/data/data/", "/data/user/0/"};

    private static volatile byte[][] from = null;
    private static volatile byte[][] to = null;

    private PackagePathPatcher() {}

    public static void init(Context context) {
        configure(context.getPackageName());
    }

    /** Visible for tests. */
    public static synchronized void configure(String pkg) {
        if (pkg.equals(UPSTREAM_PACKAGE)) {
            from = to = null;
            return;
        }
        if (pkg.length() != UPSTREAM_PACKAGE.length()) {
            Log.e(TAG, "Package name '" + pkg + "' must have " + UPSTREAM_PACKAGE.length()
                    + " characters for path patching; patching disabled");
            from = to = null;
            return;
        }
        byte[][] f = new byte[PREFIXES.length][];
        byte[][] t = new byte[PREFIXES.length][];
        for (int i = 0; i < PREFIXES.length; i++) {
            f[i] = (PREFIXES[i] + UPSTREAM_PACKAGE).getBytes(StandardCharsets.US_ASCII);
            t[i] = (PREFIXES[i] + pkg).getBytes(StandardCharsets.US_ASCII);
        }
        from = f;
        to = t;
    }

    public static boolean isActive() {
        return from != null;
    }

    /** Wraps an output stream so that all written bytes are patched. */
    public static OutputStream wrap(OutputStream out) {
        byte[][] f = from;
        return f == null ? out : new PatchingOutputStream(out, f, to);
    }

    /** Rewrites a symbolic link target. */
    public static String patchLinkTarget(String target) {
        if (target == null || from == null) return target;
        String result = target;
        for (int i = 0; i < PREFIXES.length; i++) {
            result = result.replace(new String(from[i], StandardCharsets.US_ASCII),
                    new String(to[i], StandardCharsets.US_ASCII));
        }
        return result;
    }

    /** Patches a byte array in place (upstream path -> PocketLator path). */
    public static int patch(byte[] data) {
        return from == null ? 0 : replaceAll(data, data.length, from, to);
    }

    /** Reverses {@link #patch(byte[])} in place (PocketLator path -> upstream path). */
    public static int unpatch(byte[] data) {
        return from == null ? 0 : replaceAll(data, data.length, to, from);
    }

    private static int replaceAll(byte[] data, int length, byte[][] patterns, byte[][] replacements) {
        int count = 0;
        for (int p = 0; p < patterns.length; p++) {
            byte[] pattern = patterns[p];
            byte[] replacement = replacements[p];
            int n = pattern.length;
            int i = 0;
            while (i <= length - n) {
                if (matches(data, i, pattern)) {
                    System.arraycopy(replacement, 0, data, i, n);
                    i += n;
                    count++;
                } else {
                    i++;
                }
            }
        }
        return count;
    }

    private static boolean matches(byte[] data, int offset, byte[] pattern) {
        if (data[offset] != pattern[0]) return false;
        for (int j = 1; j < pattern.length; j++) {
            if (data[offset + j] != pattern[j]) return false;
        }
        return true;
    }

    /**
     * Streams data through while replacing patterns of equal length. Keeps at most
     * (longest pattern - 1) bytes back so that matches across write() calls are found.
     */
    static final class PatchingOutputStream extends FilterOutputStream {
        private final byte[][] patterns;
        private final byte[][] replacements;
        private final int maxLength;
        private byte[] work = new byte[0];
        private int pending = 0;
        private boolean closed = false;

        PatchingOutputStream(OutputStream out, byte[][] patterns, byte[][] replacements) {
            super(out);
            this.patterns = patterns;
            this.replacements = replacements;
            int max = 0;
            for (byte[] p : patterns) max = Math.max(max, p.length);
            this.maxLength = max;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            if (len <= 0) return;
            int total = pending + len;
            if (work.length < total) {
                byte[] grown = new byte[Math.max(total, 64 * 1024)];
                System.arraycopy(work, 0, grown, 0, pending);
                work = grown;
            }
            System.arraycopy(b, off, work, pending, len);

            // Scan every start position that can still hold a complete match.
            int i = 0;
            int limit = total - maxLength;
            while (i <= limit) {
                int matched = -1;
                for (int p = 0; p < patterns.length; p++) {
                    byte[] pattern = patterns[p];
                    if (i + pattern.length <= total && matches(work, i, pattern)) {
                        matched = p;
                        break;
                    }
                }
                if (matched >= 0) {
                    System.arraycopy(replacements[matched], 0, work, i, patterns[matched].length);
                    i += patterns[matched].length;
                } else {
                    i++;
                }
            }
            int emit = Math.min(i, total);
            out.write(work, 0, emit);
            pending = total - emit;
            System.arraycopy(work, emit, work, 0, pending);
        }

        private void drainTail() throws IOException {
            // Remaining bytes are shorter than the longest pattern; shorter patterns may still fit.
            int i = 0;
            while (i < pending) {
                int matched = -1;
                for (int p = 0; p < patterns.length; p++) {
                    byte[] pattern = patterns[p];
                    if (i + pattern.length <= pending && matches(work, i, pattern)) {
                        matched = p;
                        break;
                    }
                }
                if (matched >= 0) {
                    System.arraycopy(replacements[matched], 0, work, i, patterns[matched].length);
                    i += patterns[matched].length;
                } else {
                    i++;
                }
            }
            out.write(work, 0, pending);
            pending = 0;
        }

        @Override
        public void close() throws IOException {
            if (closed) return;
            closed = true;
            try {
                drainTail();
            } finally {
                super.close();
            }
        }
    }
}
