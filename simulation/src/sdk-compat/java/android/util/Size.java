package android.util;

/** Stand-in for Android's Size, as used by {@code VisionPortal.Builder.setCameraResolution(new Size(640, 480))}. */
public final class Size
{
    private final int width;
    private final int height;

    public Size(int width, int height)
    {
        this.width = width;
        this.height = height;
    }

    public int getWidth() { return width; }

    public int getHeight() { return height; }

    @Override
    public boolean equals(Object o)
    {
        return o instanceof Size s && s.width == width && s.height == height;
    }

    @Override
    public int hashCode() { return height ^ ((width << (Integer.SIZE / 2)) | (width >>> (Integer.SIZE / 2))); }

    @Override
    public String toString() { return width + "x" + height; }

    public static Size parseSize(String string)
    {
        int sep = string.indexOf('*');
        if (sep < 0) sep = string.indexOf('x');
        if (sep < 0) throw new NumberFormatException("Invalid Size: \"" + string + "\"");
        return new Size(Integer.parseInt(string.substring(0, sep)), Integer.parseInt(string.substring(sep + 1)));
    }
}
