package com.pajor.arkadiusz.iot_rule_engine.event;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;

public record SensorDataReceivedEvent(SensorEventDto data) {}
