package support;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

public final class BenchmarkData {

    public static final long RULE_SEED = 42;
    public static final long EVENT_SEED = 7;
    public static final int EVENT_POOL_SIZE = 10_000;

    private BenchmarkData() {
    }

    public static List<Rule> rules(int ruleCount, int valueRange) {
        return new RuleGenerator(RULE_SEED, valueRange).generate(ruleCount);
    }

    public static SensorEventDto[] events(int valueRange) {
        Random random = new Random(EVENT_SEED);
        String[] types = RuleGenerator.TYPES;
        SensorEventDto[] pool = new SensorEventDto[EVENT_POOL_SIZE];
        for (int i = 0; i < EVENT_POOL_SIZE; i++) {
            pool[i] = new SensorEventDto("bench-sensor", types[random.nextInt(types.length)],
                    (double) random.nextInt(valueRange + 1), LocalDateTime.now());
        }
        return pool;
    }
}