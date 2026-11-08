package engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import support.BenchmarkData;
import support.Engines;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the custom evaluator and every Drools configuration trigger exactly the same rules
 * after every event, for the same rule sets and event pools that EngineBenchmark measures
 */
class EngineEquivalenceTest {

    private static final int POOL_PASSES = 2;

    /**
     * -Dequivalence.full=true adds the 2000 and 5000 rule sets measured by EngineBenchmark
     * (several minutes); without it the test covers up to 1000 rules and stays fast enough
     * for every build.
     */
    private static final boolean FULL = Boolean.getBoolean("equivalence.full");

    static Stream<Arguments> configurations() {
        List<Integer> ruleCounts = FULL
                ? List.of(10, 50, 100, 500, 1000, 2000, 5000)
                : List.of(10, 50, 100, 500, 1000);
        return Stream.of(Engines.DROOLS, Engines.DROOLS_EXEC)
                .flatMap(drools -> ruleCounts.stream()
                        .flatMap(rules -> Stream.of(40, 10_000).map(range -> Arguments.of(drools, rules, range))));
    }

    @ParameterizedTest(name = "custom vs {0}, {1} rules, values 0-{2}")
    @MethodSource("configurations")
    void bothEnginesTriggerTheSameRules(String droolsEngine, int ruleCount, int valueRange) {

        List<Rule> rules = BenchmarkData.rules(ruleCount, valueRange);
        Map<Long, String> conditionById = rules.stream()
                .collect(Collectors.toMap(Rule::getId, Rule::getConditionJson));

        RuleEvaluator custom = Engines.create(Engines.CUSTOM, rules);
        RuleEvaluator drools = Engines.create(droolsEngine, rules);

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