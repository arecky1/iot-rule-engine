package com.pajor.arkadiusz.iot_rule_engine.engine.condition;

/**
 * Identifies one sliding time window: the readings of one sensor type from the last
 * {@code lengthMillis} milliseconds of event time.
 */
public record WindowSpec(String sensorType, long lengthMillis) {

    public WindowSpec {
        if (sensorType == null || sensorType.isBlank()) {
            throw new IllegalArgumentException("Window sensor type must not be blank");
        }
        if (lengthMillis <= 0) {
            throw new IllegalArgumentException("Window length must be positive, got " + lengthMillis + " ms");
        }
    }
}
