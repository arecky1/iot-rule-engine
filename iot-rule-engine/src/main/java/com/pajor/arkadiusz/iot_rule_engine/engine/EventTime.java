package com.pajor.arkadiusz.iot_rule_engine.engine;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Converts event timestamps to milliseconds. Both engines use this conversion, so they
 * place every reading at exactly the same point of the event-time axis.
 */
public final class EventTime {

    private EventTime() {
    }

    /**
     * The timestamp is interpreted as UTC. Only differences between timestamps matter for
     * sliding windows, so the choice of offset does not affect the result.
     */
    public static long toMillis(LocalDateTime timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("Event timestamp is required for windowed aggregation");
        }
        return timestamp.toEpochSecond(ZoneOffset.UTC) * 1000L + timestamp.getNano() / 1_000_000;
    }
}
