package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

@Component
public class DrlGenerator {

    private final ObjectMapper objectMapper;

    public DrlGenerator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String generate(List<Rule> rules) {
        StringBuilder drl = new StringBuilder();
        drl.append("package com.pajor.arkadiusz.iot_rule_engine.engine.drools;\n");
        drl.append("import com.pajor.arkadiusz.iot_rule_engine.engine.drools.SensorReading;\n");
        drl.append("global java.util.Set triggered;\n\n");

        for (Rule rule : rules) {
            JsonNode root = objectMapper.readTree(rule.getConditionJson());
            drl.append("rule \"rule_").append(rule.getId()).append("\"\n");
            drl.append("when\n    ").append(toDrl(root)).append("\n");
            drl.append("then\n    triggered.add(").append(rule.getId()).append("L);\n");
            drl.append("end\n\n");
        }
        return drl.toString();
    }

    private String toDrl(JsonNode node) {
        String type = node.get("type").asText();

        if (type.equals("AND") || type.equals("OR")) {
            String joiner = type.equals("AND") ? " and " : " or ";
            List<String> parts = new ArrayList<>();
            for (JsonNode child : node.get("conditions")) {
                parts.add(toDrl(child));
            }
            return "(" + String.join(joiner, parts) + ")";
        }

        String operator = switch (node.get("operator").asText()) {
            case "GREATER_THAN" -> ">";
            case "LESS_THAN" -> "<";
            case "EQUALS" -> "==";
            default -> throw new IllegalArgumentException(
                    "Unknown operator: " + node.get("operator").asText());
        };

        return "SensorReading(type == \"" + type + "\", value " + operator + " "
                + node.get("value").asDouble() + ")";
    }
}