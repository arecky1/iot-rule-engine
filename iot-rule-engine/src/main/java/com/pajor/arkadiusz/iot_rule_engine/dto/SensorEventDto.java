package com.pajor.arkadiusz.iot_rule_engine.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SensorEventDto {
    private String sensorId;
    private String type;
    private Double value;
    private LocalDateTime timestamp;
}
