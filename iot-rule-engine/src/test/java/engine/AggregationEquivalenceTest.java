package engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import support.BenchmarkData;
import support.Engines;
import support.EventStream;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Same check as EngineEquivalenceTest, for rule sets in which part of the leaves are averages
 * over sliding windows (10 s and 60 s), for every Drools configuration. Events are spaced by a fixed event-time interval:
 * 50 ms gives full windows, 5 s gives windows that often run empty, so that adding readings,
 * expiring readings and empty windows are all exercised.
 */
class AggregationEquivalenceTest {

    private static final int VALUE_RANGE = 40;
    private static final double AGGREGATE_SHARE = 0.4;
    private static final int[] WINDOWS = {10, 60};
    private static final int EVENTS = 20_000;

    /**
     * -Dequivalence.full=true adds the 1000, 2000 and 5000 rule sets measured by
     * AggregationBenchmark (several minutes); without it the test covers up to 500 rules.
     */
    private static final boolean FULL = Boolean.getBoolean("equivalence.full");

    static Stream<Arguments> configurations() {
        List<Integer> ruleCounts = FULL
                ? List.of(10, 100, 500, 1000, 2000, 5000)
                : List.of(10, 100, 500);
        return Stream.of(Engines.DROOLS, Engines.DROOLS_EXEC, Engines.DROOLS_PER_RULE)
                .flatMap(drools -> ruleCounts.stream()
                        // drools-per-rule is benchmarked only on request and is very slow above 500 rules
                        .filter(rules -> !drools.equals(Engines.DROOLS_PER_RULE) || rules <= 500)
                        .flatMap(rules -> Stream.of(0.2, 1.0, 20.0)
                                .map(rate -> Arguments.of(drools, rules, rate))));
    }

    @ParameterizedTest(name = "custom vs {0}, {1} rules, {2} events/s")
    @MethodSource("configurations")
    void bothEnginesTriggerTheSameRules(String droolsEngine, int ruleCount, double eventsPerSecond) {
        List<Rule> rules = BenchmarkData.aggregationRules(ruleCount, VALUE_RANGE, AGGREGATE_SHARE, WINDOWS);
        Set<Long> aggregateRuleIds = rules.stream()
                .filter(rule -> rule.getConditionJson().contains("\"aggregate\""))
                .map(Rule::getId)
                .collect(Collectors.toSet());

        RuleEvaluator custom = Engines.create(Engines.CUSTOM, rules);
        RuleEvaluator drools = Engines.create(droolsEngine, rules);

        EventStream stream = BenchmarkData.timedEvents(VALUE_RANGE, eventsPerSecond);
        long aggregateTriggers = 0;
        for (int i = 0; i < EVENTS; i++) {
            SensorEventDto event = stream.next();
            Set<Long> expected = ids(custom.evaluate(event));
            Set<Long> actual = ids(drools.evaluate(event));
            if (!expected.equals(actual)) {
                throw new AssertionError(mismatch(i, event, expected, actual, rules));
            }
            aggregateTriggers += expected.stream().filter(aggregateRuleIds::contains).count();
        }

        assertTrue(!aggregateRuleIds.isEmpty(), "Rule set has no aggregation, the test proves nothing");
        assertTrue(aggregateTriggers > 0, "No aggregation rule was triggered, the test proves nothing");
    }

    private static Set<Long> ids(List<Rule> rules) {
        return rules.stream().map(Rule::getId).collect(Collectors.toCollection(TreeSet::new));
    }

    private static String mismatch(int index, SensorEventDto event, Set<Long> expected, Set<Long> actual,
                                   List<Rule> rules) {
        Set<Long> differing = new TreeSet<>(expected);
        differing.addAll(actual);
        Set<Long> common = new TreeSet<>(expected);
        common.retainAll(actual);
        differing.removeAll(common);
        Map<Long, String> conditions = rules.stream().collect(Collectors.toMap(Rule::getId, Rule::getConditionJson));

        StringBuilder message = new StringBuilder("Mismatch at event #" + index + " (" + event.getType()
                + " = " + event.getValue() + " at " + event.getTimestamp() + ")\n"
                + "custom=" + expected + "\ndrools=" + actual + "\n");
        differing.forEach(id -> message.append("rule ").append(id).append(": ").append(conditions.get(id)).append("\n"));
        return message.toString();
    }
}
