package benchmark;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.*;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DrlGenerator;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DroolsRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import support.BenchmarkData;
import org.openjdk.jmh.annotations.*;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@State(Scope.Thread)
@BenchmarkMode({Mode.AverageTime, Mode.SampleTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(2)
public class EngineBenchmark {

    @Param({"custom", "drools"})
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
        JsonMapper mapper = JsonMapper.builder().build();

        List<Rule> rules = BenchmarkData.rules(ruleCount, valueRange);
        RuleRepository repository = mock(RuleRepository.class);
        when(repository.findByActiveTrue()).thenReturn(rules);

        RuleCache cache = new RuleCache(repository, new ConditionParser(mapper),
                mock(ApplicationEventPublisher.class));
        cache.reload();

        if (engine.equals("custom")) {
            evaluator = new CustomRuleEvaluator(cache, new SensorState());
        } else {
            DroolsRuleEvaluator drools = new DroolsRuleEvaluator(cache, new DrlGenerator(mapper));
            drools.rebuild();
            evaluator = drools;
        }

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