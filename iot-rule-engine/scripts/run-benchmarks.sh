#!/usr/bin/env bash
# Benchmark runner for the thesis: custom engine vs Drools (executable model) in three scenarios.
# Usage: ./scripts/run-benchmarks.sh [stats|filter|corr|agg|all]   (default: all)
#   stats   events-to-triggered-rules statistics of every configuration -> results/rule-set-stats.csv
#   filter  filtering: 10-5000 rules x selectivity 1 % and 10 %         -> results/filter/
#   corr    correlation in time: 100-5000 rules x 2 and 5 conditions     -> results/corr/
#   agg     aggregation: 10-5000 rules, AVG over 60 s                    -> results/agg/
#   all     stats, filter, cooldown, corr, cooldown, agg                 (about 3 h)
# Each scenario writes the JMH results (results.csv, output.txt, with allocation rate from -prof gc),
# the retained heap of every configuration (memory.csv, one JVM each) and the conditions (conditions.txt).
# Environment: DRY=1 only runs the checks, FORCE=1 allows overwriting existing results,
#   IDLE_MAX_WAIT=<seconds> stops waiting for an idle CPU after that time (default: wait as long as needed).
# Before every scenario the script waits until the CPU is at least 90 % idle (it does not abort).
# Existing results are never overwritten, and src/ must be committed, so every result belongs to one commit.
# Wykorzystano Claude do pomocy w stworzeniu tego skryptu.
set -euo pipefail

# keep the Mac awake for the whole run
if [ -z "${CAFFEINATED:-}" ]; then
  CAFFEINATED=1 exec caffeinate -i bash "$0" "$@"
fi
cd "$(dirname "$0")/.."

MODE="${1:-all}"
ENGINES="custom drools-exec"
# 4 GB for every engine: building 5000 rules with the Drools executable model needs more than 2 GB
JVM_ARGS="-Xms4g -Xmx4g"
COOLDOWN=600
# the CPU must be at least IDLE_MIN % idle before every scenario; checked every IDLE_POLL seconds
IDLE_MIN=90
IDLE_POLL=30
IDLE_MAX_WAIT="${IDLE_MAX_WAIT:-0}"
CP="target/test-classes:target/classes:$(cat cp.txt 2>/dev/null || true)"

fail() { echo "ERROR: $*" >&2; exit 1; }

guard_output() {
  if [ -z "${FORCE:-}" ] && [ -e "$1" ]; then
    fail "$1 already exists (FORCE=1 to overwrite)"
  fi
  return 0
}

check_source() {
  [ -z "$(git status --porcelain -- src)" ] \
    || fail "Uncommitted changes in src/ (see: git status --porcelain -- src)"
}

# CPU idle (%) averaged over 3 s
cpu_idle() {
  top -l 2 -s 3 -n 0 | grep "CPU usage" | tail -1 | awk '{print $7}' | tr -d '%' | tr ',' '.'
}

# Waits until the CPU is at least IDLE_MIN % idle, so that a background process (Spotlight,
# Time Machine, updates) delays the run instead of ending it. Prints the idle percentage.
# IDLE_MAX_WAIT (seconds, default 0 = no limit) ends the run if the CPU stays busy for longer.
wait_for_idle() {
  local idle waited=0
  while true; do
    idle=$(cpu_idle)
    if awk -v i="$idle" -v m="$IDLE_MIN" 'BEGIN { exit !(i + 0 >= m) }'; then
      echo "$idle"
      return 0
    fi
    if [ -n "${DRY:-}" ]; then
      echo "WARNING: CPU idle only ${idle}%, a real run would wait here until it reaches ${IDLE_MIN}%" >&2
      echo "$idle"
      return 0
    fi
    if [ "$IDLE_MAX_WAIT" -gt 0 ] && [ "$waited" -ge "$IDLE_MAX_WAIT" ]; then
      fail "CPU idle still only ${idle}% after waiting ${waited}s"
    fi
    {
      echo "$(date '+%H:%M:%S') CPU idle ${idle}% < ${IDLE_MIN}%, waiting ${IDLE_POLL}s (waited ${waited}s so far). Busiest processes:"
      ps -Ao pcpu,comm -r | head -n 4
    } >&2
    sleep "$IDLE_POLL"
    waited=$((waited + IDLE_POLL))
  done
}

