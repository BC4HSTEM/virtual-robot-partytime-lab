/*
 * Copyright (c) 2023 FIRST
 *
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without modification,
 * are permitted (subject to the limitations in the disclaimer below) provided that
 * the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice, this list
 * of conditions and the following disclaimer.
 *
 * Redistributions in binary form must reproduce the above copyright notice, this
 * list of conditions and the following disclaimer in the documentation and/or
 * other materials provided with the distribution.
 *
 * Neither the name of FIRST nor the names of its contributors may be used to
 * endorse or promote products derived from this software without specific prior
 * written permission.
 *
 * NO EXPRESS OR IMPLIED LICENSES TO ANY PARTY'S PATENT RIGHTS ARE GRANTED BY THIS
 * LICENSE. THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO,
 * THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR
 * TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF
 * THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

/*
 * Modified for the Partytime lab simulator: the same public API as FTC SDK 12.0.0, but build() returns a
 * simulated processor (AprilTagProcessorImpl here) that works out detections from where the robot and the
 * HIVES are, instead of looking at camera pictures. See src/sdk-compat/README.md.
 */

package org.firstinspires.ftc.vision.apriltag;

import org.firstinspires.ftc.robotcore.external.matrices.OpenGLMatrix;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.AxesOrder;
import org.firstinspires.ftc.robotcore.external.navigation.AxesReference;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Orientation;
import org.firstinspires.ftc.robotcore.external.navigation.Position;
import org.firstinspires.ftc.robotcore.external.navigation.YawPitchRollAngles;
import org.firstinspires.ftc.vision.VisionProcessor;

import java.util.ArrayList;

public abstract class AprilTagProcessor implements VisionProcessor
{
    public static final int THREADS_DEFAULT = 3;

    /** The simulator only has 36h11 tags (the FTC family); the others are accepted and see nothing. */
    public enum TagFamily
    {
        TAG_36h11,
        TAG_25h9,
        TAG_16h5,
        TAG_standard41h12
    }

    public static AprilTagProcessor easyCreateWithDefaults()
    {
        return new AprilTagProcessor.Builder().build();
    }

    public static class Builder
    {
        private Position cameraPosition = new Position();
        private YawPitchRollAngles cameraOrientation = new YawPitchRollAngles(AngleUnit.DEGREES, 0, 0, 0, 0);
        private double fx, fy, cx, cy;
        private TagFamily tagFamily = TagFamily.TAG_36h11;
        private AprilTagLibrary tagLibrary = AprilTagGameDatabase.getCurrentGameTagLibrary();
        private DistanceUnit outputUnitsLength = DistanceUnit.INCH;
        private AngleUnit outputUnitsAngle = AngleUnit.DEGREES;

        /** Where the camera is on the robot, for {@code robotPose}. See the SDK's ConceptAprilTagLocalization. */
        public Builder setCameraPose(Position position, YawPitchRollAngles orientation)
        {
            cameraPosition = position;
            cameraOrientation = orientation;
            return this;
        }

        /** Accepted for compatibility. The simulated lens comes from the robot profile's camera (fovDeg). */
        public Builder setLensIntrinsics(double fx, double fy, double cx, double cy)
        {
            this.fx = fx;
            this.fy = fy;
            this.cx = cx;
            this.cy = cy;
            return this;
        }

        public Builder setSuppressCalibrationWarnings(boolean suppressCalibrationWarnings) { return this; }

        public Builder setTagFamily(TagFamily tagFamily)
        {
            this.tagFamily = tagFamily;
            return this;
        }

        public Builder setTagLibrary(AprilTagLibrary tagLibrary)
        {
            this.tagLibrary = tagLibrary;
            return this;
        }

        public Builder setOutputUnits(DistanceUnit distanceUnit, AngleUnit angleUnit)
        {
            this.outputUnitsLength = distanceUnit;
            this.outputUnitsAngle = angleUnit;
            return this;
        }

        /** Drawing options do nothing: the simulator has no camera picture to draw on. */
        public Builder setDrawAxes(boolean drawAxes) { return this; }

        public Builder setDrawCubeProjection(boolean drawCube) { return this; }

        public Builder setDrawTagOutline(boolean drawOutline) { return this; }

        public Builder setDrawTagID(boolean drawTagId) { return this; }

        public Builder setNumThreads(int threads) { return this; }

        public AprilTagProcessor build()
        {
            if (tagLibrary == null)
            {
                throw new RuntimeException("Cannot create AprilTagProcessor without setting tag library!");
            }
            if (tagFamily == null)
            {
                throw new RuntimeException("Cannot create AprilTagProcessor without setting tag family!");
            }

            OpenGLMatrix cameraRotationMatrix = new Orientation(
                    AxesReference.INTRINSIC, AxesOrder.ZXZ, AngleUnit.DEGREES,
                    (float) cameraOrientation.getYaw(AngleUnit.DEGREES),
                    (float) cameraOrientation.getPitch(AngleUnit.DEGREES),
                    (float) cameraOrientation.getRoll(AngleUnit.DEGREES),
                    cameraOrientation.getAcquisitionTime())
                    .getRotationMatrix();

            OpenGLMatrix robotInCameraFrame = OpenGLMatrix.identityMatrix()
                    .translated(
                            (float) cameraPosition.toUnit(DistanceUnit.INCH).x,
                            (float) cameraPosition.toUnit(DistanceUnit.INCH).y,
                            (float) cameraPosition.toUnit(DistanceUnit.INCH).z)
                    .multiplied(cameraRotationMatrix)
                    .inverted();

            return new AprilTagProcessorImpl(robotInCameraFrame, outputUnitsLength, outputUnitsAngle, tagLibrary, tagFamily);
        }
    }

    /** Accepted for compatibility; the simulator's detector has no decimation. */
    public abstract void setDecimation(float decimation);

    public enum PoseSolver
    {
        APRILTAG_BUILTIN,
        OPENCV_ITERATIVE,
        OPENCV_SOLVEPNP_EPNP,
        OPENCV_IPPE,
        OPENCV_IPPE_SQUARE,
        OPENCV_SQPNP
    }

    /** Accepted for compatibility; the simulator's poses are exact whichever solver is chosen. */
    public abstract void setPoseSolver(PoseSolver poseSolver);

    public abstract int getPerTagAvgPoseSolveTime();

    /** The detections from the latest frame (empty, never null, before the first one). */
    public abstract ArrayList<AprilTagDetection> getDetections();

    /** The detections from a frame that hasn't been returned here before, else null. */
    public abstract ArrayList<AprilTagDetection> getFreshDetections();
}
