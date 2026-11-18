package support;

import com.pajor.arkadiusz.iot_rule_engine.engine.condition.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.custom.CustomRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.custom.SensorState;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DrlGenerator;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DroolsRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * Builds an engine outside Spring for tests and benchmarks.
 * Names:
 * custom      - the custom engine
 * drools-exec - Drools with the executable model
 */
public final class Engines {

    public static final String CUSTOM = "custom";
    public static final String DROOLS_EXEC = "drools-exec";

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
            case DROOLS_EXEC -> drools(cache, mapper);
            default -> throw new IllegalArgumentException("Unknown engine: " + engine);
        };
    }

    private static RuleEvaluator drools(RuleCache cache, JsonMapper mapper) {
        DroolsRuleEvaluator drools = new DroolsRuleEvaluator(cache, new DrlGenerator(mapper));
        drools.rebuild();
        return drools;
    }
}
