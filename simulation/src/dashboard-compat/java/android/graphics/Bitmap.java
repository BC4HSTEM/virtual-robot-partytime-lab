package android.graphics;

import java.io.OutputStream;

/** Partytime lab: stand-in. The simulator has no camera frames, so nothing is ever encoded. */
public class Bitmap {
    public enum CompressFormat { JPEG, PNG, WEBP }

    public boolean compress(CompressFormat format, int quality, OutputStream stream) { return false; }
}
