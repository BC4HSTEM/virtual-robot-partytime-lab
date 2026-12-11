package com.qualcomm.robotcore.eventloop.opmode;

import org.firstinspires.ftc.robotcore.internal.opmode.OpModeMeta;

/** Partytime lab: same shape as the FTC SDK's. The simulator finds OpModes itself, so registering does nothing. */
public interface OpModeManager {
    String DEFAULT_OP_MODE_NAME = "$Stop$Robot$";

    void register(String name, Class<? extends OpMode> opModeClass);

    void register(OpModeMeta meta, Class<? extends OpMode> opModeClass);

    void register(String name, OpMode opModeInstance);

    void register(OpModeMeta meta, OpMode opModeInstance);
}
