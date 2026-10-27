package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RuleCache {

    public record CompiledRule(Rule rule, Condition condition) {}

    private final RuleRepository ruleRepository;
    private final ConditionParser conditionParser;
    @Getter
    private volatile List<CompiledRule> compiledRules = List.of();
    private ApplicationEventPublisher eventPublisher;

    public RuleCache(RuleRepository ruleRepository, ConditionParser conditionParser,
                     ApplicationEventPublisher eventPublisher) {
        this.ruleRepository = ruleRepository;
        this.conditionParser = conditionParser;
        this.eventPublisher = eventPublisher;
    }

    @PostConstruct
    public void reload(){
        this.compiledRules = ruleRepository.findByActiveTrue().stream()
                .map(rule -> new CompiledRule(rule, conditionParser.parse(rule.getConditionJson())))
                .toList();

        eventPublisher.publishEvent(new RulesReloadedEvent());
    }

}
