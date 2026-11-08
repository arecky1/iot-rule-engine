package support;

import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Retained heap of one engine after its windows were filled (JMH -prof gc reports only the
 * allocation rate). One configuration per JVM run, so the measurements do not affect each other:
 * java -Xmx1g -cp ... support.AggregationMemory custom|drools|drools-exec|drools-per-rule 100 1000 [results/agg/memory.csv]
 * Appends "engine;ruleCount;eventsPerSecond;windowSeconds;retainedMiB" to the CSV file, or
 * "...;OOM" when the engine does not fit into the heap.
 */
public final class AggregationMemory {

    private static final int VALUE_RANGE = 40;
    private static final int WINDOW_SECONDS = 60;
    private static final double AGGREGATE_SHARE = 0.5;

    private AggregationMemory() {
    }

    public static void main(String[] args) throws Exception {
        String engine = args[0];
        int ruleCount = Integer.parseInt(args[1]);
        int eventsPerSecond = Integer.parseInt(args[2]);
        Path target = Path.of(args.length > 3 ? args[3] : "results/agg/memory.csv");

        String result;
        try {
            long baseline = usedHeapAfterGc();
            RuleEvaluator evaluator = engine(engine, ruleCount);
            EventStream stream = BenchmarkData.timedEvents(VALUE_RANGE, eventsPerSecond);
            long events = (long) (WINDOW_SECONDS + 1) * eventsPerSecond;
            for (long i = 0; i < events; i++) {
                evaluator.evaluate(stream.next());
            }
            long retained = usedHeapAfterGc() - baseline;
            result = String.format(Locale.ROOT, "%.1f", retained / 1024.0 / 1024.0);
            if (evaluator.hashCode() == 0) {
                System.out.println(); // keeps the evaluator reachable until after the measurement
            }
        } catch (OutOfMemoryError e) {
            result = "OOM";
        }

        String line = String.join(";", engine, String.valueOf(ruleCount), String.valueOf(eventsPerSecond),
                String.valueOf(WINDOW_SECONDS), result);
        System.out.println(line);
        if (target.toAbsolutePath().getParent() != null) {
            Files.createDirectories(target.toAbsolutePath().getParent());
        }
        if (!Files.exists(target)) {
            Files.writeString(target, "engine;ruleCount;eventsPerSecond;windowSeconds;retainedMiB\n");
        }
        Files.writeString(target, line + "\n", java.nio.file.StandardOpenOption.APPEND);
    }

    private static RuleEvaluator engine(String engine, int ruleCount) {
        List<Rule> rules = BenchmarkData.aggregationRules(ruleCount, VALUE_RANGE, AGGREGATE_SHARE, WINDOW_SECONDS);
        return Engines.create(engine, rules);
    }

    private static long usedHeapAfterGc() throws InterruptedException {
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(200);
        }
        return memory.getHeapMemoryUsage().getUsed();
    }
}
