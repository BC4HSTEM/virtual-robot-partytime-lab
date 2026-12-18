package android.graphics;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Partytime lab: stand-in for Android's Bitmap, backed by a desktop image. Enough for FTC Dashboard's camera view
 * (compress to JPEG) and for robot code that makes a Bitmap to stream. A Bitmap made without a picture compresses
 * to nothing, as before.
 */
public class Bitmap {
    public enum CompressFormat { JPEG, PNG, WEBP }

    public enum Config { ALPHA_8, RGB_565, ARGB_4444, ARGB_8888 }

    private final BufferedImage image;

    public Bitmap() { this.image = null; }

    private Bitmap(BufferedImage image) { this.image = image; }

    public static Bitmap createBitmap(int width, int height, Config config) {
        return new Bitmap(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB));
    }

    /** Lab only: wrap a desktop image. */
    public static Bitmap wrap(BufferedImage image) { return new Bitmap(image); }

    /** Lab only: the desktop image underneath, or null. */
    public BufferedImage image() { return image; }

    public int getWidth() { return image == null ? 0 : image.getWidth(); }

    public int getHeight() { return image == null ? 0 : image.getHeight(); }

    public int getPixel(int x, int y) { return image.getRGB(x, y) | 0xFF000000; }

    public void setPixel(int x, int y, int color) { image.setRGB(x, y, color); }

    public void recycle() { }

    public boolean compress(CompressFormat format, int quality, OutputStream stream) {
        if (image == null) return false;
        try {
            if (format != CompressFormat.JPEG) return ImageIO.write(image, "png", stream);
            BufferedImage rgb = image;
            if (image.getType() != BufferedImage.TYPE_INT_RGB) {
                rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
                rgb.getGraphics().drawImage(image, 0, 0, null);
            }
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(Math.max(0, Math.min(100, quality)) / 100f);
            try (ImageOutputStream out = ImageIO.createImageOutputStream(stream)) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(rgb, null, null), param);
            } finally {
                writer.dispose();
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
