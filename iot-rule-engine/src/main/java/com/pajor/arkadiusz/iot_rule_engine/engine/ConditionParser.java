package com.pajor.arkadiusz.iot_rule_engine.engine;

import com.pajor.arkadiusz.iot_rule_engine.engine.strategy.EqualsStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.strategy.GreaterThanStrategy;
import com.pajor.arkadiusz.iot_rule_engine.engine.strategy.LessThanStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

@Component
public class ConditionParser {

    private final ObjectMapper objectMapper;
    private final Logger log = LoggerFactory.getLogger(ConditionParser.class);

    public ConditionParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Condition parse(String conditionJson){
        try{
            JsonNode root = objectMapper.readTree(conditionJson);
            return parseNode(root);
        }catch (Exception e){
            throw new RuntimeException("Błąd parsowania warunku: " + e.getMessage());
        }
    }

    private Condition parseNode(JsonNode node){
        log.info("Parsowanie węzła: {}", node.toString());

        JsonNode nodeType = node.get("type");
        log.info("typeNode: {}", nodeType);

        String type = nodeType.asText();
        log.info("type: {}", type);
        // String type = node.get("type").asText();

        if(type.equals("AND") || type.equals("OR")){
            List<Condition> conditions = new ArrayList<>();
            for (JsonNode child : node.get("conditions")){
            conditions.add(parseNode(child));
            }
            CompositeCondition.LogicalOperator operator =
            CompositeCondition.LogicalOperator.valueOf(type);
            return new CompositeCondition(operator, conditions);
        } else{
            JsonNode operatorNode = node.get("operator");
            JsonNode valueNode = node.get("value");
            log.info("operatorNode: {}, valueNode: {}", operatorNode.asText(), valueNode.asText());

            String operator = node.get("operator").asText();
            Double threshold = node.get("value").asDouble();
            log.info("Tworzenie SimpleCondition: type={}, operator={}, threshold={}", type, operator, threshold);
            ComparisonStrategy strategy = resolveStrategy(operator);
            log.info("Strategy: {}", strategy.getClass().getSimpleName());
            return new SimpleCondition(type, strategy, threshold);
        }
    }

    private ComparisonStrategy resolveStrategy(String operator){
        return switch(operator) {
            case "GREATER_THAN" -> new GreaterThanStrategy();
            case "LESS_THAN" -> new LessThanStrategy();
            case "EQUALS" -> new EqualsStrategy();
            default -> throw new RuntimeException("Nieznany operator: " + operator);
        };
    }
}
