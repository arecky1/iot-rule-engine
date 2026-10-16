package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;

public interface Condition {
    boolean evaluate(SensorEventDto event);
}
