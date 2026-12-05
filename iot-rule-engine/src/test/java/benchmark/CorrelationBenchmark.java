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
 * Correlation in time: cost of one evaluate call for rules that correlate 2 or 5 conditions
 * ("each satisfied by some reading from the last 30 s"). The correlation windows are filled
 * before measuring. See Workloads#correlation.
 */
@State(Scope.Thread)
@BenchmarkMode({Mode.AverageTime, Mode.SampleTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(2)
public class CorrelationBenchmark {

    @Param({"custom", "drools-exec"})
    public String engine;

    @Param({"100", "1000", "5000"})
    public int ruleCount;

    @Param({"2", "5"})
    public int conditions;

    @Param({"30"})
    public int withinSeconds;

    /** event-time rate of the stream, decides how many readings a window holds */
    @Param({"100"})
    public int eventsPerSecond;

    private RuleEvaluator evaluator;
    private EventSource events;

    @Setup(Level.Trial)
    public void setUp() {
        Workloads.Workload workload = Workloads.correlation(ruleCount, conditions, withinSeconds, eventsPerSecond);
        evaluator = Engines.create(engine, workload.rules());
        events = workload.events().get();
        for (long i = 0; i < workload.prefillEvents(); i++) {
            evaluator.evaluate(events.next());
        }
    }

    @Benchmark
    public List<Rule> evaluate() {
        SensorEventDto event = events.next();
        // returned so that JMH does not eliminate the call as dead code
        return evaluator.evaluate(event);
    }
}
