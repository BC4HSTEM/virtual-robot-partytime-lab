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
import virtual_robot.robots.classes.PartytimeProfileBot;

import java.lang.reflect.Field;

/**
 * Partytime lab: upstream's window, with one change: it opens on the Partytime Profile Bot instead of upstream's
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
        Dashboards.start(getControllerHandle());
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
            robots.setValue(PartytimeProfileBot.class);   // fires setConfig, which builds the robot
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("Partytime lab: could not pre-select the Profile Bot (" + e
                    + "). Pick \"Partytime Profile Bot\" in the robot dropdown.");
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
