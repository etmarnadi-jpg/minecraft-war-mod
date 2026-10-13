#!/bin/zsh
# Runs the full selftest without taking Ethan's mouse or keyboard (war phase 1, 12 Oct 2026).
#  - builds the launch command (login token read from the launcher file, written only to a private 600 temp file, never printed)
#  - SDL_MAC_BACKGROUND_APP=1: Minecraft 26.3 uses SDL3; this makes the game a background app that never takes focus
#  - a watcher hands focus back if the game ever comes to the front (logged in $OUT/focus.log)
#  - caffeinate keeps the screen on; ~/bin/mac-heavy keeps it to one heavy job at a time
# Usage: selftest/run-bg.sh [world]   (default "Claude world"). Close the real game first; install the jar first.
# Results: printed [BCTEST] lines; full log testrun/logs/latest.log; screenshots testrun/screenshots/.
set -u
B="${0:A:h:h}"
OUT=$(mktemp -d "${TMPDIR:-/tmp}/bctest.XXXXXX")
if pgrep -f "FabricMcEmu.*--gameDir $HOME/Library/Application Support/minecraft" >/dev/null; then
  echo "the real game is open: close it first (PICK-UP.md)"; exit 1
fi
python3 -I - "$OUT/argv.json" "$B" <<'PY'
import json, os, sys
MC = os.path.expanduser("~/Library/Application Support/minecraft")
token = next(iter(json.load(open(MC + "/launcher_accounts.json"))["accounts"].values()))["accessToken"]
a = [token if t == "@TOKEN@" else t for t in json.load(open(sys.argv[2] + "/launch/argv.template.json"))]
a += ["--quickPlaySingleplayer", "X"]
fd = os.open(sys.argv[1], os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
os.write(fd, json.dumps(a).encode()); os.close(fd)
PY
export SDL_MAC_BACKGROUND_APP=1 SDL_WINDOW_ACTIVATE_WHEN_SHOWN=0
( last=""
  while [ ! -f "$OUT/done" ]; do
    f=$(osascript -e 'tell application "System Events" to get name of first process whose frontmost is true' 2>/dev/null)
    if [ "$f" = "java" ]; then
      echo "$(date +%T) the game took focus, handed back to $last" >> "$OUT/focus.log"
      [ -n "$last" ] && osascript -e "tell application \"$last\" to activate" 2>/dev/null
    elif [ -n "$f" ]; then last=$f; fi
    sleep 0.3
  done ) &
WORLD="${1:-Claude world}" ARGV="$OUT/argv.json" caffeinate -dims ~/bin/mac-heavy zsh "$B/selftest/run.sh"
touch "$OUT/done"; sleep 1
rm -f "$OUT/argv.json"
if [ -f "$OUT/focus.log" ]; then echo "FOCUS: the game came to the front:"; cat "$OUT/focus.log"; else echo "focus: the game never came to the front"; fi
