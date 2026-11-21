package com.pajor.arkadiusz.iot_rule_engine.controller;

import com.pajor.arkadiusz.iot_rule_engine.repository.SensorEventRepository;
import com.pajor.arkadiusz.iot_rule_engine.service.SensorEventService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Validation of the query parameters of GET /api/events.
 */
@WebMvcTest(SensorEventController.class)
@Import(SensorEventService.class)
class SensorEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SensorEventRepository sensorEventRepository;

    @Test
    void usesDefaultLimit() throws Exception {
        mockMvc.perform(get("/api/events").param("sensorId", "s1"))
                .andExpect(status().isOk());
        verify(sensorEventRepository).findBySensorIdOrderByTimestampDesc("s1", PageRequest.of(0, 50));
    }

    @Test
    void requiresSensorId() throws Exception {
        mockMvc.perform(get("/api/events"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("sensorId is required"));
    }

    @Test
    void rejectsLimitAboveMaximum() throws Exception {
        mockMvc.perform(get("/api/events").param("sensorId", "s1").param("limit", "5000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("limit ")));
    }

    @Test
    void rejectsNonNumericLimit() throws Exception {
        mockMvc.perform(get("/api/events").param("sensorId", "s1").param("limit", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("limit has an invalid value: abc"));
    }
}
