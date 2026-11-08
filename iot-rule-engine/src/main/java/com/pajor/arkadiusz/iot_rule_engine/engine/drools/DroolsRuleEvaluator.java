package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.EventTime;
import com.pajor.arkadiusz.iot_rule_engine.engine.MatchSpec;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.RulesReloadedEvent;
import com.pajor.arkadiusz.iot_rule_engine.engine.WindowSpec;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import jakarta.annotation.PostConstruct;
import org.drools.model.codegen.ExecutableModelProject;
import org.kie.api.KieBase;
import org.kie.api.KieServices;
import org.kie.api.conf.EventProcessingOption;
import org.kie.api.conf.KieBaseOption;
import org.kie.api.io.ResourceType;
import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.KieSessionConfiguration;
import org.kie.api.runtime.conf.ClockTypeOption;
import org.kie.api.runtime.rule.FactHandle;
import org.kie.api.time.SessionPseudoClock;
import org.kie.internal.conf.ShareBetaNodesOption;
import org.kie.internal.utils.KieHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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

    /** set when some rule uses a window (aggregation or correlation): STREAM mode with a pseudo clock driven by event time */
    private SessionPseudoClock pseudoClock;
    private Set<String> measuredTypes = Set.of();
    private long clockMillis = Long.MIN_VALUE;

    private final WindowStrategy windowStrategy;
    private final DroolsCompiler compiler;

    public DroolsRuleEvaluator(RuleCache ruleCache, DrlGenerator drlGenerator) {
        this(ruleCache, drlGenerator, WindowStrategy.SHARED, DroolsCompiler.MVEL);
    }

    @Autowired
    public DroolsRuleEvaluator(RuleCache ruleCache, DrlGenerator drlGenerator,
                               @Value("${rules.drools.window-strategy:SHARED}") WindowStrategy windowStrategy,
                               @Value("${rules.drools.compiler:MVEL}") DroolsCompiler compiler) {
        this.ruleCache = ruleCache;
        this.drlGenerator = drlGenerator;
        this.windowStrategy = windowStrategy;
        this.compiler = compiler;
    }

    @PostConstruct
    public synchronized void rebuild(){
        RuleCache.Snapshot snapshot = ruleCache.getSnapshot();
        List<Rule> rules = snapshot.rules().stream()
                .map(RuleCache.CompiledRule::rule)
                .toList();
        boolean windowed = snapshot.usesEventTime();

        String drl = drlGenerator.generate(rules, windowStrategy);
        log.debug("Generated DRL:\n{}", drl);

        KieHelper helper = new KieHelper();
        helper.addContent(drl, ResourceType.DRL);
        // PER_RULE only: beta node sharing is switched off, because with shared accumulate nodes
        // Drools 9.44 throws a NullPointerException in PhreakAccumulateNode.addMatch once many
        // rules contain identical window accumulations (reproduced by AggregationEquivalenceTest
        // with 500 rules). SHARED has one accumulation per distinct window, so it keeps the
        // default configuration, the same as rule sets without windows.
        List<KieBaseOption> options = new ArrayList<>();
        if (windowed) {
            options.add(EventProcessingOption.STREAM);
            if (windowStrategy == WindowStrategy.PER_RULE) {
                options.add(ShareBetaNodesOption.NO);
            }
        }
        KieBaseOption[] optionArray = options.toArray(KieBaseOption[]::new);
        KieBase kieBase = compiler == DroolsCompiler.EXECUTABLE_MODEL
                ? helper.build(ExecutableModelProject.class, optionArray)
                : helper.build(optionArray);

        KieSession newSession;
        SessionPseudoClock newClock = null;
        if (windowed) {
            // windows run on event time, so the session clock is moved by event timestamps
            KieSessionConfiguration configuration = KieServices.Factory.get().newKieSessionConfiguration();
            configuration.setOption(ClockTypeOption.PSEUDO);
            newSession = kieBase.newKieSession(configuration, null);
            newClock = newSession.getSessionClock();
            if (clockMillis != Long.MIN_VALUE) {
                newClock.advanceTime(clockMillis - newClock.getCurrentTime(), TimeUnit.MILLISECONDS);
            }
        } else {
            newSession = kieBase.newKieSession();
        }
        newSession.setGlobal("triggered", triggered);

        // latest values are carried over; windows start empty, the same as in the custom engine
        handles.clear();
        for(SensorReading reading : readings.values()) {
            handles.put(reading.getType(), newSession.insert(reading));
        }
        if (windowed && windowStrategy == WindowStrategy.SHARED) {
            for (WindowSpec spec : snapshot.windows()) {
                newSession.insert(new WindowAverage(spec.sensorType(), spec.lengthMillis() / 1000));
            }
        }
        // matches that exist before any new event (carried-over latest values, initial window
        // results) are not caused by an event, so they are fired here and discarded; otherwise
        // the next event would report them, which the custom engine does not do
        newSession.fireAllRules();
        triggered.clear();

        if (session != null) {
            session.dispose();
        }
        session = newSession;
        pseudoClock = newClock;
        measuredTypes = Stream.concat(
                        snapshot.windows().stream().map(WindowSpec::sensorType),
                        snapshot.matchWindows().stream().map(MatchSpec::sensorType))
                .collect(Collectors.toUnmodifiableSet());
        rulesById = rules.stream().collect(Collectors.toMap(Rule::getId, r -> r));
    }

    @EventListener
    public void onRulesReloaded(RulesReloadedEvent event){
        rebuild();
    }

    @Override
    public synchronized List<Rule> evaluate(SensorEventDto event){
        if (pseudoClock != null) {
            insertMeasurement(event);
        }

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

    /**
     * Moves the pseudo clock to the event time (never backwards), which expires readings that
     * left their windows, and inserts the reading as an event if some window (aggregation or
     * correlation) uses its type.
     */
    private void insertMeasurement(SensorEventDto event) {
        long timestamp = Math.max(clockMillis, EventTime.toMillis(event.getTimestamp()));
        clockMillis = timestamp;
        long delta = timestamp - pseudoClock.getCurrentTime();
        if (delta > 0) {
            pseudoClock.advanceTime(delta, TimeUnit.MILLISECONDS);
        }
        if (measuredTypes.contains(event.getType())) {
            session.insert(new SensorMeasurement(event.getType(), event.getValue(), timestamp));
        }
    }
}
