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
    private final double aggregateShare;
    private final int[] windowSeconds;

    public RuleGenerator(long seed) {
        this(seed, 40);
    }

    public RuleGenerator(long seed, int maxValue) {
        this(seed, maxValue, 0.0, new int[0]);
    }

    /**
     * @param aggregateShare probability that a leaf is an average over a sliding window
     *                       instead of a condition on the latest value; with 0 the generator
     *                       draws exactly the same random numbers as before aggregation existed,
     *                       so the rule sets used by EngineBenchmark do not change
     * @param windowSeconds  window lengths to choose from for aggregation leaves
     */
    public RuleGenerator(long seed, int maxValue, double aggregateShare, int[] windowSeconds) {
        if (aggregateShare > 0 && windowSeconds.length == 0) {
            throw new IllegalArgumentException("At least one window length is required for aggregation");
        }
        this.random = new Random(seed);
        this.maxValue = maxValue;
        this.aggregateShare = aggregateShare;
        this.windowSeconds = windowSeconds.clone();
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
            int value = random.nextInt(maxValue + 1);
            if (aggregateShare > 0 && random.nextDouble() < aggregateShare) {
                int window = windowSeconds[random.nextInt(windowSeconds.length)];
                return "{\"type\":\"%s\",\"aggregate\":\"AVG\",\"windowSeconds\":%d,\"operator\":\"%s\",\"value\":%d.0}"
                        .formatted(type, window, operator, value);
            }
            return "{\"type\":\"%s\",\"operator\":\"%s\",\"value\":%d.0}"
                    .formatted(type, operator, value);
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