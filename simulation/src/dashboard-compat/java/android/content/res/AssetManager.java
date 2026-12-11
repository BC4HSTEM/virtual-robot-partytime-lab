package android.content.res;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * Partytime lab: reads an app's "assets" from a folder on disk. The build unpacks the web pages
 * of FTC Dashboard and Panels there (see the unpackDashboards task) and passes the folder in the
 * lab.dashboards.assets system property.
 */
public class AssetManager {
    private final File root;

    public AssetManager(String root) { this.root = new File(root); }

    public String[] list(String path) {
        String[] names = new File(root, path).list();
        if (names == null) return new String[0];
        Arrays.sort(names);
        return names;
    }

    public InputStream open(String path) throws FileNotFoundException {
        File f = new File(root, path);
        if (!f.isFile()) throw new FileNotFoundException(path);
        return new FileInputStream(f);
    }
}
