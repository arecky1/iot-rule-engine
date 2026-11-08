package com.pajor.arkadiusz.iot_rule_engine.engine;

import java.util.Set;

/**
 * Leaf condition on the average of one sensor type over a sliding time window,
 * e.g. "average temperature from the last 60 seconds is greater than 25".
 * <p>
 * The leaf is triggered whenever the content of its window changed during the current event:
 * a new reading of its sensor type arrived or an old reading expired. This is the same
 * behaviour as an accumulate over window:time in Drools, where both changes produce a new match.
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
