# War phase 5: soldiers and sides (13 Oct 2026)

## The result
- Your army has soldiers now. They go into your game the next time you close Minecraft (ready at 04:51 on 13 Oct).
- Four kinds:
  - Rifleman: AK, round combat helmet with a camouflage net.
  - Machine gunner: the spinning machine gun, held in both hands, with a cap and a gold ammo belt.
  - Officer: pistol, green beret, sunglasses.
  - Pilot: white flight helmet, oxygen mask, flight suit, pistol.
- Two uniforms: green camouflage, or all black with a face mask. Six different faces.
- Everyone is on a side now. You, your soldiers and all your machines are the army. Villagers and iron golems are the city. Zombies and animals are neither.
- Your bullets fly through your own soldiers, and theirs fly through you. Your tank shell landing next to a soldier does not hurt him.
- In peace nobody shoots. In war the soldiers fight the city only. Proven in the test game:
  - 3 soldiers stood 10 blocks from a golem and a villager for 30 seconds of peace and fired nothing.
  - In war they shot the golem and left the villager beside it alone.
  - Each kind fires in bursts and really reloads (it stops and crouches).
  - A rifleman kills a zombie in 6 hits.
  - 10 soldiers firing for a full minute at a strong golem (500 health) did about 300 damage and did not kill it, as the plan asked.
  - A soldier ordered to march walked 120 blocks in 27 seconds.
  - Two soldiers sitting in the big tank fired out of their own side windows and never got out.
- They are light for the computer: 10 fighting soldiers cost well under a thousandth of a second each game tick.
- Your own guns are 3D now too: the AK, machine gun and pistol look the same in your hand as in theirs. The machine gun's barrels spin while you fire.
- The look (31 pictures in `war/screens/phase5-*.png`, every one checked):
  - A row of 8 soldiers, from close and from 20 blocks: clearly soldiers in uniform, not zombies or villagers.
  - Side by side with a pillager and a husk they look nothing alike.
  - Riflemen aim with the back of the AK against the left shoulder, the left hand on the trigger grip by the cheek, the right hand holding the front, both elbows bent, head down to the sights. The AK is drawn 1.4 times thicker and 1.2 times longer than before, so its wooden stock, magazine and barrel show.
  - Gunners carry the machine gun low at the right hip on a strap over the left shoulder. The right fist is on the carry handle on top, the left fist on the second handle on top at the front. The gun is 1.33 times bigger than before and its six barrels turn between frames.
  - Officers hold the pistol out in both hands.

## What Ethan should do
- Close Minecraft once so the new version goes in.
- To try them: `/warspawn soldier rifleman 4` (or `gunner`, `pistoleer`, `pilot`) puts soldiers in a row in front of you.
- They only fight once a war is on. The war buttons come in a later phase.
- The new armour (combat helmet, vest, trousers, boots, in camouflage and black) is in the creative tab, so you can dress like them.

## What is not working or not proven
- The fix-round full test: 131 passed, 1 failed. The failure was the test looking too early for a reload the server started a moment later; the test now waits for it, not run again.
- The new holds (fix round, 13 Oct): from the test camera's angles the machine gunner's fists sit on top of the handles but are partly hidden behind his own arms and strap; they read best from the front-left. Not checked by a person in the real game.
- In first person you see the 3D gun but not your hands holding it. Minecraft 26.3 gives no way to draw the arms with a held item that looked right.
- Sometimes the small tank cannot climb out of its own crater, when the blast leaves an overhanging edge. This happened in 1 test run of 3. It is old tank code, not changed this time.
- The last full test run was 130 passed and 1 failed: one soldier pistol shot was slow. Soldier pistols were also breaking blocks, the only extra work in a pistol shot. That is now switched off, and every soldier check passes on the final version, with no slow shot. The full test was not run again (3 runs was the limit).
- The machine gun's barrels spin about 4 times a second on screen, not the real 20. Faster spinning flickers and looks like it turns backwards.
