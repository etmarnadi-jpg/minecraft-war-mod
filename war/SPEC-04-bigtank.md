# PHASE 4: the big tank ("Daddy tank"): biggest vehicle, interior, bullet-proof see-through glass, soldiers' seats

READ FIRST: 1. war/SPEC-00-MASTER.md (R8, R9, numbers) 2. this file 3. PICK-UP.md 4. war/PROGRESS.md 5. entity/{Machine,Tank}.java, client/{MachineModel,MachineRenderer}.java, ModEntities.java, ModItems.java

## (13 Oct) SUPERSEDED in part by SPEC-04B: Ethan wants to walk around inside and a bay for small tanks; that is done in phase 8B with a carry method. This phase stays as built.
## Honest design note (put it in the report in one line)
A player cannot walk around inside a moving entity in Minecraft. So: the player SITS inside a modelled cabin, seen from inside with real inside walls, floor, seats, a console and glass windows, and the soldiers sit inside too. If Ethan wants a walk-around interior, that is a block building, a different design.

## Entity: entity/BigTank.java extends Tank (or Machine), id `warmachines:big_tank`
1. Size 6.0 wide x 4.6 tall x 12 long hitbox is not possible as one AABB in Mob (width x height square). Use width 6.0, height 4.6; length is shown by the model (12) and by two extra hit-detection `Interaction`-free children are NOT used; accept the square AABB (6 x 6 footprint) and make the model 6 wide, 12 long centred, overhanging 3 blocks front and back. Report any clipping trouble.
2. Seats 5. Passenger attachment points inside the cabin: seat 0 driver/gunner front centre, seats 1..4 behind (two left, two right). Player must always be seat 0 (driver); soldiers fill the others. Boarding: right-click enters the first free seat; the first player becomes driver.
3. HP 3000, maxClimb 9 (climb speed 0.25), top speed lower than Tank (0.30), turn 2.2 deg/tick, crush damage 40, knockback resistance 1, fireImmune.
4. Cannon (use key): power 16 soft blast plus 3 extra blasts of 7, direct damage 100, 36 ticks. F: salvo of 4 rockets (direct 25, blast 5, 60 ticks). Barrel position at the model's muzzle.
5. Bullet-proof: `hurtServer` returns false (no damage, no knockback) for `Shooting.SHOOTING` damage and for arrow/trident/thrown damage. Passengers inside take no damage from anything aimed at the tank: override `Player/Soldier` damage when the source's direct entity is a bullet and the victim is a passenger of a BigTank (ALLOW_DAMAGE event). Explosions near it still hurt the tank (x0.25) but passengers take 0 from explosions too while seated (they are armoured inside).
6. Glass: its windows are the only see-through parts. Bullets hitting the window do nothing: since hitting the tank already does nothing, the visible rule is "the windscreen never breaks, never cracks". Add a small spark particle at the impact spot on the glass.
7. Drops/packing: Shift+right-click when empty packs it into the item (like the tank), item `big_tank` (VehicleItem), recipe (expensive: 4 tank items + 9 iron blocks + 4 glass; shapeless is fine), creative tab, kit (one in the kit so Ethan can test before the base exists).

## Model (client/BigTankModel.java, ModelPart cubes are right here; this is a boxy armoured machine so cubes are fine, but make it detailed and well proportioned)
Dimensions in blocks: hull 6 wide x 2.6 tall x 12 long, tracks 1.4 wide x 2.4 tall x 13 long each side with road wheels and sprocket detail (use many small cubes, plus tread texture), sloped glacis front plate (rotated cube 30 deg), rear engine deck with grilles. Turret/cabin on top: 4.6 wide x 2.2 tall x 6 long, and a long main barrel 9 blocks with muzzle brake, a smaller coaxial gun and two rocket pods (2 x 2 tubes each) on the turret sides. Turret turns with the rider's yaw (like Tank), barrel pitches.
INTERIOR (this is the point): the cabin is built from thin wall slabs (0.3 thick), not solid blocks, so the player sitting in it sees inside faces: floor panel with grating texture, ceiling with lights (full-bright small cubes), left/right/back walls with panel lines, a front console with screens (bright cyan cubes), a periscope tube, 5 seats (cube seats with backs, dark cloth texture) in the places of the attachment points, an ammo rack with shells, a hatch ring, pipes along the roof. Everything the player sees from the driver seat in first person must be sensible: no outer hull face blocking the view except in the unglazed areas.
GLASS: front windscreen (wide, 3 panes with thin frames), two side windows each side, a rear window, rendered translucent (a translucent render type pass or `entityTranslucent` with an alpha-blue-tinted texture, alpha about 0.35) so that outside and inside are both seen through it. The windscreen is at the driver's eye height.
First person: the camera sits at the driver seat eye position inside the cabin. Because the turret turns with the head and the player's body is inside it, the cabin model (turret) must turn with the player's yaw, which means in first person the world rotates around the cabin: that is expected. If it feels wrong, make the cabin stay with the hull and only the barrel/pods/commander cupola turn, and say which was chosen. (Recommended: cabin fixed to the hull, only gun parts turn. The driver looks out of the windscreen in any case.)
Texture: `textures/entity/big_tank.png` (256x256+, make it larger if needed, `gen_assets.py`), olive/desert camo outside, dark steel interior, glass tint, tread texture, roundels/stencil number.
Item icon 16x16.

## Soldiers aboard (needs phase 5)
In this phase: seats exist, `canAddPassenger` allows any LivingEntity into seats 1..4 (players too, as passengers). Phase 11 loads the crew. Passengers that are Soldiers keep shooting out of the windows (phase 5 AI handles it, with the BigTank as their cover: they ignore the line-of-sight block of the tank's own hull). Leave a clear hook: `BigTank.crewFire(Soldier)`.

## Checks
T-B1 Spawn, board with the test player: player is seat 0, `getControllingPassenger()` is the player; drive forward 30 blocks; climb a 9-block wall; not a 10-block wall.
T-B2 Cannon: crater at least 7 deep and 12 wide in dirt; rider unhurt; 36-tick cooldown; F salvo of 4.
T-B3 Bullets: 500 AK hits do 0 damage to the tank and to the rider; a village cannonball-sized explosion (power 4 at the tank) hurts the tank, not the rider.
T-B4 Five riders: the player plus four husks/zombies as passengers all seat without ejection for 600 ticks.
T-B5 SCREENSHOTS: outside (front 3/4, side, top), and FIRST PERSON FROM THE DRIVER SEAT looking forward through the windscreen, and looking at the console. The builder READS each image and says in plain words: can you see the interior? the glass? the outside through it? The interior must be visible and credible; if the view is just the sky or a solid grey, fix the model before reporting.
T-B6 Old tests pass.

## Done = checks pass, screenshots looked at, installed, report written.

## LOOK (R32)
The soldiers inside wear the combat helmet and vest; hull in camo paint with stencil numbers, flag and unit markings, stowed gear (jerrycans, tow cable, tarp roll) on the hull, smoke grenade launchers on the turret.
