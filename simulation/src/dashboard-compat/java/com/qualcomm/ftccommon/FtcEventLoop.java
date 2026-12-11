package com.qualcomm.ftccommon;

import com.qualcomm.robotcore.eventloop.opmode.OpModeManagerImpl;

/** Partytime lab: stand-in for the Robot Controller's event loop. Only hands out the OpMode manager. */
public class FtcEventLoop {
    public OpModeManagerImpl getOpModeManager() { return OpModeManagerImpl.INSTANCE; }
}
