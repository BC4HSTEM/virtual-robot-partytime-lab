package android.content;

import android.content.res.AssetManager;

/**
 * Partytime lab: desktop stand-in for Android's Context. Replaces virtual_robot's own stub (same
 * two methods) and adds what FTC Dashboard and Panels need on a desktop: their web files
 * (getAssets) and their on/off setting (getSharedPreferences).
 */
public class Context {
    public static final int MODE_PRIVATE = 0;

    private static AssetManager assets = new AssetManager(System.getProperty("lab.dashboards.assets", ""));
    private static final java.util.Map<String, SharedPreferences> prefs = new java.util.HashMap<>();

    Resources none;

    public Resources getResources() { return none; }

    public String getPackageName() { return "virtual_robot"; }

    public AssetManager getAssets() { return assets; }

    /** On a robot this is the APK. The desktop has none, so class scans that read it find nothing. */
    public String getPackageCodePath() { return ""; }

    public synchronized SharedPreferences getSharedPreferences(String name, int mode) {
        return prefs.computeIfAbsent(name, n -> new MemoryPreferences());
    }
}
