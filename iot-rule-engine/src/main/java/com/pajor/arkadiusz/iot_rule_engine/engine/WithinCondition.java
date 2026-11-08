package com.pajor.arkadiusz.iot_rule_engine.engine;

import java.util.Set;

/**
 * Correlation leaf: some reading of a sensor type satisfied the comparison during the last
 * X seconds of event time, e.g. "motion detected within the last 30 seconds". Combined with AND
 * it correlates events that occurred close in time ("motion and temperature above 26 within
 * 30 seconds").
 * <p>
 * Triggered when the condition becomes true, that is when the first matching reading enters an
 * empty window; matching readings that arrive while it is already true do not trigger it again.
 * This is how exists over window:time behaves in Drools.
 */
public class WithinCondition implements Condition {

    private final MatchSpec spec;

    public WithinCondition(MatchSpec spec) {
        this.spec = spec;
    }

    @Override
    public boolean evaluate(SensorState state) {
        return state.isMatched(spec);
    }

    @Override
    public boolean isTriggeredBy(SensorState state, String eventType) {
        return state.becameMatched(spec);
    }

    @Override
    public void collectMatchWindows(Set<MatchSpec> matchWindows) {
        matchWindows.add(spec);
    }
}
