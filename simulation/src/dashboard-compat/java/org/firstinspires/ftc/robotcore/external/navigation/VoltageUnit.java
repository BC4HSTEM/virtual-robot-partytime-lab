package org.firstinspires.ftc.robotcore.external.navigation;

/** Partytime lab: same values as the FTC SDK's. */
public enum VoltageUnit {
    VOLTS, MILLIVOLTS;

    public double convert(double value, VoltageUnit unit) {
        if (unit == this) return value;
        return this == VOLTS ? value / 1000.0 : value * 1000.0;
    }
}
