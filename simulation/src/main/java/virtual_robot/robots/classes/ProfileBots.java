package virtual_robot.robots.classes;

import org.bc4hstem.lab.profile.RobotProfile;
import virtual_robot.controller.VirtualBot;

/** Which simulator robot stands in for a robot profile. The lab picks it for you when the simulator opens. */
public final class ProfileBots {
    private ProfileBots() {}

    /** {@link PartytimeTankBot} for a "tank" drivetrain, {@link PartytimeProfileBot} for "mecanum". */
    public static Class<? extends VirtualBot> botClassFor(RobotProfile p) {
        return p.drivetrain != null && p.drivetrain.isTank() ? PartytimeTankBot.class : PartytimeProfileBot.class;
    }

    /** The robot class for the selected profile ({@code -Plab.profile}). */
    public static Class<? extends VirtualBot> botClassForSelectedProfile() {
        return botClassFor(ProfileParts.profile());
    }
}
