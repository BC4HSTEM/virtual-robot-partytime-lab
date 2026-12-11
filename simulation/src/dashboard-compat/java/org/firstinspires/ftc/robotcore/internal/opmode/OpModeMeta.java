package org.firstinspires.ftc.robotcore.internal.opmode;

/** Partytime lab: same shape as the FTC SDK's description of an OpMode (name, group, TeleOp or Autonomous). */
public class OpModeMeta {
    public static final String DefaultGroup = "$$$$$$$";

    public enum Flavor { AUTONOMOUS, TELEOP, SYSTEM }

    public enum Source { ANDROID_STUDIO, BLOCKLY, ONBOTJAVA, EXTERNAL_LIBRARY }

    public final Flavor flavor;
    public final String group;
    public final String name;
    public final String autoTransition;
    public final Source source;

    private OpModeMeta(Builder b) {
        flavor = b.flavor;
        group = b.group;
        name = b.name;
        autoTransition = b.autoTransition;
        source = b.source;
    }

    @Override
    public String toString() { return name; }

    public static class Builder {
        Flavor flavor = Flavor.TELEOP;
        String group = DefaultGroup;
        String name = "";
        String autoTransition = null;
        Source source = Source.ANDROID_STUDIO;

        public Builder setFlavor(Flavor flavor) { this.flavor = flavor; return this; }
        public Builder setGroup(String group) { this.group = group; return this; }
        public Builder setName(String name) { this.name = name; return this; }
        public Builder setTransitionTarget(String target) { this.autoTransition = target; return this; }
        public Builder setSource(Source source) { this.source = source; return this; }
        public OpModeMeta build() { return new OpModeMeta(this); }
    }
}
