package com.pajor.arkadiusz.iot_rule_engine.engine.custom;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/** Custom engine: updates SensorState, then checks every rule in turn (linear scan). */
@Service
@ConditionalOnProperty(name = "rules.engine", havingValue = "custom", matchIfMissing = true)
public class CustomRuleEvaluator implements RuleEvaluator {

    private final RuleCache ruleCache;
    private final SensorState sensorState;
    private RuleCache.Snapshot configuredFor;

    public CustomRuleEvaluator(RuleCache ruleCache, SensorState sensorState) {
        this.ruleCache = ruleCache;
        this.sensorState = sensorState;
    }

    @Override
    public List<Rule> evaluate(SensorEventDto event) {
        RuleCache.Snapshot snapshot = ruleCache.getSnapshot();
        if (snapshot != configuredFor) {
            configureWindows(snapshot);
        }
        // without windows the state is a ConcurrentHashMap, so no lock is needed
        if (!snapshot.usesEventTime()) {
            return evaluateUnsynchronized(snapshot, event);
        }
        // windows are mutable state shared by update and evaluation, like a Drools session
        synchronized (this) {
            return evaluateUnsynchronized(snapshot, event);
        }
    }

    // checked again under the lock: only the first thread after a reload rebuilds the windows
    private synchronized void configureWindows(RuleCache.Snapshot snapshot) {
        if (snapshot != configuredFor) {
            sensorState.configure(snapshot.windows(), snapshot.matchWindows());
            configuredFor = snapshot;
        }
    }

    /** Updates the state with the event, then checks every rule (linear scan) */
    private List<Rule> evaluateUnsynchronized(RuleCache.Snapshot snapshot, SensorEventDto event) {
        sensorState.update(event);
        List<Rule> triggered = new ArrayList<>();
        for (RuleCache.CompiledRule compiled : snapshot.rules()) {
            if (compiled.condition().isTriggeredBy(sensorState, event.getType())) {
                triggered.add(compiled.rule());
            }
        }
        return triggered;
    }
}
