package com.pajor.arkadiusz.iot_rule_engine.exception;

public class RuleNotFoundException extends RuntimeException {
    public RuleNotFoundException(Long id) {
        super("The requested rule with id " + id + " was not found.");
    }
}
