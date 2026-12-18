package org.firstinspires.ftc.robotcore.external.stream;

import android.graphics.Bitmap;
import org.firstinspires.ftc.robotcore.external.function.Consumer;
import org.firstinspires.ftc.robotcore.external.function.Continuation;

/**
 * Partytime lab: the FTC SDK's CameraStreamSource, as an interface like on the robot (virtual_robot has an empty
 * class). FTC Dashboard asks a source for frames with it; the simulator's VisionPortal is one.
 */
public interface CameraStreamSource {
    void getFrameBitmap(Continuation<? extends Consumer<Bitmap>> continuation);
}