# prints the CPU idle percentage once the machine is ready
check_environment() {
  [ -s cp.txt ] || fail "cp.txt missing or empty (./mvnw dependency:build-classpath -Dmdep.outputFile=cp.txt -Dmdep.includeScope=test)"
  [ -f target/test-classes/META-INF/BenchmarkList ] || fail "BenchmarkList missing, run ./mvnw clean test-compile"
  pmset -g batt | grep -q "AC Power" || fail "Not on AC power"
  wait_for_idle
}

write_conditions() {
  local file="$1" idle="$2"
  {
    echo "== Start =="; date
    echo "== Git =="; git rev-parse HEAD; git describe --tags --always; git status --porcelain
    echo "== Source tree (src) =="; git rev-parse HEAD:./src
    echo "== Wi-Fi =="; networksetup -getairportpower en0 2>&1 || true
    echo "== Power =="; pmset -g batt
    echo "== Thermal =="; pmset -g therm
    echo "== Load =="; uptime
    echo "== Memory pressure =="; memory_pressure | tail -n 3
    echo "== Swap =="; sysctl vm.swapusage
    echo "== CPU idle before run =="; echo "${idle}%"
  } > "$file"
}

run_stats() {
  guard_output results/rule-set-stats.csv
  if [ -n "${DRY:-}" ]; then echo "DRY RUN: stats would be written to results/rule-set-stats.csv"; return 0; fi
  mkdir -p results
  java $JVM_ARGS -cp "$CP" support.RuleSetStats results/rule-set-stats.csv
}

# memory <csv> <engine> <scenario> <ruleCount> <parameter>
memory() {
  java $JVM_ARGS -cp "$CP" support.ScenarioMemory "$@" || echo "$3;$2;$4;$5;ERROR" >> "$1"
}

memory_filter() {
  local engine rules selectivity
  for engine in $ENGINES; do for rules in 10 100 1000 5000; do for selectivity in 0.01 0.1; do
    memory "$1" "$engine" filtering "$rules" "$selectivity"
  done; done; done
}

memory_corr() {
  local engine rules conditions
  for engine in $ENGINES; do for rules in 100 1000 5000; do for conditions in 2 5; do
    memory "$1" "$engine" correlation "$rules" "$conditions"
  done; done; done
}

memory_agg() {
  local engine rules
  for engine in $ENGINES; do for rules in 10 100 1000 5000; do
    memory "$1" "$engine" aggregation "$rules" -
  done; done
}

# run_scenario <name> <JMH class> <memory function>; parameters come from the @Param defaults of the class
run_scenario() {
  local name="$1" benchmark="$2" memory_function="$3" dir="results/$1" idle
  guard_output "$dir/results.csv"
  check_source
  idle=$(check_environment)
  if [ -n "${DRY:-}" ]; then echo "DRY RUN: checks passed for ${name} (CPU idle ${idle}%), nothing measured"; return 0; fi
  mkdir -p "$dir"
  write_conditions "$dir/conditions.txt" "$idle"

  echo "Scenario ${name} (${benchmark})..."
  java -cp "$CP" org.openjdk.jmh.Main "$benchmark" -jvmArgs "$JVM_ARGS" -prof gc \
    -rf csv -rff "$dir/results.csv" | tee "$dir/output.txt"
  echo "Retained heap of every ${name} configuration..."
  "$memory_function" "$dir/memory.csv"

  { echo "== After run =="; date; pmset -g therm; uptime; } >> "$dir/conditions.txt"
}

# full class names, so that one benchmark's name is never part of another's
run_filter() { run_scenario filter benchmark.FilteringBenchmark memory_filter; }
run_corr()   { run_scenario corr benchmark.CorrelationBenchmark memory_corr; }
run_agg()    { run_scenario agg benchmark.AggregationBenchmark memory_agg; }

cooldown() { echo "Cooling down ${COOLDOWN}s..."; [ -n "${DRY:-}" ] || sleep "$COOLDOWN"; }

case "$MODE" in
  stats)  run_stats ;;
  filter) run_filter ;;
  corr)   run_corr ;;
  agg)    run_agg ;;
  all)
    run_stats
    run_filter
    cooldown
    run_corr
    cooldown
    run_agg
    ;;
  *) echo "Usage: $0 [stats|filter|corr|agg|all]" >&2; exit 1 ;;
esac
echo "Done."
