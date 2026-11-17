package com.pajor.arkadiusz.iot_rule_engine.controller;

import com.pajor.arkadiusz.iot_rule_engine.model.SensorEvent;
import com.pajor.arkadiusz.iot_rule_engine.service.SensorEventService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/events")
public class SensorEventController {

    private final SensorEventService sensorEventService;

    public SensorEventController(SensorEventService sensorEventService) {
        this.sensorEventService = sensorEventService;
    }

    @GetMapping
    public List<SensorEvent> getLatestEvents(@RequestParam @NotBlank String sensorId,
                                             @RequestParam(defaultValue = "50") @Min(1) @Max(1000) int limit) {
        return sensorEventService.getLatestEvents(sensorId, limit);
    }
}
