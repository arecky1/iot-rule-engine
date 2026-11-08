package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

/**
 * Current average of one sliding window, maintained by a generated aggregation rule
 * (WindowStrategy.SHARED) and matched by the condition leaves of user rules.
 * One fact per distinct window is inserted when the session is built.
 */
public class WindowAverage {

    private final String type;
    private final long windowSeconds;
    private long count;
    private double average;

    public WindowAverage(String type, long windowSeconds) {
        this.type = type;
        this.windowSeconds = windowSeconds;
    }

    public String getType() {
        return type;
    }

    public long getWindowSeconds() {
        return windowSeconds;
    }

    public long getCount() {
        return count;
    }

    /** Number, because accumulate functions return boxed numbers of version-dependent types. */
    public void setCount(Number count) {
        this.count = count.longValue();
    }

    public double getAverage() {
        return average;
    }

    public void setAverage(Number average) {
        this.average = average == null ? 0.0 : average.doubleValue();
    }
}
