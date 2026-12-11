package org.firstinspires.ftc.robotcore.internal.system;

import android.app.Activity;

/** Partytime lab: stand-in. The desktop has no Robot Controller app, so there is no activity to draw on. */
public class AppUtil {
    private static final AppUtil INSTANCE = new AppUtil();

    public static AppUtil getInstance() { return INSTANCE; }

    public Activity getActivity() { return null; }

    public Activity getRootActivity() { return null; }

    public void runOnUiThread(Runnable action) {
        try { action.run(); } catch (RuntimeException ignored) { }
    }
}
