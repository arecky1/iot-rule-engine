package com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy;

public class GreaterThanStrategy implements ComparisonStrategy {
    @Override
    public boolean compare(Double actualValue, Double thresholdValue) {
        return actualValue > thresholdValue;
    }
}
