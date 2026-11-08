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
 * and, when rules need them, sliding time windows over past readings (aggregation) and
 * correlation windows of readings that satisfied a condition (correlation in time).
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
    private static final MatchWindow[] NO_MATCH_WINDOWS = new MatchWindow[0];

    private final Map<String, Double> latest = new ConcurrentHashMap<>();

    private volatile Windows windows = Windows.NONE;
    private long clock = Long.MIN_VALUE;

    /** The configured windows, indexed by spec and by sensor type; replaced as a whole. */
    private record Windows(Map<WindowSpec, SlidingWindow> sliding,
                           Map<String, SlidingWindow[]> slidingByType,
                           SlidingWindow[] allSliding,
                           Map<MatchSpec, MatchWindow> matching,
                           Map<String, MatchWindow[]> matchingByType,
                           MatchWindow[] allMatching) {

        static final Windows NONE = new Windows(Map.of(), Map.of(), NO_WINDOWS, Map.of(), Map.of(), NO_MATCH_WINDOWS);

        boolean isEmpty() {
            return allSliding.length == 0 && allMatching.length == 0;
        }
    }

    public void configureWindows(Set<WindowSpec> specs) {
        configure(specs, Set.of());
    }

    /**
     * Replaces the set of maintained windows. All windows start empty, the same as in the
     * Drools engine, which builds a new session when the rules change.
     */
    public void configure(Set<WindowSpec> windowSpecs, Set<MatchSpec> matchSpecs) {
        Map<WindowSpec, SlidingWindow> sliding = new HashMap<>();
        Map<String, List<SlidingWindow>> slidingByType = new HashMap<>();
        for (WindowSpec spec : windowSpecs) {
            SlidingWindow window = new SlidingWindow(spec.lengthMillis());
            sliding.put(spec, window);
            slidingByType.computeIfAbsent(spec.sensorType(), type -> new ArrayList<>()).add(window);
        }

        Map<MatchSpec, MatchWindow> matching = new HashMap<>();
        Map<String, List<MatchWindow>> matchingByType = new HashMap<>();
        for (MatchSpec spec : matchSpecs) {
            MatchWindow window = new MatchWindow(spec.lengthMillis(),
                    ConditionParser.strategyFor(spec.operator()), spec.threshold());
            matching.put(spec, window);
            matchingByType.computeIfAbsent(spec.sensorType(), type -> new ArrayList<>()).add(window);
        }

        this.windows = new Windows(Map.copyOf(sliding), toArrays(slidingByType, NO_WINDOWS),
                sliding.values().toArray(NO_WINDOWS), Map.copyOf(matching),
                toArrays(matchingByType, NO_MATCH_WINDOWS), matching.values().toArray(NO_MATCH_WINDOWS));
    }

    public void update(SensorEventDto event) {
        latest.put(event.getType(), event.getValue());

        Windows current = windows;
        if (current.isEmpty()) {
            return;
        }
        long timestamp = Math.max(clock, EventTime.toMillis(event.getTimestamp()));
        clock = timestamp;
        for (SlidingWindow window : current.allSliding()) {
            window.advanceTo(timestamp);
        }
        for (MatchWindow window : current.allMatching()) {
            window.advanceTo(timestamp);
        }
        SlidingWindow[] sliding = current.slidingByType().get(event.getType());
        if (sliding != null) {
            for (SlidingWindow window : sliding) {
                window.add(timestamp, event.getValue());
            }
        }
        MatchWindow[] matching = current.matchingByType().get(event.getType());
        if (matching != null) {
            for (MatchWindow window : matching) {
                window.offer(timestamp, event.getValue());
            }
        }
    }

    public Optional<Double> get(String sensorType) {
        return Optional.ofNullable(latest.get(sensorType));
    }

    /** @return the window average, or NaN when the window is empty or not configured */
    public double average(WindowSpec spec) {
        SlidingWindow window = windows.sliding().get(spec);
        return window == null ? Double.NaN : window.average();
    }

    /** @return whether the last update added or expired a reading of this window */
    public boolean isWindowChanged(WindowSpec spec) {
        SlidingWindow window = windows.sliding().get(spec);
        return window != null && window.isChanged();
    }

    /** @return number of readings currently held in the window (0 if not configured) */
    public int windowSize(WindowSpec spec) {
        SlidingWindow window = windows.sliding().get(spec);
        return window == null ? 0 : window.size();
    }

    /** @return whether some reading in the correlation window satisfied its condition */
    public boolean isMatched(MatchSpec spec) {
        MatchWindow window = windows.matching().get(spec);
        return window != null && window.isMatched();
    }

    /** @return whether the correlation window went from empty to non-empty in the last update */
    public boolean becameMatched(MatchSpec spec) {
        MatchWindow window = windows.matching().get(spec);
        return window != null && window.becameMatched();
    }

    private static <W> Map<String, W[]> toArrays(Map<String, List<W>> lists, W[] empty) {
        Map<String, W[]> arrays = new HashMap<>();
        lists.forEach((type, list) -> arrays.put(type, list.toArray(empty)));
        return Map.copyOf(arrays);
    }
}
