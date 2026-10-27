package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.RulesReloadedEvent;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import jakarta.annotation.PostConstruct;
import org.kie.api.KieBase;
import org.kie.api.io.ResourceType;
import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.rule.FactHandle;
import org.kie.internal.utils.KieHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(name = "rules.engine", havingValue = "drools")
public class DroolsRuleEvaluator implements RuleEvaluator {

    private static final Logger log = LoggerFactory.getLogger(DroolsRuleEvaluator.class);

    private final RuleCache ruleCache;
    private final DrlGenerator drlGenerator;

    private final Map<String, SensorReading> readings = new HashMap<>();
    private final Map<String, FactHandle> handles = new HashMap<>();
    private final Set<Long> triggered = new LinkedHashSet<>();

    private KieSession session;
    private Map<Long, Rule> rulesById = Map.of();

    public DroolsRuleEvaluator(RuleCache ruleCache, DrlGenerator drlGenerator) {
        this.ruleCache = ruleCache;
        this.drlGenerator = drlGenerator;
    }

    @PostConstruct
    public synchronized void rebuild(){
        List<Rule> rules = ruleCache.getCompiledRules().stream()
                .map(RuleCache.CompiledRule::rule)
                .toList();

        String drl = drlGenerator.generate(rules);
        log.info("Generated DRL:\n{}", drl);

        KieHelper helper = new KieHelper();
        helper.addContent(drl, ResourceType.DRL);
        KieBase kieBase = helper.build();

        KieSession newSession = kieBase.newKieSession();
        newSession.setGlobal("triggered", triggered);

        handles.clear();
        for(SensorReading reading : readings.values()) {
            handles.put(reading.getType(), newSession.insert(reading));
        }

        if (session != null) {
            session.dispose();
        }
        session = newSession;
        rulesById = rules.stream().collect(Collectors.toMap(Rule::getId, r -> r));
    }

    @EventListener
    public void onRulesReloaded(RulesReloadedEvent event){
        rebuild();
    }

    @Override
    public synchronized  List<Rule> evaluate(SensorEventDto event){
        SensorReading reading = readings.get(event.getType());
        if(reading == null){
            reading = new SensorReading(event.getType(), event.getValue());
            readings.put(event.getType(), reading);
            handles.put(event.getType(), session.insert(reading));
        }else{
            reading.setValue(event.getValue());
            session.update(handles.get(event.getType()), reading);
        }

        triggered.clear();
        session.fireAllRules();

        List<Rule> result = new ArrayList<>();
        for(Long id : triggered){
            Rule rule = rulesById.get(id);
            if(rule != null){
                result.add(rule);
            }
        }
        return result;
    }
}
