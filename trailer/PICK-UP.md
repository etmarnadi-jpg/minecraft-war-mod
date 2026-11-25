# PICK-UP: the Java Play trailer ("WAR MACHINES"), for a new Claude Sonnet 5.5 session

Written 20 Oct 2026. Nothing is filmed or built yet. Ethan starts this when he wants, with: "start working on java play trailer". Do not start anything before he says that.

READ FIRST: read ALL of these before you do anything else, in this order, so nothing is unclear:
1. this file (all of it)
2. `~/builds/minecraft-java-mods/trailer/RESEARCH-INFINITY-WAR-ENDGAME.md` (the style: Infinity War's size plus Endgame's grief, the beat sheet, the 9 spoken lines, the voice rules)
3. `~/builds/minecraft-java-mods/war/SPEC-13-trailer.md` (the full spec: file names, sizes, how to render, how to edit, music, proof; its ADDENDUM 20 Oct at the bottom adds the spoken voices; where the research file differs, the research file wins)
4. `~/TRUTH.md` (voices, keys, models: lines on Cartesia and Deepgram) and `~/USAGE-RULES.md` and `~/TIMELINE-RULES.md`
5. `~/builds/minecraft-java-mods/war/PROGRESS.md` (test gate, play-copy rule, the picture machinery, `tick freeze`) and `~/builds/minecraft-java-mods/PICK-UP.md` (folder map)
6. `~/builds/minecraft-java-mods/war/PHASE-14-REPORT.md` (the newest state of the game, bottom first) and the other `war/PHASE-*-REPORT.md` as needed for what exists to show
7. `~/builds/minecraft-java-mods/selftest/src/ethan/bctest` (how pictures are taken and scenes staged)
If any is missing or disagrees, say so first, and follow TRUTH.md.

## The job in one paragraph
Make one finished movie-theater trailer of the war game: `WAR-MACHINES-trailer.mp4` (100-150 s, 2.39:1, 60 fps if clean, H.264 or HEVC, AAC) and a 30 s teaser `WAR-MACHINES-teaser.mp4`, in the Desktop folder `~/Desktop/5 Screenshots and recordings/War Machines trailer/` (the folder exists; it already holds the research PDF). Style: Infinity War trailer size and escalation joined to the Endgame trailer's quiet grief (quiet and sad first, a hard turn, fast and huge, one silent beat, a last big charge, the title built from falling dust that turns to steel). Done means the file exists, plays, and you have LOOKED at it frame by frame and measured its sound (SPEC-13 "Proof").

## Ethan's words (his words are the spec)
- 14 Oct: "can you put together a gameplay trailer of all of it that is movie theater style and very fast paced and high quality ... use cinematic shots and stuff, and make the video, this is the goal, reach it". And: "it should be like avengers infinity trailer dramatic style, research by yourself, and get the result".
- 20 Oct: "I want to make the cinematic avengers infinity war style trailer, first research all the frames for the popular one, and combine the feeling with the popular trailer of avengers endgame" (the research is done: file 2 above).
- 20 Oct: "make sure the dialogue said is all human sounding, like it's all human voices that are masculine the dialogue said by the characters in the trailer."

