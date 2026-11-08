package support;

import com.pajor.arkadiusz.iot_rule_engine.engine.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.CustomRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.SensorState;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DrlGenerator;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DroolsCompiler;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DroolsRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.WindowStrategy;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * Builds an engine outside Spring for tests and benchmarks.
 * Names:
 * custom          - the custom engine
 * drools          - Drools, classic MVEL compilation, shared windows (configuration of benchmark run 1)
 * drools-exec     - Drools, executable model, shared windows (recommended Drools configuration)
 * drools-per-rule - Drools, classic MVEL compilation, one window per condition leaf
 */
public final class Engines {

    public static final String CUSTOM = "custom";
    public static final String DROOLS = "drools";
    public static final String DROOLS_EXEC = "drools-exec";
    public static final String DROOLS_PER_RULE = "drools-per-rule";

    private Engines() {
    }

    public static RuleEvaluator create(String engine, List<Rule> rules) {
        JsonMapper mapper = JsonMapper.builder().build();
        RuleRepository repository = Mockito.mock(RuleRepository.class);
        Mockito.when(repository.findByActiveTrue()).thenReturn(rules);
        RuleCache cache = new RuleCache(repository, new ConditionParser(mapper),
                Mockito.mock(ApplicationEventPublisher.class));
        cache.reload();

        return switch (engine) {
            case CUSTOM -> new CustomRuleEvaluator(cache, new SensorState());
            case DROOLS -> drools(cache, mapper, WindowStrategy.SHARED, DroolsCompiler.MVEL);
            case DROOLS_EXEC -> drools(cache, mapper, WindowStrategy.SHARED, DroolsCompiler.EXECUTABLE_MODEL);
            case DROOLS_PER_RULE -> drools(cache, mapper, WindowStrategy.PER_RULE, DroolsCompiler.MVEL);
            default -> throw new IllegalArgumentException("Unknown engine: " + engine);
        };
    }

    private static RuleEvaluator drools(RuleCache cache, JsonMapper mapper, WindowStrategy strategy,
                                        DroolsCompiler compiler) {
        DroolsRuleEvaluator drools = new DroolsRuleEvaluator(cache, new DrlGenerator(mapper), strategy, compiler);
        drools.rebuild();
        return drools;
    }
}
