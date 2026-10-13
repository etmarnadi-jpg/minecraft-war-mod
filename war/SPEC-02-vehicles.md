# PHASE 2: vehicles climb walls, tanks hit harder and leave their own hole, tank rockets

READ FIRST: 1. war/SPEC-00-MASTER.md 2. this file 3. PICK-UP.md 4. war/PROGRESS.md 5. entity/{Machine,Tank,Car}.java, Shooting.java, Projectiles.java, client/WarMachinesClient.java, FirePayload.java

## Do
1. Climb assist in `Machine.tick` (server). Abstract `maxClimb()` (car 3, tank 7, later big tank 9). When the machine is driven forward (rider's `zza > 0`, or later the AI's wish to move) and `horizontalCollision` is true: look straight ahead (the machine's facing, 1.5 blocks beyond the front edge, across the machine's width) for the height of the obstacle column; if the column is solid for h <= maxClimb and there is room above it (machine height of air) then lift: set vertical velocity +0.32 (0.25 for the big tank) each tick and keep the forward push, until the bottom is above the obstacle top, then let it roll on. Keep `STEP_HEIGHT` small (about 1.1) so the normal ground stays smooth. No teleporting, the climb must look like driving up (the model tilts nose-up while climbing: add a synced float `pitch` the renderer reads; tilt up to 35 degrees, smoothed).
2. Same assist is what gets the tank out of a hole: a crater wall is just a wall. Check it on a 6-deep, 8-wide crater made by the tank's own shell (see 3).
3. Tank shell: replace the shot with the table in SPEC-00: soft blast power 12 at the impact plus two extra blasts of 6 within 6 blocks; direct damage 60 to the entity hit; sound + big smoke + camera-shake-like screen push is not needed. Crater must be a real hole (depth about 5 to 6 on dirt/stone). The tank takes no damage from its own blast (NoSelfHarm already covers the owner and root vehicle) and the driver neither.
4. Never trap the tank: if the machine stays on the same spot for 3 s while the driver holds forward and the climb assist cannot find a way (hole deeper than max), allow the driver to press Space to exit (already) and Shift+F nothing; do not add magic. Report the deepest hole escaped.
5. Tank rockets on F (attack key): new secondary fire. New payload `AltFirePayload` (client sends while attack key is held and the player rides a Tank/BigTank/Jet-not). The attack key must not also hit things while riding. Server: `Tank.fireRockets(p)`: salvo of 2 (big tank 4) using `Projectiles` ROCKET from the left/right barrel positions, direct damage 25, blast power 5 (soft true), cooldown 50 ticks (big tank 60). Remove the old extra-6-blasts rocket explosion: rockets are now `Kind.ROCKET` with direct 25 and one blast of 5, and `Projectiles` takes the numbers from the shot (add fields). Rockets fly 300 blocks.
6. Bullet rules: `Machine.hurtServer` scales: bullets (`Shooting.SHOOTING`) x0.2 tank / x0 later for the big tank; explosions x0.5 tank (table), golem melee x0.5. Keep "hit twice to pack up" for the car and tank. Give each machine a synced `isMilitary` via interface `ethan.warmachines.Side` (created in phase 5; for now just a TODO comment). Do not break the car.
7. Tank HP 600 (table). Death blast stays.
8. Car: `maxClimb` 3.

## Checks
T-V1 Tank (driver forward) meets a 3-block wall (stone), is on top in at most 6 s. Same for a 7-block wall. A 9-block wall: it stops (and the report says so).
T-V2 Car climbs 3 blocks, stops at 4.
T-V3 Tank fires at the ground 20 blocks ahead: crater depth at least 5 (count air blocks below original surface), tank and rider take 0 damage from it, then the tank drives into the crater and out the far side within 20 s.
T-V4 F fires a salvo of 2 rockets that land; the cooldown is respected; the attack key does not break blocks while riding.
T-V5 Tank takes between 8 and 12 damage from 10 AK bullets (5 each x0.2 = 1 each), and never dies from 100 AK bullets (HP 600).
T-V6 Screenshot of the tank climbing at 30 degrees nose-up; Read it and describe.
T-V7 Old tank/car tests (16) still pass.

## Done = checks pass, installed, report written.
