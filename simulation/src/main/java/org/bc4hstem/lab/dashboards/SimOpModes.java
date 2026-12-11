package org.bc4hstem.lab.dashboards;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.OpModeManagerNotifier.Notifications;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import org.firstinspires.ftc.robotcore.internal.opmode.OpModeMeta;
import virtual_robot.controller.VirtualRobotController;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The simulator's OpMode, seen the way FTC Dashboard and Panels see one on the robot.
 *
 * <p>On a robot the SDK tells these libraries "an OpMode is initializing / starting / stopped", and
 * they can ask it to INIT, START or STOP one. The simulator window has no such hooks, so this class
 * watches the window's state (a few times per robot loop) and, when asked, presses the window's own
 * INIT/START/STOP button. Whatever starts an OpMode, the window, the dashboard or Panels, everyone
 * sees the same thing.
 */
public final class SimOpModes {
    public enum Status { STOPPED, INIT, RUNNING }

    private static final List<Notifications> listeners = new CopyOnWriteArrayList<>();
    private static volatile VirtualRobotController controller;
    private static volatile List<Class<?>> opModeClasses = List.of();
    private static volatile Status status = Status.STOPPED;
    private static volatile OpMode activeOpMode;
    private static volatile String activeName = "";

    private SimOpModes() { }

    /** Called once the simulator window is up. Starts watching it. */
    @SuppressWarnings("unchecked")
    public static void attach(VirtualRobotController c) {
        controller = c;
        try {
            opModeClasses = new ArrayList<>(((ComboBox<Class<?>>) field("cbxOpModes")).getItems());
        } catch (ReflectiveOperationException e) {
            System.out.println("Partytime lab: dashboards can't read the OpMode list: " + e);
        }
        Thread watcher = new Thread(SimOpModes::watch, "lab OpMode watcher");
        watcher.setDaemon(true);
        watcher.start();
    }

    public static void addListener(Notifications l) { if (!listeners.contains(l)) listeners.add(l); }

    public static void removeListener(Notifications l) { listeners.remove(l); }

    public static Status status() { return status; }

    public static OpMode activeOpMode() { return activeOpMode; }

    public static String activeOpModeName() { return activeName; }

    /** Every OpMode in the simulator's menu, with its name, group and kind. */
    public static List<OpModeMeta> list() {
        List<OpModeMeta> out = new ArrayList<>();
        for (Class<?> c : opModeClasses) {
            Autonomous a = c.getAnnotation(Autonomous.class);
            TeleOp t = c.getAnnotation(TeleOp.class);
            String group = a != null ? a.group() : t != null ? t.group() : "";
            out.add(new OpModeMeta.Builder()
                    .setName(nameOf(c))
                    .setGroup(group == null || group.isEmpty() ? OpModeMeta.DefaultGroup : group)
                    .setFlavor(a != null ? OpModeMeta.Flavor.AUTONOMOUS : OpModeMeta.Flavor.TELEOP)
                    .build());
        }
        return out;
    }

    public static String nameOf(Class<?> c) {
        TeleOp t = c.getAnnotation(TeleOp.class);
        if (t != null && !t.name().isEmpty()) return t.name();
        Autonomous a = c.getAnnotation(Autonomous.class);
        if (a != null && !a.name().isEmpty()) return a.name();
        return c.getSimpleName();
    }

    /** Pick the OpMode called {@code name} and press INIT, as if in the window. */
    @SuppressWarnings("unchecked")
    public static void init(String name) {
        onFx(() -> {
            if (status != Status.STOPPED) {
                System.out.println("Partytime lab: a dashboard asked to INIT \"" + name + "\", but an OpMode is already running. Stop it first.");
                return;
            }
            Class<?> match = opModeClasses.stream().filter(c -> nameOf(c).equals(name)).findFirst().orElse(null);
            if (match == null) {
                System.out.println("Partytime lab: a dashboard asked to INIT \"" + name + "\", which isn't in the simulator's OpMode list.");
                return;
            }
            ((ComboBox<Class<?>>) field("cbxOpModes")).setValue(match);
            button().fire();
        });
    }

    /** Press START, if an OpMode is waiting after INIT. */
    public static void start() {
        onFx(() -> { if (status == Status.INIT) button().fire(); });
    }

    /** Press STOP. The simulator can only stop a started OpMode, so a stop during INIT is ignored. */
    public static void stop() {
        onFx(() -> {
            if (status == Status.RUNNING) button().fire();
            else if (status == Status.INIT)
                System.out.println("Partytime lab: the simulator can't stop an OpMode during INIT. Press START, then STOP.");
        });
    }

    private interface FxAction { void run() throws ReflectiveOperationException; }

    private static void onFx(FxAction action) {
        if (controller == null) return;
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (ReflectiveOperationException | RuntimeException e) {
                System.out.println("Partytime lab: dashboard OpMode control failed: " + e);
            }
        });
    }

    private static Button button() throws ReflectiveOperationException { return (Button) field("driverButton"); }

    private static Object field(String name) throws ReflectiveOperationException {
        Field f = VirtualRobotController.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(controller);
    }

    private static boolean flag(String name) throws ReflectiveOperationException { return (Boolean) field(name); }

    private static void watch() {
        while (true) {
            try {
                boolean started = flag("opModeStarted");
                boolean initialized = flag("opModeInitialized");
                Status now = started ? Status.RUNNING : initialized ? Status.INIT : Status.STOPPED;
                if (now != status) {
                    OpMode op = (OpMode) field("opMode");
                    Status before = status;
                    status = now;
                    if (op != null) {
                        activeOpMode = op;
                        activeName = nameOf(op.getClass());
                    }
                    if (before == Status.STOPPED) notifyAll(op, "init");
                    if (now == Status.RUNNING) notifyAll(op, "start");
                    if (now == Status.STOPPED) notifyAll(op, "stop");
                }
                Thread.sleep(2);
            } catch (InterruptedException e) {
                return;
            } catch (ReflectiveOperationException | RuntimeException e) {
                System.out.println("Partytime lab: OpMode watcher stopped: " + e);
                return;
            }
        }
    }

    private static void notifyAll(OpMode op, String what) {
        for (Notifications l : listeners) {
            try {
                switch (what) {
                    case "init" -> l.onOpModePreInit(op);
                    case "start" -> l.onOpModePreStart(op);
                    default -> l.onOpModePostStop(op);
                }
            } catch (Throwable t) {
                System.out.println("Partytime lab: " + l.getClass().getSimpleName() + " failed on OpMode " + what + ": " + t);
            }
        }
    }
}
