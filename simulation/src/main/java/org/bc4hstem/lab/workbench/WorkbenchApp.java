package org.bc4hstem.lab.workbench;

import com.qualcomm.robotcore.hardware.configuration.MotorType;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.bc4hstem.lab.profile.ProfileException;
import org.bc4hstem.lab.profile.ProfileLoader;
import org.bc4hstem.lab.profile.RobotProfile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Robot Workbench v1: edit a robot profile in a form and watch the robot drawing change as you type.
 * Saves {@code robot-profiles/<id>.json}, the same file the simulator reads.
 */
public class WorkbenchApp extends Application {

    /** Names the simulator robot always has (upstream's own devices), so code using them still works. */
    private static final Set<String> BUILT_IN = Set.of("imu", "pinpoint", "color_sensor", "voltage_sensor",
            "front_distance", "back_distance", "left_distance", "right_distance",
            "front_left_motor", "front_right_motor", "back_left_motor", "back_right_motor");
    private static final List<String> MOTORS = Arrays.stream(MotorType.values()).map(Enum::name).toList();

    static Path profilesDir = Path.of("robot-profiles");
    static Path teamCodeDir;
    static String initialId;

    private Stage stage;
    private RobotProfile current;
    private Path currentFile;
    private String savedJson = "";
    private boolean loading;
    private String highlight;
    private boolean valid;

    private final ComboBox<String> robotPicker = new ComboBox<>();
    private final Button saveButton = new Button("Save");
    private final Button revertButton = new Button("Undo changes");
    private final Label status = new Label();

    private final TextField nameField = new TextField();
    private final ColorPicker colorPicker = new ColorPicker();
    private final ComboBox<String> driveType = new ComboBox<>();
    private final ComboBox<String> driveMotor = new ComboBox<>();
    private final Map<String, TextField> wheelFields = new LinkedHashMap<>();
    private final ComboBox<String> localizerType = new ComboBox<>();
    private final TextField localizerName = new TextField();
    private final VBox mechanismRows = new VBox(6);
    private final List<MechanismRow> rows = new ArrayList<>();
    private final Label motorFacts = new Label();

    private final Canvas canvas = new Canvas(700, 560);
    private final ListView<String> problems = new ListView<>();
    private final ListView<String> codeNames = new ListView<>();
    private Map<String, Set<String>> codeUses = Map.of();

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        codeUses = HardwareUsage.scan(teamCodeDir);

        BorderPane root = new BorderPane();
        root.setTop(toolbar());
        root.setLeft(form());
        root.setCenter(diagramPane());
        root.setRight(sidePanel());
        root.setStyle("-fx-font-size: 13px;");

        stage.setTitle("Robot Workbench · Partytime lab");
        stage.setScene(new Scene(root, 1380, 760));
        stage.setOnCloseRequest(e -> { if (!confirmDiscard()) e.consume(); });

        reloadPicker(initialId);
        stage.show();

