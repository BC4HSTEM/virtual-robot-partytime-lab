package org.bc4hstem.lab.vision;

/**
 * A vision processor the simulated {@code VisionPortal} can feed: it is told which camera it is attached to and the
 * image size. The simulator has no pictures, so processors work from the scene instead.
 */
public interface SimVisionProcessor {

    /** Called when the portal is built, and with {@code camera = null} when it is closed. */
    void attach(LabWebcam camera, int widthPx, int heightPx);

    /** The portal stopped or resumed streaming, or this processor was switched off or on. */
    void setRunning(boolean running);
}
