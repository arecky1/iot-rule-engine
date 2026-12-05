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
 * Filtering: cost of one evaluate call for rules with one condition each, when an event of the
 * rule's sensor type satisfies the rule with probability {@code selectivity}. See
 * Workloads#filtering.
 */
@State(Scope.Thread)
@BenchmarkMode({Mode.AverageTime, Mode.SampleTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(2)
public class FilteringBenchmark {

    /** engine names: see support.Engines */
    @Param({"custom", "drools-exec"})
    public String engine;

    @Param({"10", "100", "1000", "5000"})
    public int ruleCount;

    @Param({"0.01", "0.1"})
    public double selectivity;

    private RuleEvaluator evaluator;
    private EventSource events;

    @Setup(Level.Trial)
    public void setUp() {
        Workloads.Workload workload = Workloads.filtering(ruleCount, selectivity);
        evaluator = Engines.create(engine, workload.rules());
        events = workload.events().get();
    }

    @Benchmark
    public List<Rule> evaluate() {
        SensorEventDto event = events.next();
        // returned so that JMH does not eliminate the call as dead code
        return evaluator.evaluate(event);
    }
}
