package support;

import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/**
 * Retained heap of one engine for one benchmark configuration after its windows were filled
 * (JMH -prof gc reports only the allocation rate). Run one configuration per JVM, so the
 * measurements do not affect each other:
 * <pre>
 * java -Xms4g -Xmx4g -cp ... support.ScenarioMemory &lt;csv&gt; &lt;engine&gt; filtering   &lt;rules&gt; &lt;selectivity&gt;
 *                                                     correlation &lt;rules&gt; &lt;conditions&gt;
 *                                                     aggregation &lt;rules&gt; -
 * </pre>
 * Appends "scenario;engine;ruleCount;parameter;retainedMiB" (or "...;OOM") to the CSV file. The
 * value includes the compiled rules (in Drools the knowledge base), not only the window state.
 */
public final class ScenarioMemory {

    private ScenarioMemory() {
    }

    public static void main(String[] args) throws Exception {
        Path target = Path.of(args[0]);
        String engine = args[1];
        String scenario = args[2];
        int ruleCount = Integer.parseInt(args[3]);
        String parameter = args.length > 4 ? args[4] : "-";

        String result;
        try {
            long baseline = usedHeapAfterGc();
            Workloads.Workload workload = switch (scenario) {
                case "filtering" -> Workloads.filtering(ruleCount, Double.parseDouble(parameter));
                case "correlation" -> Workloads.correlation(ruleCount, Integer.parseInt(parameter), 30, 100);
                case "aggregation" -> Workloads.aggregation(ruleCount, 60, 1000);
                default -> throw new IllegalArgumentException("Unknown scenario: " + scenario);
            };
            RuleEvaluator evaluator = Engines.create(engine, workload.rules());
            EventSource events = workload.events().get();
            for (long i = 0; i < Math.max(workload.prefillEvents(), 10_000); i++) {
                evaluator.evaluate(events.next());
            }
            long retained = usedHeapAfterGc() - baseline;
            result = String.format(Locale.ROOT, "%.1f", retained / 1024.0 / 1024.0);
            if (evaluator.hashCode() == 0 && events.hashCode() == 0) {
                System.out.println(); // keeps both reachable until after the measurement
            }
        } catch (OutOfMemoryError e) {
            result = "OOM";
        }

        String line = String.join(";", scenario, engine, String.valueOf(ruleCount), parameter, result);
        System.out.println(line);
        if (target.toAbsolutePath().getParent() != null) {
            Files.createDirectories(target.toAbsolutePath().getParent());
        }
        if (!Files.exists(target)) {
            Files.writeString(target, "scenario;engine;ruleCount;parameter;retainedMiB\n");
        }
        Files.writeString(target, line + "\n", StandardOpenOption.APPEND);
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
