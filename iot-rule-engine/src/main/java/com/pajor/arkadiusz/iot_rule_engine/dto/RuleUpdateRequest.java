package com.pajor.arkadiusz.iot_rule_engine.dto;

import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RuleUpdateRequest {
    @Pattern(regexp = ".*\\S.*", message = "name must not be blank")
    private String name;
    @Pattern(regexp = ".*\\S.*", message = "condition must not be blank")
    private String conditionJson;
    @Pattern(regexp = ".*\\S.*", message = "action must not be blank")
    private String action;
}
