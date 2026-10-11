package com.pajor.arkadiusz.iot_rule_engine.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.stereotype.Service;

@Service
public class MqttMessageListener {

    private static final Logger log = LoggerFactory.getLogger(MqttMessageListener.class);

    @ServiceActivator(inputChannel = "mqttInputChannel")
    public void handleMessage(String payload) {
        log.info("Oderbano wiadomość MQTT: {}", payload);
    }
}
