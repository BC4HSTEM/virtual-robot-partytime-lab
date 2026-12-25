package org.bc4hstem.lab.workbench;

import com.qualcomm.hardware.rev.RevBlinkinLedDriver;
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
import org.bc4hstem.lab.profile.DriverHubConfig;
import org.bc4hstem.lab.profile.HubPorts;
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
            "front_left_motor", "front_right_motor", "back_left_motor", "back_right_motor",
            "left_motor", "right_motor", "simStartPose");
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
    private final Map<String, TextField> wheelFields = new LinkedHashMap<>();   // mecanum and tank wheels; only one set shows
    private final Map<String, Label> wheelLabels = new LinkedHashMap<>();
    private final TextField wheelDiameterField = new TextField(), trackWidthField = new TextField();   // tank only
    private final Label wheelDiameterLabel = new Label("Wheel Ø (in)"), trackWidthLabel = new Label("Track width (in)");
    private final ComboBox<String> localizerType = new ComboBox<>();
    private final TextField localizerName = new TextField();
    private final VBox mechanismRows = new VBox(6);
    private final List<MechanismRow> rows = new ArrayList<>();
    private final Label motorFacts = new Label();
    private final TextField batteryField = new TextField();

    // game pieces (profile "balls")
    private final javafx.scene.control.CheckBox ballsOn = new javafx.scene.control.CheckBox("This robot picks up and launches game pieces");
    private final GridPane ballsGrid = new GridPane();
    private final TextField ballsCapacity = new TextField(), ballsPreload = new TextField(), ballsPerDeg = new TextField(),
            ballsAngle = new TextField(), ballsHeight = new TextField(), ballsIntakeWidth = new TextField(), ballsGateAt = new TextField();
    private final ComboBox<String> ballsIntake = new ComboBox<>(), ballsFeeder = new ComboBox<>(), ballsGate = new ComboBox<>(),
            ballsLauncher = new ComboBox<>(), ballsTurret = new ComboBox<>(), ballsIntakeSide = new ComboBox<>(), ballsLaunchSide = new ComboBox<>(), ballsGateWay = new ComboBox<>(),
            ballsWheelLeft = new ComboBox<>(), ballsWheelRight = new ComboBox<>();
    private static final String NONE = "(none)";

    private final Canvas plot = new Canvas(700, 240);
    private final TextField plotTarget = new TextField();
    private final Label plotFacts = new Label();
    private FlywheelPlot.Run plotRun;
    private int plotRow = -1;          // the flywheel row being edited, or -1 for the first flywheel
    private double hoverX = -1;

    // hub ports (profile "wiring"): "control.motor0" -> its picker
    private final Map<String, ComboBox<String>> portBoxes = new LinkedHashMap<>();
    private final Label wiringFacts = new Label();
    // devices on ports that the simulator doesn't model: name -> Driver Hub type
    private final Map<String, String> otherTypes = new LinkedHashMap<>();
    private final VBox otherRows = new VBox(4);
    private final Label where = new Label();
    private final javafx.scene.control.CheckBox secondHub = new javafx.scene.control.CheckBox("This robot has a second Expansion Hub");
    private final ScrollPane hubsScroll = new ScrollPane();
    private List<String> otherShown = List.of();
    /** TeamCode/src/main/res/xml: where Save writes the Driver Hub configuration (null in the bare lab). */
    private static final Path configDir = System.getProperty("lab.hardwareConfigDir") == null ? null
            : Path.of(System.getProperty("lab.hardwareConfigDir"));
    private final javafx.scene.control.TabPane bottomTabs = new javafx.scene.control.TabPane();

    private final Canvas canvas = new Canvas(700, 560);
    private ScrollPane formScroll;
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
        root.setBottom(org.bc4hstem.lab.OutputPanel.create(stage, false));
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
                if ("hubs".equals(System.getProperty("lab.workbench.tab"))) bottomTabs.getSelectionModel().select(1);
                String scrollTo = System.getProperty("lab.workbench.scroll");   // 0 = top of the form, 1 = bottom
                boolean hubsTab = "hubs".equals(System.getProperty("lab.workbench.tab"));
                if (scrollTo != null) (hubsTab ? hubsScroll : formScroll).setVvalue(Double.parseDouble(scrollTo));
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
        batteryField.setPromptText("volts, default 12.5");
        batteryField.setTooltip(new Tooltip("Battery voltage for the simulator. Fresh ≈ 13 V, tired ≈ 12 V or less.\nLower voltage = lower top speed for every motor."));
        g.addRow(r++, new Label("Battery (V)"), batteryField);

        g.add(heading("Drivetrain"), 0, r++, 2, 1);
        driveType.getItems().setAll(ProfileLoader.DRIVETRAINS);
        driveType.setTooltip(new Tooltip("mecanum: four wheels (frontLeft, frontRight, backLeft, backRight)\ntank: two drive wheels (left, right)"));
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
        List<String> allWheels = new ArrayList<>(ProfileLoader.WHEELS);
        allWheels.addAll(ProfileLoader.TANK_WHEELS);
        for (String wheel : allWheels) {
            TextField f = new TextField();
            f.setPromptText("hardware name");
            focusHighlights(f, wheel);
            wheelFields.put(wheel, f);
            Label l = new Label(wheel);
            wheelLabels.put(wheel, l);
            g.addRow(r++, l, f);
        }
        wheelDiameterField.setPromptText("default 4");
        wheelDiameterField.setTooltip(new Tooltip("Drive wheel diameter in inches. Sets ticks per inch and top speed."));
        trackWidthField.setPromptText("default 16");
        trackWidthField.setTooltip(new Tooltip("Distance between the left and right wheels, center to center, inches.\nWider = turns more slowly for the same wheel speeds."));
        g.addRow(r++, wheelDiameterLabel, wheelDiameterField);
        g.addRow(r++, trackWidthLabel, trackWidthField);

        g.add(heading("Odometry"), 0, r++, 2, 1);
        localizerType.getItems().setAll(ProfileLoader.LOCALIZERS);
        localizerType.setTooltip(new Tooltip("pinpoint: a goBILDA Pinpoint (give its hardware name)\n"
                + "driveEncoders: your code works out the pose from the drive motor encoders and the IMU\nnone: no odometry"));
        g.addRow(r++, new Label("Type"), localizerType);
        localizerName.setPromptText("e.g. odo");
        focusHighlights(localizerName, "localizer");
        g.addRow(r++, new Label("Name"), localizerName);

        g.add(heading("Mechanisms"), 0, r++, 2, 1);
        g.add(mechanismRows, 0, r++, 2, 1);
        Button add = new Button("+ Add mechanism");
        add.setOnAction(e -> { addRow(new RobotProfile.Mechanism()); onEdit(); });
        g.add(add, 0, r++, 2, 1);

        g.add(heading("Game pieces"), 0, r++, 2, 1);
        g.add(ballsOn, 0, r++, 2, 1);
        g.add(ballsForm(), 0, r, 2, 1);

        ChangeListener<Object> edit = (o, a, b) -> onEdit();
        nameField.textProperty().addListener(edit);
        colorPicker.valueProperty().addListener(edit);
        driveType.valueProperty().addListener(edit);
        driveMotor.valueProperty().addListener(edit);
        wheelFields.values().forEach(f -> f.textProperty().addListener(edit));
        wheelDiameterField.textProperty().addListener(edit);
        trackWidthField.textProperty().addListener(edit);
        localizerType.valueProperty().addListener(edit);
        localizerName.textProperty().addListener(edit);
        batteryField.textProperty().addListener(edit);
        ballsOn.selectedProperty().addListener(edit);
        for (TextField f : List.of(ballsCapacity, ballsPreload, ballsPerDeg, ballsAngle, ballsHeight, ballsIntakeWidth, ballsGateAt)) f.textProperty().addListener(edit);
        for (ComboBox<String> c : List.of(ballsIntake, ballsFeeder, ballsGate, ballsLauncher, ballsTurret, ballsIntakeSide, ballsLaunchSide, ballsGateWay,
                ballsWheelLeft, ballsWheelRight)) c.valueProperty().addListener(edit);

        ScrollPane scroll = new ScrollPane(g);
        formScroll = scroll;
        scroll.setFitToWidth(true);
        scroll.setPrefWidth(370);
        return scroll;
    }

    private Node ballsForm() {
        ballsGrid.setHgap(6);
        ballsGrid.setVgap(5);
        for (TextField f : List.of(ballsCapacity, ballsPreload, ballsPerDeg, ballsAngle, ballsHeight, ballsIntakeWidth, ballsGateAt)) f.setPrefWidth(60);
        for (ComboBox<String> c : List.of(ballsIntake, ballsFeeder, ballsGate, ballsLauncher, ballsTurret, ballsWheelLeft)) c.setPrefWidth(100);
        ballsWheelRight.setPrefWidth(78);
        for (ComboBox<String> c : List.of(ballsIntakeSide, ballsLaunchSide)) c.setPrefWidth(78);
        ballsGateWay.setPrefWidth(82);
        ballsGrid.getColumnConstraints().addAll(new javafx.scene.layout.ColumnConstraints(52), new javafx.scene.layout.ColumnConstraints(100),
                new javafx.scene.layout.ColumnConstraints(82), new javafx.scene.layout.ColumnConstraints(78));
        ballsIntakeSide.getItems().setAll(ProfileLoader.SIDES);
        ballsLaunchSide.getItems().setAll(ProfileLoader.SIDES);
        ballsGateWay.getItems().setAll("above", "below");
        int r = 0;
        ballsGrid.addRow(r++, small("Holds"), ballsCapacity, small("Starts with"), ballsPreload);
        ballsGrid.addRow(r++, small("Intake"), ballsIntake, small("on the"), ballsIntakeSide);
        ballsGrid.addRow(r++, small("Width in"), ballsIntakeWidth);
        ballsGrid.addRow(r++, small("Wheel L"), ballsWheelLeft, small("Wheel R"), ballsWheelRight);
        ballsGrid.addRow(r++, small("Feeder"), ballsFeeder, small("°/ball"), ballsPerDeg);
        ballsGrid.addRow(r++, small("Gate"), ballsGate, ballsGateWay, ballsGateAt);
        ballsGateAt.setPrefWidth(60);
        ballsGateWay.setTooltip(new Tooltip("Open when the servo is above (or below) this position."));
        ballsGrid.addRow(r++, small("Launcher"), ballsLauncher, small("out the"), ballsLaunchSide);
        ballsGrid.addRow(r++, small("Turret"), ballsTurret);
        ballsGrid.addRow(r, small("Angle °"), ballsAngle, small("Height in"), ballsHeight);
        ballsTurret.setTooltip(new Tooltip("Turret that aims the launcher. Pieces then leave from its pivot, the way it points,\ninstead of out of the launch side. (none) = no turret."));
        ballsIntakeWidth.setTooltip(new Tooltip("Width of the intake opening, inches."));
        Tooltip wheels = new Tooltip("CR servo wheels at the two ends of the intake, drawn turning in the simulator so you can check\n"
                + "their direction. Mirror mount assumed: the right one needs setDirection(REVERSE). (none) = no wheels.");
        ballsWheelLeft.setTooltip(wheels);
        ballsWheelRight.setTooltip(wheels);
        ballsIntake.setTooltip(new Tooltip("Motor that picks game pieces up. Positive power pulls them in."));
        ballsFeeder.setTooltip(new Tooltip("Moves pieces to the launcher, one per \"°/ball\" of forward turning (360 ÷ slots)."));
        ballsGate.setTooltip(new Tooltip("Servo that must be open for pieces to reach the launcher. Its real position lags the command."));
        ballsAngle.setTooltip(new Tooltip("Launch angle above the floor, set by the hood."));
        ballsCapacity.setTooltip(new Tooltip("Most game pieces the robot can hold."));
        ballsPreload.setTooltip(new Tooltip("Loaded at every INIT."));
        return ballsGrid;
    }

    private void fillBallsForm(RobotProfile p) {
        RobotProfile.Balls b = p.balls == null ? new RobotProfile.Balls() : p.balls;
        ballsOn.setSelected(p.balls != null);
        refreshBallChoices();
        ballsCapacity.setText(String.valueOf(b.capacity));
        ballsPreload.setText(String.valueOf(b.preload));
        ballsIntake.setValue(b.intake == null ? NONE : b.intake);
        ballsIntakeSide.setValue(b.intakeSide);
        ballsIntakeWidth.setText(num(b.intakeWidthIn));
        ballsWheelLeft.setValue(b.intakeWheels == null || b.intakeWheels.left == null ? NONE : b.intakeWheels.left);
        ballsWheelRight.setValue(b.intakeWheels == null || b.intakeWheels.right == null ? NONE : b.intakeWheels.right);
        ballsFeeder.setValue(b.feeder == null ? NONE : b.feeder);
        ballsPerDeg.setText(num(b.degreesPerBall));
        ballsGate.setValue(b.gate == null ? NONE : b.gate);
        ballsGateWay.setValue(b.gateOpenBelow != null ? "below" : "above");
        ballsGateAt.setText(num(b.gateOpenBelow != null ? b.gateOpenBelow : b.gateOpenAbove == null ? 0.5 : b.gateOpenAbove));
        ballsLauncher.setValue(b.launcher == null ? NONE : b.launcher);
        ballsLaunchSide.setValue(b.launchSide);
        ballsTurret.setValue(b.turret == null ? NONE : b.turret);
        ballsAngle.setText(num(b.launchAngleDeg));
        ballsHeight.setText(num(b.launchHeightIn));
    }

    /** The mechanism pickers list the robot's current mechanism names. */
    private void refreshBallChoices() {
        List<String> names = new ArrayList<>();
        names.add(NONE);
        for (MechanismRow row : rows) { String n = row.name.getText().trim(); if (!n.isEmpty()) names.add(n); }
        for (ComboBox<String> c : List.of(ballsIntake, ballsFeeder, ballsGate, ballsLauncher, ballsTurret, ballsWheelLeft, ballsWheelRight)) {
            String keep = c.getValue();
            if (!c.getItems().equals(names)) c.getItems().setAll(names);
            if (keep != null && !names.contains(keep)) c.getItems().add(keep);   // still shown, and the checks explain
            c.setValue(keep);
        }
    }

    private RobotProfile.Balls readBalls() {
        if (!ballsOn.isSelected()) return null;
        RobotProfile.Balls b = new RobotProfile.Balls();
        b.capacity = (int) Math.round(parse(ballsCapacity));
        b.preload = (int) Math.round(parse(ballsPreload));
        b.intake = pick(ballsIntake);
        b.intakeSide = ballsIntakeSide.getValue();
        b.intakeWidthIn = parse(ballsIntakeWidth);
        String wheelLeft = pick(ballsWheelLeft), wheelRight = pick(ballsWheelRight);
        if (wheelLeft != null || wheelRight != null) {   // one alone is kept, and the checks ask for the other
            b.intakeWheels = new RobotProfile.IntakeWheels();
            b.intakeWheels.left = wheelLeft;
            b.intakeWheels.right = wheelRight;
        }
        b.feeder = pick(ballsFeeder);
        b.degreesPerBall = parse(ballsPerDeg);
        b.gate = pick(ballsGate);
        boolean below = "below".equals(ballsGateWay.getValue());
        b.gateOpenAbove = b.gate == null || below ? null : parse(ballsGateAt);
        b.gateOpenBelow = b.gate == null || !below ? null : parse(ballsGateAt);
        b.launcher = pick(ballsLauncher);
        b.launchSide = ballsLaunchSide.getValue();
        b.turret = pick(ballsTurret);
        b.launchAngleDeg = parse(ballsAngle);
        b.launchHeightIn = parse(ballsHeight);
        return b;
    }

    private static String pick(ComboBox<String> c) {
        return c.getValue() == null || NONE.equals(c.getValue()) ? null : c.getValue();
    }

    private Node diagramPane() {
        javafx.scene.control.Tab fly = new javafx.scene.control.Tab("Flywheel", plotPane());
        javafx.scene.control.Tab hubs = new javafx.scene.control.Tab("Hubs & ports", hubsPane());
        bottomTabs.getTabs().setAll(fly, hubs);
        bottomTabs.setTabClosingPolicy(javafx.scene.control.TabPane.TabClosingPolicy.UNAVAILABLE);
        javafx.scene.control.SplitPane split = new javafx.scene.control.SplitPane(diagramOnly(), bottomTabs);
        // The hub ports need more room than the plot: raise the divider while that tab is open.
        bottomTabs.getSelectionModel().selectedIndexProperty().addListener((o, a, b) ->
                split.setDividerPositions(b.intValue() == 1 ? 0.5 : 0.62));
        split.setOrientation(javafx.geometry.Orientation.VERTICAL);
        split.setDividerPositions(0.62);
        return split;
    }

    private Node plotPane() {
        Pane holder = new Pane(plot);
        plot.widthProperty().bind(holder.widthProperty());
        plot.heightProperty().bind(holder.heightProperty());
        plot.widthProperty().addListener((o, a, b) -> drawPlot());
        plot.heightProperty().addListener((o, a, b) -> drawPlot());
        plot.setOnMouseMoved(e -> { hoverX = e.getX(); drawPlot(); });
        plot.setOnMouseExited(e -> { hoverX = -1; drawPlot(); });
        plotTarget.setPrefWidth(80);
        plotTarget.setPromptText("ticks/s");
        plotTarget.setTooltip(new Tooltip("Try any speed your code might ask for with setVelocity(). Not saved."));
        plotTarget.textProperty().addListener((o, a, b) -> updatePlot());
        plotFacts.setWrapText(true);
        plotFacts.setStyle("-fx-text-fill: #374151; -fx-font-size: 12px;");
        Label tryLabel = new Label("Try a target:");
        HBox controls = new HBox(8, tryLabel, plotTarget, new Label("ticks/s"));
        controls.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(6, holder, controls, plotFacts);
        VBox.setVgrow(holder, Priority.ALWAYS);
        box.setPadding(new Insets(8, 12, 10, 12));
        box.setStyle("-fx-background-color: white;");
        box.setMinHeight(150);
        return box;
    }

    /** Both hubs' ports, like the Driver Hub configuration screen: pick the device plugged into each one. */
    private Node hubsPane() {
        Label help = new Label("Which port is each device plugged into? Same names as the Driver Hub configuration. "
                + "Saved in the robot profile, so it lives on GitHub with the code.");
        help.setWrapText(true);
        help.setStyle("-fx-text-fill: #374151; -fx-font-size: 12px;");
        wiringFacts.setWrapText(true);
        wiringFacts.setStyle("-fx-font-size: 12px;");
        Button importButton = new Button("Read a Driver Hub file…");
        importButton.setTooltip(new Tooltip("Take the ports from a configuration file pulled off the robot (/sdcard/FIRST/<name>.xml)"));
        importButton.setOnAction(e -> importDriverHubFile());
        where.setWrapText(true);
        where.setStyle("-fx-text-fill: #6b7280; -fx-font-size: 11px;");
        HBox top = new HBox(10, importButton, where);
        top.setAlignment(Pos.CENTER_LEFT);
        Label otherHelp = new Label("Devices on a port that the simulator doesn't model. The Driver Hub needs each one's type.");
        otherHelp.setWrapText(true);
        otherHelp.setStyle("-fx-text-fill: #6b7280; -fx-font-size: 11px;");
        VBox box = new VBox(6, help, top, wiringFacts, hubGrid(HubPorts.CONTROL), hubGrid(HubPorts.EXPANSION), hubGrid(HubPorts.EXPANSION2),
                heading("Other devices"), otherHelp, otherRows);
        box.setPadding(new Insets(8, 12, 10, 12));
        box.setStyle("-fx-background-color: white;");
        hubsScroll.setContent(box);
        hubsScroll.setFitToWidth(true);
        hubsScroll.setStyle("-fx-background-color: white;");
        return hubsScroll;
    }

    private Node hubGrid(String hub) {
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(4);
        // Motors, servos and I2C side by side; digital and analog underneath.
        for (HubPorts.Kind kind : HubPorts.Kind.values()) {
            boolean lower = kind == HubPorts.Kind.DIGITAL || kind == HubPorts.Kind.ANALOG;
            int col = lower ? kind.ordinal() - HubPorts.Kind.DIGITAL.ordinal() : kind.ordinal();
            int top = lower ? HubPorts.Kind.SERVO.count + 1 : 0;
            Label title = new Label(kind.title);
            title.setStyle("-fx-text-fill: #6b7280; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: " + (lower ? "6" : "0") + " 0 0 0;");
            grid.add(title, col, top);
            for (int n = 0; n < kind.count; n++) {
                ComboBox<String> c = new ComboBox<>();
                c.setEditable(true);
                c.setPrefWidth(150);
                c.setStyle("-fx-font-size: 12px;");
                String port = kind.key(n);
                if (HubPorts.CONTROL.equals(hub) && "i2c0".equals(port)) c.setPromptText("imu (built in)");
                c.valueProperty().addListener((o, a, b) -> onEdit());
                c.getEditor().focusedProperty().addListener((o, was, is) -> { if (!is) c.setValue(c.getEditor().getText()); });
                portBoxes.put(hub + "." + port, c);
                Label num = new Label(HubPorts.portLabel(port));
                num.setMinWidth(34);
                num.setStyle("-fx-font-size: 11px; -fx-text-fill: #374151;");
                HBox cell = new HBox(4, num, c);
                cell.setAlignment(Pos.CENTER_LEFT);
                grid.add(cell, col, top + n + 1);
            }
        }
        if (HubPorts.EXPANSION2.equals(hub)) {
            // Most robots have one Expansion Hub: keep the second one folded away until it's asked for.
            grid.visibleProperty().bind(secondHub.selectedProperty());
            grid.managedProperty().bind(secondHub.selectedProperty());
            secondHub.selectedProperty().addListener((o, was, is) -> {
                if (!is && !loading) portBoxes.forEach((k, c) -> { if (k.startsWith(HubPorts.EXPANSION2 + ".")) c.setValue(null); });
            });
            Label note = small("Set its address to 3 with the REV Hardware Client, so it doesn't clash with the first (address 2).");
            return new VBox(4, heading(HubPorts.hubName(hub)), secondHub, note, grid);
        }
        return new VBox(4, heading(HubPorts.hubName(hub)), grid);
    }

    private String driverHubConfigPath() {
        Path base = profilesDir.toAbsolutePath().getParent();
        Path dir = configDir.toAbsolutePath();
        String shown = base != null && dir.startsWith(base) ? base.relativize(dir).toString() : dir.toString();
        return shown.replace('\\', '/') + "/" + (current == null ? "<id>" : DriverHubConfig.resourceName(current.id)) + ".xml";
    }

    /** Wired names that aren't simulated mechanisms, in port order. */
    private List<String> otherNames() {
        Map<String, HubPorts.Kind> simulated = HubPorts.devices(current);
        List<String> out = new ArrayList<>();
        if (current.wiring == null) return out;
        for (String hub : HubPorts.HUBS) {
            for (String name : HubPorts.ports(current.wiring, hub).values()) {
                if (!simulated.containsKey(name) && !out.contains(name)) out.add(name);
            }
        }
        return out;
    }

    /** The kind of port a name is on (first one found). */
    private HubPorts.Kind kindOn(String name) {
        for (String hub : HubPorts.HUBS) {
            for (Map.Entry<String, String> e : HubPorts.ports(current.wiring, hub).entrySet()) {
                if (name.equals(e.getValue())) return HubPorts.kindOf(e.getKey());
            }
        }
        return null;
    }

    /** One type picker per other device; rebuilt only when the list of names changes, so typing isn't interrupted. */
    private void refreshOtherRows() {
        List<String> names = otherNames();
        if (names.equals(otherShown)) return;
        otherShown = names;
        otherRows.getChildren().clear();
        if (names.isEmpty()) {
            Label none = small("None. Type a sensor's name on a port to add one.");
            otherRows.getChildren().add(none);
            return;
        }
        for (String name : names) {
            HubPorts.Kind kind = kindOn(name);
            ComboBox<String> type = new ComboBox<>();
            for (HubPorts.OtherType t : HubPorts.OTHER_TYPES) if (t.kind() == kind) type.getItems().add(t.tag());
            type.setCellFactory(lv -> otherTypeCell());
            type.setButtonCell(otherTypeCell());
            type.setPromptText("pick its type");
            type.setPrefWidth(330);
            type.setValue(otherTypes.get(name));
            type.valueProperty().addListener((o, a, b) -> { otherTypes.put(name, b); onEdit(); });
            Label l = new Label("\"" + name + "\"");
            l.setMinWidth(150);
            l.setStyle("-fx-font-size: 12px;");
            HBox row = new HBox(8, l, type);
            row.setAlignment(Pos.CENTER_LEFT);
            otherRows.getChildren().add(row);
        }
    }

    private static ListCell<String> otherTypeCell() {
        return new ListCell<>() {
            @Override protected void updateItem(String tag, boolean empty) {
                super.updateItem(tag, empty);
                HubPorts.OtherType t = empty || tag == null ? null : HubPorts.otherType(tag);
                setText(t == null ? null : t.label() + "  (" + t.tag() + ")");
            }
        };
    }

    private List<RobotProfile.OtherDevice> readOtherDevices() {
        List<RobotProfile.OtherDevice> out = new ArrayList<>();
        for (String name : otherNames()) out.add(new RobotProfile.OtherDevice(name, otherTypes.get(name)));
        return out.isEmpty() ? null : out;
    }

    private void importDriverHubFile() {
        if (current == null) return;
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle("Driver Hub configuration file");
        fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Driver Hub configuration", "*.xml"));
        java.io.File file = fc.showOpenDialog(stage);
        if (file == null) return;
        try {
            DriverHubConfig.Read r = DriverHubConfig.read(Files.readString(file.toPath()));
            List<String> notes = DriverHubConfig.apply(r, current);
            show(current);
            otherShown = List.of();
            onEdit();
            Alert a = new Alert(Alert.AlertType.INFORMATION, notes.isEmpty() ? "Every device matched this robot." : String.join("\n", notes));
            a.setHeaderText("Read the ports from " + file.getName() + ". Check them, then Save.");
            a.initOwner(stage);
            a.show();
        } catch (IOException | IllegalArgumentException e) {
            alert("Couldn't read that file", e.getMessage());
        }
    }

    /** The port pickers as the profile's wiring; null when nothing is plugged in anywhere. */
    private RobotProfile.Wiring readWiring() {
        RobotProfile.Wiring w = new RobotProfile.Wiring();
        portBoxes.forEach((key, c) -> {
            String name = c.getValue() == null ? "" : c.getValue().trim();
            if (name.isEmpty()) return;
            String[] hp = key.split("\\.");
            HubPorts.portsToFill(w, hp[0]).put(hp[1], name);
        });
        HubPorts.tidy(w);
        return HubPorts.isEmpty(w) ? null : w;
    }

    private void fillWiring(RobotProfile p) {
        secondHub.setSelected(!HubPorts.ports(p.wiring, HubPorts.EXPANSION2).isEmpty());
        otherTypes.clear();
        if (p.otherDevices != null) p.otherDevices.forEach(d -> { if (d != null && d.name != null) otherTypes.put(d.name, d.type); });
        otherShown = null;
        portBoxes.forEach((key, c) -> {
            String[] hp = key.split("\\.");
            c.setValue(HubPorts.ports(p.wiring, hp[0]).get(hp[1]));
        });
    }

    /** Each picker lists the robot's devices that fit that kind of port, then the TeamCode names the robot doesn't have yet. */
    private void refreshPortChoices() {
        Map<String, HubPorts.Kind> devices = HubPorts.devices(current);
        List<String> fromCode = codeUses.keySet().stream().filter(n -> !devices.containsKey(n)).toList();
        boolean was = loading;
        loading = true;
        try {
            portBoxes.forEach((key, c) -> {
                HubPorts.Kind kind = HubPorts.kindOf(key.substring(key.indexOf('.') + 1));
                List<String> items = new ArrayList<>();
                items.add("");
                devices.forEach((n, k) -> { if (k == kind) items.add(n); });
                items.addAll(fromCode);
                if (!items.equals(c.getItems())) {
                    String v = c.getValue();
                    c.getItems().setAll(items);
                    c.setValue(v);
                }
            });
        } finally {
            loading = was;
        }
    }

    private void updateWiringFacts() {
        where.setText(configDir == null ? "In a season repo, Save also writes the Driver Hub configuration."
                : "Save also writes " + driverHubConfigPath() + ". On the Driver Hub, activate that read-only configuration.");
        List<String> unplugged = HubPorts.unplugged(current);
        if (current.wiring == null) {
            wiringFacts.setText("Not wired yet. Pick the device on each port, or type a sensor's name.");
            wiringFacts.setStyle("-fx-font-size: 12px; -fx-text-fill: #6b7280;");
        } else if (unplugged.isEmpty()) {
            wiringFacts.setText("✓ Every motor, servo and Pinpoint on this robot has a port.");
            wiringFacts.setStyle("-fx-font-size: 12px; -fx-text-fill: #15803d;");
        } else {
            wiringFacts.setText("Not plugged in yet: " + String.join(", ", unplugged));
            wiringFacts.setStyle("-fx-font-size: 12px; -fx-text-fill: #b45309;");
        }
    }

    private Node diagramOnly() {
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
                setStyle(empty || s == null ? "" : s.startsWith("✓") ? "-fx-text-fill: #15803d;" : s.startsWith("•") ? "-fx-text-fill: #b45309;" : "-fx-text-fill: #b91c1c;");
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
            wheelDiameterField.setText(p.drivetrain.wheelDiameterIn == null ? "" : num(p.drivetrain.wheelDiameterIn));
            trackWidthField.setText(p.drivetrain.trackWidthIn == null ? "" : num(p.drivetrain.trackWidthIn));
            localizerType.setValue(p.localizer.type);
            localizerName.setText(nz(p.localizer.name));
            batteryField.setText(p.batteryVolts == null ? "" : String.valueOf(p.batteryVolts));
            rows.clear();
            mechanismRows.getChildren().clear();
            for (RobotProfile.Mechanism m : p.mechanisms) addRow(m);
            fillBallsForm(p);
            fillWiring(p);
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
            String config = writeDriverHubConfig();
            savedJson = ProfileLoader.toJson(current);
            reloadPickerKeeping();
            status.setText("Saved " + currentFile.getFileName() + (config == null ? "" : " and " + config) + ". Commit "
                    + (config == null ? "it" : "both") + " on your robot's branch.");
            status.setStyle("-fx-text-fill: #15803d;");
        } catch (ProfileException e) {
            alert("Fix these first", String.join("\n", e.problems()));
        } catch (IOException e) {
            alert("Couldn't save", e.getMessage());
        }
    }

    /** Writes (or removes) this robot's Driver Hub configuration. Returns the file name written, or null. */
    private String writeDriverHubConfig() throws IOException {
        if (configDir == null) return null;
        Path x = configDir.resolve(DriverHubConfig.resourceName(current.id) + ".xml");
        String xml = DriverHubConfig.toXml(current);
        if (xml == null) {
            if (Files.isRegularFile(x) && Files.readString(x).contains(DriverHubConfig.MARKER)) Files.delete(x);
            return null;
        }
        Files.createDirectories(configDir);
        Files.writeString(x, xml, StandardCharsets.UTF_8);
        return x.getFileName().toString();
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
        // Only the wheels of the chosen drivetrain: mecanum has four, tank two (left, right).
        boolean tank = current.drivetrain.isTank();
        List<String> wheels = ProfileLoader.wheelsFor(current.drivetrain.type);
        Map<String, String> motors = new LinkedHashMap<>();
        wheelFields.forEach((k, f) -> {
            boolean shown = wheels.contains(k);
            f.setVisible(shown); f.setManaged(shown);
            wheelLabels.get(k).setVisible(shown); wheelLabels.get(k).setManaged(shown);
            if (shown) motors.put(k, f.getText().trim());
        });
        current.drivetrain.motors = motors;
        for (Node n : List.of(wheelDiameterField, trackWidthField, wheelDiameterLabel, trackWidthLabel)) { n.setVisible(tank); n.setManaged(tank); }
        current.drivetrain.wheelDiameterIn = tank ? optional(wheelDiameterField) : null;
        current.drivetrain.trackWidthIn = tank ? optional(trackWidthField) : null;
        if (!tank) current.drivetrain.reversedMotor = null; // tank only; kept as the profile file says (no field yet)
        current.localizer.type = localizerType.getValue();
        current.localizer.name = "pinpoint".equals(localizerType.getValue()) ? localizerName.getText().trim() : null;
        localizerName.setDisable(!"pinpoint".equals(localizerType.getValue()));
        current.mechanisms = new ArrayList<>(rows.stream().map(MechanismRow::read).toList());
        refreshBallChoices();
        ballsGrid.setDisable(!ballsOn.isSelected());
        current.balls = readBalls();
        refreshPortChoices();
        current.wiring = readWiring();
        refreshOtherRows();
        current.otherDevices = readOtherDevices();
        String volts = batteryField.getText().trim();
        try { current.batteryVolts = volts.isEmpty() ? null : Double.parseDouble(volts); }
        catch (NumberFormatException e) { current.batteryVolts = -1.0; }   // reported by the checks

        motorFacts.setText(motorFactsText(current.drivetrain.motorType,
                tank ? current.drivetrain.wheelDiameterInOrDefault() : MotorInfo.WHEEL_DIAMETER_IN));
        List<String> found = ProfileLoader.validate(current);
        List<String> shown = new ArrayList<>(found.isEmpty() ? List.of("✓ Ready to save and simulate") : found.stream().map(s -> "✗ " + s).toList());
        List<String> unplugged = HubPorts.unplugged(current);
        if (!unplugged.isEmpty()) shown.add("• Not plugged into a hub port yet: " + String.join(", ", unplugged));
        problems.getItems().setAll(shown);
        updateWiringFacts();
        valid = found.isEmpty();
        updateCodeNames();
        updateStatus();
        redraw();
        updatePlot();
    }

    /** Re-runs the flywheel model for the flywheel being edited (or the first one) and redraws the plot. */
    private void updatePlot() {
        if (current == null) return;
        RobotProfile.Mechanism fly = null;
        if (plotRow >= 0 && plotRow < current.mechanisms.size() && "flywheel".equals(current.mechanisms.get(plotRow).type)) fly = current.mechanisms.get(plotRow);
        if (fly == null) fly = current.mechanisms.stream().filter(m -> "flywheel".equals(m.type)).findFirst().orElse(null);
        plotRun = null;
        plotFacts.setText("");
        if (fly != null) {
            RobotProfile probe = new RobotProfile();
            probe.id = "probe"; probe.name = "probe";
            probe.drivetrain = current.drivetrain;
            probe.localizer = current.localizer;
            probe.batteryVolts = current.batteryVolts;
            probe.mechanisms = List.of(fly);
            List<String> issues = ProfileLoader.validate(probe).stream().filter(s -> s.startsWith("mechanisms") || s.startsWith("batteryVolts")).toList();
            if (!issues.isEmpty()) {
                plotFacts.setText("Fix the flywheel's settings to see its plot: " + issues.get(0));
            } else {
                com.qualcomm.robotcore.hardware.configuration.MotorType t = com.qualcomm.robotcore.hardware.configuration.MotorType.valueOf(fly.motorType);
                if (plotTarget.getText().isBlank()) {
                    plotTarget.setText(String.valueOf(Math.round(t.MAX_TICKS_PER_SECOND * 0.4 / 50) * 50));
                    return;   // the text listener re-runs this
                }
                double target;
                try { target = Double.parseDouble(plotTarget.getText().trim()); } catch (NumberFormatException e) { target = -1; }
                if (target <= 0 || target > 100_000) plotFacts.setText("Type a target speed above 0, in ticks per second.");
                else {
                    plotRun = FlywheelPlot.simulate(fly, current.batteryVoltsOrDefault(), target, current.balls);
                    plotFacts.setText(plotRun.facts());
                }
            }
        }
        drawPlot();
    }

    private void drawPlot() {
        FlywheelPlot.draw(plot, plotRun, hoverX);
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
        return motorFactsText(motorType, MotorInfo.WHEEL_DIAMETER_IN);
    }

    /** Facts about the drive motors on wheels of this diameter (tank wheels can be any size; mecanum are 4 in). */
    static String motorFactsText(String motorType, double wheelDiameterIn) {
        try {
            MotorInfo m = MotorInfo.of(motorType);
            double ticksPerInch = m.ticksPerRev() / (Math.PI * wheelDiameterIn);
            double topSpeed = m.simMaxRpm() / 60.0 * Math.PI * wheelDiameterIn;
            return String.format("%s%nSimulator: %.0f RPM max, %.1f encoder ticks per turn.%n"
                            + "On %s in wheels: %.1f ticks per inch, top speed about %.0f in/s (%.1f m/s).",
                    m.realName(), m.simMaxRpm(), m.ticksPerRev(), num(wheelDiameterIn), ticksPerInch,
                    topSpeed, topSpeed * 0.0254);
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
        final TextField gear = new TextField(), diameter = new TextField(), mass = new TextField(), ball = new TextField();
        final TextField servoRange = new TextField(), servoSpeed = new TextField();
        final Label servoFacts = new Label();
        final VBox servoBox;
        final GridPane flywheelBox = new GridPane();
        final ColorPicker ledColor1 = new ColorPicker(), ledColor2 = new ColorPicker();
        final ComboBox<String> ledPattern = new ComboBox<>();
        final VBox ledBox;
        final TextField turretGear = new TextField(), turretMin = new TextField(), turretMax = new TextField(),
                turretStart = new TextField(), turretX = new TextField(), turretY = new TextField();
        final Label turretFacts = new Label();
        final VBox turretBox;
        final TextField camModel = new TextField(), camSerial = new TextField(), camTurret = new TextField(),
                camX = new TextField(), camY = new TextField(), camHeight = new TextField(), camHeading = new TextField(),
                camPitch = new TextField(), camFov = new TextField(), camW = new TextField(), camH = new TextField();
        final GridPane cameraBox = new GridPane();
        final RobotProfile.Mechanism original;
        final VBox box;

        MechanismRow(RobotProfile.Mechanism m) {
            original = m;
            type.getItems().setAll("motor", "flywheel", "servo", "crservo", "led", "turret", "camera");
            type.setValue(m.type == null ? "motor" : m.type);
            name.setText(nz(m.name));
            name.setPromptText("hardware name");
            motor.getItems().setAll(MOTORS);
            motor.setCellFactory(lv -> motorCell());
            motor.setButtonCell(motorCell());
            motor.setValue(m.motorType == null ? "Gobilda192" : m.motorType);
            speed.setText(m.maxDegreesPerSecond == null ? "" : String.valueOf(m.maxDegreesPerSecond));
            speed.setPromptText("°/s, default 360");
            RobotProfile.Flywheel fw = m.flywheel == null ? new RobotProfile.Flywheel() : m.flywheel;
            gear.setText(num(fw.gearRatio)); diameter.setText(num(fw.wheelDiameterMm));
            mass.setText(num(fw.wheelMassG)); ball.setText(num(fw.ballMassG));
            flywheelBox.setHgap(6); flywheelBox.setVgap(4);
            flywheelBox.addRow(0, small("Gear ratio"), gear, small("Wheel Ø mm"), diameter);
            flywheelBox.addRow(1, small("Spinning g"), mass, small("Ball g"), ball);
            gear.setTooltip(new Tooltip("Motor turns per wheel turn. 1 = wheel on the motor shaft;\n0.5 = geared up, wheel spins twice as fast (less torque)."));
            mass.setTooltip(new Tooltip("Everything that spins with the wheel: wheels, hubs, shaft, added weight.\nHeavier = slower spin-up but a smaller dip per shot."));
            ball.setTooltip(new Tooltip("Mass of one game piece."));
            for (TextField f : List.of(gear, diameter, mass, ball)) f.setPrefWidth(62);
            servoRange.setText(num(m.rangeDegrees == null ? 270 : m.rangeDegrees));
            servoSpeed.setText(num(m.secondsPer60Degrees == null ? 0.14 : m.secondsPer60Degrees));
            servoRange.setPrefWidth(62); servoSpeed.setPrefWidth(62);
            servoRange.setTooltip(new Tooltip("Degrees between position 0 and 1. REV Smart Servo: 270. goBILDA 2000: 300."));
            servoSpeed.setTooltip(new Tooltip("From the spec sheet: seconds to turn 60°. Smaller is faster."));
            servoFacts.setStyle("-fx-font-size: 11px; -fx-text-fill: #4b5563;");
            servoFacts.setWrapText(true);
            servoFacts.setMaxWidth(320);
            servoBox = new VBox(2, new HBox(6, small("Range °"), servoRange, small("s per 60°"), servoSpeed), servoFacts);
            RobotProfile.Led led = m.led == null ? new RobotProfile.Led() : m.led;
            ledColor1.setValue(Color.web(led.color1));
            ledColor2.setValue(Color.web(led.color2));
            ledPattern.getItems().setAll(Arrays.stream(RevBlinkinLedDriver.BlinkinPattern.values()).map(Enum::name).toList());
            ledPattern.setValue(led.defaultPattern);
            ledPattern.setVisibleRowCount(16);
            ledColor1.setTooltip(new Tooltip("The Blinkin's Color 1, set with its knob. Used by CP1_ and CP1_2_ patterns."));
            ledColor2.setTooltip(new Tooltip("The Blinkin's Color 2, set with its knob. Used by CP2_ and CP1_2_ patterns."));
            ledPattern.setTooltip(new Tooltip("What the Blinkin shows when no OpMode is running: at power-on and after STOP.\nSet it on the Blinkin itself; the code can't change it."));
            GridPane ledGrid = new GridPane();
            ledGrid.setHgap(6); ledGrid.setVgap(4);
            ledGrid.addRow(0, small("Color 1"), ledColor1);
            ledGrid.addRow(1, small("Color 2"), ledColor2);
            ledGrid.addRow(2, small("Idle pattern"), ledPattern);
            for (Node n : ledGrid.getChildren()) if (n instanceof Label l) l.setMinWidth(Label.USE_PREF_SIZE);
            Label ledHint = small("Idle = no OpMode running (power-on, after STOP). Set these on the Blinkin itself.");
            ledHint.setWrapText(true);
            ledHint.setMaxWidth(320);
            ledBox = new VBox(4, ledGrid, ledHint);
            RobotProfile.Turret tu = m.turret == null ? new RobotProfile.Turret() : m.turret;
            turretGear.setText(num(tu.gearRatio)); turretStart.setText(num(tu.startAngleDeg));
            turretMin.setText(num(tu.minAngleDeg)); turretMax.setText(num(tu.maxAngleDeg));
            turretX.setText(num(tu.offsetXIn)); turretY.setText(num(tu.offsetYIn));
            for (TextField f : List.of(turretGear, turretMin, turretMax, turretStart, turretX, turretY)) f.setPrefWidth(62);
            GridPane turretGrid = new GridPane();
            turretGrid.setHgap(6); turretGrid.setVgap(4);
            turretGrid.addRow(0, small("Gear ratio"), turretGear, small("Start °"), turretStart);
            turretGrid.addRow(1, small("Stop right °"), turretMin, small("Stop left °"), turretMax);
            turretGrid.addRow(2, small("Pivot X in"), turretX, small("Pivot Y in"), turretY);
            for (Node n : turretGrid.getChildren()) if (n instanceof Label l) l.setMinWidth(Label.USE_PREF_SIZE);
            turretGear.setTooltip(new Tooltip("Motor turns per turret turn. 4 = the motor turns 4 times for one turret turn."));
            turretStart.setTooltip(new Tooltip("Where the turret points at the start (and after STOP). 0 = straight ahead."));
            turretMin.setTooltip(new Tooltip("Hard stop on the right (clockwise) side, degrees, e.g. -180.\nThe motor stalls here. Your code's soft limit should stop before it."));
            turretMax.setTooltip(new Tooltip("Hard stop on the left (counter-clockwise) side, degrees, e.g. 180.\nThe motor stalls here. Your code's soft limit should stop before it."));
            turretX.setTooltip(new Tooltip("Turret pivot from the robot's center, inches: + forward, - back."));
            turretY.setTooltip(new Tooltip("Turret pivot from the robot's center, inches: + left, - right."));
            turretFacts.setStyle("-fx-font-size: 11px; -fx-text-fill: #4b5563;");
            turretFacts.setWrapText(true);
            turretFacts.setMaxWidth(320);
            turretBox = new VBox(4, turretGrid, turretFacts);
            RobotProfile.Camera ca = m.camera == null ? new RobotProfile.Camera() : m.camera;
            camModel.setText(nz(ca.model)); camSerial.setText(nz(ca.serialNumber)); camTurret.setText(nz(ca.turret));
            camX.setText(num(ca.offsetXIn)); camY.setText(num(ca.offsetYIn)); camHeight.setText(num(ca.heightIn));
            camHeading.setText(num(ca.headingDeg)); camPitch.setText(num(ca.pitchDeg)); camFov.setText(num(ca.fovDeg));
            camW.setText(String.valueOf(ca.widthPx)); camH.setText(String.valueOf(ca.heightPx));
            camSerial.setPromptText("from the Driver Hub");
            camTurret.setPromptText("(none)");
            for (TextField f : List.of(camX, camY, camHeight, camHeading, camPitch, camFov, camW, camH)) f.setPrefWidth(62);
            cameraBox.setHgap(6); cameraBox.setVgap(4);
            cameraBox.add(small("Model"), 0, 0); cameraBox.add(camModel, 1, 0, 3, 1);
            cameraBox.add(small("Serial no."), 0, 1); cameraBox.add(camSerial, 1, 1, 3, 1);
            cameraBox.add(small("On turret"), 0, 2); cameraBox.add(camTurret, 1, 2, 3, 1);
            cameraBox.addRow(3, small("Lens X in"), camX, small("Lens Y in"), camY);
            cameraBox.addRow(4, small("Height in"), camHeight, small("Looks °"), camHeading);
            cameraBox.addRow(5, small("Tilt °"), camPitch, small("View °"), camFov);
            cameraBox.addRow(6, small("Width px"), camW, small("Height px"), camH);
            for (Node n : cameraBox.getChildren()) if (n instanceof Label l) l.setMinWidth(Label.USE_PREF_SIZE);
            camModel.setTooltip(new Tooltip("What it is, e.g. Logitech C270 or goBILDA USB camera."));
            camSerial.setTooltip(new Tooltip("The webcam's serial number, from the Driver Hub (Configure Robot, then the webcam).\nThe generated configuration file lists the webcam only when this is filled in."));
            camTurret.setTooltip(new Tooltip("The turret the camera is mounted on, so it turns with it. Leave blank for a camera on the chassis.\nOn a turret, the lens position and direction are measured from the turret's pivot and its 0."));
            camX.setTooltip(new Tooltip("Lens position, inches: + forward of the robot's center (or the turret's pivot), - back."));
            camY.setTooltip(new Tooltip("Lens position, inches: + left of the robot's center (or the turret's pivot), - right."));
            camHeight.setTooltip(new Tooltip("Lens height above the floor, inches."));
            camHeading.setTooltip(new Tooltip("Which way it looks, degrees: 0 = straight ahead, 90 = left, -90 = right, 180 = backwards."));
            camPitch.setTooltip(new Tooltip("Tilt, degrees: 0 = level, + tilted up, - tilted down."));
            camFov.setTooltip(new Tooltip("Horizontal field of view from the spec sheet, degrees (Logitech C270 about 60, C920 about 70)."));
            camW.setTooltip(new Tooltip("Image width your code asks for, pixels (e.g. 640)."));
            camH.setTooltip(new Tooltip("Image height your code asks for, pixels (e.g. 480)."));
            Button remove = new Button("✕");
            remove.setTooltip(new Tooltip("Remove this mechanism"));
            HBox top = new HBox(6, type, name, remove);
            HBox.setHgrow(name, Priority.ALWAYS);
            box = new VBox(4, top, motor, flywheelBox, servoBox, ledBox, turretBox, cameraBox, speed);
            box.setPadding(new Insets(6));
            box.setStyle("-fx-background-color: #f4f6fa; -fx-background-radius: 6;");
            ChangeListener<Object> edit = (o, a, b) -> { syncVisibility(); onEdit(); };
            type.valueProperty().addListener(edit);
            name.textProperty().addListener(edit);
            motor.valueProperty().addListener(edit);
            speed.textProperty().addListener(edit);
            ledColor1.valueProperty().addListener(edit);
            ledColor2.valueProperty().addListener(edit);
            ledPattern.valueProperty().addListener(edit);
            for (TextField f : List.of(gear, diameter, mass, ball, servoRange, servoSpeed, turretGear, turretMin, turretMax, turretStart, turretX, turretY,
                    camModel, camSerial, camTurret, camX, camY, camHeight, camHeading, camPitch, camFov, camW, camH)) {
                f.textProperty().addListener(edit);
            }
            remove.setOnAction(e -> { rows.remove(this); mechanismRows.getChildren().remove(box); onEdit(); });
            for (Node n : List.of(type, name, motor, speed, gear, diameter, mass, ball)) {
                n.focusedProperty().addListener((o, was, is) -> {
                    int i = rows.indexOf(this);
                    if (is) { highlight = "mech:" + i; plotRow = i; updatePlot(); }
                    redraw();
                });
            }
            syncVisibility();
        }

        void syncVisibility() {
            boolean isFly = "flywheel".equals(type.getValue());
            boolean isTurret = "turret".equals(type.getValue());
            boolean isMotor = "motor".equals(type.getValue()) || isFly || isTurret;
            turretBox.setVisible(isTurret); turretBox.setManaged(isTurret);
            boolean isCamera = "camera".equals(type.getValue());
            cameraBox.setVisible(isCamera); cameraBox.setManaged(isCamera);
            flywheelBox.setVisible(isFly); flywheelBox.setManaged(isFly);
            boolean isServo = "servo".equals(type.getValue());
            servoBox.setVisible(isServo); servoBox.setManaged(isServo);
            boolean isCr = "crservo".equals(type.getValue());
            boolean isLed = "led".equals(type.getValue());
            ledBox.setVisible(isLed); ledBox.setManaged(isLed);
            motor.setVisible(isMotor); motor.setManaged(isMotor);
            speed.setVisible(isCr); speed.setManaged(isCr);
        }

        RobotProfile.Mechanism read() {
            RobotProfile.Mechanism m = new RobotProfile.Mechanism();
            m.type = type.getValue();
            m.name = name.getText().trim();
            m.notes = original.notes;
            if ("motor".equals(m.type) || "flywheel".equals(m.type) || "turret".equals(m.type)) m.motorType = motor.getValue();
            if ("servo".equals(m.type)) {
                m.rangeDegrees = parse(servoRange);
                m.secondsPer60Degrees = parse(servoSpeed);
                servoFacts.setText(m.rangeDegrees > 0 && m.secondsPer60Degrees > 0
                        ? String.format("Full 0 → 1 sweep takes %.2f s. getPosition() returns the command, not where it is.",
                                m.rangeDegrees / 60 * m.secondsPer60Degrees) : "");
            }
            if ("flywheel".equals(m.type)) {
                m.flywheel = new RobotProfile.Flywheel();
                m.flywheel.gearRatio = parse(gear);
                m.flywheel.wheelDiameterMm = parse(diameter);
                m.flywheel.wheelMassG = parse(mass);
                m.flywheel.ballMassG = parse(ball);
            }
            if ("led".equals(m.type)) {
                m.led = new RobotProfile.Led();
                m.led.color1 = toHex(ledColor1.getValue());
                m.led.color2 = toHex(ledColor2.getValue());
                m.led.defaultPattern = ledPattern.getValue();
            }
            if ("turret".equals(m.type)) {
                m.turret = new RobotProfile.Turret();
                m.turret.gearRatio = parse(turretGear);
                m.turret.minAngleDeg = parseAny(turretMin);
                m.turret.maxAngleDeg = parseAny(turretMax);
                m.turret.startAngleDeg = parseAny(turretStart);
                m.turret.offsetXIn = parseAny(turretX);
                m.turret.offsetYIn = parseAny(turretY);
                turretFacts.setText(turretFactsText(m.motorType, m.turret));
            }
            if ("camera".equals(m.type)) {
                m.camera = new RobotProfile.Camera();
                m.camera.model = camModel.getText().trim().isEmpty() ? null : camModel.getText().trim();
                m.camera.serialNumber = camSerial.getText().trim().isEmpty() ? null : camSerial.getText().trim();
                m.camera.turret = camTurret.getText().trim().isEmpty() ? null : camTurret.getText().trim();
                m.camera.offsetXIn = parseAny(camX);
                m.camera.offsetYIn = parseAny(camY);
                m.camera.heightIn = parseAny(camHeight);
                m.camera.headingDeg = parseAny(camHeading);
                m.camera.pitchDeg = parseAny(camPitch);
                m.camera.fovDeg = parse(camFov);
                m.camera.widthPx = (int) Math.round(parse(camW));
                m.camera.heightPx = (int) Math.round(parse(camH));
            }
            if ("crservo".equals(m.type) && !speed.getText().isBlank()) {
                try { m.maxDegreesPerSecond = Double.parseDouble(speed.getText().trim()); }
                catch (NumberFormatException e) { m.maxDegreesPerSecond = -1.0; }   // reported by the checks
            }
            return m;
        }
    }

    /**
     * A number that may be negative (angles, offsets); far out of range if it isn't one, so the checks report
     * it. (Not NaN: the profile is turned into JSON on every edit, and JSON has no NaN.)
     */
    private static double parseAny(TextField f) {
        try {
            double v = Double.parseDouble(f.getText().trim());
            return Double.isFinite(v) ? v : 99999;
        } catch (NumberFormatException e) {
            return 99999;
        }
    }

    /** What the turret settings mean in encoder ticks: the number robot code needs. */
    static String turretFactsText(String motorType, RobotProfile.Turret t) {
        try {
            MotorInfo m = MotorInfo.of(motorType);
            return String.format("%s ticks/rev × %s ÷ 360 = %.3f ticks per turret degree. "
                            + "Your code's ticks-per-degree should match. Turns %.0f° per second at full power.",
                    num(m.ticksPerRev()), num(t.gearRatio), m.ticksPerRev() * t.gearRatio / 360, m.simMaxRpm() * 6 / t.gearRatio);
        } catch (RuntimeException e) {
            return "Pick the turret's motor model.";
        }
    }

    /** A number from a form field; -1 if it isn't one, so the checks report it. */
    /** A blank field is "use the default" (null); a bad number is -1, which the checks report. */
    private static Double optional(TextField f) {
        return f.getText().trim().isEmpty() ? null : parse(f);
    }

    private static double parse(TextField f) {
        try { return Double.parseDouble(f.getText().trim()); } catch (NumberFormatException e) { return -1; }
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static Label small(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size: 11px; -fx-text-fill: #4b5563;");
        return l;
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
