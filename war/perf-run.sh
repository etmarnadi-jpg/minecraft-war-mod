#!/bin/zsh
# War phase 12: one performance run (BCTEST_ONLY=perf on "War world") and its results kept in logs/phase12/<name>/
# (log, PERF lines, GC log, flight recording, the 12 pictures). Usage: war/perf-run.sh <name> [REAL=1 etc. in the environment]
set -u
B="${0:A:h:h}"; N=${1:?name}; O="$B/logs/phase12/$N"; T="$B/testrun"
mkdir -p "$O"
export BCTEST_ONLY=perf
export JVM_EXTRA="${JVM_EXTRA:-} -Xlog:gc:file=@T@/gc.log:uptime -XX:FlightRecorderOptions:stackdepth=256"
echo "perf run $N: REAL=${REAL:-0} start $(date +%T)" | tee "$O/run.txt"
"$B/selftest/run-bg.sh" "War world" 2>&1 | tee -a "$O/run.txt"
cp "$T/logs/latest.log" "$O/latest.log" 2>/dev/null
cp "$T/gc.log" "$O/gc.log" 2>/dev/null
cp "$T/perf-war.jfr" "$O/perf-war.jfr" 2>/dev/null; cp "$T/perf-peace.jfr" "$O/perf-peace.jfr" 2>/dev/null
mkdir -p "$O/screens"; cp "$T"/screenshots/p12-*.png "$O/screens/" 2>/dev/null
grep -a "PERF\|\[perf\]" "$O/latest.log" > "$O/perf.txt"
echo "perf run $N: end $(date +%T)" | tee -a "$O/run.txt"
