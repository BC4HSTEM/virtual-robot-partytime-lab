/*
 * Partytime lab: tiny stand-ins for the Sloth/Sinister class scanner (dev.frozenmilk), which Panels
 * plugins use on the robot to find @Configurable classes and OpModes. Sloth is an Android library.
 * On the desktop, org.bc4hstem.lab.dashboards.PanelsHost does that scan itself and calls the
 * plugins' scan()/afterScan() directly; these types only need to exist.
 */
package dev.frozenmilk.sinister.sdk.opmodes;

import java.util.List;
import org.bc4hstem.lab.dashboards.SimOpModes;
import org.firstinspires.ftc.robotcore.internal.opmode.OpModeMeta;

/** The OpModes Panels lists: the ones in the simulator's OpMode menu. */
public final class SinisterRegisteredOpModes {
    public static final SinisterRegisteredOpModes INSTANCE = new SinisterRegisteredOpModes();

    private SinisterRegisteredOpModes() { }

    public List<OpModeMeta> getOpModes() { return SimOpModes.list(); }
}
