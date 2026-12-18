package org.firstinspires.ftc.vision.apriltag;

import android.graphics.Canvas;

import org.bc4hstem.lab.vision.HiveTags;
import org.bc4hstem.lab.vision.LabWebcam;
import org.bc4hstem.lab.vision.SimCamera;
import org.bc4hstem.lab.vision.SimVisionProcessor;
import org.firstinspires.ftc.robotcore.external.matrices.GeneralMatrixF;
import org.firstinspires.ftc.robotcore.external.matrices.MatrixF;
import org.firstinspires.ftc.robotcore.external.matrices.OpenGLMatrix;
import org.firstinspires.ftc.robotcore.external.matrices.VectorF;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.AxesOrder;
import org.firstinspires.ftc.robotcore.external.navigation.AxesReference;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Orientation;
import org.firstinspires.ftc.robotcore.external.navigation.Pose3D;
import org.firstinspires.ftc.robotcore.external.navigation.Position;
import org.firstinspires.ftc.robotcore.external.navigation.Quaternion;
import org.firstinspires.ftc.robotcore.external.navigation.YawPitchRollAngles;
import org.firstinspires.ftc.robotcore.internal.camera.calibration.CameraCalibration;
import org.opencv.core.Mat;
import org.opencv.core.Point;

import java.util.ArrayList;
import java.util.List;

/**
 * The simulator's AprilTag processor (Partytime lab). Instead of finding tags in a picture, it asks the camera where
 * the robot and the HIVES are ({@link SimCamera}) and builds the same detections the SDK would: one
 * {@link AprilTagClusterDetection} per cluster in the tag library with at least one tag in view, and an
 * {@link AprilTagSingleDetection} for a seen tag the library doesn't know (no pose, like the SDK).
 *
 * <p>Poses are exact: no noise, no blur, nothing hidden behind robots. Frames come at about 30 per second, worked
 * out when the code asks for them.
 */
class AprilTagProcessorImpl extends AprilTagProcessor implements SimVisionProcessor
{
    static final long FRAME_NANOS = 33_333_333L;

    private final OpenGLMatrix robotInCameraFrame;
    private final DistanceUnit outputUnitsLength;
    private final AngleUnit outputUnitsAngle;
    private final AprilTagLibrary tagLibrary;
    private final boolean family36h11;

    private volatile LabWebcam camera;
    private volatile SimCamera.Intrinsics intrinsics;
    private volatile boolean running = true;

    private ArrayList<AprilTagDetection> detections = new ArrayList<>();
    private ArrayList<AprilTagDetection> detectionsUpdate = null;
    private long lastFrameNanos = Long.MIN_VALUE;

    AprilTagProcessorImpl(OpenGLMatrix robotInCameraFrame, DistanceUnit outputUnitsLength, AngleUnit outputUnitsAngle,
                          AprilTagLibrary tagLibrary, TagFamily tagFamily)
    {
        this.robotInCameraFrame = robotInCameraFrame;
        this.outputUnitsLength = outputUnitsLength;
        this.outputUnitsAngle = outputUnitsAngle;
        this.tagLibrary = tagLibrary;
        this.family36h11 = tagFamily == TagFamily.TAG_36h11;
    }

    // ---- simulator side ----------------------------------------------------------------------------------------

    @Override
    public synchronized void attach(LabWebcam camera, int widthPx, int heightPx)
    {
        this.camera = camera;
        this.intrinsics = camera == null ? null : SimCamera.Intrinsics.fromFov(camera.mount().fovDeg, widthPx, heightPx);
        detections = new ArrayList<>();
        detectionsUpdate = null;
        lastFrameNanos = Long.MIN_VALUE;
    }

    @Override
    public void setRunning(boolean running) { this.running = running; }

    /** Takes a new "frame" if the last one is more than a frame old (and the camera is running). */
    private synchronized void maybeTakeFrame()
    {
        long now = System.nanoTime();
        if (camera == null || !running) return;
        if (lastFrameNanos != Long.MIN_VALUE && now - lastFrameNanos < FRAME_NANOS) return;
        lastFrameNanos = now;
        detections = detect(now);
        detectionsUpdate = detections;
    }

