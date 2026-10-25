package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class CustomRuleEvaluator implements RuleEvaluator {

    private final RuleCache ruleCache;

    public CustomRuleEvaluator(RuleCache ruleCache) {
        this.ruleCache = ruleCache;
    }

    @Override
    public List<Rule> evaluate(SensorEventDto event){
        List<Rule> triggered = new ArrayList<>();
        for(RuleCache.CompiledRule compiled : ruleCache.getCompiledRules()) {
            if(compiled.condition().evaluate(event)) {
                triggered.add(compiled.rule());
            }
        }
        return triggered;
    }
}
