package org.bc4hstem.lab.mechanisms.led;

import com.qualcomm.hardware.rev.RevBlinkinLedDriver;
import com.qualcomm.hardware.rev.RevBlinkinLedDriver.BlinkinPattern;
import javafx.animation.AnimationTimer;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import org.bc4hstem.lab.profile.RobotProfile;

/**
 * A REV Blinkin and its LED strip, drawn as a ring of LEDs on the simulated robot.
 *
 * <p>Like the real thing: it shows the pattern the robot code last set with
 * {@code setPattern(...)}. When no OpMode has set one (before INIT, after STOP), it shows the
 * Blinkin's own idle pattern from the profile. The ring keeps animating whether or not an
 * OpMode is running, because a real Blinkin never stops.
 */
public final class LedStrip {
    /** LEDs in the ring. */
    public static final int COUNT = 24;
    /** The ring sits inside the wheels, in the chassis drawing's 75 × 75 coordinates. */
    private static final double INSET = 14, SIZE = 75 - 2 * INSET, RADIUS = 2.6;

    private final RevBlinkinLedDriver driver = new RevBlinkinLedDriver();
    private final Color color1, color2;
    private final BlinkinPattern idle;
    private final Circle[] leds = new Circle[COUNT];
    private final long startNanos = System.nanoTime();
    private AnimationTimer timer;

    public LedStrip(RobotProfile.Led settings) {
        RobotProfile.Led s = settings == null ? new RobotProfile.Led() : settings;
        color1 = Color.web(s.color1);
        color2 = Color.web(s.color2);
        idle = BlinkinPattern.valueOf(s.defaultPattern);   // the profile checks guarantee a valid name
    }

    /** The device robot code gets from the hardware map. */
    public RevBlinkinLedDriver driver() {
        return driver;
    }

    /** What the strip shows right now: the code's pattern, or the idle pattern if there isn't one. */
    public BlinkinPattern showing() {
        BlinkinPattern p = driver.getPattern();
        return p == null ? idle : p;
    }

    /** Adds the ring to the robot's drawing and starts animating it. Call on the JavaFX thread. */
    public void attach(Group layer) {
        for (int i = 0; i < COUNT; i++) {
            double[] xy = position(i);
            leds[i] = new Circle(xy[0], xy[1], RADIUS);
            leds[i].setStroke(Color.web("#111a2e"));
            leds[i].setStrokeWidth(0.6);
            layer.getChildren().add(leds[i]);
        }
        timer = new AnimationTimer() {
            @Override public void handle(long now) { draw((now - startNanos) / 1e9); }
        };
        timer.start();
        draw(0);
    }

    /** Stops animating (when the robot is removed from the field). */
    public void detach() {
        if (timer != null) timer.stop();
    }

    /** Back to "no signal" at STOP, so the idle pattern returns, as on the robot. */
    public void powerDown() {
        driver.resetDeviceConfigurationForOpMode();
    }

    private void draw(double seconds) {
        Color[] frame = BlinkinLook.frame(showing(), color1, color2, seconds, COUNT);
        for (int i = 0; i < COUNT; i++) if (leds[i] != null) leds[i].setFill(frame[i]);
    }

    /** LED i's place on a square ring, clockwise from the front-left corner. */
    static double[] position(int i) {
        double along = i * 4 * SIZE / COUNT;
        int side = (int) (along / SIZE);
        double d = along - side * SIZE;
        return switch (side) {
            case 0 -> new double[]{INSET + d, INSET};                 // front edge, left to right
            case 1 -> new double[]{INSET + SIZE, INSET + d};          // right edge, front to back
            case 2 -> new double[]{INSET + SIZE - d, INSET + SIZE};   // back edge, right to left
            default -> new double[]{INSET, INSET + SIZE - d};         // left edge, back to front
        };
    }
}
