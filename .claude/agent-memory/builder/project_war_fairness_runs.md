---
name: war-fairness-runs
description: Phase 11 AI-only war fairness runs (BCTEST_ONLY=fair BCTEST_SEED=n): what swung them and the traps found, for any later balance work
metadata:
  type: project
---

Each fair run is about 15 min (12-minute war cap + start); 3 seeds about 50 min chained with `sleep 65` for mac-heavy's
cooldown. Results swing hard between seeds with the same code (round 1: military 5:57, city held, military 5:26), so
one seed never proves a lever.

**Why:** the spec allows only 2 tuning rounds, each re-running all 3 seeds; bugs found mid-round (troops that could not
reach the flag on the keep's roof, a gunship over the keep "capturing" it at 1:08) wasted whole rounds.

**How to apply:** before any tuning round, read the per-minute `[war] minute` lines (troop positions + why) and the
`lost:` causes for bugs first; only then touch balance levers. Never rebuild the jar while a chained set is running
(run.sh copies the jar at each seed's start, so later seeds silently test the new jar). Slow steps of 300-580 ms were
AI tank shells whose 600-block ray loaded chunks: `Shooting.shell` now stops at unloaded chunks.
Phase 11B (14 Oct) findings from the kill counts: city swordsmen and golems idling AT the gate were tank fodder (most
city fighters died in minutes 1-3 to "city:tank"), and the knights left the keep's hall to fight near the city centre
(71 blocks away), so paratroopers took an empty keep. Levers added: idle fighters wait at a muster inside the city
(VillageDefender.muster), KeepDefence garrison/rally in the hall, archers prefer men over armour.
Result of phase 11B: the swing overshot. City held all 8 runs (3 rounds; 8-run bound used). Round 2 showed a stalemate:
paratroopers on the roof flag vs hall guards 32 below (Flag counts the whole column), nobody could reach anybody; round 3
dropped them at the keep door (2 per gunship, 1 gunship a minute) and they died at the door. Next lever: more paratroopers
or a second ground wave, not more city AI. Minute-1 war cost jumped 3-4x (all systems at once, client too) from 16:00 on:
Mac load, not code; check server ms/tick before blaming a change.
Phase 11C (14-15 Oct): fast-ropes, 3 gunships together, reload 4, squad muster still lost 4 of 4: the squads died at
the keep door to knights in plate (soldier AK x0.45 = 1.7 a hit; "mob by defender" 46+). The lever that moved it was
`Soldier.PARA_WAR_DAMAGE` (paratroopers' gun damage in a war): 0.8 = army won 2 of 2 (8:18, 6:37), 0.6 = army 2 of 3
(8:23 flag, city 11:58, 6:10). Same seed, same code can still flip (seed 1: 11:58 city, then 6:37 army with one lever).
The wave reaches the gate in ~20 s, so a "wave on the road" picture is nearly impossible; shoot it at the gate.
Related: [[test-run-memory-gate]], [[builder-handback-trap]].
