# IoT Rule Engine – a dedicated rule engine vs JBoss Drools

Source code of the engineering thesis **„Dedykowany silnik reguł IoT a JBoss Drools w architekturze zdarzeniowej”**
(*A dedicated IoT rule engine versus JBoss Drools in an event-driven architecture*),
Wrocław University of Science and Technology, Faculty of Information and Communication Technology, 2026.

Author: Arkadiusz Pajor · Supervisor: dr Jerzy Ramert-Greblicki

The project contains:

- a **custom rule engine** for building automation that supports filtering, temporal correlation
  of events and aggregation over sliding time windows,
- an **integration of both engines** (custom and Drools 10, executable model) in one Spring Boot
  application fed by an MQTT broker, with rules managed through a REST API at runtime,
- **JMH benchmarks** comparing both engines for 10–5000 rules, together with equivalence tests
  that check that both engines trigger exactly the same rules.

## Architecture

```
 sensor simulator ──MQTT──▶ Mosquitto ──▶ Spring Integration ──▶ PostgreSQL
   (Python)                                      │
                                                 ▼ SensorDataReceivedEvent
                       REST API ──▶ RuleCache ──▶ RuleEvaluator
                                                 ├─ CustomRuleEvaluator  (rules.engine=custom)
                                                 └─ DroolsRuleEvaluator  (rules.engine=drools)
```

Every reading published to the broker is saved in the database and passed as an application
event to the active rule engine. Both engines implement the same `RuleEvaluator` interface,
use the same rules (Drools rules are generated from the JSON rules by `DrlGenerator`),
the same event-time model and the same triggering semantics: a rule is triggered when it
starts to be satisfied.

## Technologies

| Area | Used |
|---|---|
| Language and runtime | Java 21 |
| Application | Spring Boot 4.1, Spring Web MVC, Spring Data JPA, Spring Integration MQTT (Eclipse Paho), Bean Validation, Lombok |
| Rule engine compared | Drools 10.2.0 (executable model, STREAM mode) |
| Infrastructure | Eclipse Mosquitto 2, PostgreSQL 16, Docker Compose |
| Benchmarks and tests | JMH 1.37, JUnit 5, Mockito, MockMvc |
| Simulator and analysis | Python 3, paho-mqtt 2.1, Matplotlib |

## Repository layout

```
iot-rule-engine/
├── docker-compose.yml        Mosquitto and PostgreSQL
├── mosquitto/config/         broker configuration
├── simulator/                Python sensor simulator
├── src/main/java/…           application
│   ├── controller, service, repository, model, dto, exception   REST API and persistence
│   ├── listener, config, event                                   MQTT input and application events
│   └── engine/               RuleEvaluator, RuleCache, event time
│       ├── condition/        condition tree, JSON parser, comparison strategies
│       ├── custom/           custom engine (sensor state, sliding and match windows)
│       └── drools/           DRL generator and Drools evaluator
├── src/test/java/
│   ├── engine/               semantics and equivalence tests
│   ├── …/controller/         REST API tests
│   ├── benchmark/            JMH benchmarks (filtering, correlation, aggregation)
│   └── support/              workloads, rule and event generators, memory measurement
├── scripts/run-benchmarks.sh benchmark runner
└── analysis/plot_results.py  figures and LaTeX tables from benchmark results
```

## Running the application

Requirements: JDK 21, Docker, Python 3.

```bash
cd iot-rule-engine

# 1. broker and database
docker compose up -d

# 2. application (http://localhost:8080)
./mvnw spring-boot:run

# 3. sensor simulator (in another terminal)
cd simulator
python3 -m venv venv && source venv/bin/activate
pip install -r requirements.txt
python simulator.py
```

The simulator publishes one reading per second for each sensor type to the topics
`sensors/temperature`, `sensors/humidity`, `sensors/motion` and `sensors/light`.

The active engine is selected in `src/main/resources/application.properties`:

```properties
rules.engine=custom   # or: drools
```

## Rules

A rule condition is a JSON tree of `AND` / `OR` nodes and leaves. A leaf compares a sensor
value with a threshold (`GREATER_THAN`, `LESS_THAN`, `EQUALS`) and can be one of three kinds:

