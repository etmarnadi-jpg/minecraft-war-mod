# Minecraft window fix (6 Oct 2026)

Problem: game always opened on the MacBook screen and the mouse could not leave it after Esc.

Done:
- options.txt: exclusiveFullscreen:false (this was what locked the game to the MacBook and trapped the mouse). Backup: options.txt.before-windowfix.
- "Minecraft Fast" profile window size 1600x900. Backup: launcher_profiles.json.before-windowfix.
- Small add-on mods/windowfix-1.0.0.jar (source here, rebuild with ./build.sh): opens the game on the monitor the mouse is on.

How to use: F11 switches full screen on/off. Out of full screen the window drags to any monitor.
Full screen goes onto whichever monitor the window is on, and Esc lets the mouse out.

Status:
- Moving the game to a Dell and full screen there: works (Ethan did it, 19:19).
- Auto-opening on the launcher's monitor: not proven. Test run was mixed with full screen being saved back on.
  Proving step: quit the game, launch once from the launcher on a Dell, check where it opens.