        String snapshot = System.getProperty("lab.workbench.snapshot");
        if (snapshot != null && !snapshot.isBlank()) {
            String focus = System.getProperty("lab.workbench.highlight");
            Platform.runLater(() -> {
                if (focus != null) { highlight = focus; redraw(); }
                Platform.runLater(() -> { saveSnapshot(Path.of(snapshot)); Platform.exit(); });
            });
        }
    }

    // ---- layout ------------------------------------------------------------------------------------

    private Node toolbar() {
        Label title = new Label("Robot");
        title.setStyle("-fx-font-weight: bold;");
        robotPicker.setPrefWidth(200);
        robotPicker.setOnAction(e -> {
            String id = robotPicker.getValue();
            if (loading || id == null || (current != null && id.equals(current.id))) return;
            if (!confirmDiscard()) { selectQuietly(current.id); return; }
            open(profilesDir.resolve(id + ".json"));
        });
        Button newButton = new Button("New robot…");
        newButton.setOnAction(e -> newRobot());
        saveButton.setDefaultButton(true);
        saveButton.setOnAction(e -> save());
        revertButton.setOnAction(e -> { if (currentFile != null && Files.exists(currentFile)) open(currentFile); });
        Label folder = new Label("Folder: " + profilesDir.toAbsolutePath().normalize());
        folder.setStyle("-fx-text-fill: #6b7280;");
        Pane spacer = new Pane();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(10, title, robotPicker, newButton, new Separator(), saveButton, revertButton, status, spacer, folder);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 14, 10, 14));
        bar.setStyle("-fx-background-color: #eef1f6; -fx-border-color: transparent transparent #d5dae3 transparent;");
        return bar;
    }

    private Node form() {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.setPadding(new Insets(14));
        g.getColumnConstraints().addAll(new javafx.scene.layout.ColumnConstraints(95), new javafx.scene.layout.ColumnConstraints(230));
        int r = 0;

        g.add(heading("Robot"), 0, r++, 2, 1);
        g.addRow(r++, new Label("Name"), nameField);
        g.addRow(r++, new Label("Color"), colorPicker);

        g.add(heading("Drivetrain"), 0, r++, 2, 1);
        driveType.getItems().setAll("mecanum");
        g.addRow(r++, new Label("Type"), driveType);
        driveMotor.getItems().setAll(MOTORS);
        driveMotor.setMaxWidth(Double.MAX_VALUE);
        driveMotor.setCellFactory(lv -> motorCell());
        driveMotor.setButtonCell(motorCell());
        g.addRow(r++, new Label("Motors"), driveMotor);
        motorFacts.setWrapText(true);
        motorFacts.setMaxWidth(300);
        motorFacts.setStyle("-fx-text-fill: #374151; -fx-font-size: 12px;");
        g.add(motorFacts, 0, r++, 2, 1);
        for (String wheel : List.of("frontLeft", "frontRight", "backLeft", "backRight")) {
            TextField f = new TextField();
            f.setPromptText("hardware name");
            focusHighlights(f, wheel);
            wheelFields.put(wheel, f);
            g.addRow(r++, new Label(wheel), f);
        }

        g.add(heading("Odometry"), 0, r++, 2, 1);
        localizerType.getItems().setAll("pinpoint", "none");
        g.addRow(r++, new Label("Type"), localizerType);
        localizerName.setPromptText("e.g. odo");
        focusHighlights(localizerName, "localizer");
        g.addRow(r++, new Label("Name"), localizerName);

        g.add(heading("Mechanisms"), 0, r++, 2, 1);
        g.add(mechanismRows, 0, r++, 2, 1);
        Button add = new Button("+ Add mechanism");
        add.setOnAction(e -> { addRow(new RobotProfile.Mechanism()); onEdit(); });
        g.add(add, 0, r, 2, 1);

        ChangeListener<Object> edit = (o, a, b) -> onEdit();
        nameField.textProperty().addListener(edit);
        colorPicker.valueProperty().addListener(edit);
        driveType.valueProperty().addListener(edit);
        driveMotor.valueProperty().addListener(edit);
        wheelFields.values().forEach(f -> f.textProperty().addListener(edit));
        localizerType.valueProperty().addListener(edit);
        localizerName.textProperty().addListener(edit);

        ScrollPane scroll = new ScrollPane(g);
        scroll.setFitToWidth(true);
        scroll.setPrefWidth(370);
        return scroll;
    }

    private Node diagramPane() {
        Pane pane = new Pane(canvas);
        pane.setStyle("-fx-background-color: " + toHex(RobotDiagram.BACKGROUND) + ";");
        canvas.widthProperty().bind(pane.widthProperty());
        canvas.heightProperty().bind(pane.heightProperty());
        canvas.widthProperty().addListener((o, a, b) -> redraw());
        canvas.heightProperty().addListener((o, a, b) -> redraw());
        return pane;
    }

    private Node sidePanel() {
        problems.setPrefHeight(220);
        problems.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(String s, boolean empty) {
                super.updateItem(s, empty);
                setText(empty ? null : s);
                setWrapText(true);
                setPrefWidth(0);
                setStyle(empty || s == null ? "" : s.startsWith("✓") ? "-fx-text-fill: #15803d;" : "-fx-text-fill: #b91c1c;");
            }
        });
        codeNames.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(String s, boolean empty) {
                super.updateItem(s, empty);
                setText(empty ? null : s);
                setTooltip(null);
                if (empty || s == null) { setStyle(""); return; }
                setStyle(s.startsWith("✗") ? "-fx-text-fill: #b91c1c;" : s.startsWith("•") ? "-fx-text-fill: #6b7280;" : "-fx-text-fill: #15803d;");
                String name = s.substring(2).split(" ")[0].replace("\"", "");
                Set<String> files = codeUses.get(name);
                if (files != null) setTooltip(new Tooltip("Used in:\n" + String.join("\n", files)));
            }
        });
        Label codeHelp = new Label(teamCodeDir == null ? "No TeamCode folder given." :
                "Names your robot code asks for. ✗ = not on this robot yet. Hover for the files.");
        codeHelp.setWrapText(true);
        codeHelp.setStyle("-fx-text-fill: #6b7280; -fx-font-size: 12px;");
        VBox box = new VBox(8, heading("Checks"), problems, heading("Hardware names in TeamCode"), codeHelp, codeNames);
        VBox.setVgrow(codeNames, Priority.ALWAYS);
        box.setPadding(new Insets(14));
        box.setPrefWidth(330);
        return box;
    }

    // ---- loading and saving --------------------------------------------------------------------------

    private void reloadPicker(String select) {
        List<String> ids = new ArrayList<>();
        if (Files.isDirectory(profilesDir)) {
            try (Stream<Path> s = Files.list(profilesDir)) {
                s.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json")).sorted()
                        .forEach(n -> ids.add(n.substring(0, n.length() - 5)));
            } catch (IOException e) {
                status.setText("Can't read " + profilesDir + ": " + e.getMessage());
            }
        }
        loading = true;
        robotPicker.getItems().setAll(ids);
        loading = false;
        if (ids.isEmpty()) {
            startFromExample();
            return;
        }
        String id = select != null && ids.contains(select) ? select : ids.get(0);
        open(profilesDir.resolve(id + ".json"));
    }

    private void open(Path file) {
        RobotProfile p;
        try {
            p = ProfileLoader.load(file);
        } catch (ProfileException e) {
            // Load what we can so the student can fix it here.
            try {
                p = new com.google.gson.Gson().fromJson(Files.readString(file), RobotProfile.class);
            } catch (Exception ex) {
                alert("Can't open " + file.getFileName(), e.getMessage());
                return;
            }
        }
        currentFile = file;
        show(p);
        savedJson = ProfileLoader.toJson(current);
        updateStatus();
    }

    private void startFromExample() {
        try (var in = ProfileLoader.class.getResourceAsStream(ProfileLoader.EXAMPLE_RESOURCE)) {
            RobotProfile p = ProfileLoader.parse(new InputStreamReader(Objects.requireNonNull(in), StandardCharsets.UTF_8), "example");
            p.id = "my-robot";
            p.name = "My Robot";
            currentFile = profilesDir.resolve("my-robot.json");
            show(p);
            savedJson = "";
            updateStatus();
        } catch (IOException e) {
            alert("Can't load the example robot", e.getMessage());
        }
    }

    private void show(RobotProfile p) {
        loading = true;
        try {
            current = p;
            if (current.drivetrain == null) current.drivetrain = new RobotProfile.Drivetrain();
            if (current.localizer == null) { current.localizer = new RobotProfile.Localizer(); current.localizer.type = "none"; }
            if (current.mechanisms == null) current.mechanisms = new ArrayList<>();
            selectQuietly(current.id);
            nameField.setText(nz(p.name));
            try { colorPicker.setValue(Color.web(p.color)); } catch (RuntimeException e) { colorPicker.setValue(Color.web("#ffd23f")); }
            driveType.setValue(p.drivetrain.type);
            driveMotor.setValue(p.drivetrain.motorType);
            wheelFields.forEach((k, f) -> f.setText(nz(p.drivetrain.motors == null ? null : p.drivetrain.motors.get(k))));
            localizerType.setValue(p.localizer.type);
            localizerName.setText(nz(p.localizer.name));
            rows.clear();
            mechanismRows.getChildren().clear();
            for (RobotProfile.Mechanism m : p.mechanisms) addRow(m);
        } finally {
            loading = false;
        }
        onEdit();
    }

    private void save() {
        if (current == null) return;
        try {
            Files.createDirectories(profilesDir);
            ProfileLoader.write(current, currentFile);
            savedJson = ProfileLoader.toJson(current);
            reloadPickerKeeping();
            status.setText("Saved " + currentFile.getFileName() + ". Commit it on your robot's branch.");
            status.setStyle("-fx-text-fill: #15803d;");
        } catch (ProfileException e) {
            alert("Fix these first", String.join("\n", e.problems()));
        } catch (IOException e) {
            alert("Couldn't save", e.getMessage());
        }
    }

    private void reloadPickerKeeping() {
        loading = true;
        try (Stream<Path> s = Files.list(profilesDir)) {
            robotPicker.getItems().setAll(s.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json")).sorted()
                    .map(n -> n.substring(0, n.length() - 5)).toList());
        } catch (IOException ignored) {
        } finally {
            loading = false;
        }
        selectQuietly(current.id);
    }

    private void newRobot() {
        if (!confirmDiscard()) return;
        TextInputDialog d = new TextInputDialog();
        d.setTitle("New robot");
        d.setHeaderText("Starts as a copy of \"" + nz(current == null ? null : current.name) + "\".\n"
                + "Robot id: lowercase, e.g. yellow. It names the file and the bots/<id>/main branch.");
        d.setContentText("id:");
        d.showAndWait().map(String::trim).ifPresent(id -> {
            if (!id.matches("[a-z0-9][a-z0-9-]*")) { alert("Not a valid id", "Use lowercase letters, numbers and dashes, e.g. yellow"); return; }
            Path file = profilesDir.resolve(id + ".json");
            if (Files.exists(file)) { alert("Already exists", file.getFileName() + " is already a robot. Pick it in the list."); return; }
            RobotProfile copy = current == null ? new RobotProfile() : ProfileLoader.copy(current);
            copy.id = id;
            copy.name = Character.toUpperCase(id.charAt(0)) + id.substring(1) + " Bot";
            currentFile = file;
            savedJson = "";
            show(copy);
        });
    }

    // ---- editing -------------------------------------------------------------------------------------

    private void onEdit() {
        if (loading || current == null) return;
        current.name = nameField.getText();
        current.color = toHex(colorPicker.getValue());
        current.drivetrain.type = driveType.getValue();
        current.drivetrain.motorType = driveMotor.getValue();
        Map<String, String> motors = new LinkedHashMap<>();
        wheelFields.forEach((k, f) -> motors.put(k, f.getText().trim()));
        current.drivetrain.motors = motors;
        current.localizer.type = localizerType.getValue();
        current.localizer.name = "pinpoint".equals(localizerType.getValue()) ? localizerName.getText().trim() : null;
        localizerName.setDisable(!"pinpoint".equals(localizerType.getValue()));
        current.mechanisms = new ArrayList<>(rows.stream().map(MechanismRow::read).toList());

        motorFacts.setText(motorFactsText(current.drivetrain.motorType));
        List<String> found = ProfileLoader.validate(current);
        problems.getItems().setAll(found.isEmpty() ? List.of("✓ Ready to save and simulate") : found.stream().map(s -> "✗ " + s).toList());
        valid = found.isEmpty();
        updateCodeNames();
        updateStatus();
        redraw();
    }

    private void updateCodeNames() {
        Set<String> onRobot = new HashSet<>();
        current.drivetrain.motors.values().forEach(onRobot::add);
        if (current.localizer.name != null) onRobot.add(current.localizer.name);
        current.mechanisms.forEach(m -> { if (m.name != null) onRobot.add(m.name); });
        List<String> missing = new ArrayList<>(), present = new ArrayList<>(), builtIn = new ArrayList<>();
        codeUses.forEach((name, files) -> {
            String line = "\"" + name + "\"  (" + files.size() + (files.size() == 1 ? " file)" : " files)");
            if (onRobot.contains(name)) present.add("✓ " + line);
            else if (BUILT_IN.contains(name)) builtIn.add("• " + line + " built into the simulator");
            else missing.add("✗ " + line);
        });
        List<String> all = new ArrayList<>(missing);
        all.addAll(present);
        all.addAll(builtIn);
        codeNames.getItems().setAll(all);
    }

    private void updateStatus() {
        boolean dirty = current != null && !ProfileLoader.toJson(current).equals(savedJson);
        status.setText(dirty ? "● Unsaved changes" : current == null ? "" : "Saved");
        status.setStyle(dirty ? "-fx-text-fill: #b45309;" : "-fx-text-fill: #6b7280;");
        revertButton.setDisable(!dirty || savedJson.isEmpty());
        saveButton.setDisable(!dirty || !valid);
    }

    private void redraw() {
        RobotDiagram.draw(canvas.getGraphicsContext2D(), canvas.getWidth(), canvas.getHeight(), current, highlight);
    }

    private void focusHighlights(Node field, String key) {
        field.focusedProperty().addListener((o, was, is) -> {
            if (is) highlight = key;
            else if (key.equals(highlight)) highlight = null;
            redraw();
        });
    }

    static String motorFactsText(String motorType) {
        try {
            MotorInfo m = MotorInfo.of(motorType);
            return String.format("%s%nSimulator: %.0f RPM max, %.1f encoder ticks per turn.%n"
                            + "On %.0f in wheels: %.1f ticks per inch, top speed about %.0f in/s (%.1f m/s).",
                    m.realName(), m.simMaxRpm(), m.ticksPerRev(), MotorInfo.WHEEL_DIAMETER_IN, m.ticksPerInch(),
                    m.topSpeedInPerSec(), m.topSpeedInPerSec() * 0.0254);
        } catch (RuntimeException e) {
            return "Pick the motor model on the wheels.";
        }
    }

    private void addRow(RobotProfile.Mechanism m) {
        MechanismRow row = new MechanismRow(m);
        rows.add(row);
        mechanismRows.getChildren().add(row.box);
    }

    /** One mechanism in the form: type, name, motor model (motors) or top speed (CR servos), remove. */
    private final class MechanismRow {
        final ComboBox<String> type = new ComboBox<>();
        final TextField name = new TextField();
        final ComboBox<String> motor = new ComboBox<>();
        final TextField speed = new TextField();
        final RobotProfile.Mechanism original;
        final VBox box;

        MechanismRow(RobotProfile.Mechanism m) {
            original = m;
            type.getItems().setAll("motor", "servo", "crservo");
            type.setValue(m.type == null ? "motor" : m.type);
            name.setText(nz(m.name));
            name.setPromptText("hardware name");
            motor.getItems().setAll(MOTORS);
            motor.setCellFactory(lv -> motorCell());
            motor.setButtonCell(motorCell());
            motor.setValue(m.motorType == null ? "Gobilda192" : m.motorType);
            speed.setText(m.maxDegreesPerSecond == null ? "" : String.valueOf(m.maxDegreesPerSecond));
            speed.setPromptText("°/s, default 360");
            Button remove = new Button("✕");
            remove.setTooltip(new Tooltip("Remove this mechanism"));
            HBox top = new HBox(6, type, name, remove);
            HBox.setHgrow(name, Priority.ALWAYS);
            box = new VBox(4, top, motor, speed);
            box.setPadding(new Insets(6));
            box.setStyle("-fx-background-color: #f4f6fa; -fx-background-radius: 6;");
            ChangeListener<Object> edit = (o, a, b) -> { syncVisibility(); onEdit(); };
            type.valueProperty().addListener(edit);
            name.textProperty().addListener(edit);
            motor.valueProperty().addListener(edit);
            speed.textProperty().addListener(edit);
            remove.setOnAction(e -> { rows.remove(this); mechanismRows.getChildren().remove(box); onEdit(); });
            for (Node n : List.of(type, name, motor, speed)) {
                n.focusedProperty().addListener((o, was, is) -> {
                    int i = rows.indexOf(this);
                    if (is) highlight = "mech:" + i;
                    redraw();
                });
            }
            syncVisibility();
        }

        void syncVisibility() {
            boolean isMotor = "motor".equals(type.getValue());
            boolean isCr = "crservo".equals(type.getValue());
            motor.setVisible(isMotor); motor.setManaged(isMotor);
            speed.setVisible(isCr); speed.setManaged(isCr);
        }

        RobotProfile.Mechanism read() {
            RobotProfile.Mechanism m = new RobotProfile.Mechanism();
            m.type = type.getValue();
            m.name = name.getText().trim();
            m.notes = original.notes;
            if ("motor".equals(m.type)) m.motorType = motor.getValue();
            if ("crservo".equals(m.type) && !speed.getText().isBlank()) {
                try { m.maxDegreesPerSecond = Double.parseDouble(speed.getText().trim()); }
                catch (NumberFormatException e) { m.maxDegreesPerSecond = -1.0; }   // reported by the checks
            }
            return m;
        }
    }

    // ---- helpers -------------------------------------------------------------------------------------

    private static ListCell<String> motorCell() {
        return new ListCell<>() {
            @Override protected void updateItem(String s, boolean empty) {
                super.updateItem(s, empty);
                if (empty || s == null) { setText(null); return; }
                try { setText(MotorInfo.realName(MotorType.valueOf(s))); } catch (RuntimeException e) { setText(s); }
            }
        };
    }

    private void selectQuietly(String id) {
        boolean was = loading;   // may be called while the form is being filled: keep that guard on
        loading = true;
        try {
            if (id != null && !robotPicker.getItems().contains(id)) robotPicker.getItems().add(id);
            robotPicker.setValue(id);
        } finally {
            loading = was;
        }
    }

    private boolean confirmDiscard() {
        if (current == null || ProfileLoader.toJson(current).equals(savedJson)) return true;
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, "Your changes to " + nz(current.name) + " aren't saved. Throw them away?",
                ButtonType.YES, ButtonType.NO);
        a.setHeaderText(null);
        return a.showAndWait().filter(b -> b == ButtonType.YES).isPresent();
    }

    private static Label heading(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-padding: 8 0 0 0;");
        return l;
    }

    private void alert(String header, String body) {
        Alert a = new Alert(Alert.AlertType.ERROR, body);
        a.setHeaderText(header);
        a.initOwner(stage);
        a.show();
    }

    private void saveSnapshot(Path file) {
        WritableImage img = stage.getScene().snapshot(null);
        PixelReader r = img.getPixelReader();
        int w = (int) img.getWidth(), h = (int) img.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out.setRGB(x, y, r.getArgb(x, y));
        try {
            ImageIO.write(out, "png", file.toFile());
            System.out.println("Workbench snapshot: " + file);
        } catch (IOException e) {
            System.out.println("Workbench snapshot failed: " + e);
        }
    }

    static String toHex(Color c) {
        return String.format("#%02x%02x%02x", Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255), Math.round(c.getBlue() * 255));
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