| Leaf | Meaning | Example |
|---|---|---|
| plain | latest value of the sensor type | `{"type":"TEMPERATURE","operator":"GREATER_THAN","value":26}` |
| correlation | some reading in the last *n* seconds satisfied the comparison | `{"type":"MOTION","withinSeconds":30,"operator":"EQUALS","value":1}` |
| aggregation | average over a sliding window of *n* seconds | `{"type":"TEMPERATURE","aggregate":"AVG","windowSeconds":60,"operator":"GREATER_THAN","value":25}` |

## REST API

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/rules` | all rules |
| `GET` | `/api/rules/{id}` | one rule |
| `POST` | `/api/rules` | create a rule |
| `PUT` | `/api/rules/{id}` | update an active rule |
| `DELETE` | `/api/rules/{id}` | deactivate a rule (soft delete) |
| `PATCH` | `/api/rules/{id}/activate` | activate a rule again |
| `GET` | `/api/events?sensorId=…&limit=50` | latest readings of a sensor (limit 1–1000) |

Example:

```bash
curl -X POST http://localhost:8080/api/rules \
  -H "Content-Type: application/json" \
  -d '{
        "name": "warm and someone in the hallway",
        "conditionJson": "{\"type\":\"AND\",\"conditions\":[{\"type\":\"MOTION\",\"withinSeconds\":30,\"operator\":\"EQUALS\",\"value\":1},{\"type\":\"TEMPERATURE\",\"aggregate\":\"AVG\",\"windowSeconds\":60,\"operator\":\"GREATER_THAN\",\"value\":25}]}",
        "action": "VENTILATION_ON"
      }'
```

Errors are returned as `{"status", "error", "message", "timestamp"}` with status 400
(invalid request or condition), 404 (rule not found) or 409 (update of an inactive rule).

## Tests

```bash
./mvnw test
```

- `CorrelationSemanticsTest`, `AggregationSemanticsTest` – both engines on hand-checked scenarios,
  including window edge cases and late events,
- `ScenarioEquivalenceTest`, `AggregationEquivalenceTest` – both engines trigger the same rules after
  every event on the benchmark workloads; `-Dequivalence.full=true` checks every benchmarked configuration:

  ```bash
  ./mvnw test -Dtest='ScenarioEquivalenceTest,AggregationEquivalenceTest' -Dequivalence.full=true
  ```

- `RuleControllerTest`, `SensorEventControllerTest` – REST API: status codes, validation and errors.

## Benchmarks

The benchmarks measure only rule evaluation (no broker, no database) with JMH.

```bash
cd iot-rule-engine
./mvnw clean test-compile
./mvnw dependency:build-classpath -Dmdep.outputFile=cp.txt -Dmdep.includeScope=test
./scripts/run-benchmarks.sh all        # or: stats | filter | corr | agg
```

The full run takes about 3 hours. Results are written to `results/` (JMH results, retained heap
and statistics of triggered rules). The script refuses to overwrite existing results and requires
`src/` to be committed, so that every result belongs to one commit. It keeps the machine awake with
`caffeinate`, so it is meant to be run on macOS.

Figures and LaTeX tables used in the thesis:

```bash
python3 -m venv .venv-analysis && .venv-analysis/bin/pip install matplotlib
.venv-analysis/bin/python analysis/plot_results.py <run dir> [<run dir> ...] --out <output dir>
```

## Main results

Mean time of processing one event, 5000 rules, environment: MacBook Air M2, 16 GB, OpenJDK 21, 4 GB heap.

| Scenario | Custom engine | Drools | Faster |
|---|---|---|---|
| filtering, selectivity 1% | 44.1 µs | 15.7 µs | Drools, 2.8× |
| filtering, selectivity 10% | 40.5 µs | 160 µs | custom, 4.0× |
| correlation, 5 conditions | 846 µs | 7 993 µs | custom, 9.5× |
| aggregation | 607 µs | 497 µs | Drools, 1.2× |

With 10 rules the custom engine is 3.7–6.6 times faster in every scenario. With 5000 rules Drools uses
25–119 times more memory than the custom engine, which needs 11–24 MiB in all benchmarks.
The advantage of RETE depends mainly on the structure of rules (shared, indexable conditions that
are rarely satisfied), not only on their number. Details are in the thesis.
