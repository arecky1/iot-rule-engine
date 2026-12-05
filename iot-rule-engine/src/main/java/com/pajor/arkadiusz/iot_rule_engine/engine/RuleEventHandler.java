package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.event.SensorDataReceivedEvent;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class RuleEventHandler {

    private static final Logger log = LoggerFactory.getLogger(RuleEventHandler.class);

    private final RuleEvaluator ruleEvaluator;

    public RuleEventHandler(RuleEvaluator ruleEvaluator) {
        this.ruleEvaluator = ruleEvaluator;
    }

    @EventListener
    public void onSensorData(SensorDataReceivedEvent event) {
        SensorEventDto dto = event.data();
        // actions are only logged, executing them is outside the scope of the thesis
        for (Rule rule : ruleEvaluator.evaluate(dto)){
            log.info("Rule '{}' triggered for {} -> {} action: {}",
                    rule.getName(), dto.getSensorId(), dto.getValue(), rule.getAction());
        }
    }
}
