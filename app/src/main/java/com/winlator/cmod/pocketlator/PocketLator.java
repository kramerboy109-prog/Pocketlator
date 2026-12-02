package com.winlator.cmod.pocketlator;

/** PocketLator-wide switches. Kept in one place so upstream merges stay simple. */
public final class PocketLator {
    private PocketLator() {}

    public static final String APP_NAME = "PocketLator";
    public static final String BASED_ON = "Winlator Ludashi";

    /**
     * The built-in updater downloads Ludashi releases, which use a different package name and
     * signature and cannot update PocketLator. PocketLator is updated by installing a new APK
     * from its own GitHub Actions build, so the updater (and its network check) is disabled.
     */
    public static final boolean UPSTREAM_UPDATES_ENABLED = false;
}
