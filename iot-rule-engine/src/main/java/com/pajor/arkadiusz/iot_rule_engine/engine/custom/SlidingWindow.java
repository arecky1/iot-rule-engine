package com.pajor.arkadiusz.iot_rule_engine.engine.custom;

/**
 * Readings of one sensor type from the last {@code length} ms (ts > now - length, as window:time
 * in Drools), kept in a ring buffer with a running sum, so the average is O(1).
 * Not thread-safe: updated only through {@link SensorState}.
 */
final class SlidingWindow {

    private static final int INITIAL_CAPACITY = 16;

    private final long lengthMillis;
    private long[] timestamps = new long[INITIAL_CAPACITY];
    private double[] values = new double[INITIAL_CAPACITY];
    private int head;
    private int size;
    private double sum;
    private boolean changed;

    SlidingWindow(long lengthMillis) {
        this.lengthMillis = lengthMillis;
    }

    /** Moves the window to {@code now}, dropping readings that are too old. */
    void advanceTo(long now) {
        changed = false;
        long limit = now - lengthMillis;
        int mask = timestamps.length - 1;
        while (size > 0 && timestamps[head] <= limit) {
            sum -= values[head];
            head = (head + 1) & mask;
            size--;
            changed = true;
        }
        if (size == 0) {
            sum = 0.0; // drop any accumulated rounding error
        }
    }

    /** Adds a reading, timestamps must not decrease. */
    void add(long timestamp, double value) {
        if (size == timestamps.length) {
            grow();
        }
        int tail = (head + size) & (timestamps.length - 1);
        timestamps[tail] = timestamp;
        values[tail] = value;
        size++;
        sum += value;
        changed = true;
    }

    /** @return the average of the readings in the window, or NaN when the window is empty */
    double average() {
        return size == 0 ? Double.NaN : sum / size;
    }

    /** @return whether the last event added or expired a reading of this window */
    boolean isChanged() {
        return changed;
    }

    private void grow() {
        int capacity = timestamps.length * 2;
        long[] newTimestamps = new long[capacity];
        double[] newValues = new double[capacity];
        for (int i = 0; i < size; i++) {
            int index = (head + i) & (timestamps.length - 1);
            newTimestamps[i] = timestamps[index];
            newValues[i] = values[index];
        }
        timestamps = newTimestamps;
        values = newValues;
        head = 0;
    }
}
