package org.bc4hstem.lab.dashboards;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Panels is an Android library; src/dashboard-compat supplies the Android and SDK pieces it expects.
 * This loads every Panels class and everything its methods and fields mention, so a Panels upgrade
 * that needs a new stand-in fails here, with the missing class named, instead of in a student's run.
 */
class DashboardLibrariesTest {

    @Test
    void everyPanelsClassLinks() throws IOException {
        List<File> jars = new ArrayList<>();
        for (String p : System.getProperty("java.class.path").split(File.pathSeparator)) {
            if (p.replace('\\', '/').contains("/dashboards/jars/")) jars.add(new File(p));
        }
        assertTrue(!jars.isEmpty(), "Panels jars are not on the test classpath (unpackDashboards didn't run?)");

        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (File jar : jars) {
            try (JarFile jf = new JarFile(jar)) {
                Enumeration<JarEntry> entries = jf.entries();
                while (entries.hasMoreElements()) {
                    String name = entries.nextElement().getName();
                    if (!name.startsWith("com/bylazar/") || !name.endsWith(".class")) continue;
                    String cls = name.substring(0, name.length() - 6).replace('/', '.');
                    try {
                        Class<?> c = Class.forName(cls, false, getClass().getClassLoader());
                        c.getDeclaredMethods();
                        c.getDeclaredFields();
                        c.getDeclaredConstructors();
                        checked++;
                    } catch (Throwable t) {
                        problems.add(cls + ": " + t);
                    }
                }
            }
        }
        assertTrue(checked > 100, "expected the Panels plugins, found only " + checked + " classes");
        assertTrue(problems.isEmpty(), "Panels classes that can't link on the desktop:\n" + String.join("\n", problems));
    }
}
