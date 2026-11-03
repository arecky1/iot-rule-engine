package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.engine.strategy.EqualsStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.strategy.GreaterThanStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.strategy.LessThanStrategy;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

@Component
public class ConditionParser {

    private final ObjectMapper objectMapper;

    public ConditionParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Condition parse(String conditionJson) {
        try {
            JsonNode root = objectMapper.readTree(conditionJson);
            return parseNode(root);
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse condition: " + e.getMessage());
        }
    }

    private Condition parseNode(JsonNode node) {
        JsonNode nodeType = node.get("type");
        String type = nodeType.asText();

        if (type.equals("AND") || type.equals("OR")) {
            List<Condition> conditions = new ArrayList<>();
            for (JsonNode child : node.get("conditions")) {
                conditions.add(parseNode(child));
            }
            CompositeCondition.LogicalOperator operator =
                    CompositeCondition.LogicalOperator.valueOf(type);
            return new CompositeCondition(operator, conditions);
        } else {
            String operator = node.get("operator").asText();
            Double threshold = node.get("value").asDouble();
            ComparisonStrategy strategy = resolveStrategy(operator);
            return new SimpleCondition(type, strategy, threshold);
        }
    }

    private ComparisonStrategy resolveStrategy(String operator) {
        return switch (operator) {
            case "GREATER_THAN" -> new GreaterThanStrategy();
            case "LESS_THAN" -> new LessThanStrategy();
            case "EQUALS" -> new EqualsStrategy();
            default -> throw new RuntimeException("Unknown operator: " + operator);
        };
    }
}
