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
}
