# PHASE 8B part 2: open helicopters, more space and fewer limits in every vehicle

READ FIRST: 1. war/SPEC-00-MASTER.md (QUALITY BAR, R33) 2. war/SPEC-07-helicopters.md and war/PHASE-7-REPORT.md 3. this file 4. war/PROGRESS.md 5. client/{HeliMesh,HeliRenderer,MotorMesh,TransportRenderer,MachineModel}.java, entity/{Helicopter,Machine,Tank,Soldier}.java
Ethan, 13 Oct, after seeing the helicopter: "the walls should be open on both sides, there should be walls in between the machine guns [he means: there should be NO walls between the machine guns, read the picture phase7-heli_door_gunners.png: pillars/frames split the cabin], it should be more space not less, and less constraint for every vehicle please."

## Helicopters (gunships and the Captain)
1. Both sides fully open from the cockpit bulkhead back to the tail boom: remove the door panel, the window frames and the pillars between the gun positions on the LEFT and the RIGHT. Keep only a floor, a slim roof beam, a rear bulkhead and thin seat/gun mounts. The inside of the far side is visible through the near side and the sky behind the far gunner is visible.
2. NO wall or pillar between the machine guns: the 4 door guns (2 left, 2 right) sit on open swing arms on the floor edge, a clear gap between neighbours of at least 1.6 blocks; gunners can swing 120 degrees each way and fire down.
3. MORE SPACE: cabin about 40% longer and 25% wider and 20% taller than now (the hull and the tail grow in proportion, keep it looking like a real utility helicopter; rotor and skids scale). Benches along the middle for troops (paratroopers sit/stand and jump out of either side). The Captain gets the same open cabin plus the ramp.
4. Soldiers inside still fire correctly, from both sides, with tracers visible. Update hit boxes and the passenger attachment points to the larger cabin; keep the helicopter easy to board from either side.
5. Screenshots to LOOK at (Read the PNG): left side, right side, from the front through the cabin, from above, from inside the cabin looking out both sides, the Captain; say in plain words that you can see straight through. Update the heli tests (T-H*) for the new size; the fleet of 10 still has to fit the pads.

## Every vehicle: more room, fewer limits (measurable list; do all that applies)
1. SPACE: cabins and seat areas of the tank (driver/commander area), the Humvees (troop bed and gun ring area), the troop truck bed, and the jet cockpit (head room, nothing touching the pilot) are made roomier by about 20-30%, with no pillars or walls between seats that are not needed. Soldiers must not clip into walls.
2. SEATING FREEDOM: the player may take ANY free seat by right-clicking near it (including the gunner seats), swap seats with a key (default B) while inside, and nobody is forced to be "the driver" first; dismounting is allowed from any side (Shift) and always puts him on solid ground, never inside blocks, no fall damage when the vehicle is low.
3. CONTROL FREEDOM: full 360 degree look and aim from gun seats and pintle guns; no "you cannot do that" messages for harmless actions; turrets, guns and cameras are not limited by the vehicle's own hull except where the barrel would clip the model.
4. MOVEMENT LIMITS loosened (first try, record the old and new numbers in PROGRESS.md): car/Humvee/truck top speed +20%, turn rate +25%, climb +1 block; tank climb 7 -> 9 and top speed +15%; helicopter forward speed +15%, climb rate +20%, turn +20%; gunships and AI follow the same numbers. The jet keeps its flight model (only its view changes, SPEC-03B).
5. COLLISION: vehicles no longer get stuck on 1-block lips, fences, trees and slabs (step height >= 1.1, small objects are driven through or over), and they never block a soldier from walking past (soldiers can step over the tracks/wheels area or around).
6. The AI uses the same machines, so the fairness test in phase 11 will use these numbers; note any shift in PROGRESS.md.

## Tests
T-O1 Helicopter: a screenshot-based plus geometry check that the left and right cabin sides have no wall or pillar over the whole cabin length (mesh part list check), 4 gunners seated apart by >= 1.6, all fire from both sides at zombies, 10 helis fit 10 pads.
T-O2 Seat freedom: the test player takes each seat of the Humvee gun, the troop Humvee, the tank (both), the helicopter and the truck by right-clicking it, swaps seat with B, dismounts from both sides onto solid ground.
T-O3 Movement: the speed, turn, climb numbers match PROGRESS.md; a Humvee drives over a fence, a 2-block step and a log without stopping; no vehicle stuck for more than 3 s in an obstacle course.
T-O4 All old vehicle tests still pass or are updated for the new numbers, say which.
Rules as every phase: git commit, `cmp` installed == built, stage, PHASE-8B-REPORT.md (plain words: result, what he should do, what is not working), screenshots war/screens/phase8b-*.png, never touch ~/builds/minecraft-play.
