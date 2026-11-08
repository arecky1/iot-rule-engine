package benchmark;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.openjdk.jmh.annotations.*;
import support.Engines;
import support.EventSource;
import support.Workloads;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Aggregation: cost of one evaluate call when half of the condition leaves are averages over a
 * 60 s sliding window. See Workloads#aggregation.
 * <p>
 * eventsPerSecond is the event-time rate of the simulated stream, not the load put on the
 * engine: it decides how many readings a window holds (60 s x 1000 events/s / 4 sensor types =
 * 15 000 readings per type). The engines are measured at their maximum speed. Before measuring,
 * the windows are filled with a full window length of events, so every new reading also
 * expires an old one.
 */
@State(Scope.Thread)
@BenchmarkMode({Mode.AverageTime, Mode.SampleTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(2)
public class AggregationBenchmark {

    /** engine names: see support.Engines */
    @Param({"custom", "drools-exec"})
    public String engine;

    @Param({"10", "100", "1000", "5000"})
    public int ruleCount;

    @Param({"60"})
    public int windowSeconds;

    @Param({"1000"})
    public int eventsPerSecond;

    private RuleEvaluator evaluator;
    private EventSource events;

    @Setup(Level.Trial)
    public void setUp() {
        Workloads.Workload workload = Workloads.aggregation(ruleCount, windowSeconds, eventsPerSecond);
        evaluator = Engines.create(engine, workload.rules());
        events = workload.events().get();
        for (long i = 0; i < workload.prefillEvents(); i++) {
            evaluator.evaluate(events.next());
        }
    }

    @Benchmark
    public List<Rule> evaluate() {
        SensorEventDto event = events.next();
        return evaluator.evaluate(event);
    }
}
