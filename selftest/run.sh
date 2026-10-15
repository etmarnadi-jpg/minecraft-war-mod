#!/bin/zsh
# Runs the scripted end-to-end check of the mod in a throwaway copy of the world (testrun/). Prints the [BCTEST] lines.
# Needs a saved launch command in $ARGV (json list); selftest/run-bg.sh makes it.
# Safe to run while Ethan plays (rules of 12 Oct 2026, war/PROGRESS.md "Ethan plays while we build"):
#  - never touches his game or the real mods folder: the jar under test is the build output ($B/bedrockcontrols-2.0.0.jar),
#    the other mods are copied (read only) from the real mods folder
#  - the world is the stable snapshot testworld/<WORLD> when it exists (his live save can be mid-write), else the real save
#  - muted (master volume 0), 2 GB heap, starts only when memory pressure is not critical; if it turns critical the TEST game
#    alone is stopped, and the run waits and starts again (up to 3 tries). Same tests every time, nothing skipped.
B="${0:A:h:h}"; M=~/Library/Application\ Support/minecraft; T=$B/testrun
ARGV=${ARGV:?set ARGV to the json argv file}
W="${WORLD:-Claude world}"
SRC="$B/testworld/$W"; [ -d "$SRC" ] || SRC="$M/saves/$W"
pressure() { sysctl -n kern.memorystatus_vm_pressure_level; }   # 1 normal, 2 warning, 4 critical
stop_test() { pkill -TERM -f "gameDir $T" 2>/dev/null; for i in {1..20}; do pgrep -f "gameDir $T" >/dev/null || return 0; sleep 1; done; pkill -KILL -f "gameDir $T" 2>/dev/null; }
stop_test
trap 'stop_test; exit 143' TERM INT HUP   # if this script is stopped (mac-heavy, Ctrl-C), the test game goes too
for attempt in 1 2 3; do
  for i in {1..60}; do [ "$(pressure)" -lt 4 ] && break; echo "memory pressure critical: waiting before the test game starts"; sleep 10; done
  if [ "$(pressure)" -ge 4 ]; then echo "memory pressure stayed critical: test NOT run"; exit 1; fi
  if [ "${KEEP:-0}" = 1 ] && [ -d "$T/saves/BCTEST" ]; then   # KEEP=1: the world of the last run is kept (the restart check, BCTEST_ONLY=warbuild2)
    rm -f "$T/saves/BCTEST/session.lock" "$T/logs/latest.log"; rm -f "$T"/mods/*.jar
  else
    rm -rf "$T"; mkdir -p "$T/saves" "$T/mods"
    cp -R "$SRC" "$T/saves/BCTEST"; rm -f "$T/saves/BCTEST/session.lock"
    [ -f "$M/warvillage.site" ] && cp "$M/warvillage.site" "$T/"   # the old village's place (phase 10 keeps the city and the base away from it)
    [ -f "$B/testworld/$W.sites" ] && cp "$B/testworld/$W.sites" "$T/warwar.sites"   # phase 11: a built world's places (the city, the base, the buttons) go with it
  fi
  [ "${BCTEST_ONLY:-}" = warbuild ] && touch "$T/warbuild.once"   # phase 10: the build starts from the marker, as in Ethan's world
  cp "$M/options.txt" "$T/options.txt"
  sed -i '' 's/^pauseOnLostFocus:true/pauseOnLostFocus:false/; s/^fullscreen:true/fullscreen:false/; s/^soundCategory_master:.*/soundCategory_master:0.0/' "$T/options.txt"
  grep -q '^soundCategory_master:' "$T/options.txt" || echo 'soundCategory_master:0.0' >> "$T/options.txt"
  for j in "$M"/mods/*.jar; do case "${j:t}" in bedrockcontrols-*) ;; *) cp "$j" "$T/mods/";; esac; done
  # TEST_JAR (phase 12): measure another build, e.g. the last phase's, under the same test
  cp "${TEST_JAR:-$B/bedrockcontrols-2.0.0.jar}" "$T/mods/bedrockcontrols-2.0.0.jar"; cp "$B/selftest/bctest.jar" "$T/mods/"
  echo "test: jar under test $(shasum "${TEST_JAR:-$B/bedrockcontrols-2.0.0.jar}" | cut -c1-12) (${TEST_JAR:-build output}), world from ${SRC#$B/}, try $attempt" >&2
  python3 -I - "$ARGV" "$T" <<'PY'
import json,subprocess,sys
import os
a=json.load(open(sys.argv[1])); T=sys.argv[2]
real=os.environ.get("REAL")=="1"
if not real:
    # light on memory next to Ethan's game: 2 GB cap, small start heap, no pre-touching of the heap
    a=["-Xmx2G" if x.startswith("-Xmx") else "-Xms256M" if x.startswith("-Xms") else x for x in a if x != "-XX:+AlwaysPreTouch"]
    if "-Xmx2G" not in a: a.insert(1,"-Xmx2G")
# phase 12: REAL=1 keeps the launcher's own heap and JVM flags (Ethan's real settings) and a REAL_W x REAL_H window;
# JVM_EXTRA adds flags after the java path (@T@ = the test folder), e.g. a GC log
for x in reversed(os.environ.get("JVM_EXTRA","").split()): a.insert(1,x.replace("@T@",T))
a[a.index("--gameDir")+1]=T
a[a.index("--quickPlaySingleplayer")+1]="BCTEST"
a[a.index("--width")+1]=os.environ.get("REAL_W","1920") if real else "854"; a[a.index("--height")+1]=os.environ.get("REAL_H","1080") if real else "480"
print("test: JVM flags " + " ".join(x for x in a[1:a.index("net.fabricmc.loader.impl.launch.knot.KnotClient")] if x.startswith("-X")) + ", window " + a[a.index("--width")+1] + "x" + a[a.index("--height")+1], file=sys.stderr)
subprocess.Popen(a,cwd=T,stdout=open(T+"/out.log","w"),stderr=subprocess.STDOUT,start_new_session=True)
PY
  crit=0
  for i in {1..2400}; do   # 120 min: phase 11 added the war (about 25 min); 75 min before: phase 10 added building the city and the base (about 10-20 min); before that 45 min: phase 7 added the helicopters (about 8 min); phase 3 added the jet checks (about 2.5 min), phase 4 the big tank (about 3 min), phase 5 the soldiers (about 6 min)
    sleep 3
    grep -q "BCTEST\] \(DONE\|ERROR\)" "$T/logs/latest.log" 2>/dev/null && break
    if [ "$(pressure)" -ge 4 ]; then crit=1; break; fi
    if [ $i -gt 3 ] && ! pgrep -f "gameDir $T" >/dev/null; then crit=2; break; fi   # the test game closed by itself
  done
  if [ $crit = 2 ]; then
    echo "the test game stopped before the tests finished (last log line: $(tail -1 "$T/logs/latest.log" | cut -c1-120)); the whole test runs again" >&2
    cp "$T/logs/latest.log" "$B/selftest/stopped-early-$attempt.log" 2>/dev/null; sleep 20; continue
  fi
  if [ $crit = 1 ]; then
    echo "memory pressure turned critical: stopped the TEST game only; waiting 60 s, then the whole test runs again" >&2
    stop_test; sleep 60; continue
  fi
  break
done
trap - TERM INT HUP
grep "BCTEST" "$T/logs/latest.log" | sed 's/.*\[BCTEST\]/[BCTEST]/'
stop_test
