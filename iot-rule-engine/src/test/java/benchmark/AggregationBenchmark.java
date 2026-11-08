package benchmark;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.openjdk.jmh.annotations.*;
import support.BenchmarkData;
import support.Engines;
import support.EventStream;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Cost of one evaluate call when rules average readings over a sliding time window.
 * <p>
 * eventsPerSecond is the event-time rate of the simulated stream, not the load put on the
 * engine: it decides how many readings a window holds (60 s x 1000 events/s / 4 sensor types
 * = 15 000 readings per type). Configurations in which an engine runs out of the heap (4 GB in run-benchmarks.sh)
 * end with OutOfMemoryError and are missing from the CSV; that is a result, not an error. The engines are measured at their maximum speed, as in
 * EngineBenchmark. Before measuring, the windows are filled with a full window length of
 * events, so the measurement covers the steady state in which every new reading also expires
 * an old one.
 */
@State(Scope.Thread)
@BenchmarkMode({Mode.AverageTime, Mode.SampleTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(2)
public class AggregationBenchmark {

    private static final int VALUE_RANGE = 40;

    /** engine names: see support.Engines; drools-per-rule only on request (-p engine=drools-per-rule), it is slow and runs out of memory in larger configurations */
    @Param({"custom", "drools", "drools-exec"})
    public String engine;

    @Param({"10", "100", "1000"})
    public int ruleCount;

    @Param({"10", "100", "1000"})
    public int eventsPerSecond;

    @Param({"60"})
    public int windowSeconds;

    /** probability that a condition leaf is a window average instead of a latest-value check */
    @Param({"0.5"})
    public double aggregateShare;

    private RuleEvaluator evaluator;
    private EventStream stream;

    @Setup(Level.Trial)
    public void setUp() {
        List<Rule> rules = BenchmarkData.aggregationRules(ruleCount, VALUE_RANGE, aggregateShare, windowSeconds);
        evaluator = Engines.create(engine, rules);

        stream = BenchmarkData.timedEvents(VALUE_RANGE, eventsPerSecond);
        long prefill = (long) (windowSeconds + 1) * eventsPerSecond;
        for (long i = 0; i < prefill; i++) {
            evaluator.evaluate(stream.next());
        }
    }

    @Benchmark
    public List<Rule> evaluate() {
        SensorEventDto event = stream.next();
        return evaluator.evaluate(event);
    }
}
