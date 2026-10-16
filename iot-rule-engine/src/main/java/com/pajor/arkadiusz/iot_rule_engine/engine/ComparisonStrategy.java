package com.pajor.arkadiusz.iot_rule_engine.engine;

public interface ComparisonStrategy {
    boolean compare(Double actualValue, Double thresholdValue);
}
