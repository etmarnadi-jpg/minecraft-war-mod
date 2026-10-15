#!/usr/bin/env python3
# Starts Minecraft Java (Fabric profile "Minecraft Fast", with the Bedrock Controls mod) directly,
# no launcher window. Used by ~/Applications/Java.app (Spotlight: "java").
# The JVM flags live in argv.template.json. War phase 12 (15 Oct 2026): -Xms2G -Xmx5G, G1 with MaxGCPauseMillis=30, the JVM's
# own GC thread counts (ParallelGCThreads=4 ConcGCThreads=2 made the pauses longer: war/PROGRESS.md "Phase 12");
# UseTransparentHugePages is not accepted on macOS; StringDeduplication was not added (not measured as useful).
import json, os, subprocess, sys
HOME = os.path.expanduser("~")
MC = HOME + "/Library/Application Support/minecraft"
HERE = os.path.dirname(os.path.abspath(__file__))

def running():
    out = subprocess.run(["pgrep", "-f", "FabricMcEmu=.*--gameDir " + MC], capture_output=True, text=True).stdout.split()
    return [p for p in out if p != str(os.getpid())]

pids = running()
if pids:  # already open: just bring it to the front
    subprocess.run(["osascript", "-e",
        'tell application "System Events" to set frontmost of (first process whose unix id is %s) to true' % pids[0]],
        capture_output=True)
    sys.exit(0)

acc = json.load(open(MC + "/launcher_accounts.json"))["accounts"]
token = next(iter(acc.values()))["accessToken"]   # the official launcher keeps this fresh
argv = [token if t == "@TOKEN@" else t for t in json.load(open(HERE + "/argv.template.json"))]
if len(sys.argv) > 1:   # optional: world name to open straight away
    argv += ["--quickPlaySingleplayer", sys.argv[1]]
os.makedirs(HERE + "/logs", exist_ok=True)
subprocess.Popen(argv, cwd=MC, stdout=open(HERE + "/logs/last-launch.log", "w"),
                 stderr=subprocess.STDOUT, start_new_session=True)
