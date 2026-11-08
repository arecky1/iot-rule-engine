package spike;

import com.pajor.arkadiusz.iot_rule_engine.engine.drools.SensorReading;
import org.junit.jupiter.api.Test;
import org.kie.api.KieBase;
import org.kie.api.conf.EventProcessingOption;
import org.kie.api.io.ResourceType;
import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.rule.FactHandle;
import org.kie.internal.utils.KieHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Throw-away experiment (spike): can Drools compute "average of the last N readings > threshold",
 * and what does it cost? It prints a report and asserts nothing; paste the lines starting with SPIKE.
 * Semantics checked against a reference: after a TEMPERATURE event, rule i fires iff the window
 * holds N readings and their average is above threshold(i). HUMIDITY events must not fire anything.
 */
class DroolsWindowSpikeTest {

    private static final int TICKS = 3000;

    record Tick(String type, double value) {
    }

    record Result(int extra, int missed, String firstMismatch, long facts, double microsPerEvent,
                  int expectedFires) {
    }

    @Test
    void exploreWindowAggregation() {
        StringBuilder report = new StringBuilder();
        report.append("SPIKE scenario  engine   N  rules | expectedFires extra missed | facts at end | us/event | first mismatch\n");

        for (String scenario : List.of("random", "constant")) {
            List<Tick> ticks = scenario.equals("random") ? randomStream() : constantStream();
            for (int n : new int[]{5, 10}) {
                for (int rules : new int[]{1, 50}) {
                    List<Set<Long>> expected = expected(ticks, n, rules);
                    for (boolean nativeWindow : new boolean[]{true, false}) {
                        run(nativeWindow, n, rules, ticks, expected);                    // warm-up
                        Result r = run(nativeWindow, n, rules, ticks, expected);
                        report.append(String.format("SPIKE %-9s %-8s %2d %5d | %13d %5d %6d | %12d | %8.1f | %s%n",
                                scenario, nativeWindow ? "NATIVE" : "ADAPTER", n, rules,
                                r.expectedFires(), r.extra(), r.missed(), r.facts(),
                                r.microsPerEvent(), r.firstMismatch()));
                    }
                }
            }
        }
        System.out.println(report);
    }

    // ------------------------------------------------------------ data

    /** 2 of 3 events are TEMPERATURE, every third is HUMIDITY; integer values 0-40. */
    private static List<Tick> randomStream() {
        Random random = new Random(7);
        List<Tick> ticks = new ArrayList<>();
        for (int i = 0; i < TICKS; i++) {
            ticks.add(new Tick(i % 3 == 2 ? "HUMIDITY" : "TEMPERATURE", random.nextInt(41)));
        }
        return ticks;
    }

    /** Constant values: the window average never changes, which shows whether Drools re-fires. */
    private static List<Tick> constantStream() {
        List<Tick> ticks = new ArrayList<>();
        for (int i = 0; i < TICKS; i++) {
            boolean humidity = i % 3 == 2;
            ticks.add(new Tick(humidity ? "HUMIDITY" : "TEMPERATURE", humidity ? 10 : 30));
        }
        return ticks;
    }

    /** Rule 0 has threshold 20; the others spread over 0-40. */
    private static int threshold(int rule) {
        return (rule * 7 + 20) % 41;
    }

    // ------------------------------------------------------- reference

    private static List<Set<Long>> expected(List<Tick> ticks, int n, int rules) {
        List<Set<Long>> result = new ArrayList<>();
        Deque<Double> window = new ArrayDeque<>();
        for (Tick tick : ticks) {
            Set<Long> fired = new HashSet<>();
            if (tick.type().equals("TEMPERATURE")) {
                window.addLast(tick.value());
                if (window.size() > n) {
                    window.removeFirst();
                }
                if (window.size() == n) {
                    double avg = window.stream().mapToDouble(Double::doubleValue).sum() / n;
                    for (int i = 0; i < rules; i++) {
                        if (avg > threshold(i)) {
                            fired.add((long) i);
                        }
                    }
                }
            }
            result.add(fired);
        }
        return result;
    }

