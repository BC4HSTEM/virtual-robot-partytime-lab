package org.bc4hstem.lab.mechanisms;

import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Readings from the simulated mechanisms (e.g. "sim launcher ticks/s"), added to every telemetry packet
 * TeamCode sends to FTC Dashboard, so they show up in its Graph view next to the team's own numbers.
 * Lines starting with "sim " come from the simulator, not from robot code.
 */
public final class LabTelemetry {
    private static final Map<String, Supplier<Object>> READINGS = new ConcurrentSkipListMap<>();

    private LabTelemetry() { }

    public static void put(String caption, Supplier<Object> value) { READINGS.put(caption, value); }

    public static void clear() { READINGS.clear(); }

    /** Calls {@code sink} with each current reading. */
    public static void addTo(BiConsumer<String, Object> sink) {
        READINGS.forEach((k, v) -> {
            try { sink.accept(k, v.get()); } catch (RuntimeException ignored) { }
        });
    }
}
