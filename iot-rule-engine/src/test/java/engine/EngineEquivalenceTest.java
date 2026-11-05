package engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.CustomRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.SensorState;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DrlGenerator;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DroolsRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import com.pajor.arkadiusz.iot_rule_engine.support.RuleGenerator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies that the custom evaluator and the Drools evaluator trigger exactly the same
 * rules after every event. Rules and events are generated exactly as in EngineBenchmark
 * (same generator, seeds, pool size and draw order), so the test covers the same data
 * that the benchmark measures.
 */
class EngineEquivalenceTest {

    private static final long RULE_SEED = 42;
    private static final long EVENT_SEED = 7;
    private static final int EVENT_POOL_SIZE = 10_000;
    private static final String[] TYPES = {"TEMPERATURE", "HUMIDITY", "MOTION", "LIGHT"};

    private static final int POOL_PASSES = 2;

    @ParameterizedTest(name = "{0} rules")
    @ValueSource(ints = {10, 50, 100, 500, 1000})
    void bothEnginesTriggerTheSameRules(int ruleCount) {
        JsonMapper mapper = JsonMapper.builder().build();

        List<Rule> rules = new RuleGenerator(RULE_SEED).generate(ruleCount);
        Map<Long, String> conditionById = rules.stream()
                .collect(Collectors.toMap(Rule::getId, Rule::getConditionJson));

        RuleRepository repository = mock(RuleRepository.class);
        when(repository.findByActiveTrue()).thenReturn(rules);

        RuleCache cache = new RuleCache(repository, new ConditionParser(mapper),
                mock(ApplicationEventPublisher.class));
        cache.reload();

        CustomRuleEvaluator custom = new CustomRuleEvaluator(cache, new SensorState());
        DroolsRuleEvaluator drools = new DroolsRuleEvaluator(cache, new DrlGenerator(mapper));
        drools.rebuild();

        SensorEventDto[] pool = createEventPool();

        for (int i = 0; i < EVENT_POOL_SIZE * POOL_PASSES; i++) {
            SensorEventDto event = pool[i % EVENT_POOL_SIZE];

            Set<Long> expected = ids(custom.evaluate(event));
            Set<Long> actual = ids(drools.evaluate(event));

            if (!expected.equals(actual)) {
                throw new AssertionError(
                        mismatchMessage(i, event, expected, actual, conditionById));
            }
        }
    }

    private SensorEventDto[] createEventPool() {
        Random random = new Random(EVENT_SEED);
        SensorEventDto[] pool = new SensorEventDto[EVENT_POOL_SIZE];
        for (int i = 0; i < EVENT_POOL_SIZE; i++) {
            pool[i] = new SensorEventDto("bench-sensor", TYPES[random.nextInt(TYPES.length)],
                    (double) random.nextInt(41), LocalDateTime.now());
        }
        return pool;
    }

    private Set<Long> ids(List<Rule> rules) {
        return rules.stream().map(Rule::getId).collect(Collectors.toCollection(TreeSet::new));
    }

    private String mismatchMessage(int index, SensorEventDto event, Set<Long> expected,
                                   Set<Long> actual, Map<Long, String> conditionById) {
        Set<Long> differing = new TreeSet<>(expected);
        differing.addAll(actual);
        Set<Long> common = new TreeSet<>(expected);
        common.retainAll(actual);
        differing.removeAll(common);

        StringBuilder message = new StringBuilder("Mismatch at event #" + index
                + " (" + event.getType() + " = " + event.getValue() + ")\n"
                + "custom=" + expected + "\n"
                + "drools=" + actual + "\n");
        differing.forEach(id -> message.append("rule ").append(id).append(": ")
                .append(conditionById.get(id)).append("\n"));
        return message.toString();
    }
}