package org.bc4hstem.lab.dashboards;

import org.reflections.Reflections;

import java.lang.annotation.Annotation;
import java.util.Comparator;
import java.util.List;

/** Finds robot-code classes by annotation (@Config, @Configurable), the way the robot scans its app. */
public final class LabClasses {
    private static Reflections reflections;

    private LabClasses() { }

    public static synchronized List<Class<?>> annotatedWith(Class<? extends Annotation> annotation) {
        if (reflections == null) reflections = new Reflections("");
        return reflections.getTypesAnnotatedWith(annotation, true).stream()
                .sorted(Comparator.comparing(Class::getName))
                .toList();
    }
}
