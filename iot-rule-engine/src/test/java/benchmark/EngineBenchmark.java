package benchmark;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.*;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DrlGenerator;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DroolsRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import com.pajor.arkadiusz.iot_rule_engine.support.RuleGenerator;
import org.openjdk.jmh.annotations.*;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;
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

    private static final String[] TYPES = {"TEMPERATURE", "HUMIDITY", "MOTION", "LIGHT"};
    private static final int EVENT_POOL_SIZE = 10_000;

    @Param({"custom", "drools"})
    public String engine;

    @Param({"10", "50", "100", "500", "1000"})
    public int ruleCount;

    private RuleEvaluator evaluator;
    private SensorEventDto[] events;
    private int index;

    @Setup(Level.Trial)
    public void setUp() {
        JsonMapper mapper = JsonMapper.builder().build();

        List<Rule> rules = new RuleGenerator(42).generate(ruleCount);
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

        Random random = new Random(7);
        events = new SensorEventDto[EVENT_POOL_SIZE];
        for (int i = 0; i < EVENT_POOL_SIZE; i++) {
            events[i] = new SensorEventDto("bench-sensor", TYPES[random.nextInt(TYPES.length)],
                    (double) random.nextInt(41), LocalDateTime.now());
        }
        index = 0;
    }

    @Benchmark
    public List<Rule> evaluate() {
        SensorEventDto event = events[index];
        index = (index + 1) % EVENT_POOL_SIZE;
        return evaluator.evaluate(event);
    }
}