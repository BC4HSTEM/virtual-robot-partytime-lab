package virtual_robot.controller;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import org.bc4hstem.lab.dashboards.Dashboards;
import org.bc4hstem.lab.profile.ProfileException;
import org.bc4hstem.lab.profile.ProfileLoader;
import javafx.stage.Stage;
import virtual_robot.robots.classes.ProfileBots;

import java.lang.reflect.Field;

/**
 * Partytime lab: upstream's window, with one change: it opens on the Partytime Profile Bot (or Tank Bot, for a
 * tank profile) instead of upstream's
 * default robot. Upstream's default ({@code Config.DEFAULT_BOT}) is a constant we can't set from
 * outside, so we pick our robot in the dropdown right after the window opens, exactly as a student
 * would. Other robots stay in the dropdown. It also starts FTC Dashboard and Panels (see
 * {@link Dashboards}).
 *
 * <p>Lives in upstream's package because upstream loads its window layout relative to this class.
 */
public class LabApplication extends VirtualRobotApplication {

    @Override
    public void start(Stage primaryStage) throws Exception {
        super.start(primaryStage);
        addOutputPanel(primaryStage);
        Dashboards.start(getControllerHandle());
        scheduleSnapshot(primaryStage);
        try {
            ProfileLoader.loadSelected();   // check the profile before building a robot from it
        } catch (ProfileException e) {
            showProfileProblems(e);
            return;                         // stay on upstream's robot so the window still works
        }
        selectProfileBot(getControllerHandle());
        String autoInit = System.getProperty("lab.autoInit");
        if (autoInit != null && !autoInit.isBlank()) Platform.runLater(() -> autoInit(getControllerHandle(), autoInit.trim()));
    }

    /**
     * The app's output in a collapsed panel under upstream's window (org.bc4hstem.lab.OutputPanel). Opening it makes the
     * window taller, so the field keeps its size.
     */
    private static void addOutputPanel(Stage stage) {
        javafx.scene.Scene scene = stage.getScene();
        javafx.scene.Parent upstream = scene.getRoot();
        scene.setRoot(new javafx.scene.Group());   // free upstream's layout so it can sit inside ours
        javafx.scene.layout.BorderPane root = new javafx.scene.layout.BorderPane(upstream);
        root.setBottom(org.bc4hstem.lab.OutputPanel.create(stage, true));
        scene.setRoot(root);
        stage.sizeToScene();
    }

    /**
     * {@code -Plab.autoInit="Blue Auto"}: pick that OpMode (by its @TeleOp/@Autonomous name or class name)
     * and press INIT. With {@code -Plab.autoStart=2}, also press START 2 seconds later.
     * Used by CI smoke tests and for quick checks; students normally click.
     */
    @SuppressWarnings("unchecked")
    private static void autoInit(VirtualRobotController controller, String wanted) {
        try {
            ComboBox<Class<?>> opModes = (ComboBox<Class<?>>) field(controller, "cbxOpModes");
            Class<?> match = opModes.getItems().stream().filter(c -> wanted.equals(opModeName(c)) || wanted.equals(c.getSimpleName()))
                    .findFirst().orElse(null);
            if (match == null) {
                System.out.println("Partytime lab: lab.autoInit: no OpMode named \"" + wanted + "\"");
                return;
            }
            opModes.setValue(match);
            ((Button) field(controller, "driverButton")).fire();
            System.out.println("Partytime lab: INIT " + opModeName(match));
            String autoStart = System.getProperty("lab.autoStart");
            if (autoStart != null && !autoStart.isBlank()) {
                Button driver = (Button) field(controller, "driverButton");
                javafx.animation.PauseTransition wait = new javafx.animation.PauseTransition(
                        javafx.util.Duration.seconds(Double.parseDouble(autoStart.trim())));
                wait.setOnFinished(e -> { driver.fire(); System.out.println("Partytime lab: START " + opModeName(match)); });
                wait.play();
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("Partytime lab: lab.autoInit failed: " + e);
        }
    }

    /**
     * {@code -Plab.snapshot=/path/shot.png -Plab.snapshotAfter=8}: save a picture of the window after 8 seconds
     * and close the window, as a student would. For docs and checks (CI checks the program then ends).
     */
    private static void scheduleSnapshot(Stage stage) {
        String file = System.getProperty("lab.snapshot");
        if (file == null || file.isBlank()) return;
        double after = Double.parseDouble(System.getProperty("lab.snapshotAfter", "5"));
        javafx.animation.PauseTransition wait = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(after));
        wait.setOnFinished(e -> {
            javafx.scene.image.WritableImage img = stage.getScene().snapshot(null);
            int w = (int) img.getWidth(), h = (int) img.getHeight();
            java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            try {
                javax.imageio.ImageIO.write(out, "png", new java.io.File(file));
                System.out.println("Partytime lab: snapshot " + file);
            } catch (java.io.IOException ex) {
                System.out.println("Partytime lab: snapshot failed: " + ex);
            }
            // Close the window the way a student does (close button), so this also checks the program then ends.
            stage.fireEvent(new javafx.stage.WindowEvent(stage, javafx.stage.WindowEvent.WINDOW_CLOSE_REQUEST));
            stage.close();
        });
        wait.play();
    }

    private static String opModeName(Class<?> c) {
        TeleOp t = c.getAnnotation(TeleOp.class);
        if (t != null && !t.name().isEmpty()) return t.name();
        Autonomous a = c.getAnnotation(Autonomous.class);
        if (a != null && !a.name().isEmpty()) return a.name();
        return c.getSimpleName();
    }

    private static Object field(VirtualRobotController controller, String name) throws ReflectiveOperationException {
        Field f = VirtualRobotController.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(controller);
    }

    @SuppressWarnings("unchecked")
    private static void selectProfileBot(VirtualRobotController controller) {
        try {
            ComboBox<Class<?>> robots = (ComboBox<Class<?>>) field(controller, "cbxConfig");
            // Mecanum or tank, from the profile's drivetrain.type
            robots.setValue(ProfileBots.botClassForSelectedProfile());   // fires setConfig, which builds the robot
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("Partytime lab: could not pre-select the Profile Bot (" + e
                    + "). Pick \"Partytime Profile Bot\" (mecanum) or \"Partytime Tank Bot\" in the robot dropdown.");
        }
    }

    private static void showProfileProblems(ProfileException e) {
        System.out.println(e.getMessage());
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Robot profile needs fixing");
        alert.setHeaderText("The simulator can't build your robot yet. Fix these in the profile file, then run again:");
        TextArea text = new TextArea(String.join("\n", e.problems().stream().map(p -> "• " + p).toList()));
        text.setEditable(false);
        text.setWrapText(true);
        alert.getDialogPane().setContent(text);
        alert.show();
    }
}
