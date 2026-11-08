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

    public static final String AVG = "AVG";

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
            if (node.has("aggregate")) {
                return new AggregateCondition(parseWindow(node, type), strategy, threshold);
            }
            return new SimpleCondition(type, strategy, threshold);
        }
    }

    /**
     * Aggregation leaf, e.g. {"type":"TEMPERATURE","aggregate":"AVG","windowSeconds":60,
     * "operator":"GREATER_THAN","value":25.0}. Only the average is supported for now.
     */
    private WindowSpec parseWindow(JsonNode node, String sensorType) {
        String function = node.get("aggregate").asText();
        if (!AVG.equals(function)) {
            throw new RuntimeException("Unknown aggregate function: " + function);
        }
        JsonNode windowSeconds = node.get("windowSeconds");
        if (windowSeconds == null || !windowSeconds.isIntegralNumber() || windowSeconds.longValue() <= 0) {
            throw new RuntimeException("windowSeconds must be a positive integer");
        }
        return new WindowSpec(sensorType, windowSeconds.longValue() * 1000L);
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
