package org.bc4hstem.lab.workbench;

import javafx.application.Application;

import java.nio.file.Path;

/**
 * {@code ./gradlew :Simulation:workbench} (Android Studio: Robot Workbench).
 * Args: robot profiles folder, then optionally the TeamCode source folder. A plain class for the same
 * reason as LabLauncher: JavaFX on the classpath can't start an Application subclass directly.
 */
public final class WorkbenchLauncher {
    private WorkbenchLauncher() {}

    public static void main(String[] args) {
        org.bc4hstem.lab.OutputPanel.capture();   // first, so start-up messages show in the Output panel too
        if (args.length > 0) WorkbenchApp.profilesDir = Path.of(args[0]);
        if (args.length > 1) WorkbenchApp.teamCodeDir = Path.of(args[1]);
        WorkbenchApp.initialId = System.getProperty("lab.workbench.profile");
        Application.launch(WorkbenchApp.class, args);
        // Closing the window ends JavaFX, but background threads (FTC Dashboard, Panels, timers) would keep this program
        // running, holding the dashboard ports, so the next one couldn't start (Windows users had to end it in Task Manager).
        System.exit(0);
    }
}
