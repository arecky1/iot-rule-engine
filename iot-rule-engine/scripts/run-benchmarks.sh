#!/usr/bin/env bash
# Benchmark runner for the thesis.
# Usage: ./scripts/run-benchmarks.sh [stats|1|2|gc|agg|all]  (default: all)
#   stats  rule set statistics               -> results/rule-set-stats.csv
#   1      pass 1, engines custom,drools,drools-exec     -> results/run1/
#   2      pass 2, engines drools-exec,drools,custom     -> results/run2/
#   gc     GC profile                        -> results/gc/
#   agg    windowed aggregation (AVG, 60 s)  -> results/agg/   (not part of "all", long: prefill of 60 s of events per trial)
#   all    stats, 1, cooldown, 2, cooldown, gc  (about 2.5 h)
# Environment: DRY=1 only runs the checks, FORCE=1 allows overwriting existing results.
# Existing results are never overwritten and src/ must be committed and identical to pass 1.
set -euo pipefail

# keep the Mac awake for the whole run
if [ -z "${CAFFEINATED:-}" ]; then
  CAFFEINATED=1 exec caffeinate -i bash "$0" "$@"
fi
cd "$(dirname "$0")/.."

MODE="${1:-all}"
# rule counts measured in every mode; 2000 and 5000 show where the engines cross over
RULE_COUNTS="10,50,100,500,1000,2000,5000"
AGG_RULE_COUNTS="10,100,1000,2000,5000"
# 4 GB for every engine: building 5000 rules with the Drools executable model needs more than 2 GB
JVM_ARGS="-Xms4g -Xmx4g"
COOLDOWN=600
CP="target/test-classes:target/classes:$(cat cp.txt 2>/dev/null || true)"

fail() { echo "ERROR: $*" >&2; exit 1; }

guard_output() {
  if [ -z "${FORCE:-}" ] && [ -e "$1" ]; then
    fail "$1 already exists (FORCE=1 to overwrite)"
  fi
  return 0
}

source_tree() { git rev-parse HEAD:./src; }

# src/ must be committed, and for later passes identical to the code measured in pass 1
check_source() {
  [ -z "$(git status --porcelain -- src)" ] \
    || fail "Uncommitted changes in src/ (see: git status --porcelain -- src)"
  # pass 1 defines the reference code; the aggregation benchmark is a separate experiment
  if [ "$1" = "1" ] || [ "$1" = "agg" ]; then
    return 0
  fi
  if [ ! -f results/run1/conditions.txt ]; then
    echo "WARNING: results/run1/conditions.txt missing, cannot verify that src/ is the same as in pass 1" >&2
    return 0
  fi
  local ref_commit ref_tree
  ref_commit=$(awk '/^== Git ==/{getline; print; exit}' results/run1/conditions.txt)
  ref_tree=$(git rev-parse "${ref_commit}:./src" 2>/dev/null) \
    || fail "Cannot read src/ of the pass 1 commit (${ref_commit})"
  [ "$ref_tree" = "$(source_tree)" ] \
    || fail "src/ differs from the code measured in pass 1 (commit ${ref_commit}); results would not be comparable"
}

# prints the CPU idle percentage on success
check_environment() {
  [ -s cp.txt ] || fail "cp.txt missing or empty (./mvnw dependency:build-classpath -Dmdep.outputFile=cp.txt -Dmdep.includeScope=test)"
  [ -f target/test-classes/META-INF/BenchmarkList ] || fail "BenchmarkList missing, run ./mvnw clean test-compile"
  pmset -g batt | grep -q "AC Power" || fail "Not on AC power"
  local idle
  idle=$(top -l 2 -s 3 -n 0 | grep "CPU usage" | tail -1 | awk '{print $7}' | tr -d '%' | tr ',' '.')
  awk -v i="$idle" 'BEGIN { exit !(i + 0 >= 90) }' || fail "CPU idle only ${idle}%, close other programs"
  echo "$idle"
}

run_stats() {
  guard_output results/rule-set-stats.csv
  if [ -n "${DRY:-}" ]; then echo "DRY RUN: stats would be written to results/rule-set-stats.csv"; return 0; fi
  mkdir -p results
  java -cp "$CP" support.RuleSetStats results/rule-set-stats.csv
}

