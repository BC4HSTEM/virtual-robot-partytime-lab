package org.bc4hstem.lab;

import javafx.application.Application;
import virtual_robot.controller.LabApplication;

/**
 * Entry point for the Partytime lab simulator.
 *
 * <p>It exists because the JVM refuses to start a class that extends javafx.application.Application
 * directly when JavaFX is on the classpath ("JavaFX runtime components are missing").
 * Starting from this plain class avoids that. {@link LabApplication} is upstream's window plus lab setup.
 */
public final class LabLauncher {
    private LabLauncher() {}

    public static void main(String[] args) {
        OutputPanel.capture();   // first, so start-up messages show in the window's Output panel too
        Application.launch(LabApplication.class, args);
        // Closing the window ends JavaFX, but background threads (FTC Dashboard, Panels, timers) would keep this program
        // running, holding the dashboard ports, so the next one couldn't start (Windows users had to end it in Task Manager).
        System.exit(0);
    }
}