    ArrayList<AprilTagDetection> detect(long captureTimeNanos)
    {
        ArrayList<AprilTagDetection> out = new ArrayList<>();
        LabWebcam cam = camera;
        SimCamera.Intrinsics k = intrinsics;
        if (cam == null || k == null || !family36h11) return out;
        LabWebcam.Scene scene = cam.scene();
        SimCamera.Pose lens = cam.lensPose();
        if (scene == null || lens == null) return out;

        for (SimCamera.SeenCluster seen : SimCamera.look(lens, k, scene.hives()))
        {
            AprilTagClusterMetadata cluster = tagLibrary.lookupCluster(seen.cluster().firstId());
            if (cluster != null)
            {
                AprilTagPoseRaw rawPose = rawPose(lens, seen.cluster(), cluster.distanceUnit);
                int percent = Math.round(((float) seen.tags().size() / cluster.clusterMembers.size()) * 100);
                out.add(new AprilTagClusterDetection(percent, cluster, outputUnitsLength, ftcPose(rawPose), rawPose,
                        robotPose(rawPose, cluster.fieldPosition, cluster.fieldOrientation, captureTimeNanos), captureTimeNanos));
            }
            else
            {
                for (SimCamera.SeenTag t : seen.tags())
                {
                    AprilTagMetadata metadata = tagLibrary.lookupTag(t.id());
                    AprilTagPoseRaw rawPose = null;
                    AprilTagPoseFtc ftcPose = null;
                    Pose3D robotPose = null;
                    if (metadata != null)
                    {
                        rawPose = tagRawPose(lens, seen.cluster(), t.id() - seen.cluster().firstId());
                        ftcPose = ftcPose(rawPose);
                        robotPose = robotPose(rawPose, metadata.fieldPosition, metadata.fieldOrientation, captureTimeNanos);
                    }
                    Point[] corners = new Point[4];
                    for (int j = 0; j < 4; j++) corners[j] = new Point(t.cornersPx()[j][0], t.cornersPx()[j][1]);
                    out.add(new AprilTagSingleDetection(t.id(), 0, 100f, new Point(t.centerPx()[0], t.centerPx()[1]), corners,
                            metadata, ftcPose, rawPose, robotPose, captureTimeNanos, outputUnitsLength));
                }
            }
        }
        return out;
    }

    /** The cluster's origin and axes in the camera frame (OpenCV: x right, y down, z ahead), in output units. */
    private AprilTagPoseRaw rawPose(SimCamera.Pose lens, HiveTags.Cluster c, DistanceUnit unused)
    {
        return frameInCamera(lens, c.origin(), c.xAxis(), c.yAxis(), c.zAxis());
    }

    /** One member tag on its own: same axes, origin at the tag's centre. */
    private AprilTagPoseRaw tagRawPose(SimCamera.Pose lens, HiveTags.Cluster c, int member)
    {
        return frameInCamera(lens, c.tagCenter(member), c.xAxis(), c.yAxis(), c.zAxis());
    }

    private AprilTagPoseRaw frameInCamera(SimCamera.Pose lens, double[] origin, double[] xAxis, double[] yAxis, double[] zAxis)
    {
        double[] t = lens.toCamera(origin);
        double[] cx = lens.dirToCamera(xAxis), cy = lens.dirToCamera(yAxis), cz = lens.dirToCamera(zAxis);
        float[] r = {
                (float) cx[0], (float) cy[0], (float) cz[0],
                (float) cx[1], (float) cy[1], (float) cz[1],
                (float) cx[2], (float) cy[2], (float) cz[2]};
        return new AprilTagPoseRaw(
                outputUnitsLength.fromUnit(DistanceUnit.INCH, t[0]),
                outputUnitsLength.fromUnit(DistanceUnit.INCH, t[1]),
                outputUnitsLength.fromUnit(DistanceUnit.INCH, t[2]),
                new GeneralMatrixF(3, 3, r));
    }

