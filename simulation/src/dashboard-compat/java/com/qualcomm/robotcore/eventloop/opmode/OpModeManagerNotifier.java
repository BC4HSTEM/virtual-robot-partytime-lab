package com.qualcomm.robotcore.eventloop.opmode;

/** Partytime lab: same shape as the FTC SDK's. Lets dashboards hear when an OpMode inits, starts and stops. */
public interface OpModeManagerNotifier {
    interface Notifications {
        void onOpModePreInit(OpMode opMode);
        void onOpModePreStart(OpMode opMode);
        void onOpModePostStop(OpMode opMode);
    }

    OpMode registerListener(Notifications listener);

    void unregisterListener(Notifications listener);
}
