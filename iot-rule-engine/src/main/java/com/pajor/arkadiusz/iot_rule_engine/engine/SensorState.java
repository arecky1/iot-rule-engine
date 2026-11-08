package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * State the custom engine evaluates rules against: the latest reading of every sensor type
 * and, when rules use aggregation, sliding time windows over past readings.
 * <p>
 * Windows run on event time: the clock is the latest event timestamp seen so far and never
 * moves back, so a late event is treated as if it arrived at the current clock. When the
 * clock moves forward, readings that left a window are dropped from all windows, also from
 * windows of sensor types other than the type of the current event.
 * <p>
 * The latest-value map is safe for concurrent use. Window updates are not, so callers must
 * serialise {@link #update} and the evaluation that follows it when windows are configured.
 */
@Component
public class SensorState {

    private static final SlidingWindow[] NO_WINDOWS = new SlidingWindow[0];

    private final Map<String, Double> latest = new ConcurrentHashMap<>();

    private volatile Map<WindowSpec, SlidingWindow> windows = Map.of();
    private volatile Map<String, SlidingWindow[]> windowsByType = Map.of();
    private volatile SlidingWindow[] allWindows = NO_WINDOWS;
    private long clock = Long.MIN_VALUE;

    /**
     * Replaces the set of maintained windows. All windows start empty, the same as in the
     * Drools engine, which builds a new session when the rules change.
     */
    public void configureWindows(Set<WindowSpec> specs) {
        Map<WindowSpec, SlidingWindow> bySpec = new HashMap<>();
        Map<String, List<SlidingWindow>> byType = new HashMap<>();
        for (WindowSpec spec : specs) {
            SlidingWindow window = new SlidingWindow(spec.lengthMillis());
            bySpec.put(spec, window);
            byType.computeIfAbsent(spec.sensorType(), type -> new ArrayList<>()).add(window);
        }
        Map<String, SlidingWindow[]> byTypeArrays = new HashMap<>();
        byType.forEach((type, list) -> byTypeArrays.put(type, list.toArray(NO_WINDOWS)));

        this.windows = Map.copyOf(bySpec);
        this.windowsByType = Map.copyOf(byTypeArrays);
        this.allWindows = bySpec.values().toArray(NO_WINDOWS);
    }

    public void update(SensorEventDto event) {
        latest.put(event.getType(), event.getValue());

        SlidingWindow[] all = allWindows;
        if (all.length == 0) {
            return;
        }
        long timestamp = Math.max(clock, EventTime.toMillis(event.getTimestamp()));
        clock = timestamp;
        for (SlidingWindow window : all) {
            window.advanceTo(timestamp);
        }
        SlidingWindow[] own = windowsByType.get(event.getType());
        if (own != null) {
            for (SlidingWindow window : own) {
                window.add(timestamp, event.getValue());
            }
        }
    }

    public Optional<Double> get(String sensorType) {
        return Optional.ofNullable(latest.get(sensorType));
    }

    /** @return the window average, or NaN when the window is empty or not configured */
    public double average(WindowSpec spec) {
        SlidingWindow window = windows.get(spec);
        return window == null ? Double.NaN : window.average();
    }

    /** @return whether the last update added or expired a reading of this window */
    public boolean isWindowChanged(WindowSpec spec) {
        SlidingWindow window = windows.get(spec);
        return window != null && window.isChanged();
    }

    /** @return number of readings currently held in the window (0 if not configured) */
    public int windowSize(WindowSpec spec) {
        SlidingWindow window = windows.get(spec);
        return window == null ? 0 : window.size();
    }
}
