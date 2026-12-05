package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

import com.pajor.arkadiusz.iot_rule_engine.engine.condition.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

@Component
public class DrlGenerator {

    private final ObjectMapper objectMapper;

    public DrlGenerator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Translates the rules into one DRL: declarations, one aggregation rule per distinct window,
     * then one DRL rule per user rule, which adds its id to the global "triggered" set when it fires.
     */
    public String generate(List<Rule> rules) {
        StringBuilder body = new StringBuilder();
        // distinct windows: name -> (type, seconds), sorted for a stable DRL
        Map<String, Window> windows = new TreeMap<>();
        // sensor types of withinSeconds leaves; only checked for emptiness (declare SensorMeasurement)
        Set<String> withinTypes = new TreeSet<>();
        RuleContext context = new RuleContext(windows, withinTypes);

        for (Rule rule : rules) {
            JsonNode root = objectMapper.readTree(rule.getConditionJson());
            body.append("rule \"rule_").append(rule.getId()).append("\"\n");
            body.append("when\n    ").append(toDrl(root, context)).append("\n");
            body.append("then\n    triggered.add(").append(rule.getId()).append("L);\n");
            body.append("end\n\n");
        }

        StringBuilder drl = new StringBuilder();
        drl.append("package com.pajor.arkadiusz.iot_rule_engine.engine.drools;\n");
        drl.append("import com.pajor.arkadiusz.iot_rule_engine.engine.drools.SensorReading;\n");
        boolean usesMeasurements = !windows.isEmpty() || !withinTypes.isEmpty();
        if (usesMeasurements) {
            drl.append("import com.pajor.arkadiusz.iot_rule_engine.engine.drools.SensorMeasurement;\n");
        }
        if (!windows.isEmpty()) {
            drl.append("import com.pajor.arkadiusz.iot_rule_engine.engine.drools.WindowAverage;\n");
        }
        drl.append("global java.util.Set triggered;\n\n");
        if (usesMeasurements) {
            drl.append("declare SensorMeasurement\n    @role( event )\n    @timestamp( timestamp )\nend\n\n");
        }
        windows.forEach((name, window) -> drl.append(aggregationRule(name, window)));
        return drl.append(body).toString();
    }

    /** Translates one condition node recursively: AND/OR into "and"/"or", a leaf into a DRL pattern. */
    private String toDrl(JsonNode node, RuleContext context) {
        String type = node.get("type").asText();

        if (type.equals("AND") || type.equals("OR")) {
            String joiner = type.equals("AND") ? " and " : " or ";
            List<String> parts = new ArrayList<>();
            for (JsonNode child : node.get("conditions")) {
                parts.add(toDrl(child, context));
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
        double threshold = node.get("value").asDouble();

        if (node.has("aggregate")) {
            return aggregateToDrl(node, type, operator, threshold, context);
        }
        if (node.has("withinSeconds")) {
            context.withinTypes().add(type);
            return "exists( SensorMeasurement( type == \"" + type + "\", value " + operator + " " + threshold
                    + " ) over window:time( " + node.get("withinSeconds").longValue() + "s ) )";
        }
        return "SensorReading(type == \"" + type + "\", value " + operator + " " + threshold + ")";
    }

    /**
     * Aggregation leaf: registers its window (shared by all rules) and only reads the average
     * that the window's aggregation rule keeps in a WindowAverage fact.
     */
    private String aggregateToDrl(JsonNode node, String type, String operator, double threshold,
                                  RuleContext context) {
        String function = node.get("aggregate").asText();
        if (!ConditionParser.AVG.equals(function)) {
            throw new IllegalArgumentException("Unknown aggregate function: " + function);
        }
        long windowSeconds = node.get("windowSeconds").longValue();
        context.windows().putIfAbsent(windowName(type, windowSeconds), new Window(type, windowSeconds));

        // WindowAverage(type == "TEMPERATURE", windowSeconds == 60, count > 0, average > 25.0)
        return "WindowAverage(type == \"" + type + "\", windowSeconds == " + windowSeconds
                + ", count > 0, average " + operator + " " + threshold + ")";
    }

    /**
     * One rule per distinct window: recomputes the average when a reading enters or leaves the
     * window and stores it in WindowAverage. Salience 1000 runs it before user rules,
     * no-loop stops its own modify from re-activating it.
     */
    private static String aggregationRule(String name, Window window) {
        return "rule \"" + name + "\"\n"
                + "    salience 1000\n"
                + "    no-loop true\n"
                + "when\n"
                + "    $w : WindowAverage( type == \"" + window.type() + "\", windowSeconds == "
                + window.seconds() + " )\n"
                + "    accumulate( SensorMeasurement( type == \"" + window.type() + "\", $v : value )"
                + " over window:time( " + window.seconds() + "s ); $n : count( 1 ), $a : average( $v ) )\n"
                + "then\n"
                + "    modify( $w ) { setCount( $n ), setAverage( $a ) }\n"
                + "end\n\n";
    }

    private static String windowName(String type, long seconds) {
        return "window_" + type.replaceAll("\\W", "_") + "_" + seconds + "s";
    }

    private record Window(String type, long seconds) {
    }

    /** Distinct windows and correlated sensor types collected while translating the rules. */
    private record RuleContext(Map<String, Window> windows, Set<String> withinTypes) {
    }
}
