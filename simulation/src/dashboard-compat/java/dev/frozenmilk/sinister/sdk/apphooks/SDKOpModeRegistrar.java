/*
 * Partytime lab: tiny stand-ins for the Sloth/Sinister class scanner (dev.frozenmilk), which Panels
 * plugins use on the robot to find @Configurable classes and OpModes. Sloth is an Android library.
 * On the desktop, org.bc4hstem.lab.dashboards.PanelsHost does that scan itself and calls the
 * plugins' scan()/afterScan() directly; these types only need to exist.
 */
package dev.frozenmilk.sinister.sdk.apphooks;

public final class SDKOpModeRegistrar {
    public static final SDKOpModeRegistrar INSTANCE = new SDKOpModeRegistrar();

    private SDKOpModeRegistrar() { }
}
