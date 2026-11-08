package com.pajor.arkadiusz.iot_rule_engine.engine;

import java.util.Set;

public interface Condition {
    boolean evaluate(SensorState state);
    boolean isTriggeredBy(SensorState state, String eventType);

    /** Adds the sliding windows this condition needs; plain conditions need none. */
    default void collectWindows(Set<WindowSpec> windows) {
    }

    /** Adds the correlation windows this condition needs; plain conditions need none. */
    default void collectMatchWindows(Set<MatchSpec> matchWindows) {
    }
}
