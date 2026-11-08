package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

import com.pajor.arkadiusz.iot_rule_engine.engine.ConditionParser;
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

    public String generate(List<Rule> rules) {
        return generate(rules, WindowStrategy.SHARED);
    }

    public String generate(List<Rule> rules, WindowStrategy strategy) {
        StringBuilder body = new StringBuilder();
        // distinct windows: name -> (type, seconds), sorted for a stable DRL
        Map<String, Window> windows = new TreeMap<>();
        // set when some rule correlates in time (withinSeconds), which also needs measurement events
        Set<String> withinTypes = new TreeSet<>();

        for (Rule rule : rules) {
            JsonNode root = objectMapper.readTree(rule.getConditionJson());
            RuleContext context = new RuleContext(strategy, windows, withinTypes);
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
        if (strategy == WindowStrategy.SHARED) {
            windows.forEach((name, window) -> drl.append(aggregationRule(name, window)));
        }
        return drl.append(body).toString();
    }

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
            // some reading satisfied the comparison during the last X seconds; exists makes the
            // leaf match once, when the first matching reading enters an empty window
            context.withinTypes.add(type);
            return "exists( SensorMeasurement( type == \"" + type + "\", value " + operator + " " + threshold
                    + " ) over window:time( " + node.get("withinSeconds").longValue() + "s ) )";
        }
        return "SensorReading(type == \"" + type + "\", value " + operator + " " + threshold + ")";
    }

    private String aggregateToDrl(JsonNode node, String type, String operator, double threshold,
                                  RuleContext context) {
        String function = node.get("aggregate").asText();
        if (!ConditionParser.AVG.equals(function)) {
            throw new IllegalArgumentException("Unknown aggregate function: " + function);
        }
        long windowSeconds = node.get("windowSeconds").longValue();
        context.windows.putIfAbsent(windowName(type, windowSeconds), new Window(type, windowSeconds));

        if (context.strategy == WindowStrategy.SHARED) {
            // WindowAverage(type == "TEMPERATURE", windowSeconds == 60, count > 0, average > 25.0)
            return "WindowAverage(type == \"" + type + "\", windowSeconds == " + windowSeconds
                    + ", count > 0, average " + operator + " " + threshold + ")";
        }
        // accumulate( SensorMeasurement( type == "TEMPERATURE", $v0 : value ) over window:time( 60s );
        //             $n0 : count( 1 ), $a0 : average( $v0 ); $n0 > 0, $a0 > 25.0 )
        int i = context.aggregates++;
        return "accumulate( SensorMeasurement( type == \"" + type + "\", $v" + i + " : value )"
                + " over window:time( " + windowSeconds + "s ); "
                + "$n" + i + " : count( 1 ), $a" + i + " : average( $v" + i + " ); "
                + "$n" + i + " > 0, $a" + i + " " + operator + " " + threshold + " )";
    }

    /**
     * One native window per distinct (type, length). It fires whenever a reading enters or
     * leaves the window and copies the result to the WindowAverage fact. The high salience makes
     * it run before user rules, so they never see an outdated average; no-loop stops its own
     * modify from activating it again. An empty window gives count 0, which every leaf rejects.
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

    /** Per-rule state: unique variable names for PER_RULE, and the shared sets of windows. */
    private static final class RuleContext {
        private final WindowStrategy strategy;
        private final Map<String, Window> windows;
        private final Set<String> withinTypes;
        private int aggregates;

        private RuleContext(WindowStrategy strategy, Map<String, Window> windows, Set<String> withinTypes) {
            this.strategy = strategy;
            this.windows = windows;
            this.withinTypes = withinTypes;
        }
    }
}
