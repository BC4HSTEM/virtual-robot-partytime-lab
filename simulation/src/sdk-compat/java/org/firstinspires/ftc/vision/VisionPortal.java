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
 * Modified for the Partytime lab simulator: the same public API as FTC SDK 12.0.0, built on the simulator's
 * webcam. Processors made by the SDK classes here (the AprilTag processor) see the HIVE AprilTags; any other
 * processor is attached but gets no frames. As on the robot it is a CameraStreamSource, so
 * FtcDashboard.getInstance().startCameraStream(portal, 0) shows a drawing of what the camera sees, and
 * saveNextFrameRaw saves one as a PNG. See src/sdk-compat/README.md.
 */

package org.firstinspires.ftc.vision;

import android.graphics.Bitmap;
import android.util.Size;

import org.bc4hstem.lab.vision.LabWebcam;
import org.bc4hstem.lab.vision.SimCamera;
import org.bc4hstem.lab.vision.SimCameraView;
import org.bc4hstem.lab.vision.SimSnapshots;
import org.bc4hstem.lab.vision.SimVisionProcessor;
import org.firstinspires.ftc.robotcore.external.function.Consumer;
import org.firstinspires.ftc.robotcore.external.function.Continuation;
import org.firstinspires.ftc.robotcore.external.hardware.camera.BuiltinCameraDirection;
import org.firstinspires.ftc.robotcore.external.hardware.camera.CameraName;
import org.firstinspires.ftc.robotcore.external.hardware.camera.WebcamName;
import org.firstinspires.ftc.robotcore.external.hardware.camera.controls.CameraControl;
import org.firstinspires.ftc.robotcore.external.stream.CameraStreamSource;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public abstract class VisionPortal implements CameraStreamSource
{
    public static final int DEFAULT_VIEW_CONTAINER_ID = 0;

    public enum StreamFormat
    {
        YUY2,
        MJPEG
    }

    public enum MultiPortalLayout
    {
        VERTICAL,
        HORIZONTAL
    }

    /** The simulator has no camera monitor views: each portal gets 0 (no live view). */
    public static int[] makeMultiPortalView(int numPortals, MultiPortalLayout mpl)
    {
        return new int[numPortals];
    }

    /** Phone cameras aren't simulated: throws, as building on a missing camera would. */
    public static VisionPortal easyCreateWithDefaults(BuiltinCameraDirection cameraDirection, VisionProcessor... processors)
    {
        return new Builder()
                .setCamera(cameraDirection)
                .addProcessors(processors)
                .build();
    }

    public static VisionPortal easyCreateWithDefaults(CameraName cameraName, VisionProcessor... processors)
    {
        return new Builder()
                .setCamera(cameraName)
                .addProcessors(processors)
                .build();
    }

    public static class Builder
    {
        private static final ArrayList<VisionProcessor> attachedProcessors = new ArrayList<>();

        private CameraName camera;
        private boolean autoStartStreamOnBuild = true;
        private Size cameraResolution = null;   // null: the robot profile's widthPx x heightPx
        private final List<VisionProcessor> processors = new ArrayList<>();

        public Builder setCamera(CameraName camera)
        {
            this.camera = camera;
            return this;
        }

        public Builder setCamera(BuiltinCameraDirection cameraDirection)
        {
            throw new RuntimeException("The simulator has no phone camera: use a webcam from the robot profile, "
                    + "hardwareMap.get(WebcamName.class, \"Webcam 1\")");
        }

        public Builder setStreamFormat(StreamFormat streamFormat) { return this; }

        public Builder enableLiveView(boolean enableLiveView) { return this; }

        public Builder setAutoStopLiveView(boolean autoPause) { return this; }

        public Builder setLiveViewContainerId(int liveViewContainerId) { return this; }

        public Builder setCameraResolution(Size cameraResolution)
        {
            this.cameraResolution = cameraResolution;
            return this;
        }

        public Builder addProcessor(VisionProcessor processor)
        {
            synchronized (attachedProcessors)
            {
                if (attachedProcessors.contains(processor))
                {
                    throw new RuntimeException("This VisionProcessor has already been attached to a VisionPortal, either a different one or perhaps even this same portal.");
                }
                else
                {
                    attachedProcessors.add(processor);
                }
            }

            processors.add(processor);
            return this;
        }

        public Builder addProcessors(VisionProcessor... processors)
        {
            for (VisionProcessor p : processors)
            {
                addProcessor(p);
            }
            return this;
        }

        public Builder setAutoStartStreamOnBuild(boolean autoStartStreamOnBuild)
        {
            this.autoStartStreamOnBuild = autoStartStreamOnBuild;
            return this;
        }

        public Builder setShowStatsOverlay(boolean showStatsOverlay) { return this; }

        public VisionPortal build()
        {
            if (camera == null)
            {
                throw new RuntimeException("You can't build a vision portal without setting a camera!");
            }
            if (!(camera instanceof LabWebcam webcam))
            {
                throw new RuntimeException("The simulator only has webcams from the robot profile (a \"camera\" mechanism)");
            }
            int w = cameraResolution != null ? cameraResolution.getWidth() : webcam.mount().widthPx;
            int h = cameraResolution != null ? cameraResolution.getHeight() : webcam.mount().heightPx;
            return new SimVisionPortal(webcam, w, h, processors, autoStartStreamOnBuild, () -> {
                synchronized (attachedProcessors) { attachedProcessors.removeAll(processors); }
            });
        }
    }

    public abstract void setProcessorEnabled(VisionProcessor processor, boolean enabled);

    public abstract boolean getProcessorEnabled(VisionProcessor processor);

    public enum CameraState
    {
        OPENING_CAMERA_DEVICE,
        CAMERA_DEVICE_READY,
        STARTING_STREAM,
        STREAMING,
        STOPPING_STREAM,
        CLOSING_CAMERA_DEVICE,
        CAMERA_DEVICE_CLOSED,
        ERROR
    }

    public abstract CameraState getCameraState();

    /**
     * Saves the next frame, without the processors' drawings, as VisionPortal-&lt;filename&gt;.png. On the robot that
     * is in /sdcard; in the simulator it is in the folder {@link org.bc4hstem.lab.vision.SimSnapshots#folder()}.
     */
    public abstract void saveNextFrameRaw(String filename);

    public abstract void stopStreaming();

    public abstract void resumeStreaming();

    public abstract void stopLiveView();

    public abstract void resumeLiveView();

    public abstract float getFps();

    /** Camera controls (exposure, gain, focus) aren't simulated: returns null. */
    public abstract <T extends CameraControl> T getCameraControl(Class<T> controlType);

    public abstract void setActiveCamera(WebcamName webcamName);

    public abstract WebcamName getActiveCamera();

    public abstract void close();

    /** The simulator's portal: hands its webcam to the processors and tracks streaming. */
    static final class SimVisionPortal extends VisionPortal
    {
        private final List<VisionProcessor> processors;
        private final List<VisionProcessor> disabled = new ArrayList<>();
        private final Runnable onClose;
        private final int width, height;
        private LabWebcam camera;
        private CameraState state;
        private boolean liveView = true;

        SimVisionPortal(LabWebcam camera, int width, int height, List<VisionProcessor> processors, boolean start, Runnable onClose)
        {
            this.camera = camera;
            this.width = width;
            this.height = height;
            this.processors = new ArrayList<>(processors);
            this.onClose = onClose;
            this.state = start ? CameraState.STREAMING : CameraState.CAMERA_DEVICE_READY;
            for (VisionProcessor p : this.processors)
            {
                p.init(width, height, null);
                if (p instanceof SimVisionProcessor s)
                {
                    s.attach(camera, width, height);
                    s.setRunning(start);
                }
            }
        }

        private synchronized void updateRunning()
        {
            boolean streaming = state == CameraState.STREAMING;
            for (VisionProcessor p : processors)
            {
                if (p instanceof SimVisionProcessor s) s.setRunning(streaming && !disabled.contains(p));
            }
        }

        @Override
        public synchronized void setProcessorEnabled(VisionProcessor processor, boolean enabled)
        {
            if (!processors.contains(processor))
            {
                throw new IllegalArgumentException("Processor not attached to this portal!");
            }
            if (enabled) disabled.remove(processor);
            else if (!disabled.contains(processor)) disabled.add(processor);
            updateRunning();
        }

        @Override
        public synchronized boolean getProcessorEnabled(VisionProcessor processor)
        {
            if (!processors.contains(processor))
            {
                throw new IllegalArgumentException("Processor not attached to this portal!");
            }
            return !disabled.contains(processor);
        }

        @Override
        public synchronized CameraState getCameraState() { return state; }

        @Override
        public void saveNextFrameRaw(String filename)
        {
            BufferedImage frame = frame(false);
            if (frame != null) SimSnapshots.save(frame, "VisionPortal-" + filename + ".png");
        }

        /** What the camera sees now, or null before the robot is on the field or when not streaming. */
        private BufferedImage frame(boolean annotate)
        {
            LabWebcam cam;
            boolean annotations;
            synchronized (this)
            {
                if (state != CameraState.STREAMING) return null;
                cam = camera;
                annotations = annotate && liveView && processors.stream().anyMatch(p -> !disabled.contains(p));
            }
            SimCamera.Pose lens = cam.lensPose();
            LabWebcam.Scene scene = cam.scene();
            if (lens == null || scene == null) return null;
            SimCamera.Intrinsics k = SimCamera.Intrinsics.fromFov(cam.mount().fovDeg, width, height);
            return SimCameraView.render(lens, k, scene.hives(), annotations, cam.name() + " · simulated");
        }

        /** FTC Dashboard's camera view asks for frames here. Before streaming starts it gets a grey picture. */
        @Override
        public void getFrameBitmap(Continuation<? extends Consumer<Bitmap>> continuation)
        {
            BufferedImage frame = frame(true);
            if (frame == null) frame = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Bitmap bitmap = Bitmap.wrap(frame);
            continuation.dispatch(consumer -> consumer.accept(bitmap));
        }

        @Override
        public synchronized void stopStreaming()
        {
            if (state == CameraState.STREAMING) state = CameraState.CAMERA_DEVICE_READY;
            updateRunning();
        }

        @Override
        public synchronized void resumeStreaming()
        {
            if (state == CameraState.CAMERA_DEVICE_READY) state = CameraState.STREAMING;
            updateRunning();
        }

        /** Stops the processors' drawings on the Dashboard picture (there is no Driver Station screen here). */
        @Override
        public synchronized void stopLiveView() { liveView = false; }

        @Override
        public synchronized void resumeLiveView() { liveView = true; }

        @Override
        public synchronized float getFps() { return state == CameraState.STREAMING ? 30f : 0f; }

        @Override
        public <T extends CameraControl> T getCameraControl(Class<T> controlType) { return null; }

        @Override
        public synchronized void setActiveCamera(WebcamName webcamName)
        {
            if (!(webcamName instanceof LabWebcam webcam))
            {
                throw new RuntimeException("The simulator only has webcams from the robot profile (a \"camera\" mechanism)");
            }
            camera = webcam;
            for (VisionProcessor p : processors)
            {
                if (p instanceof SimVisionProcessor s) s.attach(camera, width, height);
            }
            updateRunning();
        }

        @Override
        public synchronized WebcamName getActiveCamera() { return camera; }

        @Override
        public synchronized void close()
        {
            if (state == CameraState.CAMERA_DEVICE_CLOSED) return;
            state = CameraState.CAMERA_DEVICE_CLOSED;
            for (VisionProcessor p : processors)
            {
                if (p instanceof SimVisionProcessor s)
                {
                    s.setRunning(false);
                    s.attach(null, width, height);
                }
            }
            onClose.run();
        }
    }
}
