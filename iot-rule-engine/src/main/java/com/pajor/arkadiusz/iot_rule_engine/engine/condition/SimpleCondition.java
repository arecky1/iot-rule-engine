package com.pajor.arkadiusz.iot_rule_engine.engine.condition;

import com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy.ComparisonStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.custom.SensorState;

public class SimpleCondition implements Condition {

    private final String sensorType;
    private final ComparisonStrategy strategy;
    private final Double thresholdValue;

    public SimpleCondition(String sensorType, ComparisonStrategy strategy, Double thresholdValue){
        this.sensorType = sensorType;
        this.strategy = strategy;
        this.thresholdValue = thresholdValue;
    }

    @Override
    public boolean evaluate(SensorState state) {
        return state.get(sensorType)
                .map(value -> strategy.compare(value, thresholdValue))
                .orElse(false);
    }

    @Override
    public boolean isTriggeredBy(SensorState state, String eventType) {
        // a plain leaf reacts only to readings of its own type
        return sensorType.equals(eventType) && evaluate(state);
    }
}
