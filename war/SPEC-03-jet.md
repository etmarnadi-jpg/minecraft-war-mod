# PHASE 3: the fighter jet (genuine, smooth, fluid, with guns)

READ FIRST: 1. war/SPEC-00-MASTER.md (R6, R7, numbers) 2. this file 3. PICK-UP.md 4. war/PROGRESS.md 5. entity/Machine.java, client/{MachineRenderer,MachineModel,VehicleRenderState}.java 6. `javap -cp <26.3.jar> net.minecraft.client.renderer.OrderedSubmitNodeCollector` (`submitCustomGeometry(PoseStack, RenderType, CustomGeometryRenderer)` exists and is how the jet is drawn) 7. selftest/src/.../TestMixin.java (screenshots)

Ethan: "genuine fighter jets, not finicky and blocky and moving in a block way, natural and fluid, and have guns."
So: NO ModelPart cube stacks for the jet body. Draw a real triangle mesh.

## Model (client/JetMesh.java + client/JetRenderer.java)
1. Build the mesh once in code, as triangles/quads with positions, normals and UVs, drawn with `submitCustomGeometry` into a vertex consumer using an entity render type with the jet texture (find the right `RenderTypes.entityCutout(...)`/`entitySolid` in the jar). Total 700 to 2500 triangles is fine.
2. Parts (a stylised F-16 / F-22 class, about 15 blocks long, 10 wide wingspan, 4.5 high including tail, scale chosen so the 2.4 x 1.6 hitbox sits inside the fuselage):
   - Fuselage: lofted from 14 cross-section stations, each a smooth 10-sided rounded shape, narrow pointed nose (radome) widening to the cockpit, blending into the wing root, tapering to two engine nozzles. Smooth normals.
   - Canopy: teardrop bubble on the cockpit, its own tinted translucent material (a second render pass with a translucent render type, or a darker glossy patch if translucency is not workable; say which).
   - Wings: swept, tapered flat prisms with thickness (leading edge sharper than the trailing edge), wingtip rails, slight droop. Tailplanes (horizontal stabilisers) swept. Two vertical fins canted outward 12 degrees.
   - Air intakes under the cockpit sides. Two engine nozzles: ring + inner cone; afterburner: glowing orange/blue cone mesh (full-bright, light 15, no shading), length and brightness follow throttle, only when throttle > 70%.
   - Landing gear (nose + 2 mains): extended when on ground or speed < 0.9, retracted in flight, animated over 12 ticks (rotate about the hinge, smoothed with partial ticks).
   - Pilot: nothing drawn; the player is the pilot. In third person (F5) the player's body shows seated (attachment point in the cockpit).
3. Texture (`gen_assets.py` makes `textures/entity/jet.png`, 256x256, PIL): panelled grey-blue camo with darker panel lines, roundel on wings and fuselage side, tail number, dark intakes, metal nozzle. The UV layout of the mesh uses flat planar mapping so panel lines run along the body.
4. Shadow radius small, nametag none, `shouldRender` always within 256 blocks.

