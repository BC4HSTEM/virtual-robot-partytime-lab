package org.bc4hstem.lab.profile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/**
 * The ports on a REV Control Hub and Expansion Hub, and which device a robot profile plugs into each
 * one ({@code "wiring"} in the profile). Both hubs have the same ports:
 * 4 motor, 6 servo, 4 I2C buses, 8 digital and 4 analog.
 *
 * <p>The Control Hub's built-in IMU sits on I2C bus 0 and is usually named "imu".
 */
public final class HubPorts {
    public static final String CONTROL = "control";
    public static final String EXPANSION = "expansion";
    /** A second Expansion Hub, set to RS-485 address 3 with the REV Hardware Client. */
    public static final String EXPANSION2 = "expansion2";
    public static final List<String> HUBS = List.of(CONTROL, EXPANSION, EXPANSION2);

    /** A kind of port: its key prefix in the profile, how many there are, and a short label. */
    public enum Kind {
        MOTOR("motor", 4, "M", "Motors"),
        SERVO("servo", 6, "S", "Servos"),
        I2C("i2c", 4, "I2C", "I2C"),
        DIGITAL("digital", 8, "D", "Digital"),
        ANALOG("analog", 4, "A", "Analog");

        public final String prefix;
        public final int count;
        public final String shortLabel;
        public final String title;

        Kind(String prefix, int count, String shortLabel, String title) {
            this.prefix = prefix;
            this.count = count;
            this.shortLabel = shortLabel;
            this.title = title;
        }

        /** Profile key for port n of this kind, e.g. "motor0". */
        public String key(int n) {
            return prefix + n;
        }
    }

    /**
     * Driver Hub device types (XML tags, from FTC SDK 12) for devices the simulator doesn't model, with the
     * kind of port each one goes on and a plain description for the Workbench.
     */
    public record OtherType(String tag, Kind kind, String label) {}

    public static final List<OtherType> OTHER_TYPES = List.of(
            new OtherType("ControlHubImuBHI260AP", Kind.I2C, "Control Hub IMU (BHI260AP, newer hubs)"),
            new OtherType("LynxEmbeddedIMU", Kind.I2C, "Hub IMU (BNO055, older hubs)"),
            new OtherType("RevColorSensorV3", Kind.I2C, "REV Color Sensor V3"),
            new OtherType("REV_VL53L0X_RANGE_SENSOR", Kind.I2C, "REV 2m Distance Sensor"),
            new OtherType("SparkFunOTOS", Kind.I2C, "SparkFun Optical Tracking Odometry Sensor"),
            new OtherType("RevExternalImu", Kind.I2C, "REV 9-Axis IMU"),
            new OtherType("RevTouchSensor", Kind.DIGITAL, "REV Touch Sensor"),
            new OtherType("DigitalDevice", Kind.DIGITAL, "Digital device (limit switch, beam break)"),
            new OtherType("AnalogInput", Kind.ANALOG, "Analog input (potentiometer, servo position)"),
            new OtherType("goBILDA5202SeriesMotor", Kind.MOTOR, "goBILDA 5202/3/4 motor (not simulated)"),
            new OtherType("Motor", Kind.MOTOR, "Unspecified motor (not simulated)"),
            new OtherType("Servo", Kind.SERVO, "Servo (not simulated)"),
            new OtherType("ContinuousRotationServo", Kind.SERVO, "Continuous rotation servo (not simulated)"));

    /** The other-device type with this tag, or null. */
    public static OtherType otherType(String tag) {
        for (OtherType t : OTHER_TYPES) if (t.tag().equals(tag)) return t;
        return null;
    }

    private HubPorts() {}

    /** "Control Hub" or "Expansion Hub". */
    public static String hubName(String hub) {
        return switch (hub) {
            case CONTROL -> "Control Hub";
            case EXPANSION2 -> "Second Expansion Hub";
            default -> "Expansion Hub";
        };
    }

