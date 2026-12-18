/*
 * Partytime lab: FTC Dashboard for the desktop simulator.
 *
 * On the robot, FtcDashboard (MIT licence, https://github.com/acmerobotics/ftc-dashboard) runs inside
 * the Robot Controller app. Its engine, DashboardCore, is plain Java, so here we run that same engine
 * with the same web page, served from your computer:
 *
 *     page:      http://localhost:8080/dash   (on the robot: http://192.168.43.1:8080/dash)
 *     data link: ws://localhost:8000          (same port as on the robot; if another program on your
 *                                             computer already uses 8000, a free port is picked and
 *                                             the page is told about it)
 *
 * Telemetry, the field drawing, @Config values, the OpMode buttons and the camera view work as on the robot.
 * The camera view shows the simulator's drawing of what the webcam sees (startCameraStream(visionPortal, 0)).
 * Not here: gamepads from the browser, Limelight streams, hardware-config editing and the battery reading.
 * The telemetry adapter and message handling follow the robot version (FtcDashboard.java, 0.6.0).
 */
package com.acmerobotics.dashboard;

import com.acmerobotics.dashboard.config.Config;
import com.acmerobotics.dashboard.config.ValueProvider;
import com.acmerobotics.dashboard.config.reflection.ReflectionConfig;
import com.acmerobotics.dashboard.config.variable.CustomVariable;
import com.acmerobotics.dashboard.message.Message;
import com.acmerobotics.dashboard.message.redux.InitOpMode;
import com.acmerobotics.dashboard.message.redux.ReceiveOpModeList;
import com.acmerobotics.dashboard.message.redux.ReceiveImage;
import com.acmerobotics.dashboard.message.redux.ReceiveRobotStatus;
import com.acmerobotics.dashboard.telemetry.TelemetryPacket;
import com.qualcomm.robotcore.eventloop.opmode.Disabled;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.OpModeManagerNotifier;
import android.graphics.Bitmap;
import android.util.Base64;
import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoWSD;
import org.bc4hstem.lab.dashboards.LabClasses;
import org.bc4hstem.lab.dashboards.SimOpModes;
import org.firstinspires.ftc.robotcore.external.Func;
import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.robotcore.external.function.Consumer;
import org.firstinspires.ftc.robotcore.external.function.Continuation;
import org.firstinspires.ftc.robotcore.external.stream.CameraStreamSource;
import org.firstinspires.ftc.robotcore.internal.opmode.OpModeMeta;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class FtcDashboard implements OpModeManagerNotifier.Notifications {
    public static final int PAGE_PORT = 8080;
    public static final int SOCKET_PORT = 8000;
    private static final int[] SPARE_SOCKET_PORTS = {18000, 28000, 38000};

    /** The port the data link really uses (8000 unless that was taken). */
    private volatile int socketPort = SOCKET_PORT;

    private static FtcDashboard instance;

    private final DashboardCore core = new DashboardCore();
    private final TelemetryAdapter telemetry = new TelemetryAdapter();
    private final List<String[]> varsToRemove = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();

    public static synchronized FtcDashboard getInstance() {
        if (instance == null) instance = new FtcDashboard();
        return instance;
    }

    private FtcDashboard() {
        core.enabled = true;
        core.withConfigRoot(FtcDashboard::addConfigClasses);
        boolean socketUp = false;
        for (int port : portsToTry()) {
            try {
                new SocketServer(port).start(NanoHTTPD.SOCKET_READ_TIMEOUT, true);
                socketPort = port;
                socketUp = true;
                break;
            } catch (IOException e) {
                // in use by another program: try the next one
            }
        }
        if (!socketUp) problems.add("ports " + SOCKET_PORT + " and the spares are all in use");
        try {
            new PageServer().start(NanoHTTPD.SOCKET_READ_TIMEOUT, true);
        } catch (IOException e) {
            problems.add("port " + PAGE_PORT + " is busy (" + e.getMessage() + ")");
        }
        SimOpModes.addListener(this);
    }

    private static int[] portsToTry() {
        int[] ports = new int[SPARE_SOCKET_PORTS.length + 1];
        ports[0] = SOCKET_PORT;
        System.arraycopy(SPARE_SOCKET_PORTS, 0, ports, 1, SPARE_SOCKET_PORTS.length);
        return ports;
    }

    /** The data-link port (8000, or a spare when 8000 was taken). */
    public int getSocketPort() { return socketPort; }

    /** Empty when both servers started; otherwise what went wrong, in plain words. */
    public List<String> problems() { return problems; }

    public boolean isEnabled() { return core.enabled; }

    public void sendTelemetryPacket(TelemetryPacket telemetryPacket) {
        org.bc4hstem.lab.mechanisms.LabTelemetry.addTo(telemetryPacket::put);   // "sim ..." readings for the Graph view
        core.sendTelemetryPacket(telemetryPacket);
    }

    public void clearTelemetry() { core.clearTelemetry(); }

    /** A Telemetry that sends to the dashboard. Combine with the Driver Station's: new MultipleTelemetry(telemetry, dashboard.getTelemetry()). */
    public Telemetry getTelemetry() { return telemetry; }

    public int getTelemetryTransmissionInterval() { return core.getTelemetryTransmissionInterval(); }

    public void setTelemetryTransmissionInterval(int ms) { core.setTelemetryTransmissionInterval(ms); }

    public void updateConfig() { core.updateConfig(); }

    public void withConfigRoot(CustomVariableConsumer function) { core.withConfigRoot(function); }

    public <T> void addConfigVariable(String category, String name, ValueProvider<T> provider) {
        core.addConfigVariable(category, name, provider);
    }

    public <T> void addConfigVariable(String category, String name, ValueProvider<T> provider, boolean autoRemove) {
        core.addConfigVariable(category, name, provider);
        if (autoRemove) synchronized (varsToRemove) { varsToRemove.add(new String[]{category, name}); }
    }

    public void removeConfigVariable(String category, String name) { core.removeConfigVariable(category, name); }

    // ---- Camera view (as on the robot: FtcDashboard.java 0.6.0, CameraStreamRunnable) ----------

    private static final int DEFAULT_IMAGE_QUALITY = 50; // 0-100
    /** With maxFps 0 the robot sends as fast as it can; the simulator draws at most this many a second. */
    private static final double SIM_MAX_FPS = 15;
    private volatile int imageQuality = DEFAULT_IMAGE_QUALITY;
    private Thread cameraStream;

    /** Sends one picture to the camera view. Stops the active stream if running. */
    public void sendImage(Bitmap bitmap) {
        if (!core.enabled) return;
        stopCameraStream();
        core.sendAll(new ReceiveImage(bitmapToJpegString(bitmap, imageQuality)));
    }

    /** Sends camera frames to the camera view, at most {@code maxFps} a second (0: as fast as the simulator draws). */
    public synchronized void startCameraStream(CameraStreamSource source, double maxFps) {
        if (!core.enabled) return;
        stopCameraStream();
        double fps = maxFps <= 0 ? SIM_MAX_FPS : Math.min(maxFps, SIM_MAX_FPS);
        cameraStream = new Thread(() -> streamFrames(source, fps), "camera stream");
        cameraStream.setDaemon(true);
        cameraStream.start();
    }

    /** Stops the camera stream (the page keeps showing the last picture). */
    public synchronized void stopCameraStream() {
        if (cameraStream != null) {
            cameraStream.interrupt();
            cameraStream = null;
        }
    }

    public int getImageQuality() { return imageQuality; }

    public void setImageQuality(int quality) { imageQuality = quality; }

    private void streamFrames(CameraStreamSource source, double maxFps) {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                long timestamp = System.currentTimeMillis();
                if (core.clientCount() == 0) {
                    Thread.sleep(250);
                    continue;
                }
                source.getFrameBitmap(Continuation.createTrivial(
                        (Consumer<Bitmap>) value -> core.sendAll(new ReceiveImage(bitmapToJpegString(value, imageQuality)))));
                Thread.sleep(Math.max((long) (1000 / maxFps - (System.currentTimeMillis() - timestamp)), 0));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                System.out.println("Partytime lab: FTC Dashboard camera stream stopped: " + e);
                return;
            }
        }
    }

    private static String bitmapToJpegString(Bitmap bitmap, int quality) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream);
        return Base64.encodeToString(outputStream.toByteArray(), Base64.DEFAULT);
    }

    // ---- OpMode lifecycle (from the simulator window) ---------------------------------------

    @Override
    public void onOpModePreInit(OpMode opMode) { clearTelemetry(); }

    @Override
    public void onOpModePreStart(OpMode opMode) { }

    @Override
    public void onOpModePostStop(OpMode opMode) {
        stopCameraStream();   // the OpMode's VisionPortal is closed now; the page keeps the last picture
        List<String[]> remove;
        synchronized (varsToRemove) { remove = new ArrayList<>(varsToRemove); varsToRemove.clear(); }
        for (String[] v : remove) {
            try { core.removeConfigVariable(v[0], v[1]); } catch (RuntimeException ignored) { }
        }
    }

    private RobotStatus robotStatus() {
        RobotStatus.OpModeStatus s = switch (SimOpModes.status()) {
            case INIT -> RobotStatus.OpModeStatus.INIT;
            case RUNNING -> RobotStatus.OpModeStatus.RUNNING;
            default -> RobotStatus.OpModeStatus.STOPPED;
        };
        // Like the robot: when nothing runs, the active OpMode is the SDK's idle one ("$Stop$Robot$"),
        // which is what makes the page show its INIT button. The simulator has no battery: -1 hides it.
        String active = s == RobotStatus.OpModeStatus.STOPPED
                ? com.qualcomm.robotcore.eventloop.opmode.OpModeManager.DEFAULT_OP_MODE_NAME : SimOpModes.activeOpModeName();
        return new RobotStatus(core.enabled, true, active, s, "", "", -1.0);
    }

    private static void addConfigClasses(CustomVariable root) {
        for (Class<?> c : LabClasses.annotatedWith(Config.class)) {
            if (c.isAnnotationPresent(Disabled.class)) continue;
            String name = c.getAnnotation(Config.class).value();
            if (name.isEmpty()) name = c.getSimpleName();
            try {
                root.putVariable(name, ReflectionConfig.createVariableFromClass(c));
            } catch (Throwable t) {
                System.out.println("Partytime lab: FTC Dashboard skipped @Config " + c.getName() + ": " + t);
            }
        }
    }

    // ---- Servers ------------------------------------------------------------------------------

    private class SocketServer extends NanoWSD {
        SocketServer(int port) { super(port); }

        @Override
        protected WebSocket openWebSocket(IHTTPSession handshake) { return new DashWebSocket(handshake); }
    }

    private class DashWebSocket extends NanoWSD.WebSocket implements SendFun {
        final SocketHandler sh = core.newSocket(this);

        DashWebSocket(NanoHTTPD.IHTTPSession handshake) { super(handshake); }

        @Override
        public void send(Message message) {
            try {
                send(DashboardCore.GSON.toJson(message));
            } catch (IOException ignored) {
                // the browser tab closed; the socket is cleaned up in onClose
            }
        }

        @Override
        protected void onOpen() {
            sh.onOpen();
            List<OpModeInfo> list = new ArrayList<>();
            for (OpModeMeta m : SimOpModes.list()) {
                list.add(new OpModeInfo(m.name, OpModeMeta.DefaultGroup.equals(m.group) ? "" : m.group));
            }
            send(new ReceiveOpModeList(list));
        }

        @Override
        protected void onClose(NanoWSD.WebSocketFrame.CloseCode code, String reason, boolean initiatedByRemote) {
            sh.onClose();
        }

        @Override
        protected void onMessage(NanoWSD.WebSocketFrame frame) {
            Message msg = DashboardCore.GSON.fromJson(frame.getTextPayload(), Message.class);
            if (msg == null || sh.onMessage(msg)) return;
            switch (msg.getType()) {
                case GET_ROBOT_STATUS -> send(new ReceiveRobotStatus(robotStatus()));
                case INIT_OP_MODE -> SimOpModes.init(((InitOpMode) msg).getOpModeName());
                case START_OP_MODE -> SimOpModes.start();
                case STOP_OP_MODE -> SimOpModes.stop();
                default -> { } // gamepads, cameras and hardware configs don't exist in the simulator
            }
        }

        @Override
        protected void onPong(NanoWSD.WebSocketFrame pong) { }

        @Override
        protected void onException(IOException exception) { }
    }

    /** Serves the dashboard's web page (unpacked from the library by the build) at /dash. */
    private class PageServer extends NanoHTTPD {
        private static final Map<String, String> TYPES = Map.of(
                "html", "text/html", "js", "application/javascript", "css", "text/css", "svg", "image/svg+xml",
                "png", "image/png", "jpg", "image/jpeg", "webp", "image/webp", "json", "application/json",
                "ico", "image/x-icon", "woff2", "font/woff2");
        private final File root = new File(System.getProperty("lab.dashboards.assets", ""));

        PageServer() { super(PAGE_PORT); }

        @Override
        public Response serve(IHTTPSession session) {
            String uri = session.getUri();
            if (uri.equals("/") || uri.equals("/dash")) uri = "/dash/";
            if (uri.endsWith("/")) uri += "index.html";
            if (!uri.startsWith("/dash/") || uri.contains("..")) {
                return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found. The dashboard is at /dash");
            }
            File f = new File(root, uri.substring(1));
            if (!f.isFile()) return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found: " + uri);
            String ext = f.getName().substring(f.getName().lastIndexOf('.') + 1).toLowerCase();
            try {
                if (ext.equals("js") && socketPort != SOCKET_PORT) {
                    // The page always connects to port 8000; point it at the port we really got.
                    String js = java.nio.file.Files.readString(f.toPath())
                            .replace(":" + SOCKET_PORT + "`", ":" + socketPort + "`");
                    return newFixedLengthResponse(Response.Status.OK, TYPES.get("js"), js);
                }
                return newFixedLengthResponse(Response.Status.OK, TYPES.getOrDefault(ext, "application/octet-stream"),
                        new FileInputStream(f), f.length());
            } catch (IOException e) {
                return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, e.toString());
            }
        }
    }

    // ---- Telemetry adapter (as on the robot, but nothing throws) ------------------------------

    private class TelemetryAdapter implements Telemetry {
        private TelemetryPacket currentPacket = new TelemetryPacket();
        private LogAdapter log = new LogAdapter(currentPacket);

        @Override public Item addData(String caption, String format, Object... args) { return addData(caption, String.format(format, args)); }

        @Override public Item addData(String caption, Object value) { currentPacket.put(caption, value); return null; }

        @Override public <T> Item addData(String caption, Func<T> valueProducer) { return addData(caption, valueProducer.value()); }

        @Override public <T> Item addData(String caption, String format, Func<T> valueProducer) { return addData(caption, String.format(format, valueProducer.value())); }

        @Override public boolean removeItem(Item item) { return false; }

        @Override public void clear() { clearTelemetry(); currentPacket = new TelemetryPacket(); log = new LogAdapter(currentPacket); }

        @Override public void clearAll() { clear(); }

        @Override public Object addAction(Runnable action) { return null; }

        @Override public boolean removeAction(Object token) { return false; }

        @Override public void speak(String text) { }

        @Override public void speak(String text, String languageCode, String countryCode) { }

        @Override public boolean update() {
            sendTelemetryPacket(currentPacket);
            currentPacket = new TelemetryPacket();
            log = new LogAdapter(currentPacket);
            return true;
        }

        @Override public Line addLine() { return null; }

        @Override public Line addLine(String lineCaption) { currentPacket.addLine(lineCaption); return null; }

        @Override public boolean removeLine(Line line) { return false; }

        @Override public boolean isAutoClear() { return false; }

        @Override public void setAutoClear(boolean autoClear) { }

        @Override public int getMsTransmissionInterval() { return getTelemetryTransmissionInterval(); }

        @Override public void setMsTransmissionInterval(int ms) { setTelemetryTransmissionInterval(ms); }

        @Override public String getItemSeparator() { return null; }

        @Override public void setItemSeparator(String itemSeparator) { }

        @Override public String getCaptionValueSeparator() { return null; }

        @Override public void setCaptionValueSeparator(String captionValueSeparator) { }

        @Override public void setDisplayFormat(DisplayFormat displayFormat) { }

        @Override public Log log() { return log; }
    }

    private static class LogAdapter implements Telemetry.Log {
        private final TelemetryPacket packet;

        LogAdapter(TelemetryPacket packet) { this.packet = packet; }

        @Override public int getCapacity() { return 0; }

        @Override public void setCapacity(int capacity) { }

        @Override public DisplayOrder getDisplayOrder() { return DisplayOrder.OLDEST_FIRST; }

        @Override public void setDisplayOrder(DisplayOrder displayOrder) { }

        @Override public void add(String entry) { packet.addLine(entry); }

        @Override public void add(String format, Object... args) { packet.addLine(String.format(format, args)); }

        @Override public void clear() { packet.clearLines(); }
    }
}
