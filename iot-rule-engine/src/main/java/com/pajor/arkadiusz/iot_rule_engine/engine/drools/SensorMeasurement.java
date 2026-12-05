package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * One reading as a Drools event (declared with @role(event) in the generated DRL). Unlike
 * {@link SensorReading}, which holds only the latest value of a sensor type, a new
 * measurement is inserted for every reading, and Drools keeps it in the session for as long
 * as it is inside some sliding window.
 */
@Getter
@AllArgsConstructor
public class SensorMeasurement {
    private final String type;
    private final double value;
    /** event time in milliseconds, see EventTime */
    private final long timestamp;
}
