#!/bin/zsh
# Installs a staged mod jar the next time Ethan's real game is closed (war build, 12 Oct 2026).
# Every 20 s: if staged/bedrockcontrols-2.0.0.jar exists and no process runs the real gameDir, the old installed jar goes to
# backups/installed-<time>.jar, the staged jar is copied into the real mods folder, checked byte for byte, and removed from
# staged/. Everything is logged in war/install.log. It never closes or touches a running game.
#   war/install-when-closed.sh            run forever (start once: nohup war/install-when-closed.sh >/dev/null 2>&1 &)
#   war/install-when-closed.sh --dry-run  one check, says what it would do, changes nothing
B="${0:A:h:h}"
M="${WAR_MC_DIR:-$HOME/Library/Application Support/minecraft}"   # override only to test the script
JAR=bedrockcontrols-2.0.0.jar
S="${WAR_STAGED:-$B/staged/$JAR}"
LOG="${WAR_LOG:-$B/war/install.log}"
PIDF="$B/war/install-when-closed.pid"
game_open() { pgrep -f "gameDir $M( |\$)" >/dev/null; }
log() { echo "$(date '+%Y-%m-%d %H:%M:%S') $*" >> "$LOG"; }
once() {   # $1 = dry
  [ -f "$S" ] || { [ -n "$1" ] && echo "dry run: nothing staged ($S missing): would do nothing"; return; }
  if game_open; then
    [ -n "$1" ] && echo "dry run: a jar is staged but Ethan's game is open: would wait"
    return
  fi
  if [ -n "$1" ]; then echo "dry run: a jar is staged and the game is closed: would back up $M/mods/$JAR and install $S"; return; fi
  mkdir -p "$B/backups"
  local bk="$B/backups/installed-$(date +%Y%m%d-%H%M%S).jar"
  [ -f "$M/mods/$JAR" ] && cp "$M/mods/$JAR" "$bk"
  cp "$S" "$M/mods/$JAR.tmp" && mv "$M/mods/$JAR.tmp" "$M/mods/$JAR"
  if cmp -s "$S" "$M/mods/$JAR"; then
    rm -f "$S"; log "installed the staged jar ($(shasum "$M/mods/$JAR" | cut -c1-12)), old one kept in $bk"
  else
    log "ERROR: installed jar differs from the staged one, staged jar kept"
  fi
}
if [ "$1" = "--dry-run" ]; then once dry; exit 0; fi
if [ "$1" = "--once" ]; then once; exit 0; fi   # one real check (used to test the script on a fake folder)
if [ -f "$PIDF" ] && kill -0 "$(cat "$PIDF")" 2>/dev/null; then echo "already running (pid $(cat "$PIDF"))"; exit 0; fi
echo $$ > "$PIDF"
log "watcher started (pid $$)"
while true; do once; sleep 20; done
