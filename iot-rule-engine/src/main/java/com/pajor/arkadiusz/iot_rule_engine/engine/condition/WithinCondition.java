package com.pajor.arkadiusz.iot_rule_engine.engine.condition;

import com.pajor.arkadiusz.iot_rule_engine.engine.custom.SensorState;

import java.util.Set;

/**
 * Correlation leaf: some reading of a sensor type satisfied the comparison within the last
 * X seconds, e.g. "motion within 30 s"; combined with AND it correlates events close in time.
 * Triggered only when the first matching reading enters an empty window (like exists over window:time).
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
