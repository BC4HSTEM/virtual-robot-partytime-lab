package org.bc4hstem.lab.mechanisms.turret;

import com.qualcomm.robotcore.hardware.DcMotorControllerImpl;
import com.qualcomm.robotcore.hardware.DcMotorExImpl;
import com.qualcomm.robotcore.hardware.configuration.MotorType;
import org.bc4hstem.lab.mechanisms.LabTelemetry;

/**
 * The {@code DcMotorEx} TeamCode gets for a turret. It is upstream's simulated motor, so the encoder
 * works as on the robot: {@code STOP_AND_RESET_ENCODER} makes {@code getCurrentPosition()} read 0 where
 * the turret is now, and {@code RUN_WITHOUT_ENCODER} + {@code setPower()} turns it.
 *
 * <p>What the lab adds: the turret's angle (motor turns ÷ gear ratio, see {@link TurretModel}) and its hard
 * stops. At a hard stop the motor stalls: the angle and the encoder stop changing, whatever power the code
 * sends.
 *
 * <p>After STOP the turret is put back at its start angle, as if someone turned it back by hand before
 * the next match. The encoder is not zeroed: robot code should reset it at INIT, as on the robot.
 */
public class TurretMotor extends DcMotorExImpl {

    private final String name;
    private final TurretModel model;
    private double home;                 // shaft position (upstream units) at the start angle
    private boolean stallReported;

    public TurretMotor(String name, MotorType type, DcMotorControllerImpl controller, int port, TurretModel model) {
        super(type, controller, port);
        this.name = name;
        this.model = model;
        home = getActualPosition();
        applyHardStops();
        LabTelemetry.put("sim " + name + " deg", () -> Math.round(angleDeg() * 10) / 10.0);
    }

    public TurretModel model() { return model; }

    /** Hardware name, e.g. "turretMotor". */
    public String name() { return name; }

    /** Where the turret points now, degrees (0 = straight ahead, counter-clockwise positive). */
    public synchronized double angleDeg() {
        double forwardTicks = (getActualPosition() - home) * (MOTOR_TYPE.REVERSED ? -1 : 1);
        return model.angleDeg(forwardTicks);
    }

    /** True while the turret sits on a hard stop. */
    public synchronized boolean atStop() {
        return model.atStop(angleDeg());
    }

    private void applyHardStops() {
        double[] lim = model.shaftLimits(MOTOR_TYPE.REVERSED);
        setActualPositionLimits(home + lim[0], home + lim[1]);
        setPositionLimitsEnabled(true);
    }

    @Override
    public synchronized double update(double milliseconds) {
        double moved = super.update(milliseconds);
        boolean stalled = atStop() && Math.abs(getPower()) > 0.05 && Math.abs(moved) < 1e-9;
        if (stalled && !stallReported) {
            stallReported = true;
            System.out.printf("Partytime lab: %s is against its hard stop at %.0f° and stalls (power %.2f). "
                    + "Robot code should keep the target inside its soft limits.%n", name, angleDeg(), getPower());
        }
        if (!atStop()) stallReported = false;
        return moved;
    }

    @Override
    public synchronized void stopAndReset() {
        super.stopAndReset();
        home = getActualPosition();   // back at the start angle for the next run
        applyHardStops();
        stallReported = false;
    }
}
