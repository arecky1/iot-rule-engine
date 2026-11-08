package engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import support.Engines;
import support.EventSource;
import support.Workloads;
import support.Workloads.Workload;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the custom engine and Drools (executable model, the configuration that is
 * benchmarked) trigger exactly the same rules after every event, on the workloads of
 * FilteringBenchmark, CorrelationBenchmark and AggregationBenchmark, including the events that
 * fill the windows before measuring. By default a subset is checked; -Dequivalence.full=true
 * checks every benchmarked configuration (takes long).
 */
class ScenarioEquivalenceTest {

    private static final boolean FULL = Boolean.getBoolean("equivalence.full");
    private static final int COMPARED_EVENTS = 20_000;

    static Stream<Arguments> configurations() {
        List<Arguments> cases = new ArrayList<>();
        for (int rules : FULL ? List.of(10, 100, 1000, 5000) : List.of(100, 1000)) {
            for (double selectivity : List.of(0.01, 0.1)) {
                add(cases, () -> Workloads.filtering(rules, selectivity));
            }
        }
        for (int rules : FULL ? List.of(100, 1000, 5000) : List.of(100)) {
            for (int conditions : List.of(2, 5)) {
                add(cases, () -> Workloads.correlation(rules, conditions, 30, 100));
            }
        }
        for (int rules : FULL ? List.of(10, 100, 1000, 5000) : List.of(100)) {
            add(cases, () -> Workloads.aggregation(rules, 60, 1000));
        }
        return cases.stream();
    }

    private static void add(List<Arguments> cases, Supplier<Workload> workload) {
        cases.add(Arguments.of(workload.get().description(), workload));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("configurations")
    void bothEnginesTriggerTheSameRules(String description, Supplier<Workload> supplier) {
        Workload workload = supplier.get();
        RuleEvaluator custom = Engines.create(Engines.CUSTOM, workload.rules());
        RuleEvaluator drools = Engines.create(Engines.DROOLS_EXEC, workload.rules());
        EventSource events = workload.events().get();

        long total = workload.prefillEvents() + COMPARED_EVENTS;
        long triggered = 0;
        for (long i = 0; i < total; i++) {
            SensorEventDto event = events.next();
            Set<Long> expected = ids(custom.evaluate(event));
            Set<Long> actual = ids(drools.evaluate(event));
            if (!expected.equals(actual)) {
                throw new AssertionError(mismatch(description, i, event, expected, actual, workload.rules()));
            }
            triggered += expected.size();
        }
        assertTrue(triggered > 0, description + ": no rule was triggered, the test proves nothing");
    }

    private static Set<Long> ids(List<Rule> rules) {
        return rules.stream().map(Rule::getId).collect(Collectors.toCollection(TreeSet::new));
    }

    private static String mismatch(String description, long index, SensorEventDto event, Set<Long> expected,
                                   Set<Long> actual, List<Rule> rules) {
        Set<Long> differing = new TreeSet<>(expected);
        differing.addAll(actual);
        Set<Long> common = new TreeSet<>(expected);
        common.retainAll(actual);
        differing.removeAll(common);
        Map<Long, String> conditions = rules.stream().collect(Collectors.toMap(Rule::getId, Rule::getConditionJson));
        StringBuilder message = new StringBuilder(description + ": mismatch at event #" + index + " ("
                + event.getType() + " = " + event.getValue() + " at " + event.getTimestamp()
                + ")\ncustom=" + expected + "\ndrools=" + actual + "\n");
        differing.stream().limit(10).forEach(id ->
                message.append("rule ").append(id).append(": ").append(conditions.get(id)).append("\n"));
        return message.toString();
    }
}
