package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.engine.condition.Condition;
import com.pajor.arkadiusz.iot_rule_engine.engine.condition.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.condition.MatchSpec;
import com.pajor.arkadiusz.iot_rule_engine.engine.condition.WindowSpec;
import com.pajor.arkadiusz.iot_rule_engine.event.RulesReloadedEvent;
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
     * Rules and the windows they need (sliding windows for aggregation, correlation windows),
     * published together so that an evaluator never sees rules from one reload and windows
     * from another.
     */
    public record Snapshot(List<CompiledRule> rules, Set<WindowSpec> windows, Set<MatchSpec> matchWindows) {

        /** true if some rule needs a window (aggregation or correlation) */
        public boolean usesEventTime() {
            return !windows.isEmpty() || !matchWindows.isEmpty();
        }
    }

    private final RuleRepository ruleRepository;
    private final ConditionParser conditionParser;
    private final ApplicationEventPublisher eventPublisher;
    private volatile Snapshot snapshot = new Snapshot(List.of(), Set.of(), Set.of());

    public RuleCache(RuleRepository ruleRepository, ConditionParser conditionParser,
                     ApplicationEventPublisher eventPublisher) {
        this.ruleRepository = ruleRepository;
        this.conditionParser = conditionParser;
        this.eventPublisher = eventPublisher;
    }

    /** Parses the active rules and collects the windows they need; called at startup and after a rule change. */
    @PostConstruct
    public void reload(){
        List<CompiledRule> rules = ruleRepository.findByActiveTrue().stream()
                .map(rule -> new CompiledRule(rule, conditionParser.parse(rule.getConditionJson())))
                .toList();

        Set<WindowSpec> windows = new HashSet<>();
        Set<MatchSpec> matchWindows = new HashSet<>();
        for (CompiledRule compiled : rules) {
            compiled.condition().collectWindows(windows);
            compiled.condition().collectMatchWindows(matchWindows);
        }
        this.snapshot = new Snapshot(rules, Set.copyOf(windows), Set.copyOf(matchWindows));

        eventPublisher.publishEvent(new RulesReloadedEvent());
    }

    public Snapshot getSnapshot() {
        return snapshot;
    }
}
