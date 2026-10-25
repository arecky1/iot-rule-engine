package com.pajor.arkadiusz.iot_rule_engine.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RuleUpdateRequest {
    private String name;
    private String conditionJson;
    private String action;
    private Boolean active;
}
