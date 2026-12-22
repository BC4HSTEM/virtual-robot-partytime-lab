package org.bc4hstem.lab.mechanisms;

import com.qualcomm.robotcore.hardware.configuration.MotorType;

/**
 * What a real DC motor can do, from its maker's spec sheet (all at 12 V, measured at the output shaft).
 * Mechanism models use these to turn "power 0.8" into torque, speed and current.
 *
 * <p>The standard DC motor model, which every FTC motor follows closely:
 * <ul>
 *   <li>Torque goes down in a straight line as speed goes up: full {@code stallTorqueNm} at 0 RPM,
 *       nothing left at {@code freeRpm}.</li>
 *   <li>Current follows torque: {@code stallCurrentA} when stalled, {@code freeCurrentA} spinning freely.</li>
 *   <li>Lower battery voltage means a lower top speed and less torque, in proportion.</li>
 * </ul>
 *
 * @param freeRpm        top speed with nothing attached, at 12 V
 * @param stallTorqueNm  torque when held still, at 12 V (newton-metres)
 * @param stallCurrentA  current when held still, at 12 V
 * @param freeCurrentA   current when spinning freely (what the motor's own friction costs)
 * @param rotorInertia   the motor's own spinning parts, as felt at the output shaft (kg·m²)
 */
public record MotorPhysics(String realName, double freeRpm, double stallTorqueNm, double stallCurrentA,
                           double freeCurrentA, double rotorInertia) {

    public static final double SPEC_VOLTS = 12.0;

    /** Inertia of a bare FTC 6000 RPM motor's rotor (kg·m²); a gearbox multiplies it by the ratio squared. */
    private static final double BARE_ROTOR = 5e-6;

    /** The spec sheet for a simulator motor model, or null if the lab doesn't have one yet. */
    public static MotorPhysics of(MotorType type) {
        return switch (type) {
            // REV-41-1291 HD Hex motor with no gearbox (also UltraPlanetary with no cartridges)
            case RevUltraPlanetaryOneToOne -> new MotorPhysics("REV HD Hex / UltraPlanetary, no gearbox",
                    6000, 0.105, 8.5, 0.4, BARE_ROTOR);
            // goBILDA 5203 Yellow Jacket 19.2:1: 24.3 kg·cm stall torque
            case Gobilda192 -> new MotorPhysics("goBILDA Yellow Jacket 19.2:1",
                    312, 2.38, 9.2, 0.25, BARE_ROTOR * 19.2 * 19.2);
            // goBILDA 5203 Yellow Jacket 13.7:1: 18.7 kg·cm stall torque
            case Gobilda137 -> new MotorPhysics("goBILDA Yellow Jacket 13.7:1",
                    435, 1.83, 9.2, 0.25, BARE_ROTOR * 13.7 * 13.7);
            // goBILDA 5203 Yellow Jacket 26.9:1 (5203-2402-0027): 33.9 kg·cm stall torque
            case Gobilda269 -> new MotorPhysics("goBILDA Yellow Jacket 26.9:1",
                    223, 3.32, 9.2, 0.25, BARE_ROTOR * 26.9 * 26.9);
            // goBILDA 5203 Yellow Jacket 50.9:1 (5203-2402-0051): 68.4 kg·cm stall torque
            case Gobilda509 -> new MotorPhysics("goBILDA Yellow Jacket 50.9:1",
                    117, 6.71, 9.2, 0.25, BARE_ROTOR * 50.9 * 50.9);
            // goBILDA 5203 Yellow Jacket 1:1 (5203-2402-0001, or any 5203 with a 1:1 gearbox): 1.47 kg·cm stall torque
            case GobildaOneToOne -> new MotorPhysics("goBILDA Yellow Jacket 1:1",
                    6000, 0.144, 9.2, 0.25, BARE_ROTOR);
            default -> null;
        };
    }

    public static MotorPhysics of(String motorType) {
        try {
            return of(MotorType.valueOf(motorType));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Top speed with nothing attached, radians per second, at 12 V. */
    public double freeRadPerSec() {
        return freeRpm * 2 * Math.PI / 60;
    }

    /** Winding resistance (ohms): a stalled motor is just a resistor. */
    public double resistance() {
        return SPEC_VOLTS / stallCurrentA;
    }

    /** Torque per amp (N·m/A). */
    public double torquePerAmp() {
        return stallTorqueNm / stallCurrentA;
    }

    /** Back-EMF: volts the spinning motor makes, per rad/s. This is why a fast motor draws less current. */
    public double voltsPerRadPerSec() {
        return (SPEC_VOLTS - resistance() * freeCurrentA) / freeRadPerSec();
    }

    /** The motor's own friction (N·m): the torque its free-running current is spent on. */
    public double frictionTorque() {
        return torquePerAmp() * freeCurrentA;
    }
}
