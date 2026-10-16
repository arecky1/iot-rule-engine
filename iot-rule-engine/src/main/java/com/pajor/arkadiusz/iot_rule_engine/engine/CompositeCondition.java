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
    public boolean evaluate(SensorEventDto event) {
        if( operator == LogicalOperator.AND){
            return conditions.stream().allMatch(c -> c.evaluate(event));
        }else {
            return conditions.stream().anyMatch(c -> c.evaluate(event));
        }
    }
}