    /** Same as the SDK's rawPoseToFtcPose. */
    private AprilTagPoseFtc ftcPose(AprilTagPoseRaw rawPose)
    {
        Orientation rot = Orientation.getOrientation(rawPose.R, AxesReference.INTRINSIC, AxesOrder.YXZ, outputUnitsAngle);
        return new AprilTagPoseFtc(
                rawPose.x,
                rawPose.z,
                -rawPose.y,
                -rot.firstAngle,
                rot.secondAngle,
                rot.thirdAngle,
                Math.hypot(rawPose.x, rawPose.z),
                outputUnitsAngle.fromUnit(AngleUnit.RADIANS, Math.atan2(-rawPose.x, rawPose.z)),
                outputUnitsAngle.fromUnit(AngleUnit.RADIANS, Math.atan2(-rawPose.y, rawPose.z)));
    }

    /**
     * Same as the SDK's computeRobotPose. BIOBUZZ clusters sit at the field origin in the tag library (they move with
     * the HIVES), so, like on the real robot, this robot pose isn't a field position.
     */
    private Pose3D robotPose(AprilTagPoseRaw rawPose, VectorF fieldPosition, Quaternion fieldOrientation, long acquisitionTime)
    {
        OpenGLMatrix tagInFieldR = new OpenGLMatrix(fieldOrientation.toMatrix());
        OpenGLMatrix tagInFieldFrame = OpenGLMatrix.identityMatrix()
                .translated(fieldPosition.get(0), fieldPosition.get(1), fieldPosition.get(2))
                .multiplied(tagInFieldR);

        OpenGLMatrix tagInCameraR = new OpenGLMatrix(rawPose.R);
        OpenGLMatrix cameraInTagFrame = OpenGLMatrix.identityMatrix()
                .translated(
                        (float) DistanceUnit.INCH.fromUnit(outputUnitsLength, rawPose.x),
                        (float) DistanceUnit.INCH.fromUnit(outputUnitsLength, rawPose.y),
                        (float) DistanceUnit.INCH.fromUnit(outputUnitsLength, rawPose.z))
                .multiplied(tagInCameraR)
                .inverted();

        OpenGLMatrix robotInFieldFrame = tagInFieldFrame.multiplied(cameraInTagFrame).multiplied(robotInCameraFrame);

        VectorF t = robotInFieldFrame.getTranslation();
        Position robotPosition = new Position(DistanceUnit.INCH, t.get(0), t.get(1), t.get(2), acquisitionTime).toUnit(outputUnitsLength);
        Orientation o = Orientation.getOrientation(robotInFieldFrame, AxesReference.INTRINSIC, AxesOrder.ZXY, outputUnitsAngle);
        return new Pose3D(robotPosition, new YawPitchRollAngles(outputUnitsAngle, o.firstAngle, o.secondAngle, o.thirdAngle, acquisitionTime));
    }

    // ---- SDK side ----------------------------------------------------------------------------------------------

    @Override
    public void setDecimation(float decimation) { }

    @Override
    public void setPoseSolver(PoseSolver poseSolver) { }

    @Override
    public int getPerTagAvgPoseSolveTime() { return 0; }

    @Override
    public ArrayList<AprilTagDetection> getDetections()
    {
        maybeTakeFrame();
        synchronized (this) { return detections; }
    }

    @Override
    public ArrayList<AprilTagDetection> getFreshDetections()
    {
        maybeTakeFrame();
        synchronized (this)
        {
            ArrayList<AprilTagDetection> ret = detectionsUpdate;
            detectionsUpdate = null;
            return ret;
        }
    }

    @Override
    public void init(int width, int height, CameraCalibration calibration) { }

    @Override
    public Object processFrame(Mat frame, long captureTimeNanos) { return null; }

    @Override
    public void onDrawFrame(Canvas canvas, int onscreenWidth, int onscreenHeight, float scaleBmpPxToCanvasPx,
                            float scaleCanvasDensity, Object userContext) { }
}
