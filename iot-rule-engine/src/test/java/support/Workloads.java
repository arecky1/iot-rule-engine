package support;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Workloads of the three benchmark scenarios: filtering, correlation and aggregation.
 * Benchmarks, equivalence tests, the memory tool and RuleSetStats all build their rules and
 * events here, so the tests check exactly what is measured. Everything is deterministic
 * (fixed seeds).
 */
public final class Workloads {

    /** filtering and correlation: values 0..10 000 give thresholds fine enough for 1 % */
    public static final int FINE_RANGE = 10_000;
    /** aggregation: values 0..40, as in the earlier benchmarks */
    public static final int AGGREGATION_RANGE = 40;

    private static final String[] TYPES = RuleGenerator.TYPES;

    private Workloads() {
    }

    /**
     * Rules and events of one benchmark configuration.
     *
     * @param prefillEvents events to process before measuring, so that windows are full
     */
    public record Workload(String description, List<Rule> rules, Supplier<EventSource> events, long prefillEvents) {
    }

    /**
     * Filtering: rules with one condition each ("value &gt; t" or "value &lt; t" on a random sensor
     * type). Thresholds are chosen so that an event of the rule's sensor type satisfies the rule
     * with probability about {@code selectivity}; each threshold is jittered by +-10 % of that
     * probability, so that rules do not collapse into identical conditions. Values are uniform on
     * 0..10 000 and the four sensor types are equally frequent, so about selectivity / 4 of all
     * rules are triggered by an event.
     */
    public static Workload filtering(int ruleCount, double selectivity) {
        Random random = new Random(BenchmarkData.RULE_SEED);
        List<Rule> rules = new ArrayList<>();
        for (int id = 1; id <= ruleCount; id++) {
            String type = TYPES[random.nextInt(TYPES.length)];
            rules.add(rule(id, thresholdLeaf(random, type, selectivity, "")));
        }
        SensorEventDto[] pool = BenchmarkData.events(FINE_RANGE);
        return new Workload(String.format(Locale.ROOT, "filtering, %d rules, selectivity %.2f", ruleCount, selectivity),
                rules, () -> EventSource.cycling(pool), 0);
    }

    /**
     * Correlation in time: AND of {@code conditions} conditions "some reading of type X satisfied
     * the comparison within the last {@code withinSeconds} s" on random sensor types. A window
     * holds about rate x withinSeconds / 4 readings of a type, and each threshold is set so that
     * a condition holds about half of the time, so a rule with n conditions holds about 0.5^n of
     * the time.
     */
    public static Workload correlation(int ruleCount, int conditions, int withinSeconds, int eventsPerSecond) {
        Random random = new Random(BenchmarkData.RULE_SEED);
        double perWindow = (double) eventsPerSecond * withinSeconds / TYPES.length;
        double perReading = 1 - Math.pow(0.5, 1 / perWindow); // P(some match in the window) = 0.5
        List<Rule> rules = new ArrayList<>();
        for (int id = 1; id <= ruleCount; id++) {
            List<String> leaves = new ArrayList<>();
            for (int c = 0; c < conditions; c++) {
                String type = TYPES[random.nextInt(TYPES.length)];
                leaves.add(thresholdLeaf(random, type, perReading, ",\"withinSeconds\":" + withinSeconds));
            }
            rules.add(rule(id, "{\"type\":\"AND\",\"conditions\":[" + String.join(",", leaves) + "]}"));
        }
        return new Workload(String.format(Locale.ROOT, "correlation, %d rules, %d conditions within %d s",
                ruleCount, conditions, withinSeconds),
                rules, () -> BenchmarkData.timedEvents(FINE_RANGE, eventsPerSecond),
                (long) (withinSeconds + 1) * eventsPerSecond);
    }

    /**
     * Aggregation: the random rule trees of the earlier benchmark with half of the condition
     * leaves replaced by averages over a sliding window, and events at a constant event-time
     * rate (a window holds about rate x windowSeconds / 4 readings of a type).
     */
    public static Workload aggregation(int ruleCount, int windowSeconds, int eventsPerSecond) {
        List<Rule> rules = BenchmarkData.aggregationRules(ruleCount, AGGREGATION_RANGE, 0.5, windowSeconds);
        return new Workload(String.format(Locale.ROOT, "aggregation, %d rules, AVG over %d s, %d events/s",
                ruleCount, windowSeconds, eventsPerSecond),
                rules, () -> BenchmarkData.timedEvents(AGGREGATION_RANGE, eventsPerSecond),
                (long) (windowSeconds + 1) * eventsPerSecond);
    }

    /** "value &gt; t" or "value &lt; t" that a uniform value on 0..10 000 satisfies with about probability p. */
    private static String thresholdLeaf(Random random, String type, double probability, String extra) {
        boolean greater = random.nextBoolean();
        double p = probability * (1 + (random.nextDouble() * 2 - 1) * 0.1);
        // value > t holds for (R - t) of the R + 1 values; value < t for t of them
        double threshold = greater ? FINE_RANGE * (1 - p) : FINE_RANGE * p;
        return String.format(Locale.ROOT, "{\"type\":\"%s\"%s,\"operator\":\"%s\",\"value\":%.4f}",
                type, extra, greater ? "GREATER_THAN" : "LESS_THAN", threshold);
    }

    private static Rule rule(long id, String condition) {
        return Rule.builder().id(id).name("rule-" + id).conditionJson(condition).action("ACTION").active(true).build();
    }
}
