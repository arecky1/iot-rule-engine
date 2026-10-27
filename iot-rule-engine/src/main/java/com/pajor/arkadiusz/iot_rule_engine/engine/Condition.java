package com.pajor.arkadiusz.iot_rule_engine.engine;

public interface Condition {
    boolean evaluate(SensorState state);
    boolean isTriggeredBy(SensorState state, String eventType);
}
