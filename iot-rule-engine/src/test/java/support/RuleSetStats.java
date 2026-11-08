package support;

import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * How many rules an event triggers in every benchmarked configuration (the achieved selectivity,
 * which the results depend on), counted with the custom engine over 10 000 events after the
 * windows were filled. Both engines trigger the same rules (ScenarioEquivalenceTest).
 * Output: scenario;ruleCount;parameter;triggeredPerEvent;triggeredSharePct
 */
public final class RuleSetStats {

    private static final int EVENTS = 10_000;

    private RuleSetStats() {
    }

    public static void main(String[] args) throws Exception {
        Path target = Path.of(args.length > 0 ? args[0] : "results/rule-set-stats.csv");
        StringBuilder csv = new StringBuilder("scenario;ruleCount;parameter;triggeredPerEvent;triggeredSharePct\n");

        for (int rules : List.of(10, 100, 1000, 5000)) {
            for (double selectivity : List.of(0.01, 0.1)) {
                append(csv, "filtering", rules, String.valueOf(selectivity), Workloads.filtering(rules, selectivity));
            }
        }
        for (int rules : List.of(100, 1000, 5000)) {
            for (int conditions : List.of(2, 5)) {
                append(csv, "correlation", rules, String.valueOf(conditions),
                        Workloads.correlation(rules, conditions, 30, 100));
            }
        }
        for (int rules : List.of(10, 100, 1000, 5000)) {
            append(csv, "aggregation", rules, "-", Workloads.aggregation(rules, 60, 1000));
        }

        Files.createDirectories(target.toAbsolutePath().getParent());
        Files.writeString(target, csv.toString());
        System.out.println(csv);
        System.out.println("Saved to " + target);
    }

    private static void append(StringBuilder csv, String scenario, int rules, String parameter,
                               Workloads.Workload workload) {
        RuleEvaluator evaluator = Engines.create(Engines.CUSTOM, workload.rules());
        EventSource events = workload.events().get();
        for (long i = 0; i < workload.prefillEvents(); i++) {
            evaluator.evaluate(events.next());
        }
        long triggered = 0;
        for (int i = 0; i < EVENTS; i++) {
            triggered += evaluator.evaluate(events.next()).size();
        }
        double perEvent = (double) triggered / EVENTS;
        csv.append(String.format(Locale.ROOT, "%s;%d;%s;%.2f;%.2f%n",
                scenario, rules, parameter, perEvent, 100.0 * perEvent / rules));
    }
}
