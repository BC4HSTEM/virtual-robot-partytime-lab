package org.bc4hstem.lab;

import virtual_robot.controller.VirtualRobotApplication;

/**
 * Entry point for the Partytime lab simulator.
 *
 * <p>It exists because the JVM refuses to start a class that extends javafx.application.Application
 * directly when JavaFX is on the classpath ("JavaFX runtime components are missing").
 * Starting from this plain class avoids that, and gives us one place to add lab setup later
 * (robot profile selection, dashboards).
 */
public final class LabLauncher {
    private LabLauncher() {}

    public static void main(String[] args) {
        VirtualRobotApplication.main(args);
    }
}