run_pass() {
  local n="$1" engines="$2" dir="results/run$1" idle
  guard_output "$dir/engine-results.csv"
  check_source "$n"
  idle=$(check_environment)
  if [ -n "${DRY:-}" ]; then echo "DRY RUN: checks passed for pass ${n} (CPU idle ${idle}%), nothing measured"; return 0; fi
  mkdir -p "$dir"
  {
    echo "== Start =="; date
    echo "== Git =="; git rev-parse HEAD; git describe --tags --always; git status --porcelain
    echo "== Source tree (src) =="; source_tree
    echo "== Engines order =="; echo "$engines"
    echo "== Wi-Fi =="; networksetup -getairportpower en0 2>&1 || true
    echo "== Power =="; pmset -g batt
    echo "== Thermal =="; pmset -g therm
    echo "== Load =="; uptime
    echo "== Memory pressure =="; memory_pressure | tail -n 3
    echo "== Swap =="; sysctl vm.swapusage
    echo "== CPU idle before pass =="; echo "${idle}%"
  } > "$dir/conditions.txt"

  echo "Pass ${n} (engines: ${engines}), about 55 min..."
  java -cp "$CP" org.openjdk.jmh.Main EngineBenchmark \
    -jvmArgs "$JVM_ARGS" -p "engine=${engines}" -p "ruleCount=${RULE_COUNTS}" \
    -rf csv -rff "$dir/engine-results.csv" | tee "$dir/engine-output.txt"

  { echo "== After pass =="; date; pmset -g therm; uptime; } >> "$dir/conditions.txt"
}

run_gc() {
  guard_output results/gc/engine-gc.csv
  check_source gc
  check_environment > /dev/null
  if [ -n "${DRY:-}" ]; then echo "DRY RUN: checks passed for the GC profile, nothing measured"; return 0; fi
  mkdir -p results/gc
  echo "GC profile (about 15 min)..."
  java -cp "$CP" org.openjdk.jmh.Main EngineBenchmark \
    -jvmArgs "$JVM_ARGS" -bm avgt -prof gc -p ruleCount=100,500,1000,2000,5000 -p engine=custom,drools,drools-exec \
    -rf csv -rff results/gc/engine-gc.csv | tee results/gc/engine-gc-output.txt
}

run_agg() {
  guard_output results/agg/aggregation-results.csv
  check_source agg
  check_environment > /dev/null
  if [ -n "${DRY:-}" ]; then echo "DRY RUN: checks passed for the aggregation benchmark, nothing measured"; return 0; fi
  mkdir -p results/agg
  { echo "== Start =="; date; echo "== Git =="; git rev-parse HEAD; git status --porcelain; echo "== Thermal =="; pmset -g therm; } \
    > results/agg/conditions.txt
  echo "Aggregation benchmark..."
  java -cp "$CP" org.openjdk.jmh.Main AggregationBenchmark \
    -jvmArgs "$JVM_ARGS" -prof gc -p "ruleCount=${AGG_RULE_COUNTS}" \
    -rf csv -rff results/agg/aggregation-results.csv | tee results/agg/aggregation-output.txt
  echo "Retained heap after filling the windows (one JVM per configuration)..."
  local engine rules eps
  for engine in custom drools drools-exec; do
    for rules in ${AGG_RULE_COUNTS//,/ }; do
      for eps in 10 100 1000; do
        java $JVM_ARGS -cp "$CP" support.AggregationMemory "$engine" "$rules" "$eps" results/agg/memory.csv \
          || echo "$engine;$rules;$eps;60;ERROR" >> results/agg/memory.csv
      done
    done
  done
  { echo "== End =="; date; pmset -g therm; } >> results/agg/conditions.txt
}

case "$MODE" in
  stats) run_stats ;;
  1)     run_pass 1 "custom,drools,drools-exec" ;;
  2)     run_pass 2 "drools-exec,drools,custom" ;;
  gc)    run_gc ;;
  agg)   run_agg ;;
  all)
    run_stats
    run_pass 1 "custom,drools,drools-exec"
    echo "Cooling down ${COOLDOWN}s..."; sleep "$COOLDOWN"
    run_pass 2 "drools-exec,drools,custom"
    echo "Cooling down ${COOLDOWN}s..."; sleep "$COOLDOWN"
    run_gc
    ;;
  *) echo "Usage: $0 [stats|1|2|gc|agg|all]" >&2; exit 1 ;;
esac
echo "Done. Next: python analysis/plot_results.py"