    // ------------------------------------------------------------ DRL

    private static String drl(boolean nativeWindow, int n, int rules) {
        StringBuilder drl = new StringBuilder("package spike;\n")
                .append("import com.pajor.arkadiusz.iot_rule_engine.engine.drools.SensorReading;\n")
                .append("global java.util.Set triggered;\n");
        if (nativeWindow) {
            drl.append("declare SensorReading\n    @role( event )\nend\n");
        }
        String window = nativeWindow ? " over window:length( " + n + " )" : "";
        for (int i = 0; i < rules; i++) {
            drl.append("rule \"agg_").append(i).append("\"\nwhen\n")
                    .append("    Number( intValue == ").append(n).append(" ) from accumulate(\n")
                    .append("        SensorReading( type == \"TEMPERATURE\" )").append(window)
                    .append(", count( 1 ) )\n")
                    .append("    Number( doubleValue > ").append(threshold(i)).append(".0 ) from accumulate(\n")
                    .append("        SensorReading( type == \"TEMPERATURE\", $v : value )").append(window)
                    .append(", average( $v ) )\n")
                    .append("then\n    triggered.add(").append(i).append("L);\nend\n");
        }
        return drl.toString();
    }

    // ------------------------------------------------------------ run

    private static Result run(boolean nativeWindow, int n, int rules, List<Tick> ticks,
                              List<Set<Long>> expected) {
        String drl = drl(nativeWindow, n, rules);
        KieBase base;
        try {
            KieHelper helper = new KieHelper().addContent(drl, ResourceType.DRL);
            base = nativeWindow ? helper.build(EventProcessingOption.STREAM) : helper.build();
        } catch (RuntimeException e) {
            throw new IllegalStateException("DRL does not compile:\n"
                    + drl.lines().limit(25).collect(Collectors.joining("\n")), e);
        }

        KieSession session = base.newKieSession();
        Set<Long> triggered = new HashSet<>();
        session.setGlobal("triggered", triggered);

        Map<String, Deque<FactHandle>> handles = new HashMap<>();
        List<Set<Long>> fired = new ArrayList<>(ticks.size());

        long start = System.nanoTime();
        for (Tick tick : ticks) {
            FactHandle handle = session.insert(new SensorReading(tick.type(), tick.value()));
            if (!nativeWindow) {
                // the adapter keeps the window: at most N facts per type stay in the session
                Deque<FactHandle> queue = handles.computeIfAbsent(tick.type(), k -> new ArrayDeque<>());
                queue.addLast(handle);
                if (queue.size() > n) {
                    session.delete(queue.removeFirst());
                }
            }
            triggered.clear();
            session.fireAllRules();
            fired.add(triggered.isEmpty() ? Set.of() : new HashSet<>(triggered));
        }
        long elapsed = System.nanoTime() - start;
        long facts = session.getFactCount();
        session.dispose();

        int extra = 0;
        int missed = 0;
        int expectedFires = 0;
        String first = "-";
        for (int i = 0; i < ticks.size(); i++) {
            Set<Long> exp = expected.get(i);
            Set<Long> act = fired.get(i);
            expectedFires += exp.size();
            if (!exp.equals(act)) {
                Set<Long> unexpected = new TreeSet<>(act);
                unexpected.removeAll(exp);
                Set<Long> notFired = new TreeSet<>(exp);
                notFired.removeAll(act);
                extra += unexpected.size();
                missed += notFired.size();
                if (first.equals("-")) {
                    first = "step " + i + " " + ticks.get(i) + " extra=" + unexpected + " missed=" + notFired;
                }
            }
        }
        return new Result(extra, missed, first, facts, elapsed / 1000.0 / ticks.size(), expectedFires);
    }
}