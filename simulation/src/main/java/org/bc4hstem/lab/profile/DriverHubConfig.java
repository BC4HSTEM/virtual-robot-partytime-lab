package org.bc4hstem.lab.profile;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The robot's Driver Hub configuration (the XML file the Robot Controller keeps in /sdcard/FIRST), made
 * from a robot profile's wiring, and read back from a file pulled off a real robot.
 *
 * <p>The season repo keeps the generated file in {@code TeamCode/src/main/res/xml/<id>.xml}. Files there ship
 * inside the robot app, and the Driver Hub lists each one as a read-only configuration. Once it is the
 * active configuration, the robot uses exactly the port map on GitHub, and nobody can change it on the
 * Driver Hub by accident. The checks fail when the file and the profile disagree.
 */
public final class DriverHubConfig {
    /** First line after the XML header; marks files this class wrote (and may rewrite or delete). */
    public static final String MARKER = "Generated from robot-profiles/";

    /**
     * Driver Hub module addresses: the Control Hub is always 173; an Expansion Hub ships as 2. A second
     * Expansion Hub must be changed to 3 (REV Hardware Client) so the two don't clash.
     */
    static final int CONTROL_ADDRESS = 173, EXPANSION_ADDRESS = 2, EXPANSION2_ADDRESS = 3;

    private DriverHubConfig() {}

    /** Android resource names allow lowercase letters, digits and underscores: "mentors-green" -> "mentors_green". */
    public static String resourceName(String id) {
        return id.replace('-', '_');
    }

    /** Simulator motor model -> Driver Hub motor type. */
    static String motorTag(String motorType) {
        if (motorType == null) return "Motor";
        return switch (motorType) {
            case "Gobilda192", "Gobilda137", "Gobilda269", "Gobilda509", "GobildaOneToOne" -> "goBILDA5202SeriesMotor";
            case "RevUltraPlanetaryOneToOne" -> "RevRoboticsUltraplanetaryHDHexMotor";
            case "Neverest20", "NeverestOrbital20" -> "NeveRest20Gearmotor";
            case "Neverest40" -> "NeveRest40Gearmotor";
            case "Neverest60" -> "NeveRest60Gearmotor";
            default -> "Motor";
        };
    }

    /** Driver Hub type for each hardware name in the profile. */
    static Map<String, String> tags(RobotProfile p) {
        Map<String, String> tags = new LinkedHashMap<>();
        if (p.drivetrain != null && p.drivetrain.motors != null) {
            for (String n : p.drivetrain.motors.values()) if (n != null) tags.put(n, motorTag(p.drivetrain.motorType));
        }
        if (p.localizer != null && "pinpoint".equals(p.localizer.type) && p.localizer.name != null) {
            tags.put(p.localizer.name, "goBILDAPinpoint");
        }
        if (p.mechanisms != null) {
            for (RobotProfile.Mechanism m : p.mechanisms) {
                if (m == null || m.name == null || m.type == null) continue;
                switch (m.type) {
                    case "motor", "flywheel", "turret" -> tags.put(m.name, motorTag(m.motorType));
                    case "servo" -> tags.put(m.name, "Servo");
                    case "crservo" -> tags.put(m.name, "ContinuousRotationServo");
                    case "led" -> tags.put(m.name, "RevBlinkinLedDriver");
                    default -> { }
                }
            }
        }
        if (p.otherDevices != null) {
            for (RobotProfile.OtherDevice d : p.otherDevices) if (d != null && d.name != null) tags.putIfAbsent(d.name, d.type);
        }
        return tags;
    }

    /** The configuration file for a valid profile, or null if the profile has no wiring. */
    public static String toXml(RobotProfile p) {
        if (p.wiring == null) return null;
        Map<String, String> tags = tags(p);
        StringBuilder x = new StringBuilder();
        x.append("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>\n");
        x.append("<!-- ").append(MARKER).append(p.id).append(".json by the Partytime lab. Change ports in the Robot Workbench, not here. -->\n");
        x.append("<Robot type=\"FirstInspires-FTC\">\n");
        x.append("    <LynxUsbDevice name=\"Control Hub Portal\" serialNumber=\"(embedded)\" parentModuleAddress=\"").append(CONTROL_ADDRESS).append("\">\n");
        Map<String, String> expansion = HubPorts.ports(p.wiring, HubPorts.EXPANSION);
        if (!expansion.isEmpty()) module(x, "Expansion Hub 2", EXPANSION_ADDRESS, expansion, tags);
        Map<String, String> expansion2 = HubPorts.ports(p.wiring, HubPorts.EXPANSION2);
        if (!expansion2.isEmpty()) module(x, "Expansion Hub 3", EXPANSION2_ADDRESS, expansion2, tags);
        module(x, "Control Hub", CONTROL_ADDRESS, HubPorts.ports(p.wiring, HubPorts.CONTROL), tags);
        x.append("    </LynxUsbDevice>\n");
        for (RobotProfile.Mechanism m : p.mechanisms == null ? List.<RobotProfile.Mechanism>of() : p.mechanisms) {
            if (m == null || !"camera".equals(m.type) || m.camera == null || m.camera.serialNumber == null) continue;
            x.append("    <Webcam name=\"").append(escape(m.name)).append("\" serialNumber=\"").append(escape(m.camera.serialNumber)).append("\" />\n");
        }
        x.append("</Robot>\n");
        return x.toString();
    }

