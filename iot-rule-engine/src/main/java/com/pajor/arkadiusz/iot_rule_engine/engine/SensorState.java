package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SensorState {

    private final Map<String, Double> latest = new ConcurrentHashMap<>();

    public void update(SensorEventDto event){
        latest.put(event.getType(), event.getValue());
    }

    public Optional<Double> get(String sensorType){
        return Optional.ofNullable(latest.get(sensorType));
    }
}
