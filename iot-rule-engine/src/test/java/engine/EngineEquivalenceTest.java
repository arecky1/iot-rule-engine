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
import support.BenchmarkData;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies that the custom evaluator and the Drools evaluator trigger exactly the same rules
 * after every event, for the same rule sets and event pools that EngineBenchmark measures
 */
class EngineEquivalenceTest {

    private static final int POOL_PASSES = 2;

    static Stream<Arguments> configurations() {
        return Stream.of(10, 50, 100, 500, 1000)
                .flatMap(rules -> Stream.of(40, 10_000).map(range -> Arguments.of(rules, range)));
    }

    @ParameterizedTest(name = "{0} rules, values 0-{1}")
    @MethodSource("configurations")
    void bothEnginesTriggerTheSameRules(int ruleCount, int valueRange) {
        JsonMapper mapper = JsonMapper.builder().build();

        List<Rule> rules = BenchmarkData.rules(ruleCount, valueRange);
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

        SensorEventDto[] pool = BenchmarkData.events(valueRange);
        long totalTriggered = 0;

        for (int i = 0; i < pool.length * POOL_PASSES; i++) {
            SensorEventDto event = pool[i % pool.length];

            Set<Long> expected = ids(custom.evaluate(event));
            Set<Long> actual = ids(drools.evaluate(event));
            totalTriggered += expected.size();

            if (!expected.equals(actual)) {
                throw new AssertionError(mismatchMessage(i, event, expected, actual, conditionById));
            }
        }

        assertTrue(totalTriggered > 0, "No rule was triggered, the test proves nothing");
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