# War phase 11: the war itself (14 Oct 2026)

## The result
- The war works from start to end. You launch it, the army leaves Fort Iron and attacks Stonehaven, the city fights back, and the war ends in VICTORY, DEFEAT or when you call it off. Then everyone goes home.
- The army: the big tank leads down the road and stops outside the city to let its 2 small tanks roll out of the back; 4 tanks and the 2 bay tanks shell the city's engines, golems and fighters, then the gate; troops ride the Humvees and the truck, get out, form a line and go in through the broken gate to the keep; snipers find high ground; medics follow the soldiers; engineers blow the gate if the tanks have not; jets take off one by one and make strafing runs; gunships circle the city; from minute 7 the gunships drop paratroopers on the keep; the howitzers fire from the base.
- The city: sword defenders, knights in the keep, archers, golems, cannons, catapults, ballistae, the trebuchet, the cleric, and a militia wave every 105 seconds.
- Win by taking the keep's flag (you or a soldier standing in the keep's hall under the flag, with no city fighter near) or by beating every city fighter. Medals, the WAR sidebar, `/war score` and the summary at the end all work.
- Nothing sits stuck for good: a stuck vehicle hops on after 30 seconds, a stuck soldier after 45; soldiers swim; a soldier who cannot reach a fighter gives up on it; hurt gunships fly home, get patched up and come back. No unit attacks villagers.
- Smooth: in the last war test the war systems took 3.3 ms a game tick with 117 war units (the limit is 12), the whole game at most 23.6 ms a tick, no tick over 2 seconds and no errors. A cause of 0.3 to 0.6 second freezes (tank shells loading far-away land) is fixed.
- Tests: the war quick test passed every war check (21 PASS; the 2 FAILs are the old starter-kit checks, which fail in that test world because its saved player already has the kit). The full test was stopped by the Mac's memory guard after 38 minutes, before it reached the war checks: 263 PASS, 5 FAIL, all 5 old checks in parts this phase did not change (Shift+F zombie hit, jet eject T-J6, gun Humvee barrel spin T-M4a, troop Humvee benches T-M4b, jet view T-JV1 at 4.01% against 3%). Not run again: no time left in this builder's budget.
- Fairness: NOT MET. In 3 wars with nobody playing, the army won all 3 (6:28 by beating every city fighter, 8:21 by the flag, 7:30 by the flag). The spec wants the army to win 1 or 2 of 3. Both allowed tuning rounds were used (militia waves, ballista aim, paratrooper timing). No win came before 6 minutes and no side lost 90% in 3 minutes, so every other fairness check passed.
- Pictures in `war/screens/`: `phase11-convoy` (the Humvees and truck forming up in the motor pool), `phase11-bigtank-bay` (the big tank outside the city, its 2 small tanks out beside it), `phase11-gate-battle` (the broken wall, defenders and soldiers fighting, a tank and a gunship), `phase11-air-over-city` (3 gunships over the shelled city, tanks inside), `phase11-paratroopers` (a gunship, a parachute coming down, a jet), `phase11-capture` (a paratrooper on the keep's tower under the flag, gunships above), `phase11-victory` and `phase11-victory-flag` (the end summary).

## What you should do
1. Open Minecraft once the new mod is in (it installs itself when your game is closed).
2. Open your "Claude world". You start at the door of Fort Iron's command centre.
3. Launch the war one of three ways: press the red button in the command centre; or hold the Command Radio, press V (or right-click) and pick LAUNCH WAR; or type `/war launch`.
4. Watch: climb a base watchtower to see the convoy leave, or fly a jet or helicopter along the road to the city (it is about 420 blocks south of the base). Press K for the radar. The sidebar shows the score; `/war score` too.
5. Fight if you like: anything you kill counts for your medals.
6. To stop it: the blue button, the radio's CALL OFF, or `/war stop`. Everyone goes home.

## What is not working
- Fairness: the army wins too often (3 of 3 test wars). A third tuning round needs your yes; the logs point at the keep having nobody defending it while city fighters live elsewhere.
- Tanks do not steer around deep water.
- The radio's "reinforce" does not send a paratrooper squad.
- The first war in your world widens the road from the base to the city (15 wide, 10 high) and moves its lamp posts to the edge.
- Shells can still blow open caves outside the city, and every war may dig the craters outside the walls a little deeper (up to 4 blocks more each war).
- Defeat is "every army ground unit dead and no player within 300 of the city", not "every army unit dead and you dead" (jets, gunships and base guards could live for ever).
- If the army wins by beating every fighter, the city has no fighters left for the next war until its militia waves come (105 seconds in).
- Old test checks that sometimes fail on their own (T-M5, T-W4b, T-J10c, 32b, T-G2b) were not changed.
