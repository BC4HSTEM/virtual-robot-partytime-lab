package org.bc4hstem.lab.profile;

import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.*;

class ProfileLoaderTest {

    private static final String VALID = """
            {
              "id": "green", "name": "Green Bot", "color": "#3ddc97",
              "drivetrain": { "type": "mecanum", "motorType": "Gobilda192",
                "motors": { "frontLeft": "frontLeft", "frontRight": "frontRight", "backLeft": "backLeft", "backRight": "backRight" } },
              "localizer": { "type": "pinpoint", "name": "odo" },
              "mechanisms": [
                { "type": "motor", "name": "launcher", "motorType": "RevUltraPlanetaryOneToOne" },
                { "type": "servo", "name": "pusher" },
                { "type": "crservo", "name": "windMill" }
              ]
            }""";

    private static RobotProfile parse(String json) {
        return ProfileLoader.parse(new StringReader(json), "test.json");
    }

    private static ProfileException problemsWith(String json) {
        return assertThrows(ProfileException.class, () -> parse(json));
    }

    @Test
    void validProfileLoads() {
        RobotProfile p = parse(VALID);
        assertEquals("green", p.id);
        assertEquals("odo", p.localizer.name);
        assertEquals(3, p.mechanisms.size());
    }

    private static final String WITH_LEDS = VALID.replace("{ \"type\": \"crservo\", \"name\": \"windMill\" }",
            "{ \"type\": \"crservo\", \"name\": \"windMill\" },\n"
                    + "{ \"type\": \"led\", \"name\": \"leds\", \"led\": { \"color1\": \"#ff8a3d\", \"color2\": \"#3ddc97\", \"defaultPattern\": \"CP1_2_COLOR_WAVES\" } }");

    @Test
    void ledMechanismLoads() {
        RobotProfile p = parse(WITH_LEDS);
        RobotProfile.Mechanism leds = p.mechanisms.get(3);
        assertEquals("led", leds.type);
        assertEquals("CP1_2_COLOR_WAVES", leds.led.defaultPattern);
    }

    @Test
    void ledWithoutSettingsUsesDefaults() {
        RobotProfile p = parse(VALID.replace("{ \"type\": \"crservo\", \"name\": \"windMill\" }",
                "{ \"type\": \"crservo\", \"name\": \"windMill\" }, { \"type\": \"led\", \"name\": \"leds\" }"));
        assertNull(p.mechanisms.get(3).led);   // the simulator fills in RobotProfile.Led's defaults
    }

