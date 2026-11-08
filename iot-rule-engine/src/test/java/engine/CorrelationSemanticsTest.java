package engine;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import support.Engines;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Hand-checked scenario for correlation in time (withinSeconds), run on the custom engine and on
 * every Drools configuration. The expected results are written by hand from the definition, so a
 * mistake made the same way in both engines is caught as well.
 * <p>
 * Rule 1: motion detected within the last 30 s and temperature above 26 (air conditioning).
 * Rule 2: humidity above 70 within the last 30 s.
 */
class CorrelationSemanticsTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 1, 1, 12, 0);

    private static final String MOTION_WITHIN_30S =
            "{\"type\":\"MOTION\",\"withinSeconds\":30,\"operator\":\"EQUALS\",\"value\":1.0}";
    private static final String TEMPERATURE_ABOVE_26 =
            "{\"type\":\"TEMPERATURE\",\"operator\":\"GREATER_THAN\",\"value\":26.0}";
    private static final String HUMIDITY_WITHIN_30S =
            "{\"type\":\"HUMIDITY\",\"withinSeconds\":30,\"operator\":\"GREATER_THAN\",\"value\":70.0}";

    private record Step(long seconds, String type, double value, Set<Long> expected, String why) {
    }

    private static final List<Step> SCENARIO = List.of(
            step(0, "TEMPERATURE", 28, "no motion yet"),
            step(5, "MOTION", 1, "motion appears while temperature is 28", 1),
            step(10, "MOTION", 1, "motion already present: nothing new"),
            step(12, "TEMPERATURE", 29, "temperature update with motion from t=5 and t=10", 1),
            step(14, "MOTION", 0, "no motion is not a match"),
            step(20, "HUMIDITY", 80, "humidity above 70 appears", 2),
            step(36, "TEMPERATURE", 30, "motion from t=5 expired, t=10 still inside", 1),
            step(40, "TEMPERATURE", 30, "motion from t=10 expires exactly now (10 <= 40 - 30): no motion"),
            step(41, "MOTION", 1, "motion appears again", 1),
            step(50, "HUMIDITY", 75, "t=20 expires and 75 arrives in the same event: appears again", 2),
            step(51, "HUMIDITY", 90, "already present"),
            step(71, "MOTION", 1, "t=41 expires and a new motion arrives: appears again", 1),
            step(69, "TEMPERATURE", 27, "late event counted at clock 71 s; motion from t=71 present", 1));

    static Stream<String> engines() {
        return Stream.of(Engines.CUSTOM, Engines.DROOLS, Engines.DROOLS_EXEC, Engines.DROOLS_PER_RULE);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("engines")
    void engineFollowsTheDefinition(String engine) {
        List<Rule> rules = List.of(
                rule(1, "{\"type\":\"AND\",\"conditions\":[" + MOTION_WITHIN_30S + "," + TEMPERATURE_ABOVE_26 + "]}"),
                rule(2, HUMIDITY_WITHIN_30S));
        RuleEvaluator evaluator = Engines.create(engine, rules);

        for (int i = 0; i < SCENARIO.size(); i++) {
            Step step = SCENARIO.get(i);
            SensorEventDto event = new SensorEventDto("sensor", step.type(), step.value(), T0.plusSeconds(step.seconds()));
            Set<Long> actual = evaluator.evaluate(event).stream()
                    .map(Rule::getId)
                    .collect(Collectors.toCollection(TreeSet::new));
            assertEquals(new TreeSet<>(step.expected()), actual,
                    "step " + i + " (t=" + step.seconds() + " s, " + step.type() + "=" + step.value() + "): " + step.why());
        }
    }

    @Test
    void parserValidatesWithinSeconds() {
        ConditionParser parser = new ConditionParser(JsonMapper.builder().build());
        parser.parse(MOTION_WITHIN_30S);
        assertThrows(RuntimeException.class, () -> parser.parse(MOTION_WITHIN_30S.replace(":30", ":0")));
        assertThrows(RuntimeException.class, () -> parser.parse(MOTION_WITHIN_30S.replace(":30", ":\"30\"")));
        assertThrows(RuntimeException.class, () -> parser.parse(
                MOTION_WITHIN_30S.replace("}", ",\"aggregate\":\"AVG\",\"windowSeconds\":60}")));
    }

    private static Step step(long seconds, String type, double value, String why, long... expected) {
        Set<Long> ids = new TreeSet<>();
        for (long id : expected) {
            ids.add(id);
        }
        return new Step(seconds, type, value, ids, why);
    }

    private static Rule rule(long id, String condition) {
        return Rule.builder().id(id).name("rule-" + id).conditionJson(condition).action("ACTION").active(true).build();
    }
}
