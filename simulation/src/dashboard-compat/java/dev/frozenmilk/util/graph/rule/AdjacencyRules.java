/*
 * Partytime lab: tiny stand-ins for the Sloth/Sinister class scanner (dev.frozenmilk), which Panels
 * plugins use on the robot to find @Configurable classes and OpModes. Sloth is an Android library.
 * On the desktop, org.bc4hstem.lab.dashboards.PanelsHost does that scan itself and calls the
 * plugins' scan()/afterScan() directly; these types only need to exist.
 */
package dev.frozenmilk.util.graph.rule;

public final class AdjacencyRules {
    private static final AdjacencyRule<Object, Object> NONE = new AdjacencyRule<Object, Object>() { };

    private AdjacencyRules() { }

    @SuppressWarnings("unchecked")
    public static <N, G> AdjacencyRule<N, G> dependsOn(Object self, Object other) { return (AdjacencyRule<N, G>) (Object) NONE; }

    @SuppressWarnings("unchecked")
    public static <N, G> AdjacencyRule<N, G> dependsOnClass(Object self, Class<?> other) { return (AdjacencyRule<N, G>) (Object) NONE; }

    @SuppressWarnings("unchecked")
    public static <N, G> AdjacencyRule<N, G> independent() { return (AdjacencyRule<N, G>) (Object) NONE; }
}
