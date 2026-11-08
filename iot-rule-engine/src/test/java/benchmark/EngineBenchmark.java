package benchmark;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import support.BenchmarkData;
import support.Engines;
import org.openjdk.jmh.annotations.*;

import java.util.List;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode({Mode.AverageTime, Mode.SampleTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(2)
public class EngineBenchmark {

    /** engine names: see support.Engines */
    @Param({"custom", "drools", "drools-exec"})
    public String engine;

    @Param({"10", "50", "100", "500", "1000"})
    public int ruleCount;

    @Param({"40", "10000"})
    public int valueRange;

    private RuleEvaluator evaluator;
    private SensorEventDto[] events;
    private int index;

    @Setup(Level.Trial)
    public void setUp() {
        evaluator = Engines.create(engine, BenchmarkData.rules(ruleCount, valueRange));

        events = BenchmarkData.events(valueRange);
        index = 0;
    }

    @Benchmark
    public List<Rule> evaluate() {
        SensorEventDto event = events[index];
        index = (index + 1) % events.length;
        return evaluator.evaluate(event);
    }
}