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

    /** Rule sets with aggregation leaves (average over a sliding window), same seed as {@link #rules}. */
    public static List<Rule> aggregationRules(int ruleCount, int valueRange, double aggregateShare,
                                              int... windowSeconds) {
        return new RuleGenerator(RULE_SEED, valueRange, aggregateShare, windowSeconds).generate(ruleCount);
    }

    /**
     * The same event pool as {@link #events}, replayed endlessly with event timestamps that keep
     * growing at the given rate, so that sliding windows fill up and expire as in a real stream.
     */
    public static EventStream timedEvents(int valueRange, double eventsPerSecond) {
        return new EventStream(events(valueRange), Math.round(1_000_000_000L / eventsPerSecond));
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