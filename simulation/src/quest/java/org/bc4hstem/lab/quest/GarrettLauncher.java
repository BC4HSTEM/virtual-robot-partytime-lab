package org.bc4hstem.lab.quest;

import javafx.application.Application;

/**
 * Starts the Garrett window. Not an Application itself, so JavaFX loads from the classpath (like LabLauncher).
 * Arguments: the repo folder, the guide's name, the Claude Code model (or "").
 */
public final class GarrettLauncher {
    private GarrettLauncher() {}

    public static void main(String[] args) {
        Application.launch(GarrettWindow.class, args);
        // Closing the window ends JavaFX, but background threads (FTC Dashboard, Panels, timers) would keep this program
        // running, holding the dashboard ports, so the next one couldn't start (Windows users had to end it in Task Manager).
        System.exit(0);
    }
}
