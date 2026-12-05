package com.pajor.arkadiusz.iot_rule_engine.engine.condition;

import com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy.ComparisonStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy.EqualsStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy.GreaterThanStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.condition.strategy.LessThanStrategy;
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

    // leaf: {"type":"MOTION","operator":"GREATER_THAN","value":0.5[,"withinSeconds":30 | ,"aggregate":"AVG","windowSeconds":60]}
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
            ComparisonStrategy strategy = strategyFor(operator);
            boolean aggregate = node.has("aggregate");
            boolean within = node.has("withinSeconds");
            if (aggregate && within) {
                throw new RuntimeException("A condition cannot have both aggregate and withinSeconds");
            }
            if (aggregate) {
                return new AggregateCondition(parseWindow(node, type), strategy, threshold);
            }
            if (within) {
                long seconds = positiveSeconds(node, "withinSeconds");
                return new WithinCondition(new MatchSpec(type, operator, threshold, seconds * 1000L));
            }
            return new SimpleCondition(type, strategy, threshold);
        }
    }

    /**
     * Aggregation leaf, e.g. {"type":"TEMPERATURE","aggregate":"AVG","windowSeconds":60,
     * "operator":"GREATER_THAN","value":25.0}.
     */
    private WindowSpec parseWindow(JsonNode node, String sensorType) {
        String function = node.get("aggregate").asText();
        if (!AVG.equals(function)) {
            throw new RuntimeException("Unknown aggregate function: " + function);
        }
        return new WindowSpec(sensorType, positiveSeconds(node, "windowSeconds") * 1000L);
    }

    private static long positiveSeconds(JsonNode node, String field) {
        JsonNode seconds = node.get(field);
        if (seconds == null || !seconds.isIntegralNumber() || seconds.longValue() <= 0) {
            throw new RuntimeException(field + " must be a positive integer");
        }
        return seconds.longValue();
    }

    public static ComparisonStrategy strategyFor(String operator) {
        return switch (operator) {
            case "GREATER_THAN" -> new GreaterThanStrategy();
            case "LESS_THAN" -> new LessThanStrategy();
            case "EQUALS" -> new EqualsStrategy();
            default -> throw new RuntimeException("Unknown operator: " + operator);
        };
    }
}
