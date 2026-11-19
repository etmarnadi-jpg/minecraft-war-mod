---
name: ethan-plays-while-building
description: Since 12 Oct 2026 Ethan plays Minecraft while builders work: never close his game or write the real mods folder; stage + watcher; selftest beside his game is slower and old timing tests flake
metadata:
  type: project
---
Ethan plays his real Minecraft while war-mod builders work (session manager rule, 2026-10-12). Never close/kill his game (java with --gameDir ~/Library/Application Support/minecraft); never write the real mods folder while it runs; `./build.sh --stage` + `war/install-when-closed.sh` (watcher) installs on his next close. Full rules: war/PROGRESS.md section "Ethan plays while we build".

**Why:** he wants to keep playing with no quality drop while phases are built.

**How to apply:** test the build output via selftest/run-bg.sh (muted, 2 GB, memory-pressure aware). With his game open the test game runs at low priority (mac-heavy) and old timing tests (Doom 30/31/32, T-G1, T-G7, 40 SKIP) flaked in phase 2 runs; a clean all-pass run still needs his game closed. Time new checks in server ticks, not client ticks.
