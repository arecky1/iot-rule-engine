package support;

import com.pajor.arkadiusz.iot_rule_engine.model.Rule;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class RuleGenerator {

    public static final String[] TYPES = {"TEMPERATURE", "HUMIDITY", "MOTION", "LIGHT"};
    private static final String[] OPERATORS = {"GREATER_THAN", "LESS_THAN", "EQUALS"};

    private final Random random;
    private final int maxValue;

    public RuleGenerator(long seed) {
        this(seed, 40);
    }

    public RuleGenerator(long seed, int maxValue) {
        this.random = new Random(seed);
        this.maxValue = maxValue;
    }

    public List<Rule> generate(int count) {
        List<Rule> rules = new ArrayList<>();
        for (long id = 1; id <= count; id++) {
            rules.add(Rule.builder()
                    .id(id)
                    .name("rule-" + id)
                    .conditionJson(randomCondition(2))
                    .action("ACTION")
                    .active(true)
                    .build());
        }
        return rules;
    }

    public String randomCondition(int depth) {
        if (depth == 0 || random.nextInt(3) == 0) {
            String type = TYPES[random.nextInt(TYPES.length)];
            String operator = OPERATORS[random.nextInt(OPERATORS.length)];
            return "{\"type\":\"%s\",\"operator\":\"%s\",\"value\":%d.0}"
                    .formatted(type, operator, random.nextInt(maxValue + 1));
        }
        String logical = random.nextBoolean() ? "AND" : "OR";
        int children = 2 + random.nextInt(2);
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < children; i++) {
            parts.add(randomCondition(depth - 1));
        }
        return "{\"type\":\"%s\",\"conditions\":[%s]}".formatted(logical, String.join(",", parts));
    }
}