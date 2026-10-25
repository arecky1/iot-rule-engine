package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.event.SensorDataReceivedEvent;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import com.pajor.arkadiusz.iot_rule_engine.repository.SensorEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RuleEngine {

    private static final Logger log = LoggerFactory.getLogger(RuleEngine.class);

    private final RuleRepository ruleRepository;
    private final SensorEventRepository sensorEventRepository;
    private final ConditionParser conditionParser;

    public RuleEngine(RuleRepository ruleRepository,
                      SensorEventRepository sensorEventRepository,
                      ConditionParser conditionParser) {
        this.ruleRepository = ruleRepository;
        this.sensorEventRepository = sensorEventRepository;
        this.conditionParser = conditionParser;
    }

    public void evaluate(SensorEventDto event) {
        List<Rule> rules = ruleRepository.findByActiveTrue();

        for(Rule rule : rules){
            Condition condition = conditionParser.parse(rule.getConditionJson());
            boolean matches = condition.evaluate(event);

            if(matches){
                log.info("Rule '{}' evaluated for event {} = {} -> action: {}",
                        rule.getName(), event.getSensorId(), event.getValue(), rule.getAction());
            }
        }
    }

    @EventListener
    public void onSensorData(SensorDataReceivedEvent event) {
        evaluate(event.data());
    }
}
