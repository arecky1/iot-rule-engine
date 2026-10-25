package com.pajor.arkadiusz.iot_rule_engine.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RuleCreateRequest {
    @NotBlank(message = "name must not be blank")
    private String name;
    @NotBlank(message = "condition must not be blank")
    private String conditionJson;
    @NotBlank(message = "action must not be blank")
    private String action;
}
