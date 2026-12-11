package com.qualcomm.robotcore.eventloop.opmode;

import org.bc4hstem.lab.dashboards.SimOpModes;
import org.firstinspires.ftc.robotcore.internal.opmode.OpModeMeta;

/**
 * Partytime lab: the FTC SDK's OpMode manager, answered by the simulator. When a dashboard asks to
 * INIT, START or STOP, the simulator window does the same as if you pressed its button.
 */
public class OpModeManagerImpl implements OpModeManager, OpModeManagerNotifier {
    public static final OpModeManagerImpl INSTANCE = new OpModeManagerImpl();

    public OpMode getActiveOpMode() { return SimOpModes.activeOpMode(); }

    public String getActiveOpModeName() { return SimOpModes.activeOpModeName(); }

    public void initOpMode(String name) { SimOpModes.init(name); }

    public void startActiveOpMode() { SimOpModes.start(); }

    public void stopActiveOpMode() { SimOpModes.stop(); }

    @Override
    public OpMode registerListener(Notifications listener) {
        SimOpModes.addListener(listener);
        return getActiveOpMode();
    }

    @Override
    public void unregisterListener(Notifications listener) { SimOpModes.removeListener(listener); }

    @Override public void register(String name, Class<? extends OpMode> opModeClass) {}
    @Override public void register(OpModeMeta meta, Class<? extends OpMode> opModeClass) {}
    @Override public void register(String name, OpMode opModeInstance) {}
    @Override public void register(OpModeMeta meta, OpMode opModeInstance) {}
}