    @Test
    void misspelledLedPatternIsReported() {
        ProfileException e = problemsWith(WITH_LEDS.replace("CP1_2_COLOR_WAVES", "COLOR_WAVES_ORANGE_GREEN"));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("\"COLOR_WAVES_ORANGE_GREEN\" is not a Blinkin pattern")), e.getMessage());
    }

    @Test
    void badLedColorIsReported() {
        ProfileException e = problemsWith(WITH_LEDS.replace("#ff8a3d", "orange"));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains(".led.color1: use a 6-digit hex color")), e.getMessage());
    }

    @Test
    void bundledExampleIsValid() {
        System.clearProperty(ProfileLoader.PROFILE_PROPERTY);
        assertEquals("example-mecanum", ProfileLoader.loadSelected().id);
    }

    @Test
    void duplicateHardwareNameIsReported() {
        ProfileException e = problemsWith(VALID.replace("\"name\": \"pusher\"", "\"name\": \"launcher\""));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("\"launcher\" is used twice")), e.getMessage());
    }

    @Test
    void unknownMotorTypeListsChoices() {
        ProfileException e = problemsWith(VALID.replace("RevUltraPlanetaryOneToOne", "Gobilda6000"));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("unknown motor \"Gobilda6000\"") && s.contains("Gobilda192")), e.getMessage());
    }

    @Test
    void missingWheelIsReported() {
        ProfileException e = problemsWith(VALID.replace("\"backRight\": \"backRight\"", "\"rearRight\": \"backRight\""));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("drivetrain.motors.backRight: missing")), e.getMessage());
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("rearRight: unknown wheel")), e.getMessage());
    }

    @Test
    void everyProblemIsReportedAtOnce() {
        ProfileException e = problemsWith(VALID.replace("\"green\"", "\"Green Bot!\"").replace("#3ddc97", "green")
                .replace("\"servo\"", "\"hydraulic\""));
        assertEquals(3, e.problems().size(), e.getMessage());
    }

    @Test
    void badJsonIsExplained() {
        ProfileException e = problemsWith("{ \"id\": ");
        assertTrue(e.problems().get(0).startsWith("not valid JSON"), e.getMessage());
    }

    @Test
    void missingTypesAreReportedNotCrashed() {
        ProfileException e = problemsWith(VALID.replace("\"type\": \"servo\", ", "").replace("\"type\": \"pinpoint\", ", "\"type\": null, "));
        assertTrue(e.problems().contains("localizer.type: missing (use " + ProfileLoader.LOCALIZERS + ")"), e.getMessage());
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("\"pusher\").type: missing")), e.getMessage());
    }

    @Test
    void writtenProfileReadsBackTheSame() {
        RobotProfile p = parse(VALID);
        assertEquals(ProfileLoader.toJson(p), ProfileLoader.toJson(parse(ProfileLoader.toJson(p))));
    }

    @Test
    void flywheelUsesDefaultsWhenTheWheelIsLeftOut() {
        RobotProfile p = parse(VALID.replace("{ \"type\": \"motor\", \"name\": \"launcher\"", "{ \"type\": \"flywheel\", \"name\": \"launcher\""));
        assertEquals("flywheel", p.mechanisms.get(0).type);
        assertEquals(12.5, p.batteryVoltsOrDefault());
    }

    @Test
    void flywheelProblemsAreReported() {
        ProfileException e = problemsWith(VALID.replace("{ \"type\": \"motor\", \"name\": \"launcher\", \"motorType\": \"RevUltraPlanetaryOneToOne\" }",
                "{ \"type\": \"flywheel\", \"name\": \"launcher\", \"motorType\": \"Neverest40\", \"flywheel\": { \"wheelMassG\": -5 } }")
                .replace("\"color\": \"#3ddc97\",", "\"color\": \"#3ddc97\", \"batteryVolts\": 30,"));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("no spec sheet for Neverest40")), e.getMessage());
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("wheelMassG")), e.getMessage());
        assertTrue(e.problems().stream().anyMatch(s -> s.startsWith("batteryVolts")), e.getMessage());
    }

    @Test
    void ballPathMustPointAtTheRightKindOfMechanism() {
        // VALID's launcher is a plain motor and there's no "intake": both are reported
        ProfileException e = problemsWith(VALID.replace("\"mechanisms\": [", "\"balls\": { \"gateOpenAbove\": 0.5 }, \"mechanisms\": ["));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("balls.launcher") && s.contains("needs to be a flywheel")), e.getMessage());
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("balls.intake") && s.contains("no mechanism named \"intake\"")), e.getMessage());
    }

    @Test
    void ballPathWithMatchingMechanismsIsValid() {
        RobotProfile p = parse(VALID.replace("{ \"type\": \"motor\", \"name\": \"launcher\"", "{ \"type\": \"flywheel\", \"name\": \"launcher\"")
                .replace("\"mechanisms\": [", "\"balls\": { \"intake\": null, \"preload\": 3 }, \"mechanisms\": ["));
        assertEquals(3, p.balls.preload);
        assertEquals("windMill", p.balls.feeder);
    }

    // ---- turret ------------------------------------------------------------------------------------

    private static final String WITH_TURRET = VALID.replace("{ \"type\": \"crservo\", \"name\": \"windMill\" }",
            "{ \"type\": \"crservo\", \"name\": \"windMill\" },\n"
                    + "{ \"type\": \"turret\", \"name\": \"turretMotor\", \"motorType\": \"Gobilda192\", "
                    + "\"turret\": { \"gearRatio\": 4, \"minAngleDeg\": -180, \"maxAngleDeg\": 180, \"offsetXIn\": -3.5, \"offsetYIn\": 0 } }");

    @Test
    void turretMechanismLoads() {
        RobotProfile.Mechanism t = parse(WITH_TURRET).mechanisms.get(3);
        assertEquals("turret", t.type);
        assertEquals(4, t.turret.gearRatio, 1e-9);
        assertEquals(-3.5, t.turret.offsetXIn, 1e-9);
        assertEquals(0, t.turret.startAngleDeg, 1e-9, "start angle defaults to straight ahead");
    }

    @Test
    void turretWithoutSettingsUsesDefaults() {
        RobotProfile p = parse(VALID.replace("{ \"type\": \"crservo\", \"name\": \"windMill\" }",
                "{ \"type\": \"crservo\", \"name\": \"windMill\" }, { \"type\": \"turret\", \"name\": \"turretMotor\", \"motorType\": \"Gobilda192\" }"));
        assertNull(p.mechanisms.get(3).turret);   // the simulator fills in RobotProfile.Turret's defaults
        RobotProfile.Turret d = new RobotProfile.Turret();
        assertEquals(4, d.gearRatio, 1e-9);
        assertEquals(-180, d.minAngleDeg, 1e-9);
        assertEquals(180, d.maxAngleDeg, 1e-9);
    }

    @Test
    void turretNeedsAMotorType() {
        ProfileException e = problemsWith(WITH_TURRET.replace("\"motorType\": \"Gobilda192\", \"turret\"", "\"turret\""));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("turretMotor") && s.contains(".motorType: missing")), e.getMessage());
    }

    @Test
    void badTurretSettingsAreReported() {
        ProfileException e = problemsWith(WITH_TURRET
                .replace("\"gearRatio\": 4", "\"gearRatio\": 0, \"startAngleDeg\": 200")
                .replace("\"minAngleDeg\": -180", "\"minAngleDeg\": 10")
                .replace("\"offsetXIn\": -3.5", "\"offsetXIn\": -12"));
        String all = String.join("\n", e.problems());
        assertTrue(all.contains(".turret.gearRatio: motor turns per turret turn"), all);
        assertTrue(all.contains(".turret.minAngleDeg: the clockwise hard stop"), all);
        assertTrue(all.contains(".turret.startAngleDeg: must be between the hard stops"), all);
        assertTrue(all.contains(".turret.offsetXIn: inches forward of the robot's center"), all);
    }

    @Test
    void ballsTurretMustBeATurret() {
        String balls = ",\n  \"balls\": { \"intake\": null, \"feeder\": \"windMill\", \"gate\": \"pusher\", \"launcher\": null, \"turret\": \"%s\" }\n}";
        String base = WITH_TURRET.substring(0, WITH_TURRET.lastIndexOf('}'));
        assertEquals("turretMotor", parse(base + balls.formatted("turretMotor")).balls.turret);
        ProfileException e = problemsWith(base + balls.formatted("pusher"));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("balls.turret: \"pusher\" is a servo; it needs to be a turret")), e.getMessage());
        assertNull(parse(base + ",\n  \"balls\": { \"intake\": null, \"launcher\": null } }").balls.turret,
                "no turret unless the profile names one");
    }

    // ---- tank drivetrains ------------------------------------------------------------------------

    private static final String TANK = """
            {
              "id": "tanky", "name": "Tanky",
              "drivetrain": { "type": "tank", "motorType": "Gobilda192", "wheelDiameterIn": 3.5, "trackWidthIn": 14,
                "motors": { "left": "leftDrive", "right": "rightDrive" } },
              "localizer": { "type": "driveEncoders" }
            }""";

    @Test
    void tankProfileLoads() {
        RobotProfile p = parse(TANK);
        assertTrue(p.drivetrain.isTank());
        assertEquals("leftDrive", p.drivetrain.motors.get("left"));
        assertEquals(3.5, p.drivetrain.wheelDiameterInOrDefault());
        assertEquals(14, p.drivetrain.trackWidthInOrDefault());
        assertEquals("driveEncoders", p.localizer.type);
        assertEquals(ProfileLoader.toJson(p), ProfileLoader.toJson(parse(ProfileLoader.toJson(p))), "saves and reloads the same");
    }

    @Test
    void tankWheelSizesAreOptional() {
        RobotProfile p = parse(TANK.replace("\"wheelDiameterIn\": 3.5, \"trackWidthIn\": 14,", ""));
        assertEquals(RobotProfile.Drivetrain.DEFAULT_WHEEL_DIAMETER_IN, p.drivetrain.wheelDiameterInOrDefault());
        assertEquals(RobotProfile.Drivetrain.DEFAULT_TRACK_WIDTH_IN, p.drivetrain.trackWidthInOrDefault());
    }

    @Test
    void tankReversedMotorDefaultsToLeft() {
        assertFalse(parse(TANK).drivetrain.rightMotorReversed());
        assertTrue(parse(TANK.replace("\"trackWidthIn\": 14,", "\"trackWidthIn\": 14, \"reversedMotor\": \"right\",")).drivetrain.rightMotorReversed());
    }

    @Test
    void tankCanUseAPinpoint() {
        assertEquals("odo", parse(TANK.replace("{ \"type\": \"driveEncoders\" }", "{ \"type\": \"pinpoint\", \"name\": \"odo\" }")).localizer.name);
    }

    @Test
    void tankNeedsLeftAndRight() {
        ProfileException e = problemsWith(TANK.replace("\"right\": \"rightDrive\"", "\"frontRight\": \"rightDrive\""));
        String all = String.join("\n", e.problems());
        assertTrue(all.contains("drivetrain.motors.right: missing hardware name (a tank drivetrain has two wheels, [left, right])"), all);
        assertTrue(all.contains("drivetrain.motors.frontRight: unknown wheel"), all);
    }

    @Test
    void mecanumWheelNamesOnATankAreExplained() {
        ProfileException e = problemsWith(VALID.replace("\"type\": \"mecanum\"", "\"type\": \"tank\""));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("drivetrain.motors.left: missing")), e.getMessage());
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("drivetrain.motors.frontLeft: unknown wheel (a tank drivetrain has two wheels")), e.getMessage());
    }

    @Test
    void badTankSizesAreReported() {
        ProfileException e = problemsWith(TANK.replace("3.5", "20").replace("14,", "30,"));
        String all = String.join("\n", e.problems());
        assertTrue(all.contains("drivetrain.wheelDiameterIn: between 1 and 8 inches"), all);
        assertTrue(all.contains("drivetrain.trackWidthIn: left-to-right wheel distance"), all);
    }

    @Test
    void wheelSizesAreOnlyForTank() {
        ProfileException e = problemsWith(VALID.replace("\"motorType\": \"Gobilda192\",", "\"motorType\": \"Gobilda192\", \"trackWidthIn\": 14,"));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("drivetrain.trackWidthIn: only for tank drivetrains")), e.getMessage());
    }

    @Test
    void unknownDrivetrainListsTheChoices() {
        ProfileException e = problemsWith(TANK.replace("\"tank\"", "\"swerve\""));
        assertTrue(e.problems().stream().anyMatch(s -> s.contains("\"swerve\" is not supported yet (supported: [mecanum, tank])")), e.getMessage());
    }

    @Test
    void ballsWithoutAGateHaveNoGate() {
        String balls = ",\n  \"balls\": { \"feeder\": \"windMill\", \"launcher\": null, \"intake\": null }\n}";
        RobotProfile p = parse(VALID.substring(0, VALID.lastIndexOf('}')) + balls);
        assertNull(p.balls.gate, "leaving \"gate\" out means no gate");
        assertEquals(ProfileLoader.toJson(p), ProfileLoader.toJson(parse(ProfileLoader.toJson(p))), "and it saves that way");
    }

    @Test
    void bundledTankExampleIsValidAndFormatted() throws Exception {
        try (var in = ProfileLoader.class.getResourceAsStream("/lab/profiles/example-tank.json")) {
            String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).replace("\r\n", "\n");   // Windows checkouts
            RobotProfile p = parse(text);
            assertTrue(p.drivetrain.isTank());
            assertEquals(ProfileLoader.toJson(p), text, "in the layout the Workbench saves");
        }
    }

    // ---- wiring (hub ports) ----

    private static String wired(String control, String expansion) {
        return VALID.substring(0, VALID.lastIndexOf('}')) + ", \"wiring\": { \"control\": { " + control
                + " }, \"expansion\": { " + expansion + " } } }";
    }

    @Test
    void wiringLoadsAndSaysWhereEachDeviceIs() {
        RobotProfile p = parse(wired("\"motor0\": \"frontLeft\", \"servo2\": \"pusher\", \"i2c1\": \"odo\", \"i2c0\": \"imu\"",
                "\"motor3\": \"launcher\", \"digital0\": \"touch\""));
        assertEquals("CH M0", HubPorts.where(p, "frontLeft"));
        assertEquals("CH S2", HubPorts.where(p, "pusher"));
        assertEquals("CH I2C 1", HubPorts.where(p, "odo"));
        assertEquals("EH M3", HubPorts.where(p, "launcher"));
        assertNull(HubPorts.where(p, "windMill"));
        assertEquals(java.util.List.of("frontRight", "backLeft", "backRight", "windMill"), HubPorts.unplugged(p));
    }

    @Test
    void noWiringIsFineAndNothingIsUnplugged() {
        RobotProfile p = parse(VALID);
        assertNull(p.wiring);
        assertTrue(HubPorts.unplugged(p).isEmpty());
    }

    @Test
    void wiringRejectsUnknownPorts() {
        String msg = String.join("\n", problemsWith(wired("\"motor4\": \"frontLeft\"", "")).problems());
        assertTrue(msg.contains("wiring.control.motor4: no such port"), msg);
    }

    @Test
    void wiringRejectsTheWrongKindOfPort() {
        String msg = String.join("\n", problemsWith(wired("\"servo0\": \"launcher\", \"motor1\": \"odo\"", "")).problems());
        assertTrue(msg.contains("\"launcher\" needs a motor port, not servo"), msg);
        assertTrue(msg.contains("\"odo\" needs an i2c port, not motor"), msg);
    }

    @Test
    void wiringRejectsADeviceOnTwoPorts() {
        String msg = String.join("\n", problemsWith(wired("\"motor0\": \"frontLeft\"", "\"motor0\": \"frontLeft\"")).problems());
        assertTrue(msg.contains("already plugged into Control Hub M0"), msg);
    }

    @Test
    void wiringSurvivesSaveAndLoad() {
        RobotProfile p = parse(wired("\"motor0\": \"frontLeft\"", "\"servo5\": \"windMill\""));
        RobotProfile back = parse(ProfileLoader.toJson(p));
        assertEquals("frontLeft", back.wiring.control.get("motor0"));
        assertEquals("windMill", back.wiring.expansion.get("servo5"));
    }
}
