package com.pajor.arkadiusz.iot_rule_engine.controller;

import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
import com.pajor.arkadiusz.iot_rule_engine.engine.condition.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import com.pajor.arkadiusz.iot_rule_engine.service.RuleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks status codes, validation and error responses of /api/rules.
 */
@WebMvcTest(RuleController.class)
@Import({RuleService.class, ConditionParser.class})
class RuleControllerTest {

    private static final String CONDITION = "{\"type\":\"TEMPERATURE\",\"operator\":\"GREATER_THAN\",\"value\":25.0}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RuleRepository ruleRepository;

    @MockitoBean
    private RuleCache ruleCache;

    @Test
    void createsRuleAndReloadsCache() throws Exception {
        when(ruleRepository.save(any(Rule.class))).thenAnswer(invocation -> {
            Rule rule = invocation.getArgument(0);
            rule.setId(1L);
            return rule;
        });

        mockMvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON)
                        .content(body("heating", CONDITION, "HEATING_OFF")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.active").value(true));
        verify(ruleCache).reload();
    }

    @Test
    void rejectsInvalidCondition() throws Exception {
        String invalid = CONDITION.replace("}", ",\"aggregate\":\"MEDIAN\",\"windowSeconds\":60}");

        mockMvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON)
                        .content(body("heating", invalid, "HEATING_OFF")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(startsWith("Invalid rule condition")));
        verify(ruleRepository, never()).save(any(Rule.class));
    }

    @Test
    void rejectsBlankName() throws Exception {
        mockMvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON)
                        .content(body(" ", CONDITION, "HEATING_OFF")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("name must not be blank")));
    }

    @Test
    void returnsNotFoundForMissingRule() throws Exception {
        when(ruleRepository.findById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/rules/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("The requested rule with id 99 was not found."));
    }

    @Test
    void rejectsNonNumericId() throws Exception {
        mockMvc.perform(get("/api/rules/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("id has an invalid value: abc"));
    }

    @Test
    void deleteDeactivatesRule() throws Exception {
        when(ruleRepository.findById(1L)).thenReturn(Optional.of(rule(true)));

        mockMvc.perform(delete("/api/rules/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        verify(ruleRepository).save(argThat(rule -> !rule.isActive()));
        verify(ruleCache).reload();
    }

    @Test
    void rejectsUpdateOfInactiveRule() throws Exception {
        when(ruleRepository.findById(1L)).thenReturn(Optional.of(rule(false)));

        mockMvc.perform(put("/api/rules/1").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"cooling\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Rule with id 1 is inactive."));
    }

    @Test
    void activatesRule() throws Exception {
        when(ruleRepository.findById(1L)).thenReturn(Optional.of(rule(false)));
        when(ruleRepository.save(any(Rule.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(patch("/api/rules/1/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    private static Rule rule(boolean active) {
        return Rule.builder().id(1L).name("heating").conditionJson(CONDITION).action("HEATING_OFF").active(active).build();
    }

    private static String body(String name, String condition, String action) {
        return "{\"name\":\"" + name + "\",\"conditionJson\":\"" + condition.replace("\"", "\\\"")
                + "\",\"action\":\"" + action + "\"}";
    }
}
