/*
 * Partytime lab: tiny stand-ins for the Sloth/Sinister class scanner (dev.frozenmilk), which Panels
 * plugins use on the robot to find @Configurable classes and OpModes. Sloth is an Android library.
 * On the desktop, org.bc4hstem.lab.dashboards.PanelsHost does that scan itself and calls the
 * plugins' scan()/afterScan() directly; these types only need to exist.
 */
package dev.frozenmilk.sinister;

import dev.frozenmilk.sinister.targeting.SearchTarget;
import dev.frozenmilk.util.graph.rule.AdjacencyRule;
import dev.frozenmilk.util.graph.rule.AdjacencyRules;

public interface Scanner {
    Companion Companion = new Companion();

    final class Companion {
        public <N, G> AdjacencyRule<N, G> INDEPENDENT() { return AdjacencyRules.independent(); }
    }

    SearchTarget getTargets();

    void scan(ClassLoader loader, Class<?> cls);

    default void afterScan(ClassLoader loader) { }

    default void beforeUnload(ClassLoader loader) { }

    default void unload(ClassLoader loader, Class<?> cls) { }

    default void afterUnload(ClassLoader loader) { }
}
