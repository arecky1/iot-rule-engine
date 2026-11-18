package com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy;

public interface ComparisonStrategy {
    boolean compare(Double actualValue, Double thresholdValue);
}
