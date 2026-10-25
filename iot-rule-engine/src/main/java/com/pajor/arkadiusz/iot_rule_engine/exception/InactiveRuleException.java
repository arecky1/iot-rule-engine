package com.pajor.arkadiusz.iot_rule_engine.exception;

public class InactiveRuleException extends RuntimeException {
    public InactiveRuleException(Long id) {
        super("Rule with id " + id + " is inactive.");
    }
}
