package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;

import java.util.List;

public interface RuleEvaluator {
    List<Rule> evaluate(SensorEventDto event);
}