    /** "CH" or "EH". */
    public static String hubShort(String hub) {
        return switch (hub) {
            case CONTROL -> "CH";
            case EXPANSION2 -> "EH2";
            default -> "EH";
        };
    }

    /** The kind of a port key ("servo3" -> SERVO), or null if there is no such port. */
    public static Kind kindOf(String port) {
        if (port == null) return null;
        for (Kind k : Kind.values()) {
            if (port.startsWith(k.prefix)) {
                String n = port.substring(k.prefix.length());
                if (n.matches("\\d")) {
                    int i = Integer.parseInt(n);
                    return i < k.count ? k : null;
                }
            }
        }
        return null;
    }

    /** "motor0" -> "M0", "i2c1" -> "I2C 1". */
    public static String portLabel(String port) {
        Kind k = kindOf(port);
        if (k == null) return port;
        String n = port.substring(k.prefix.length());
        return k == Kind.I2C ? "I2C " + n : k.shortLabel + n;
    }

    /** The port map of one hub, never null. */
    public static Map<String, String> ports(RobotProfile.Wiring w, String hub) {
        if (w == null) return Map.of();
        Map<String, String> m = switch (hub) {
            case CONTROL -> w.control;
            case EXPANSION2 -> w.expansion2;
            default -> w.expansion;
        };
        return m == null ? Map.of() : m;
    }

    /** The port map of one hub, created if missing, for filling in. */
    public static Map<String, String> portsToFill(RobotProfile.Wiring w, String hub) {
        switch (hub) {
            case CONTROL -> { if (w.control == null) w.control = new LinkedHashMap<>(); return w.control; }
            case EXPANSION2 -> { if (w.expansion2 == null) w.expansion2 = new LinkedHashMap<>(); return w.expansion2; }
            default -> { if (w.expansion == null) w.expansion = new LinkedHashMap<>(); return w.expansion; }
        }
    }

    /** True when no hub has anything plugged in. */
    public static boolean isEmpty(RobotProfile.Wiring w) {
        if (w == null) return true;
        for (String hub : HUBS) if (!ports(w, hub).isEmpty()) return false;
        return true;
    }

    /** Leaves out the second Expansion Hub when nothing is on it, so one-hub robots save as before. */
    public static void tidy(RobotProfile.Wiring w) {
        if (w != null && w.expansion2 != null && w.expansion2.isEmpty()) w.expansion2 = null;
    }

    /**
     * Every hardware name in the profile and the kind of port it needs: drive motors, motors, flywheels
     * and turrets on motor ports; servos, CR servos and Blinkin LED drivers on servo ports; a Pinpoint on I2C.
     * In profile order.
     */
    public static Map<String, Kind> devices(RobotProfile p) {
        Map<String, Kind> out = new LinkedHashMap<>();
        if (p.drivetrain != null && p.drivetrain.motors != null) {
            for (String n : p.drivetrain.motors.values()) if (n != null && !n.isBlank()) out.put(n, Kind.MOTOR);
        }
        if (p.localizer != null && "pinpoint".equals(p.localizer.type) && p.localizer.name != null && !p.localizer.name.isBlank()) {
            out.put(p.localizer.name, Kind.I2C);
        }
        if (p.mechanisms != null) {
            for (RobotProfile.Mechanism m : p.mechanisms) {
                if (m == null || m.name == null || m.name.isBlank() || m.type == null) continue;
                switch (m.type) {
                    case "motor", "flywheel", "turret" -> out.put(m.name, Kind.MOTOR);
                    case "servo", "crservo", "led" -> out.put(m.name, Kind.SERVO);
                    default -> { }
                }
            }
        }
        return out;
    }

    /** {@link #devices} plus the profile's other devices (with a known type). */
    public static Map<String, Kind> allDevices(RobotProfile p) {
        Map<String, Kind> out = devices(p);
        if (p.otherDevices != null) {
            for (RobotProfile.OtherDevice d : p.otherDevices) {
                OtherType t = d == null ? null : otherType(d.type);
                if (t != null && d.name != null && !out.containsKey(d.name)) out.put(d.name, t.kind());
            }
        }
        return out;
    }