## Flight (entity/FighterJet.java extends Machine or a sibling base; riding like the others)
State (synced, interpolated on the client with partial ticks): yaw, pitch, roll (float degrees), throttle (0..1), speed. Never snap angles: all angles ease toward targets each tick (exponential smoothing).
1. Controls: the pilot's mouse look sets the DESIRED heading and pitch; the jet turns toward it at most 3.0 deg/tick yaw and 2.2 deg/tick pitch (rates scale up with speed from 0.7 to 1.8 blocks/tick). W = throttle up (+0.012/tick), S = throttle down, Space and Shift are not flight keys: Shift exits (see 5). Use key (hold) = cannons. F = nothing on the jet (no bombs, no rockets, Ethan).
2. Roll: target roll = clamp(yaw rate in deg/tick x 14, -75, 75) eased at 6 deg/tick; so it banks into turns and levels out by itself. Pitch: eased, no jitter. The rider's camera is the normal look camera (no camera roll in Minecraft); the jet body shows the roll in third person.
3. Speed: thrust from throttle toward target speed (idle 0, cruise 1.8 at throttle 0.6, max 2.8 at 1.0), drag, climbing costs speed, diving gains it. Stall below 0.7 airborne: nose drops, speed builds again, no instant fall. Gravity is gentle and lift is derived from speed.
4. Ground: rolls forward on the ground with throttle, steering with A/D (small yaw), lifts off when speed >= 1.0 and the look pitch is up (>= 8 deg). Landing: gear down, speed < 1.0, descent < 0.35 blocks/tick, lands and rolls out; braking with S. Too hard or too fast onto the ground: damage = (speed - 1.2) x 60, blast power 2 only if HP hits 0.
5. Exit: Shift on the ground, parked, or low speed. In the air Shift = eject: rider gets Slow Falling for 20 s, the jet keeps flying 3 s then dives (an unmanned jet in peace just crashes harmlessly: remove the entity with a small explosion at 0 blast damage).
6. Collisions: terrain contact while airborne at speed > 1.2 hurts the jet (damage = speed x 40), bounces nose up a little; no stepping/sliding like a block. Entity-vs-entity: no ramming damage to others. Never lets the rider take fall damage.
7. Pitch limit +-80, can loop (pitch beyond vertical is not needed; no inverted flight needed).
8. Chunk safety: if the chunk ahead is not loaded, slow to idle speed rather than fly into a void; keep forceloaded chunks small. Test at max speed in open terrain; if the server shows "Can't keep up" for more than 2 s, lower max speed in PROGRESS.md.
9. HUD while piloting (client): speed (km/h = blocks/tick x 20 x 3.6), altitude above ground, throttle bar, heat bar for the cannons. Simple text/bars, same HUD route as phase 1.
10. Item: `fighter_jet` (VehicleItem), recipe, lang, creative tab, kit (one jet in the kit so Ethan can test before the base exists), gen_assets icon (16x16 pixel art, side view of a jet).

## Guns
Twin cannons at the wing roots: while the use key is held, one round per tick alternating left/right wing, damage 4, range 300, spread 0.4 deg, `Shooting.shoot` from the wing root along the pilot's aim (converge at 150 blocks), orange tracer every round, muzzle flash small, sound `ENTITY_GENERIC_EXPLODE` is too loud, use a rapid `ENTITY_ARROW_SHOOT`/`BLOCK_ANVIL_LAND`-like click pitch 2.0, quiet. Overheat: 60 rounds then 40 ticks cool (HUD heat bar), infinite ammo. No explosion on hits (spark only). Impact on ground leaves a puff, no crater.

## Checks
T-J1 Spawn a jet on flat ground with a rider script: throttle up, look up 12 deg at speed 1.0, lifts off within 200 ticks and reaches 60 blocks above ground within 30 s.
T-J2 Turn left 90 deg: roll peaks above 40 deg and returns to under 5 deg within 3 s after the turn. Angles change by no more than 6 deg between ticks (smoothness check logged for 600 ticks).
T-J3 Stall: throttle 0 in the air, pitch 0: the nose drops gradually, jet does not teleport or freeze, no exception.
T-J4 Cannons: 60 rounds in 60 ticks, then overheat; a zombie in front at 100 blocks takes the expected damage (about 4 per hit, hit chance counted).
T-J5 Landing: approach and land at descent 0.2 blocks/tick without damage; a 1.5 blocks/tick dive into stone damages and does not kill at full HP with speed 1.3.
T-J6 Rider never takes fall damage; Shift in air ejects with Slow Falling.
T-J7 SCREENSHOTS: selftest takes the jet from front, side, top-down, and three-quarter rear (afterburner on), plus one banking in flight and one with gear down. The builder READS each image and writes in the report, in plain words, what each shows. If it looks blocky, boxy, or like a toy, fix the mesh before reporting: this is the judge, not the code.
T-J8 Old tests pass.