## Where things stand (20 Oct 2026)
- The war game is meant to be FROZEN (phase 14, a local Opus session, 16 Oct, is the newest report; last commit `26dd844` of 16 Oct). BUT the folder is not clean (checked 20 Oct 16:55): `git status` shows 87 changed files, 35 of them mod source (`src/`, 1107 added lines: Artillery, Doom, Flag, Golems, KeepDefence, Militia, Radio, VillageDefender and more) and the test code, never committed; the newest built jar `~/builds/minecraft-java-mods/bedrockcontrols-2.0.0.jar` is dated 17 Oct 12:07, while the jar installed in the game's mods folder is dated 15 Oct 21:42 and `cmp` says they DIFFER. So which version is the final game is NOT proven. First step, before any filming: read the bottom of `war/PHASE-14-REPORT.md` (items 96 to 121 and the state at the end), `git diff --stat`, and `ls -l` of both jars, decide which build is the final one (the newest build that passed its tests), install it into the real folder with `./build.sh --install` (never while a game with that folder is open; the watcher `war/install-when-closed.sh` exists), then `cmp` the two jars and write down in `trailer/REPORT.md` which build you filmed. Film from it; change nothing in the mod (a small trailer hook only behind a dev flag that is off in the installed jar; `cmp` proves it). Do not commit or discard the uncommitted source: it is another session's work.
- "Java Play" = `~/builds/minecraft-play` (Ethan's own play copy, frozen at the phase-7 jar, no city or base in his worlds). NEVER touch, install into, test in or kill anything under it. Film in the REAL folder (`~/Library/Application Support/minecraft`, world `Claude world`, which has Stonehaven and Fort Iron) using a COPY of that world made for filming (in `testrun/` or `trailer/`), never Ethan's worlds. Check that the city and the base are really in the copy before filming; if not, read `war/PHASE-10-REPORT.md` for how they are built.
- Research (the style, the beat sheet, 9 spoken lines) is written. The Desktop PDF of it is `TRAILER-RESEARCH-Infinity-War-Endgame.pdf`.
- ffmpeg and ffprobe are installed (`/opt/homebrew/bin/`). The voice check needs nothing paid.

## The runs (the promise in `~/builds/TIMELINES.md`, 20 Oct row: likely about 21 h of machine time, worst about 35 h)
You do it yourself end to end (USAGE-RULES: no helper agents for the build; read-only Sonnet/Haiku readers are fine). Tell Ethan the finish time using `~/bin/timeline` when he says go, then one line each time it changes.
1. **Run A, shots and takes:** the cinematic camera tool (keyframed path, easing, shake, orbit, follow), frame-by-frame capture at 1920 x 1080 with `/tick freeze` or low `/tick rate`, tooling in `trailer/` (not in the jar). Stage and film the takes for the beat sheet; look at every shot; re-shoot bad ones. Keep shots on disk as encoded intermediates and delete the PNG frames after encoding (disk under 30 GB).
2. **Run A2, voices and score:** make the 9 spoken lines (below), then the original music score in code (Python synthesis) and the sound effects from the game's own sound files.
3. **Run B, edit and mix:** ffmpeg cut from a shot list on the beat grid, grade, bars, grain, text cards, title; mix voices, music and effects at about -14 LUFS, true peak under -1 dB.
4. **Run C, polish and proof:** contact sheets, a still of every shot, loudness, beat-grid test, full decode with no errors, the teaser, `trailer/REPORT.md`. Then one look-through and ONE fix round (never a third unless Ethan asks), then freeze.

## The voices (hard rule from Ethan, 20 Oct)
Every spoken line is a real-sounding MASCULINE HUMAN voice. No robot voice, no Mac `say` voice, never ElevenLabs, never pay.
- Source: a Cartesia male voice on the FREE credit of account C or D (TRUTH.md: Cartesia accounts A, C, D may be used up on tests; never B, never add a card). Keys are Spark files in `~/ethan/secrets` (never print or copy a key into a doc; use it in a script and clear the variable). Deepgram credit is kept for the real receptionist: Deepgram only for a short proof run, or with Ethan's yes.
- First step: confirm a key answers (a tiny test line). If this session is blocked from reading the key (a permission prompt: it was blocked on 20 Oct when the secrets folder was listed), say so plainly and ask Ethan once; do not work around it.
- Four voices, each a different age and sound: young sentry (quiet), elder (warm baritone), fort commander (cold, gets a radio crackle), wall captain and pilot (rough, clipped, radio), plus a deep narrator.
- The nine lines (original; the research file section 7 has the times):
  1. Sentry: "If anyone finds this, tell them we held the wall as long as we could."
  2. Elder: "They will come at dawn. They always do."
  3. Young defender: "How many?"
  4. Elder: "More than we have."
  5. Fort commander: "Every jet in the air. Every tank on the road. Nothing stops us."
  6. Wall captain: "Hold the wall! Hold it till the last man!"
  7. Pilot: "Wings up. Going in."
  8. Elder, near a whisper: "We do not leave. Not today."
  9. Narrator: "Two sides. One flag."
- Check every clip: pitch in a man's range (about 85-155 Hz, a script), a speech-to-text of the clip matches the line, no clipping or glitch, a human feel. Say what you measured. If none sounds human, stop and tell Ethan; never ship a robot voice.
- Subtitles for the lines may stay on screen as well.

## Rules that apply (short; the files above have the full text)
- Reply to Ethan in chat first, in plain words: the result, what he should do, what is not working. Chat only: no Artifacts, no online docs. Anything he opens himself is a designed PDF on the Desktop (`python3 ~/builds/minecraft-java-mods/war/mdpdf.py in.md out.pdf "Title"`; md kept in the project folder). The finished videos go in the Desktop folder above.
- Verify before saying done: ffprobe the file, look at stills, run the checks. Never "done" from memory.
- Heavy job: go through `~/bin/mac-heavy`, one at a time; before each take free memory at least 30% and `sysctl -n kern.memorystatus_vm_pressure_level` 1 or 2; the Mac is a 16 GB fanless Air that froze once from parallel heavy jobs. Long runs: `~/bin/keep-awake-for-builds` (screen on, caffeinate -dims). The test game runs muted, in the background, never taking focus and never sending keys to other windows (a `java` keystroke once went to a Claude window).
- If `pgrep -f "gameDir $HOME/builds/minecraft-play"` shows Ethan's play game open, film more slowly or wait; never close it.
- Never lower a model or its effort to save usage. No Fable unless Ethan says start. Never ElevenLabs. Music and lines are original: copy the craft, never the footage, music or lines of the movies.
- Run `~/bin/truth-check` on every doc you write. Commit trailer tooling locally (never push) with the Co-Authored-By line.
- At the end: stop keep-awake (`pkill -f keep-awake-for-builds; pkill -f "caffeinate -dims"`), fill the actual finish on the 20 Oct row of `~/builds/TIMELINES.md`, update `~/builds/minecraft-java-mods/PICK-UP.md` with one line pointing here, and write `trailer/REPORT.md`. Do not put the Mac to sleep unless Ethan asks.

## Gaps from the research (from the research file section 8)
The reference shot lists came from film-site breakdowns, not from watching the videos. Which Cartesia key works from the Mac is not verified.
