#!/bin/zsh
# Runs the scripted end-to-end check of the mod in a throwaway copy of the world (testrun/).
# Needs a saved launch command in $ARGV (json list). Prints the [BCTEST] lines.
set -e
B="${0:A:h:h}"; M=~/Library/Application\ Support/minecraft; T=$B/testrun
ARGV=${ARGV:?set ARGV to the json argv file}
pkill -TERM -f "gameDir $T" 2>/dev/null || true; sleep 3
rm -rf "$T"; mkdir -p "$T/saves" "$T/mods"
cp -R "$M/saves/${WORLD:-Ethan's world}" "$T/saves/BCTEST"
cp "$M/options.txt" "$T/options.txt"; sed -i '' 's/^pauseOnLostFocus:true/pauseOnLostFocus:false/; s/^fullscreen:true/fullscreen:false/' "$T/options.txt"
cp "$M"/mods/*.jar "$T/mods/"; cp $B/selftest/bctest.jar "$T/mods/"
python3 -I - "$ARGV" "$T" <<'PY'
import json,subprocess,sys
a=json.load(open(sys.argv[1])); T=sys.argv[2]
a[a.index("--gameDir")+1]=T
a[a.index("--quickPlaySingleplayer")+1]="BCTEST"
a[a.index("--width")+1]="854"; a[a.index("--height")+1]="480"
subprocess.Popen(a,cwd=T,stdout=open(T+"/out.log","w"),stderr=subprocess.STDOUT,start_new_session=True)
PY
for i in {1..150}; do sleep 3; grep -q "BCTEST\] \(DONE\|ERROR\)" "$T/logs/latest.log" 2>/dev/null && break; done
grep "BCTEST" "$T/logs/latest.log" | sed 's/.*\[BCTEST\]/[BCTEST]/'
pkill -TERM -f "gameDir $T" || true
