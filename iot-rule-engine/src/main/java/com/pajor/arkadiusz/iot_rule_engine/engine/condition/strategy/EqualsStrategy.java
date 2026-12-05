package com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy;

public class EqualsStrategy implements ComparisonStrategy {
    @Override
    public boolean compare(Double actualValue, Double thresholdValue) {
        return Double.compare(actualValue, thresholdValue) == 0;
    }
}
