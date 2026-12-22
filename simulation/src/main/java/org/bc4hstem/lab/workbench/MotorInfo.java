package org.bc4hstem.lab.workbench;

import com.qualcomm.robotcore.hardware.configuration.MotorType;

/** Plain-language facts about a simulator motor model, so numbers in the Workbench aren't magic. */
public record MotorInfo(MotorType type, String realName, double ticksPerRev, double simMaxRpm) {

    /** The simulator's mecanum wheels: 4 in diameter (upstream virtual_robot, fixed for now). */
    public static final double WHEEL_DIAMETER_IN = 4.0;
    /** The simulator's robot: 18 in square (upstream virtual_robot, fixed for now). */
    public static final double ROBOT_SIZE_IN = 18.0;

    public static MotorInfo of(String motorType) {
        MotorType t = MotorType.valueOf(motorType);
        return new MotorInfo(t, realName(t), t.TICKS_PER_ROTATION, t.MAX_RPM);
    }

    public static String realName(MotorType t) {
        return switch (t) {
            case Gobilda192 -> "goBILDA Yellow Jacket 19.2:1 (312 RPM)";
            case Gobilda137 -> "goBILDA Yellow Jacket 13.7:1 (435 RPM)";
            case Gobilda269 -> "goBILDA Yellow Jacket 26.9:1 (223 RPM)";
            case Gobilda509 -> "goBILDA Yellow Jacket 50.9:1 (117 RPM)";
            case GobildaOneToOne -> "goBILDA Yellow Jacket 1:1 (6000 RPM)";
            case RevUltraPlanetaryOneToOne -> "REV HD Hex / UltraPlanetary, no gearbox (6000 RPM)";
            case Neverest20 -> "AndyMark NeveRest 20";
            case NeverestOrbital20 -> "AndyMark NeveRest Orbital 20";
            case Neverest40 -> "AndyMark NeveRest 40";
            case Neverest60 -> "AndyMark NeveRest 60";
        };
    }

    /** Encoder ticks for each inch a wheel rolls. */
    public double ticksPerInch() {
        return ticksPerRev / (Math.PI * WHEEL_DIAMETER_IN);
    }

    /** Fastest straight-line speed with these motors on the simulator's wheels, inches per second. */
    public double topSpeedInPerSec() {
        return simMaxRpm / 60.0 * Math.PI * WHEEL_DIAMETER_IN;
    }
}
