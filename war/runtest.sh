#!/bin/zsh
# runtest.sh <name> <out> [world]: one self-test run; while Ethan's play game is open, the test game runs on the background cores
cd ~/builds/minecraft-java-mods
( for i in {1..120}; do P=$(pgrep -f "gameDir.*testrun" | head -1); if [ -n "$P" ]; then pgrep -f "gameDir $HOME/builds/minecraft-play" >/dev/null && taskpolicy -b -p $P && echo "clamped $P to background cores"; break; fi; sleep 2; done ) &
BCTEST_ONLY="$1" ~/bin/mac-heavy selftest/run-bg.sh "${3:-War world}" > "$2" 2>&1
echo exit $?