    private static void module(StringBuilder x, String name, int address, Map<String, String> ports, Map<String, String> tags) {
        x.append("        <LynxModule name=\"").append(name).append("\" port=\"").append(address).append("\">\n");
        for (HubPorts.Kind kind : HubPorts.Kind.values()) {
            for (int n = 0; n < kind.count; n++) {
                String device = ports.get(kind.key(n));
                if (device == null || device.isBlank()) continue;
                x.append("            <").append(tags.getOrDefault(device, "Nothing")).append(" name=\"").append(escape(device)).append("\" port=\"");
                if (kind == HubPorts.Kind.I2C) x.append("0\" bus=\"").append(n);
                else x.append(n);
                x.append("\" />\n");
            }
        }
        x.append("        </LynxModule>\n");
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** What a Driver Hub configuration file says: the port map, every device's type, and anything skipped. */
    public record Read(RobotProfile.Wiring wiring, Map<String, String> types, List<String> skipped, Map<String, String> webcams) {
        public Read(RobotProfile.Wiring wiring, Map<String, String> types, List<String> skipped) {
            this(wiring, types, skipped, Map.of());
        }
    }

    /**
     * Reads a Driver Hub configuration file (e.g. pulled from /sdcard/FIRST on the robot).
     * The hub with address 173 (or the one named "Control Hub") is the Control Hub. Of the others, the lowest
     * address is the Expansion Hub and the next the second Expansion Hub; a fourth hub is skipped.
     */
    public static Read read(String xml) {
        Document doc;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalArgumentException("not a Driver Hub configuration file: " + e.getMessage());
        }
        Element robot = doc.getDocumentElement();
        if (!"Robot".equals(robot.getTagName())) throw new IllegalArgumentException("not a Driver Hub configuration file (no <Robot>)");
        RobotProfile.Wiring w = new RobotProfile.Wiring();
        Map<String, String> types = new LinkedHashMap<>();
        List<String> skipped = new ArrayList<>();
        NodeList moduleNodes = robot.getElementsByTagName("LynxModule");
        List<Element> modules = new ArrayList<>();
        for (int i = 0; i < moduleNodes.getLength(); i++) modules.add((Element) moduleNodes.item(i));
        java.util.function.Predicate<Element> isControl = m ->
                String.valueOf(CONTROL_ADDRESS).equals(m.getAttribute("port")) || "Control Hub".equals(m.getAttribute("name"));
        List<Element> expansions = modules.stream().filter(isControl.negate())
                .sorted(java.util.Comparator.comparingInt(m -> address(m))).toList();
        for (Element m : modules) {
            boolean control = isControl.test(m);
            int index = control ? -1 : expansions.indexOf(m);
            if (index > 1) { skipped.add("hub \"" + m.getAttribute("name") + "\": the lab knows two Expansion Hubs at most"); continue; }
            Map<String, String> ports = HubPorts.portsToFill(w, control ? HubPorts.CONTROL : index == 0 ? HubPorts.EXPANSION : HubPorts.EXPANSION2);
            for (Node c = m.getFirstChild(); c != null; c = c.getNextSibling()) {
                if (!(c instanceof Element d)) continue;
                String tag = d.getTagName(), name = d.getAttribute("name");
                if ("Nothing".equals(tag) || name.isBlank()) continue;
                HubPorts.Kind kind = kindOfTag(tag, d);
                int port;
                try { port = Integer.parseInt(d.hasAttribute("bus") ? d.getAttribute("bus") : d.getAttribute("port")); }
                catch (NumberFormatException e) { skipped.add(name + " (" + tag + "): no port number"); continue; }
                if (kind == null || port < 0 || port >= kind.count) { skipped.add(name + " (" + tag + ")"); continue; }
                ports.put(kind.key(port), name);
                types.put(name, tag);
            }
        }
        Map<String, String> webcams = new LinkedHashMap<>();
        NodeList cams = robot.getElementsByTagName("Webcam");
        for (int i = 0; i < cams.getLength(); i++) {
            Element c = (Element) cams.item(i);
            webcams.put(c.getAttribute("name"), c.getAttribute("serialNumber"));
        }
        for (String other : List.of("EthernetDevice", "ServoHub")) {
            NodeList list = robot.getElementsByTagName(other);
            for (int i = 0; i < list.getLength(); i++) skipped.add(((Element) list.item(i)).getAttribute("name") + " (" + other + ", not on a hub port)");
        }
        // Keep each hub's ports in the order the Workbench writes them.
        w.control = ordered(w.control);
        w.expansion = ordered(w.expansion);
        if (w.expansion2 != null) w.expansion2 = ordered(w.expansion2);
        HubPorts.tidy(w);
        return new Read(w, types, skipped, webcams);
    }

