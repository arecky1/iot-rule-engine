package com.pajor.arkadiusz.iot_rule_engine.engine.condition;

import com.pajor.arkadiusz.iot_rule_engine.engine.custom.SensorState;

import java.util.Set;

public interface Condition {

    /** Checks if the condition is true in the current state */
    boolean evaluate(SensorState state);

    /** Checks whether the condition is true and the current event changes something it depends on, only then a rule is fired. */
    boolean isTriggeredBy(SensorState state, String eventType);

    /** Adds the sliding windows this condition needs; plain conditions need none. */
    default void collectWindows(Set<WindowSpec> windows) {
    }

    /** Adds the correlation windows this condition needs; plain conditions need none. */
    default void collectMatchWindows(Set<MatchSpec> matchWindows) {
    }
}
