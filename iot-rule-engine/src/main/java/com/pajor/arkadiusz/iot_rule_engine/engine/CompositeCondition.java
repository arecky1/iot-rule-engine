package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;

import java.util.List;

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
        if (operator == LogicalOperator.AND) {
            return evaluate(state)
                    && conditions.stream().anyMatch(c -> c.isTriggeredBy(state, eventType));
        }
        return conditions.stream().anyMatch(c -> c.isTriggeredBy(state, eventType));
    }
}
