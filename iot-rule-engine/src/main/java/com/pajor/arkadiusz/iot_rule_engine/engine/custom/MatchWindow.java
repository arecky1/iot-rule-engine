package com.pajor.arkadiusz.iot_rule_engine.engine.custom;

import com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy.ComparisonStrategy;

/**
 * Timestamps of the readings that satisfied a correlation condition within the last
 * {@code lengthMillis} of event time (same boundary as {@link SlidingWindow}).
 */
final class MatchWindow {

    private static final int INITIAL_CAPACITY = 16;

    private final long lengthMillis;
    private final ComparisonStrategy strategy;
    private final Double threshold;
    private long[] timestamps = new long[INITIAL_CAPACITY];
    private int head;
    private int size;
    private boolean becameNonEmpty;

    MatchWindow(long lengthMillis, ComparisonStrategy strategy, double threshold) {
        this.lengthMillis = lengthMillis;
        this.strategy = strategy;
        this.threshold = threshold;
    }

    /** Moves the window to {@code now}, dropping readings that are too old. */
    void advanceTo(long now) {
        becameNonEmpty = false;
        long limit = now - lengthMillis;
        int mask = timestamps.length - 1;
        while (size > 0 && timestamps[head] <= limit) {
            head = (head + 1) & mask;
            size--;
        }
    }

    /** Adds the reading if it satisfies the condition; timestamps must not decrease. */
    void offer(long timestamp, double value) {
        if (!strategy.compare(value, threshold)) {
            return;
        }
        if (size == 0) {
            becameNonEmpty = true;
        }
        if (size == timestamps.length) {
            long[] grown = new long[timestamps.length * 2];
            for (int i = 0; i < size; i++) {
                grown[i] = timestamps[(head + i) & (timestamps.length - 1)];
            }
            timestamps = grown;
            head = 0;
        }
        timestamps[(head + size) & (timestamps.length - 1)] = timestamp;
        size++;
    }

    boolean isMatched() {
        return size > 0;
    }

    boolean becameMatched() {
        return becameNonEmpty;
    }
}