    /** Where a device is plugged in, e.g. "CH M0", or null if the wiring doesn't say. */
    public static String where(RobotProfile p, String name) {
        if (p == null || name == null) return null;
        for (String hub : HUBS) {
            for (Map.Entry<String, String> e : ports(p.wiring, hub).entrySet()) {
                if (name.equals(e.getValue())) return hubShort(hub) + " " + portLabel(e.getKey());
            }
        }
        return null;
    }

    /** Profile devices with no port yet. Empty when the profile has no wiring at all (wiring is optional). */
    public static List<String> unplugged(RobotProfile p) {
        List<String> out = new ArrayList<>();
        if (p.wiring == null) return out;
        for (String name : devices(p).keySet()) if (where(p, name) == null) out.add(name);
        return out;
    }

    /** Hardware names of the profile's cameras (USB webcams: they have no hub port). */
    public static Set<String> cameras(RobotProfile p) {
        Set<String> out = new java.util.LinkedHashSet<>();
        if (p.mechanisms != null) {
            for (RobotProfile.Mechanism m : p.mechanisms) if (m != null && "camera".equals(m.type) && m.name != null) out.add(m.name);
        }
        return out;
    }

    /** Adds every wiring mistake to {@code problems}: unknown ports, wrong kind of port, a name on two ports. */
    static void check(RobotProfile p, List<String> problems) {
        Map<String, Kind> simulated = devices(p);
        Set<String> others = new HashSet<>();
        if (p.otherDevices != null) {
            for (int i = 0; i < p.otherDevices.size(); i++) {
                RobotProfile.OtherDevice d = p.otherDevices.get(i);
                String at = "otherDevices[" + i + "]";
                if (d == null || d.name == null || d.name.isBlank()) { problems.add(at + ".name: missing hardware name"); continue; }
                at += " (\"" + d.name + "\")";
                if (simulated.containsKey(d.name)) problems.add(at + ": \"" + d.name + "\" is already one of this robot's mechanisms");
                else if (!others.add(d.name)) problems.add(at + ": \"" + d.name + "\" is listed twice");
                if (otherType(d.type) == null) problems.add(at + ".type: pick a device type (" + OTHER_TYPES.stream().map(OtherType::tag).toList() + ")");
            }
        }
        if (p.wiring == null) return;
        Map<String, Kind> devices = allDevices(p);
        Map<String, String> seen = new HashMap<>();
        for (String hub : HUBS) {
            for (Map.Entry<String, String> e : ports(p.wiring, hub).entrySet()) {
                String at = "wiring." + hub + "." + e.getKey();
                Kind kind = kindOf(e.getKey());
                if (kind == null) {
                    problems.add(at + ": no such port (use motor0-3, servo0-5, i2c0-3, digital0-7 or analog0-3)");
                    continue;
                }
                String name = e.getValue();
                if (name == null || name.isBlank()) {
                    problems.add(at + ": missing hardware name (leave the port out if nothing is plugged in)");
                    continue;
                }
                String here = hubName(hub) + " " + portLabel(e.getKey());
                String before = seen.putIfAbsent(name, here);
                if (before != null) problems.add(at + ": \"" + name + "\" is already plugged into " + before + ". A device has one port");
                Kind needs = devices.get(name);
                if (needs == null && cameras(p).contains(name)) {
                    problems.add(at + ": \"" + name + "\" is a camera. Webcams plug into the Control Hub's USB port, not a hub port: take it off " + here);
                } else if (needs == null && !others.contains(name)) {
                    problems.add(at + ": what is \"" + name + "\"? Add it to otherDevices with its type (Workbench: Other devices), so the Driver Hub configuration can list it");
                }
                if (needs != null && needs != kind) {
                    problems.add(at + ": \"" + name + "\" needs " + (needs == Kind.I2C ? "an " : "a ") + needs.prefix + " port, not " + kind.prefix);
                }
            }
        }
    }
}
