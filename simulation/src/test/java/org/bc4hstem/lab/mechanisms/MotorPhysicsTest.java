package org.bc4hstem.lab.mechanisms;

import com.qualcomm.robotcore.hardware.configuration.MotorType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MotorPhysicsTest {

    /** goBILDA 5203-2402-0051 spec sheet: 117 RPM, 68.4 kg·cm stall, 9.2 A stall, 0.25 A free, 1,425.1 PPR. */
    @Test
    void gobilda117RpmMatchesItsSpecSheet() {
        MotorPhysics m = MotorPhysics.of(MotorType.Gobilda509);
        assertNotNull(m, "flywheels and turrets need a spec sheet for Gobilda509");
        assertEquals(117, m.freeRpm(), 1e-9);
        assertEquals(68.4 * 0.0980665, m.stallTorqueNm(), 0.01, "68.4 kg·cm in N·m");
        assertEquals(9.2, m.stallCurrentA(), 1e-9);
        assertEquals(0.25, m.freeCurrentA(), 1e-9);
        assertEquals(1425.1, MotorType.Gobilda509.TICKS_PER_ROTATION, 1e-9);
        assertEquals(50.9, MotorType.Gobilda509.GEARING, 1e-9);
    }

    /** goBILDA 5203-2402-0027 spec sheet: 223 RPM, 33.9 kg·cm stall, 9.2 A stall, 0.25 A free, 751.8 PPR. */
    @Test
    void gobilda223RpmMatchesItsSpecSheet() {
        MotorPhysics m = MotorPhysics.of(MotorType.Gobilda269);
        assertNotNull(m, "flywheels and turrets need a spec sheet for Gobilda269");
        assertEquals(223, m.freeRpm(), 1e-9);
        assertEquals(33.9 * 0.0980665, m.stallTorqueNm(), 0.01, "33.9 kg·cm in N·m");
        assertEquals(9.2, m.stallCurrentA(), 1e-9);
        assertEquals(751.8, MotorType.Gobilda269.TICKS_PER_ROTATION, 1e-9);
        assertEquals(26.9, MotorType.Gobilda269.GEARING, 1e-9);
    }

    /** goBILDA 5203-2402-0001 spec sheet: 6000 RPM, 1.47 kg·cm stall, 9.2 A stall, 0.25 A free, 28 PPR. */
    @Test
    void gobildaOneToOneMatchesItsSpecSheet() {
        MotorPhysics m = MotorPhysics.of(MotorType.GobildaOneToOne);
        assertNotNull(m, "launchers need a spec sheet for GobildaOneToOne");
        assertEquals(6000, m.freeRpm(), 1e-9);
        assertEquals(1.47 * 0.0980665, m.stallTorqueNm(), 0.001, "1.47 kg·cm in N·m");
        assertEquals(9.2, m.stallCurrentA(), 1e-9);
        assertEquals(28, MotorType.GobildaOneToOne.TICKS_PER_ROTATION, 1e-9);
        assertEquals(6000, MotorType.GobildaOneToOne.MAX_RPM, 1e-9);
    }
}
