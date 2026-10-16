# Manager checklist for the very end of the war build (Ethan, 12 Oct night: "put the computer to sleep once you're done")
1. After phase 12, Astra hunt, fix round, FINAL-REPORT.md, PDF on Desktop, PICK-UP.md updated: all verified.
2. Stop the keep-awake: `pkill -f keep-awake-for-builds; pkill -f "caffeinate -dims"` (check `pmset -g assertions` shows no caffeinate hold).
3. Make sure the install-when-closed watcher has nothing staged that still needs a game-closed install (it only needs the game closed, which it is).
4. Put the Mac to sleep: `pmset sleepnow` (or `osascript -e 'tell application "System Events" to sleep'`). Do this LAST, after the final chat report is written, because sleeping pauses everything.
5. Also do this if the week's usage runs out and the build stops: write the status, then sleep the Mac.

(13 Oct) Before the final install: run ~/builds/minecraft-play/refresh-mod.sh so his play copy gets the finished mod, then check cmp. His old worlds there stay as they are.
