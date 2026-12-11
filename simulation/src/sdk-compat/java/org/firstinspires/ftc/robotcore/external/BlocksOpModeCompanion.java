package org.firstinspires.ftc.robotcore.external;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.hardware.Gamepad;
import com.qualcomm.robotcore.hardware.HardwareMap;

/**
 * SDK compatibility: mirrors the FTC SDK's BlocksOpModeCompanion static fields so robot code that
 * imports them (often by accident, via IDE auto-import) still compiles in the simulator.
 *
 * <p>The simulator never fills these in. On the robot they are set only for Blocks OpModes, so
 * Java OpModes should use their own {@code telemetry}, {@code hardwareMap} and gamepads.
 */
public class BlocksOpModeCompanion {
    public static OpMode opMode;
    public static LinearOpMode linearOpMode;
    public static HardwareMap hardwareMap;
    public static Telemetry telemetry;
    public static Gamepad gamepad1;
    public static Gamepad gamepad2;

    private BlocksOpModeCompanion() {}
}
