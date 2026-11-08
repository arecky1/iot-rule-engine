package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
public class RuleCache {

    public record CompiledRule(Rule rule, Condition condition) {}

    /**
     * Rules and the sliding windows they need, published together so that an evaluator
     * never sees rules from one reload and windows from another.
     */
    public record Snapshot(List<CompiledRule> rules, Set<WindowSpec> windows) {}

    private final RuleRepository ruleRepository;
    private final ConditionParser conditionParser;
    private final ApplicationEventPublisher eventPublisher;
    private volatile Snapshot snapshot = new Snapshot(List.of(), Set.of());

    public RuleCache(RuleRepository ruleRepository, ConditionParser conditionParser,
                     ApplicationEventPublisher eventPublisher) {
        this.ruleRepository = ruleRepository;
        this.conditionParser = conditionParser;
        this.eventPublisher = eventPublisher;
    }

    @PostConstruct
    public void reload(){
        List<CompiledRule> rules = ruleRepository.findByActiveTrue().stream()
                .map(rule -> new CompiledRule(rule, conditionParser.parse(rule.getConditionJson())))
                .toList();

        Set<WindowSpec> windows = new HashSet<>();
        for (CompiledRule compiled : rules) {
            compiled.condition().collectWindows(windows);
        }
        this.snapshot = new Snapshot(rules, Set.copyOf(windows));

        eventPublisher.publishEvent(new RulesReloadedEvent());
    }

    public Snapshot getSnapshot() {
        return snapshot;
    }

    public List<CompiledRule> getCompiledRules() {
        return snapshot.rules();
    }

    public Set<WindowSpec> getWindowSpecs() {
        return snapshot.windows();
    }
}
