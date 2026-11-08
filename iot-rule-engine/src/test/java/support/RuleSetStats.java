package support;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.engine.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.CustomRuleEvaluator;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.SensorState;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RuleSetStats {

    private static final Pattern LEAF = Pattern.compile(
            "\\{\"type\":\"(\\w+)\",\"operator\":\"(\\w+)\",\"value\":([0-9.]+)\\}");
    private static final int[] RULE_COUNTS = {10, 50, 100, 500, 1000, 2000, 5000};
    private static final int[] VALUE_RANGES = {40, 10_000};

    private RuleSetStats() {
    }

    public static void main(String[] args) throws Exception {
        Path target = Path.of(args.length > 0 ? args[0] : "results/rule-set-stats.csv");
        JsonMapper mapper = JsonMapper.builder().build();

        StringBuilder csv = new StringBuilder("valueRange;ruleCount;singleConditionRulesPct;"
                + "meanConditionsPerRule;distinctConditions;totalConditions;repetitionFactor;"
                + "triggeredPerEvent;triggeredSharePct\n");

        for (int range : VALUE_RANGES) {
            SensorEventDto[] events = BenchmarkData.events(range);
            for (int count : RULE_COUNTS) {
                List<Rule> rules = BenchmarkData.rules(count, range);

                int single = 0;
                int total = 0;
                Set<String> distinct = new HashSet<>();
                for (Rule rule : rules) {
                    Matcher matcher = LEAF.matcher(rule.getConditionJson());
                    int leaves = 0;
                    while (matcher.find()) {
                        leaves++;
                        distinct.add(matcher.group());
                    }
                    total += leaves;
                    if (leaves == 1) {
                        single++;
                    }
                }

                RuleRepository repository = Mockito.mock(RuleRepository.class);
                Mockito.when(repository.findByActiveTrue()).thenReturn(rules);
                RuleCache cache = new RuleCache(repository, new ConditionParser(mapper),
                        Mockito.mock(ApplicationEventPublisher.class));
                cache.reload();
                CustomRuleEvaluator evaluator = new CustomRuleEvaluator(cache, new SensorState());

                for (SensorEventDto event : events) {
                    evaluator.evaluate(event);
                }
                long triggered = 0;
                for (SensorEventDto event : events) {
                    triggered += evaluator.evaluate(event).size();
                }
                double perEvent = (double) triggered / events.length;

                csv.append(String.format(Locale.ROOT, "%d;%d;%.1f;%.2f;%d;%d;%.2f;%.1f;%.1f%n",
                        range, count, 100.0 * single / count, (double) total / count,
                        distinct.size(), total, (double) total / distinct.size(),
                        perEvent, 100.0 * perEvent / count));
            }
        }

        Files.createDirectories(target.toAbsolutePath().getParent());
        Files.writeString(target, csv.toString());
        System.out.println(csv);
        System.out.println("Saved to " + target);
    }
}