    private static int address(Element m) {
        try { return Integer.parseInt(m.getAttribute("port")); } catch (NumberFormatException e) { return Integer.MAX_VALUE; }
    }

    private static Map<String, String> ordered(Map<String, String> ports) {
        Map<String, String> out = new LinkedHashMap<>();
        for (HubPorts.Kind k : HubPorts.Kind.values()) for (int n = 0; n < k.count; n++) if (ports.containsKey(k.key(n))) out.put(k.key(n), ports.get(k.key(n)));
        return out;
    }

    /** The kind of port a device type uses: I2C devices carry a bus; the rest are told apart by type. */
    private static HubPorts.Kind kindOfTag(String tag, Element d) {
        if (d.hasAttribute("bus")) return HubPorts.Kind.I2C;
        HubPorts.OtherType t = HubPorts.otherType(tag);
        if (t != null) return t.kind();
        if (tag.equals("RevBlinkinLedDriver") || tag.equals("ServoFullRange") || tag.contains("Servo") || tag.equals("RevSPARKMini")) return HubPorts.Kind.SERVO;
        if (tag.contains("Motor") || tag.contains("Gearmotor") || tag.equals("StudicaMaverick")) return HubPorts.Kind.MOTOR;
        if (tag.equals("AnalogInput") || tag.contains("Analog") || tag.equals("OpticalDistanceSensor")) return HubPorts.Kind.ANALOG;
        if (tag.contains("Digital") || tag.contains("Touch") || tag.equals("Led")) return HubPorts.Kind.DIGITAL;
        return null;
    }

    /**
     * Puts what a file says into the profile: the wiring, plus otherDevices for every name that isn't one of
     * the profile's mechanisms (keeping types the file gives). Returns lines describing what changed.
     */
    public static List<String> apply(Read r, RobotProfile p) {
        List<String> notes = new ArrayList<>(r.skipped().stream().map(s -> "skipped " + s).toList());
        r.webcams().forEach((name, serial) -> {
            RobotProfile.Mechanism cam = p.mechanisms == null ? null : p.mechanisms.stream()
                    .filter(m -> m != null && "camera".equals(m.type) && name.equals(m.name)).findFirst().orElse(null);
            if (cam == null) { notes.add("skipped " + name + " (Webcam, not on a hub port): add a camera mechanism named \"" + name + "\" to keep it"); return; }
            if (cam.camera == null) cam.camera = new RobotProfile.Camera();
            if (serial != null && !serial.isBlank() && !serial.equals(cam.camera.serialNumber)) {
                cam.camera.serialNumber = serial;
                notes.add("\"" + name + "\": webcam serial number " + serial + " copied from the file");
            }
        });
        Map<String, HubPorts.Kind> simulated = HubPorts.devices(p);
        List<RobotProfile.OtherDevice> others = new ArrayList<>();
        r.types().forEach((name, tag) -> {
            if (simulated.containsKey(name)) return;
            if (HubPorts.otherType(tag) == null) notes.add("\"" + name + "\" is a " + tag + ", which the lab doesn't list: pick its type under Other devices");
            others.add(new RobotProfile.OtherDevice(name, HubPorts.otherType(tag) == null ? null : tag));
        });
        for (String n : simulated.keySet()) if (!r.types().containsKey(n)) notes.add("\"" + n + "\" is on this robot but not in the file");
        p.wiring = HubPorts.isEmpty(r.wiring()) ? null : r.wiring();
        p.otherDevices = others.isEmpty() ? null : others;
        return notes;
    }
}
