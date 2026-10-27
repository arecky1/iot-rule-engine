package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SensorReading {
    private String type;
    private Double value;
}
