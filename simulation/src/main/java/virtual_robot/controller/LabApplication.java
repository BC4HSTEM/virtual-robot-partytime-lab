package virtual_robot.controller;

import javafx.scene.control.Alert;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import org.bc4hstem.lab.profile.ProfileException;
import org.bc4hstem.lab.profile.ProfileLoader;
import javafx.stage.Stage;
import virtual_robot.robots.classes.PartytimeProfileBot;

import java.lang.reflect.Field;

/**
 * Partytime lab: upstream's window, with one change: it opens on the Partytime Profile Bot instead of upstream's
 * default robot. Upstream's default ({@code Config.DEFAULT_BOT}) is a constant we can't set from
 * outside, so we pick our robot in the dropdown right after the window opens, exactly as a student
 * would. Other robots stay in the dropdown.
 *
 * <p>Lives in upstream's package because upstream loads its window layout relative to this class.
 */
public class LabApplication extends VirtualRobotApplication {

    @Override
    public void start(Stage primaryStage) throws Exception {
        super.start(primaryStage);
        try {
            ProfileLoader.loadSelected();   // check the profile before building a robot from it
        } catch (ProfileException e) {
            showProfileProblems(e);
            return;                         // stay on upstream's robot so the window still works
        }
        selectProfileBot(getControllerHandle());
    }

    @SuppressWarnings("unchecked")
    private static void selectProfileBot(VirtualRobotController controller) {
        try {
            Field f = VirtualRobotController.class.getDeclaredField("cbxConfig");
            f.setAccessible(true);
            ComboBox<Class<?>> robots = (ComboBox<Class<?>>) f.get(controller);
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
