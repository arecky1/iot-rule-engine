package com.pajor.arkadiusz.iot_rule_engine.engine.condition;

import com.pajor.arkadiusz.iot_rule_engine.engine.custom.SensorState;

import java.util.List;
import java.util.Set;

public class CompositeCondition implements Condition {

    public enum LogicalOperator {
        AND, OR
    }

    private final LogicalOperator operator;
    private final List<Condition> conditions;

    public CompositeCondition(LogicalOperator operator, List<Condition> conditions) {
        this.operator = operator;
        this.conditions = conditions;
    }

    @Override
    public boolean evaluate(SensorState state) {
        if( operator == LogicalOperator.AND){
            return conditions.stream().allMatch(c -> c.evaluate(state));
        }else {
            return conditions.stream().anyMatch(c -> c.evaluate(state));
        }
    }

    @Override
    public boolean isTriggeredBy(SensorState state, String eventType) {
        // AND: whole condition true and at least one child touched by this event; OR: any child triggered
        if (operator == LogicalOperator.AND) {
            return evaluate(state)
                    && conditions.stream().anyMatch(c -> c.isTriggeredBy(state, eventType));
        }
        return conditions.stream().anyMatch(c -> c.isTriggeredBy(state, eventType));
    }

    @Override
    public void collectWindows(Set<WindowSpec> windows) {
        for (Condition condition : conditions) {
            condition.collectWindows(windows);
        }
    }

    @Override
    public void collectMatchWindows(Set<MatchSpec> matchWindows) {
        for (Condition condition : conditions) {
            condition.collectMatchWindows(matchWindows);
        }
    }
}
