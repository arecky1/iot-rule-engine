package com.pajor.arkadiusz.iot_rule_engine.engine.condition;

import com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy.ComparisonStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.custom.SensorState;

import java.util.Set;

/**
 * Leaf condition on the average of one sensor type over a sliding time window,
 * e.g. "average temperature from the last 60 seconds is greater than 25".
 * <p>
 * Triggered whenever its window changed during the event (a reading entered or expired),
 * like accumulate over window:time in Drools.
 */
public class AggregateCondition implements Condition {

    private final WindowSpec window;
    private final ComparisonStrategy strategy;
    private final Double thresholdValue;

    public AggregateCondition(WindowSpec window, ComparisonStrategy strategy, Double thresholdValue) {
        this.window = window;
        this.strategy = strategy;
        this.thresholdValue = thresholdValue;
    }

    @Override
    public boolean evaluate(SensorState state) {
        double average = state.average(window);
        return !Double.isNaN(average) && strategy.compare(average, thresholdValue);
    }

    @Override
    public boolean isTriggeredBy(SensorState state, String eventType) {
        return state.isWindowChanged(window) && evaluate(state);
    }

    @Override
    public void collectWindows(Set<WindowSpec> windows) {
        windows.add(window);
    }
}
