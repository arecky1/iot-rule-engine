package com.pajor.arkadiusz.iot_rule_engine.listener;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.event.SensorDataReceivedEvent;
import com.pajor.arkadiusz.iot_rule_engine.model.SensorEvent;
import com.pajor.arkadiusz.iot_rule_engine.repository.SensorEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;

/** Entry point of the message bus: parses an MQTT message, stores it and passes it to the rule engine. */
@Service
public class MqttMessageListener {

    private static final Logger log = LoggerFactory.getLogger(MqttMessageListener.class);

    private final ObjectMapper objectMapper;
    private final SensorEventRepository sensorEventRepository;
    private final ApplicationEventPublisher eventPublisher;

    public MqttMessageListener(ObjectMapper objectMapper,
                               SensorEventRepository sensorEventRepository,
                               ApplicationEventPublisher eventPublisher) {
        this.objectMapper = objectMapper;
        this.sensorEventRepository = sensorEventRepository;
        this.eventPublisher = eventPublisher;
    }

    @ServiceActivator(inputChannel = "mqttInputChannel")
    public void handleMessage(String payload) {
       try{
           SensorEventDto dto = objectMapper.readValue(payload, SensorEventDto.class);
           if (dto.getTimestamp() == null) {
               // windowed aggregation runs on event time, so every event needs a timestamp
               dto.setTimestamp(LocalDateTime.now());
           }

           SensorEvent event = SensorEvent.builder()
                   .sensorId(dto.getSensorId())
                   .type(dto.getType())
                   .value(dto.getValue())
                   .timestamp(dto.getTimestamp())
                   .build();

           sensorEventRepository.save(event);
           eventPublisher.publishEvent(new SensorDataReceivedEvent(dto));
           log.info("Saved event: {} = {}", dto.getSensorId(), dto.getValue());
       }catch (Exception e){
           log.error("MQTT message deserialization failed: {}", e.getMessage());
       }
    }
}
