package com.pajor.arkadiusz.iot_rule_engine.engine.strategy;

import com.pajor.arkadiusz.iot_rule_engine.engine.ComparisonStrategy;

public class EqualsStrategy implements ComparisonStrategy {
    @Override
    public boolean compare(Double actualValue, Double thresholdValue) {
        return Double.compare(actualValue, thresholdValue) == 0;
    }
}
