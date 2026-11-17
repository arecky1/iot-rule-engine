package support;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;

import java.time.LocalDateTime;

/**
 * Replays a fixed event pool in a loop, stamping each event with a constantly growing event time,
 * so windows keep filling and expiring. The returned object is reused until the next call.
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
}
