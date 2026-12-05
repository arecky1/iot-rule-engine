package com.pajor.arkadiusz.iot_rule_engine.engine;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** Event timestamp in milliseconds, read as UTC. Used by both engines. */
public final class EventTime {

    private EventTime() {
    }

    public static long toMillis(LocalDateTime timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("Event timestamp is required for windowed aggregation");
        }
        return timestamp.toEpochSecond(ZoneOffset.UTC) * 1000L + timestamp.getNano() / 1_000_000;
    }
}
