package com.pajor.arkadiusz.iot_rule_engine.listener;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEngine;
import com.pajor.arkadiusz.iot_rule_engine.model.SensorEvent;
import com.pajor.arkadiusz.iot_rule_engine.repository.SensorEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class MqttMessageListener {

    private static final Logger log = LoggerFactory.getLogger(MqttMessageListener.class);

    private final ObjectMapper objectMapper;
    private final SensorEventRepository sensorEventRepository;
    private final RuleEngine ruleEngine;

    public MqttMessageListener(ObjectMapper objectMapper,
                               SensorEventRepository sensorEventRepository,
                               RuleEngine ruleEngine) {
        this.objectMapper = objectMapper;
        this.sensorEventRepository = sensorEventRepository;
        this.ruleEngine = ruleEngine;
    }

    @ServiceActivator(inputChannel = "mqttInputChannel")
    public void handleMessage(String payload) {
       try{
           SensorEventDto dto = objectMapper.readValue(payload, SensorEventDto.class);

           SensorEvent event = SensorEvent.builder()
                   .sensorId(dto.getSensorId())
                   .type(dto.getType())
                   .value(dto.getValue())
                   .timestamp(dto.getTimestamp())
                   .build();

           sensorEventRepository.save(event);
           ruleEngine.evaluate(dto);
           log.info("Zapisano zdarzenie: {} = {}", dto.getSensorId(), dto.getValue());
       }catch (Exception e){
           log.error("Błąd deserializacji wiadomości MQTT: {}", e.getMessage());
       }
    }
}
