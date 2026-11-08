package support;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;

import java.time.LocalDateTime;

/**
 * Replays a fixed pool of events in a loop and stamps every event with the next point of a
 * constant-rate event-time axis. Timestamps keep growing across passes over the pool, which
 * windowed aggregation needs (a replayed pool with repeated timestamps would never expire
 * anything). The returned event object is reused: it is valid until the next call.
 */
public final class EventStream implements EventSource {

    public static final LocalDateTime ORIGIN = LocalDateTime.of(2026, 1, 1, 0, 0);

    private final SensorEventDto[] pool;
    private final long intervalNanos;
    private long sequence;

    public EventStream(SensorEventDto[] pool, long intervalNanos) {
        if (intervalNanos <= 0) {
            throw new IllegalArgumentException("Interval must be positive");
        }
        this.pool = pool;
        this.intervalNanos = intervalNanos;
    }

    @Override
    public SensorEventDto next() {
        SensorEventDto event = pool[(int) (sequence % pool.length)];
        event.setTimestamp(ORIGIN.plusNanos(sequence * intervalNanos));
        sequence++;
        return event;
    }

    public int poolSize() {
        return pool.length;
    }
}