## Done = checks pass, screenshots looked at, installed, report written.

## LOOK (R32)
Military paint and markings as already specified; add the pilot helmet and oxygen mask visible in the cockpit in third person (a small seated pilot piece), wing pylons, stencil text, a faint dirty exhaust stain. Judged by the T-J7 screenshots.

## ADDED 12 Oct 21:xx (Ethan: "a machine gun for the jet, firing from the jet, with missiles from the jet too, a bomb that reloads every 75 seconds") - overrides the earlier "no bombs or rockets" lines in this spec
1. Machine gun: the twin cannons above are the machine gun (use key, hold). Keep as specified; make the muzzles and flash and tracers visible on the wings in first and third person.
2. Missiles (attack key F, new `AltFirePayload` already exists from phase 2): 4 air missiles on 2 underwing pylons (model them on the mesh: slim missiles with fins that are visible while loaded and disappear when fired). One missile per 40 ticks while F is held or tapped; after the 4th the pylons reload for 300 ticks (the HUD shows 4 pips and a reload bar). Missile: `Projectiles` kind MISSILE (smoke trail, orange motor flame, whoosh), speed 3.5, guided toward the entity under the crosshair within 150 blocks (turn at most 5 deg/tick, loses lock if the target leaves a 40 degree cone), otherwise flies straight to the crosshair point; direct damage 30, blast power 4 (soft false), life 120 ticks, no self-harm (owner and its vehicle immune). Never the hand-held RPG: that stays tanks-only.
3. Bomb (Space): one bomb under the belly (a model piece that is visible when loaded). Space releases it: falls with the jet's velocity plus gravity (ballistic, tilts nose-down as it falls, whistle sound), explodes on impact: direct 80, blast power 8 (soft false) plus three extra blasts of 4 within 8 blocks, big smoke column. Reload: 1500 ticks (75 seconds) before the next bomb, the HUD shows a bomb icon with a countdown. Only usable in the air (not while parked); the bomb never hurts the jet or its pilot or the military side (NoSelfHarm). While Space is used for the bomb the jet no longer treats Space as anything else (Shift still exits/ejects).
4. AI hook for phase 11: `FighterJet.fireMissile(target)` and `dropBomb()` callable by the autopilot with the same cooldowns.
5. Checks added: T-J9 missile flies and hits a placed target at 100 blocks (guided turn test: target 25 degrees off the nose is hit); 4 missiles then reload 300 ticks; T-J10 bomb dropped from 50 blocks lands within 6 blocks of the point below the release (accounting for speed), blast as specified, cooldown exactly 1500 ticks (second Space press before that does nothing and shows the countdown); T-J11 screenshots: jet with 4 missiles on pylons and the bomb under the belly, missile in flight with its trail, bomb falling, the explosion. READ them, describe them, same quality bar as the jet itself.
6. Fairness note for SPEC-11: bombs and missiles count in the FAIRNESS test; ballistae counter them.

## ADDED 12 Oct (Ethan): pilots wear the oxygen mask
Fighter pilots wear the real thing: a flight helmet with a tinted visor (down), and an OXYGEN MASK covering nose and mouth, with the hose running down from the mask side to the chest, bayonet fittings at the helmet cheeks, plus a flight suit with a harness. Make it a 3D equipment piece `pilot_helmet` (helmet + visor + mask + hose; same equipment system as the combat helmet) and a `flight_suit` set (chest, legs, boots; olive or grey with harness straps, G-suit hoses at the legs, patches). The player's kit gets the full pilot set so he looks like a pilot in the cockpit (visible in third person), and the jet's seated pilot piece shows it. AI pilots (Soldier kind PILOT) wear it too. Screenshot the pilot close-up from the front and side and READ it: mask, visor and hose must be recognisable.
