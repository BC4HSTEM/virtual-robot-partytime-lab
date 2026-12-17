package org.bc4hstem.lab.workbench;

import org.bc4hstem.lab.profile.RobotProfile;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class CameraPoseTest {

    private static RobotProfile robotWithTurret(double startAngleDeg) {
        RobotProfile p = new RobotProfile();
        RobotProfile.Mechanism turret = new RobotProfile.Mechanism();
        turret.type = "turret";
        turret.name = "turretMotor";
        turret.turret = new RobotProfile.Turret();
        turret.turret.offsetXIn = -3.5;
        turret.turret.startAngleDeg = startAngleDeg;
        p.mechanisms = List.of(turret);
        return p;
    }

    @Test
    void aChassisCameraStaysWhereItIsMounted() {
        RobotProfile.Camera c = new RobotProfile.Camera();
        c.offsetXIn = 7;
        c.offsetYIn = -2;
        c.headingDeg = 10;
        assertArrayEquals(new double[]{7, -2, 10}, RobotDiagram.cameraPose(robotWithTurret(90), c), 1e-9);
    }

    @Test
    void aCameraOnTheTurretTurnsWithIt() {
        RobotProfile.Camera c = new RobotProfile.Camera();
        c.turret = "turretMotor";
        c.offsetXIn = 3;   // 3 in ahead of the pivot, looking where the turret looks
        // turret turned 90° left: the lens swings to the pivot's left and looks left
        assertArrayEquals(new double[]{-3.5, 3, 90}, RobotDiagram.cameraPose(robotWithTurret(90), c), 1e-9);
        // turret straight ahead: the lens is 3 in ahead of the pivot
        assertArrayEquals(new double[]{-0.5, 0, 0}, RobotDiagram.cameraPose(robotWithTurret(0), c), 1e-9);
    }
}
