package engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.CustomRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.SensorState;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DrlGenerator;
import com.pajor.arkadiusz.iot_rule_engine.engine.drools.DroolsRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import com.pajor.arkadiusz.iot_rule_engine.support.RuleGenerator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EngineEquivalenceTest {

    private static final String[] TYPES = {"TEMPERATURE", "HUMIDITY", "MOTION", "LIGHT"};
    private static final int EVENT_COUNT = 2000;

    private final Random random = new Random(42);

    @ParameterizedTest(name = "{0} rules")
    @ValueSource(ints = {10, 50, 100, 500, 1000})
    void bothEnginesTriggerTheSameRules(int ruleCount) {
        JsonMapper mapper = JsonMapper.builder().build();

        List<Rule> rules = new RuleGenerator(42).generate(ruleCount);
        Map<Long, String> conditionById = rules.stream()
                .collect(Collectors.toMap(Rule::getId, Rule::getConditionJson));

        RuleRepository repository = mock(RuleRepository.class);
        when(repository.findByActiveTrue()).thenReturn(rules);

        RuleCache cache = new RuleCache(repository, new ConditionParser(mapper),
                mock(ApplicationEventPublisher.class));
        cache.reload();

        CustomRuleEvaluator custom = new CustomRuleEvaluator(cache, new SensorState());
        DroolsRuleEvaluator drools = new DroolsRuleEvaluator(cache, new DrlGenerator(mapper));
        drools.rebuild();

        for (int i = 0; i < EVENT_COUNT; i++) {
            String type = TYPES[random.nextInt(TYPES.length)];
            double value = random.nextInt(41);
            SensorEventDto event = new SensorEventDto("test-sensor", type, value, LocalDateTime.now());

            Set<Long> expected = ids(custom.evaluate(event));
            Set<Long> actual = ids(drools.evaluate(event));

            if (!expected.equals(actual)) {
                Set<Long> diff = new TreeSet<>(expected);
                diff.addAll(actual);
                Set<Long> same = new TreeSet<>(expected);
                same.retainAll(actual);
                diff.removeAll(same);

                StringBuilder msg = new StringBuilder(
                        "Mismatch at event #" + i + " (" + type + " = " + value + ")\n"
                                + "custom=" + expected + "\ndrools=" + actual + "\n");
                diff.forEach(id -> msg.append("rule ").append(id).append(": ")
                        .append(conditionById.get(id)).append("\n"));
                throw new AssertionError(msg.toString());
            }
        }
    }

    private Set<Long> ids(List<Rule> rules) {
        return rules.stream().map(Rule::getId).collect(Collectors.toCollection(TreeSet::new));
    }
}