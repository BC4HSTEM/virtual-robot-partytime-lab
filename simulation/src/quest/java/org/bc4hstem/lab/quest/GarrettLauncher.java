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
    }
}
