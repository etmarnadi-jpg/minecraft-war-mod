#!/bin/zsh
# One shot: wait until no self-test game is running and memory is fine, then open Ethan's play copy in "Claude world" again.
B="${0:A:h:h}"; P="$HOME/builds/minecraft-play"
while pgrep -f "gameDir $B/testrun" >/dev/null; do sleep 10; done
sleep 20; pgrep -f "gameDir $B/testrun" >/dev/null && exec "$0"
echo "$(date '+%F %T') test finished: reopening play game" >> "$B/war/play-guard.log"
/usr/bin/python3 "$P/launch/launch-play.py" "Claude world"
