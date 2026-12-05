package com.pajor.arkadiusz.iot_rule_engine.service;

import com.pajor.arkadiusz.iot_rule_engine.model.SensorEvent;
import com.pajor.arkadiusz.iot_rule_engine.repository.SensorEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SensorEventService {

    private final SensorEventRepository sensorEventRepository;

    public SensorEventService(SensorEventRepository sensorEventRepository) {
        this.sensorEventRepository = sensorEventRepository;
    }

    public List<SensorEvent> getLatestEvents(String sensorId, int limit) {
        return sensorEventRepository.findBySensorIdOrderByTimestampDesc(sensorId, PageRequest.of(0, limit));
    }
}
