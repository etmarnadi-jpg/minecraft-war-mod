#!/bin/zsh
# Ethan's rule (13 Oct): "If anything starts affecting the testing, kill the game I play and use the memory for testing."
# Every 10 s: if his PLAY game (gameDir ~/builds/minecraft-play) is open AND (a self-test game is running OR war/want-memory exists)
# AND the Mac is short of memory (free < 30% or pressure level 4), the play game gets a normal close (SIGTERM saves the world),
# and a Mac notification says so. Never touches his real-folder game or the test game. Log: war/play-guard.log.
B="${0:A:h:h}"; PLAY="$HOME/builds/minecraft-play"; LOG="$B/war/play-guard.log"; PIDF="$B/war/play-guard.pid"
[ -f "$PIDF" ] && kill -0 "$(cat "$PIDF")" 2>/dev/null && { echo "already running"; exit 0; }
echo $$ > "$PIDF"; echo "$(date '+%F %T') guard started" >> "$LOG"
while true; do
  if pgrep -f "gameDir $PLAY( |\$)" >/dev/null; then
    if pgrep -f "gameDir $B/testrun" >/dev/null || [ -f "$B/war/want-memory" ]; then
      free=$(memory_pressure 2>/dev/null | awk '/free percentage/{gsub("%","",$NF); print $NF}')
      lvl=$(sysctl -n kern.memorystatus_vm_pressure_level)
      if [ "${free:-100}" -lt 30 ] || [ "$lvl" -ge 4 ] || [ -f "$B/war/want-memory" ]; then
        echo "$(date '+%F %T') closing play game: free=${free}% level=$lvl wantflag=$([ -f "$B/war/want-memory" ] && echo yes || echo no)" >> "$LOG"
        pkill -TERM -f "gameDir $PLAY( |\$)"
        osascript -e 'display notification "Your play game was closed so the test can use the memory. Open it again when the test is done." with title "Java Play"' 2>/dev/null
        sleep 30
      fi
    fi
  fi
  sleep 10
done
