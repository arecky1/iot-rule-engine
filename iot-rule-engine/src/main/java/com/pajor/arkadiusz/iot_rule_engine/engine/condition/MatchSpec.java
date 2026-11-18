package com.pajor.arkadiusz.iot_rule_engine.engine.condition;

/**
 * Identifies one correlation window: the readings of one sensor type that satisfied
 * "value operator threshold" during the last {@code lengthMillis} milliseconds of event time.
 * Conditions with the same spec share the window.
 */
public record MatchSpec(String sensorType, String operator, double threshold, long lengthMillis) {

    public MatchSpec {
        if (sensorType == null || sensorType.isBlank()) {
            throw new IllegalArgumentException("Sensor type must not be blank");
        }
        if (lengthMillis <= 0) {
            throw new IllegalArgumentException("Correlation window must be positive, got " + lengthMillis + " ms");
        }
    }
}
