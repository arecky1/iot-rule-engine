package engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.junit.jupiter.api.Test;
import support.Engines;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Hand-checked scenario for windowed aggregation, run on the custom engine and on both
 * Drools window strategies. Unlike the equivalence
 * test, the expected results here are written by hand from the definition, so the test also
 * catches a mistake made the same way in both engines.
 * <p>
 * Rule 1: average temperature from the last 60 s is above 25.
 * Rule 2: rule 1 and motion detected (correlation of an aggregate with a plain condition).
 */
class AggregationSemanticsTest {

    private static final String AVG_TEMP_ABOVE_25 =
            "{\"type\":\"TEMPERATURE\",\"aggregate\":\"AVG\",\"windowSeconds\":60,"
                    + "\"operator\":\"GREATER_THAN\",\"value\":25.0}";
    private static final String MOTION = "{\"type\":\"MOTION\",\"operator\":\"EQUALS\",\"value\":1.0}";

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 1, 1, 12, 0);

    private record Step(long millis, String type, double value, Set<Long> expected, String why) {
    }

    private static final List<Step> SCENARIO = List.of(
            new Step(0, "TEMPERATURE", 20, Set.of(), "avg 20"),
            new Step(30_000, "TEMPERATURE", 32, Set.of(1L), "avg (20+32)/2 = 26"),
            new Step(40_000, "MOTION", 1, Set.of(2L), "window unchanged, so only rule 2 fires (via motion)"),
            new Step(59_999, "HUMIDITY", 50, Set.of(), "reading from t=0 is still inside (0 > -0.001)"),
            new Step(60_000, "HUMIDITY", 50, Set.of(1L, 2L), "reading from t=0 expires exactly now, avg 32"),
            new Step(90_000, "HUMIDITY", 50, Set.of(), "reading from t=30 expires, window empty"),
            new Step(95_000, "TEMPERATURE", 26, Set.of(1L, 2L), "avg 26"),
            new Step(94_000, "TEMPERATURE", 40, Set.of(1L, 2L), "late event counted at clock 95 s, avg 33"),
            new Step(100_000, "MOTION", 0, Set.of(), "motion off, window unchanged"),
            new Step(150_000, "LIGHT", 300, Set.of(), "nothing expires yet (95 > 90)"),
            new Step(155_000, "LIGHT", 300, Set.of(), "both readings expire, window empty"));

    @Test
    void customEngineFollowsTheDefinition() {
        runScenario(Engines.create(Engines.CUSTOM, rules()));
    }

    @Test
    void droolsEngineFollowsTheDefinition() {
        runScenario(Engines.create(Engines.DROOLS, rules()));
    }

    @Test
    void droolsExecutableModelEngineFollowsTheDefinition() {
        runScenario(Engines.create(Engines.DROOLS_EXEC, rules()));
    }

    @Test
    void droolsPerRuleEngineFollowsTheDefinition() {
        runScenario(Engines.create(Engines.DROOLS_PER_RULE, rules()));
    }

    @Test
    void parserRejectsInvalidAggregation() {
        ConditionParser parser = new ConditionParser(JsonMapper.builder().build());
        assertThrows(RuntimeException.class, () -> parser.parse(AVG_TEMP_ABOVE_25.replace("AVG", "MEDIAN")));
        assertThrows(RuntimeException.class, () -> parser.parse(AVG_TEMP_ABOVE_25.replace(":60", ":0")));
        assertThrows(RuntimeException.class, () -> parser.parse(AVG_TEMP_ABOVE_25.replace(":60", ":\"60\"")));
        assertThrows(RuntimeException.class, () -> parser.parse(AVG_TEMP_ABOVE_25.replace(",\"windowSeconds\":60", "")));
    }

    private void runScenario(RuleEvaluator evaluator) {
        for (int i = 0; i < SCENARIO.size(); i++) {
            Step step = SCENARIO.get(i);
            SensorEventDto event = new SensorEventDto("sensor", step.type(), step.value(),
                    T0.plusNanos(step.millis() * 1_000_000));
            Set<Long> actual = evaluator.evaluate(event).stream()
                    .map(Rule::getId)
                    .collect(Collectors.toCollection(TreeSet::new));
            assertEquals(new TreeSet<>(step.expected()), actual,
                    "step " + i + " (t=" + step.millis() + " ms, " + step.type() + "=" + step.value()
                            + "): " + step.why());
        }
    }

    private static List<Rule> rules() {
        return List.of(
                rule(1, AVG_TEMP_ABOVE_25),
                rule(2, "{\"type\":\"AND\",\"conditions\":[" + AVG_TEMP_ABOVE_25 + "," + MOTION + "]}"));
    }

    private static Rule rule(long id, String condition) {
        return Rule.builder().id(id).name("rule-" + id).conditionJson(condition).action("ACTION").active(true).build();
    }
}
