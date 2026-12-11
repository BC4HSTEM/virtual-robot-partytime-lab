package org.bc4hstem.lab.dashboards;

import com.acmerobotics.dashboard.FtcDashboard;
import virtual_robot.controller.VirtualRobotController;

/**
 * Starts FTC Dashboard and Panels next to the simulator, so the same telemetry, tuning values and
 * OpMode buttons you use on the robot work on your computer. Turn off with -Plab.dashboards=off.
 */
public final class Dashboards {
    private Dashboards() { }

    public static void start(VirtualRobotController controller) {
        if ("off".equalsIgnoreCase(System.getProperty("lab.dashboards", "on"))) return;
        SimOpModes.attach(controller);

        Thread t = new Thread(() -> {
            StringBuilder msg = new StringBuilder("Partytime lab: dashboards\n");
            try {
                FtcDashboard dash = FtcDashboard.getInstance();
                msg.append(dash.problems().isEmpty()
                        ? "  FTC Dashboard  http://localhost:" + FtcDashboard.PAGE_PORT + "/dash"
                          + (dash.getSocketPort() != FtcDashboard.SOCKET_PORT
                             ? "   (port " + FtcDashboard.SOCKET_PORT + " is used by another program, so its data link uses " + dash.getSocketPort() + ")" : "")
                          + "\n"
                        : "  FTC Dashboard  not started: " + String.join("; ", dash.problems()) + "\n");
            } catch (Throwable e) {
                msg.append("  FTC Dashboard  not started: ").append(e).append('\n');
            }
            String panels = PanelsHost.start();
            msg.append(panels == null
                    ? "  Panels         http://localhost:" + PanelsHost.PAGE_PORT + "\n"
                    : "  Panels         not started: " + panels + "\n");
            System.out.print(msg);
        }, "lab dashboards");
        t.setDaemon(true);
        t.start();
    }
}
