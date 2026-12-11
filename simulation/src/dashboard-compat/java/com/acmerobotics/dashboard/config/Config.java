package com.acmerobotics.dashboard.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Same as FTC Dashboard's {@code @Config} (virtual_robot's copy lacks the name). Every public static,
 * non-final field of the class shows up under "Configuration" in the dashboard, and changing it
 * there changes the running code. Classes marked {@code @Disabled} are left out.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Config {
    /** Name of this group of values in the dashboard. Defaults to the class's simple name. */
    String value() default "";
}
