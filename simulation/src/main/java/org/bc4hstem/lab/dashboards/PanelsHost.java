package org.bc4hstem.lab.dashboards;

import android.content.Context;
import com.bylazar.configurables.annotations.Configurable;
import com.bylazar.panels.Panels;
import com.qualcomm.ftccommon.FtcEventLoop;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.OpModeManagerNotifier;

/**
 * Runs Panels (https://panels.bylazar.com) on your computer next to the simulator.
 *
 * <p>Panels normally starts inside the Robot Controller app. Here we start the same library with
 * the same web page and plugins:
 * <pre>
 *     page:      http://localhost:8001   (on the robot: http://192.168.43.1:8001)
 *     data link: ws://localhost:8002     (same port as on the robot)
 * </pre>
 * On the robot, Panels finds {@code @Configurable} classes and OpModes with its own scanner (Sloth).
 * That scanner is Android-only, so we find them here and hand them to the plugins.
 */
public final class PanelsHost {
    public static final int PAGE_PORT = 8001;

    /**
     * Panels keeps the Context only as a WeakReference (on a robot the app holds it for its whole life).
     * Without this strong reference the garbage collector frees it after a while, and the page then answers
     * "Context lost, cannot serve assets" for the rest of the run.
     */
    private static Context context;

    private PanelsHost() { }

    /** Starts Panels. Returns null on success, or what went wrong. */
    public static String start() {
        try {
            context = new Context();
            FtcEventLoop eventLoop = new FtcEventLoop();
            Panels.INSTANCE.initPanels$com_bylazar_Panels_release(context, eventLoop);
            if (!Panels.INSTANCE.getWasStarted()) return "Panels did not finish starting (see messages above)";

            ClassLoader loader = PanelsHost.class.getClassLoader();
            for (Class<?> c : LabClasses.annotatedWith(Configurable.class)) {
                com.bylazar.configurables.Plugin.INSTANCE.scan(loader, c);
            }
            com.bylazar.configurables.Plugin.INSTANCE.afterScan(loader);
            com.bylazar.opmodecontrol.Plugin.INSTANCE.afterScan(loader);

            SimOpModes.addListener(new OpModeManagerNotifier.Notifications() {
                @Override public void onOpModePreInit(OpMode opMode) { Panels.INSTANCE.onOpModePreInit(opMode); }
                @Override public void onOpModePreStart(OpMode opMode) { Panels.INSTANCE.onOpModePreStart(opMode); }
                @Override public void onOpModePostStop(OpMode opMode) { Panels.INSTANCE.onOpModePostStop(opMode); }
            });
            return null;
        } catch (Throwable t) {
            return t.toString();
        }
    }
}
