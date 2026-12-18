package org.bc4hstem.lab.vision;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Where saved camera frames go: {@code VisionPortal.saveNextFrameRaw("name")} writes VisionPortal-name.png here.
 * On the robot that is /sdcard; on the computer it is "Partytime lab" in your Pictures folder, or the folder
 * given with -Plab.snapshotsDir. Add a picture to a ShopTalk note with its Library button; a mentor approves it
 * before it goes anywhere public.
 */
public final class SimSnapshots {

    private SimSnapshots() { }

    public static File folder() {
        String dir = System.getProperty("lab.snapshotsDir");
        if (dir != null && !dir.isBlank()) return new File(dir);
        return new File(new File(System.getProperty("user.home"), "Pictures"), "Partytime lab");
    }

    /** Saves {@code image} as {@code name} (a PNG) in {@link #folder()}; null if it couldn't. */
    public static File save(BufferedImage image, String name) {
        File dir = folder();
        File out = new File(dir, name.replaceAll("[\\\\/:*?\"<>|]", "_"));
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("can't make " + dir);
            ImageIO.write(image, "png", out);
            System.out.println("Partytime lab: saved the camera picture " + out);
            return out;
        } catch (IOException e) {
            System.out.println("Partytime lab: couldn't save the camera picture " + out + ": " + e.getMessage());
            return null;
        }
    }
}
