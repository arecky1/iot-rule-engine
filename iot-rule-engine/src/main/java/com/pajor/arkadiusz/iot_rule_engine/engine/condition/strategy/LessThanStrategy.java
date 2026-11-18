package com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy;

public class LessThanStrategy implements ComparisonStrategy {
    @Override
    public boolean compare(Double actualValue, Double thresholdValue) {
        return actualValue < thresholdValue;
    }
}
