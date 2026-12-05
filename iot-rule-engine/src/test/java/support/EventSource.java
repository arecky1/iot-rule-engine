package support;

import com.pajor.arkadiusz.iot_rule_engine.dto.SensorEventDto;

/** Endless, deterministic stream of events; the returned object is valid until the next call. */
public interface EventSource {

    SensorEventDto next();

    /** Replays a pool in a loop without touching timestamps (for workloads without windows). */
    static EventSource cycling(SensorEventDto[] pool) {
        return new EventSource() {
            private int index;

            @Override
            public SensorEventDto next() {
                SensorEventDto event = pool[index];
                index = (index + 1) % pool.length;
                return event;
            }
        };
    }
}
