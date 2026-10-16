package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;

public class SimpleCondition implements Condition{

    private final String sensorType;
    private final ComparisonStrategy strategy;
    private final Double thresholdValue;

    public SimpleCondition(String sensorType, ComparisonStrategy strategy, Double thresholdValue){
        this.sensorType = sensorType;
        this.strategy = strategy;
        this.thresholdValue = thresholdValue;
    }

    @Override
    public boolean evaluate(SensorEventDto event) {
        if(!event.getType().equals(sensorType)){
            return false;
        }
        return strategy.compare(event.getValue(), thresholdValue);
    }
}
