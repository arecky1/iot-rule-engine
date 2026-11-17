package com.pajor.arkadiusz.iot_rule_engine.repository;

import com.pajor.arkadiusz.iot_rule_engine.model.SensorEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SensorEventRepository extends JpaRepository<SensorEvent, Long> {
    List<SensorEvent> findBySensorIdOrderByTimestampDesc(String sensorId, Pageable pageable);
}
