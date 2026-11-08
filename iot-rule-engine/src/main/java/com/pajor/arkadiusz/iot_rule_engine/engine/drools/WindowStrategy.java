package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

/**
 * How the generated DRL computes window averages. Both strategies use native Drools CEP
 * (window:time with accumulate); they differ in how many times the same window is computed.
 */
public enum WindowStrategy {

    /**
     * Every distinct window (sensor type, length) is accumulated once by a dedicated rule that
     * keeps the result in a {@link WindowAverage} fact; condition leaves match that fact. This is
     * the idiomatic form (derived facts / forward chaining) and the same structure as in the
     * custom engine, which keeps one SlidingWindow per distinct window. Default.
     */
    SHARED,

    /**
     * Every condition leaf contains its own accumulate over window:time. The straightforward
     * translation; memory grows with the number of rules times the readings in a window. Kept
     * for comparison. Needs beta node sharing switched off (see DroolsRuleEvaluator).
     */
    PER_RULE
}
