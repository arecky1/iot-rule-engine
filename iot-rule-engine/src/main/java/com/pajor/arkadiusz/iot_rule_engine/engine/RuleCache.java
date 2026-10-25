package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RuleCache {

    public record CompiledRule(Rule rule, Condition condition) {}

    private final RuleRepository ruleRepository;
    private final ConditionParser conditionParser;
    @Getter
    private volatile List<CompiledRule> compiledRules = List.of();

    public RuleCache(RuleRepository ruleRepository, ConditionParser conditionParser) {
        this.ruleRepository = ruleRepository;
        this.conditionParser = conditionParser;
    }

    @PostConstruct
    public void reload(){
        this.compiledRules = ruleRepository.findByActiveTrue().stream()
                .map(rule -> new CompiledRule(rule, conditionParser.parse(rule.getConditionJson())))
                .toList();
    }

}
