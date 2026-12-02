package com.winlator.cmod.pocketlator;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.After;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;

public class PackagePathPatcherTest {
    private static final String PKG = "io.pocketlator.rp";

    @After
    public void reset() {
        PackagePathPatcher.configure(PackagePathPatcher.UPSTREAM_PACKAGE);
    }

    private static byte[] streamPatch(byte[] input, int chunk) throws Exception {
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        try (OutputStream out = PackagePathPatcher.wrap(sink)) {
            for (int i = 0; i < input.length; i += chunk) {
                out.write(input, i, Math.min(chunk, input.length - i));
            }
        }
        return sink.toByteArray();
    }

    @Test
    public void packageNameHasUpstreamLength() {
        assertEquals(PackagePathPatcher.UPSTREAM_PACKAGE.length(), PKG.length());
    }

    @Test
    public void upstreamPackageLeavesDataUntouched() throws Exception {
        PackagePathPatcher.configure(PackagePathPatcher.UPSTREAM_PACKAGE);
        byte[] data = "x/data/data/com.winlator.cmod/files".getBytes(StandardCharsets.US_ASCII);
        assertArrayEquals(data, streamPatch(data, 3));
    }

    @Test
    public void replacesAcrossChunkBoundaries() throws Exception {
        PackagePathPatcher.configure(PKG);
        String text = "a:/data/data/com.winlator.cmod/files/imagefs/usr/lib:/data/user/0/com.winlator.cmod/x"
                + "/data/data/com.winlator.cmod";
        String expected = text.replace("com.winlator.cmod", PKG);
        for (int chunk = 1; chunk <= text.length(); chunk++) {
            byte[] out = streamPatch(text.getBytes(StandardCharsets.US_ASCII), chunk);
            assertEquals("chunk " + chunk, expected, new String(out, StandardCharsets.US_ASCII));
        }
    }

    @Test
    public void keepsLengthOfRandomBinary() throws Exception {
        PackagePathPatcher.configure(PKG);
        Random random = new Random(7);
        byte[] data = new byte[300_000];
        random.nextBytes(data);
        byte[] path = "/data/data/com.winlator.cmod/files/imagefs".getBytes(StandardCharsets.US_ASCII);
        for (int pos : new int[]{0, 65_530, 131_071, 299_000}) System.arraycopy(path, 0, data, pos, path.length);
        byte[] expected = data.clone();
        PackagePathPatcher.patch(expected);
        byte[] out = streamPatch(data, 65_536);
        assertArrayEquals(expected, out);
        PackagePathPatcher.unpatch(out);
        assertArrayEquals(data, out);
    }

    @Test
    public void patchesSymlinkTargets() {
        PackagePathPatcher.configure(PKG);
        assertEquals("/data/data/" + PKG + "/files/imagefs/usr/lib",
                PackagePathPatcher.patchLinkTarget("/data/data/com.winlator.cmod/files/imagefs/usr/lib"));
        assertEquals("../lib", PackagePathPatcher.patchLinkTarget("../lib"));
    }
}
