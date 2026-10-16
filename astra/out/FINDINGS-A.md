Found 10 source-supported bugs. No files were edited; gameplay reproduction was not run.

Paths below are relative to `src/ethan/warmachines/`.

1. **`entity/Helicopter.java:937` — serious; high confidence**  
   **Defect:** Reloading a helicopter in `TRANSIT` can throw a `NullPointerException` because its destination is not saved.  
   **Scenario:** Exit to the title screen during a war while a nearby gunship is travelling, then reopen without quitting Minecraft. `HeliMode` reloads as `TRANSIT`, but `target` is null (`:1354–1371`). The retained war flag bypasses recovery in `WarManager.java:2195`; the helicopter then calls `flat(null)`.

2. **`WarBuild.java:472` — serious; high confidence**  
   **Defect:** City and base locations are saved globally for the Minecraft installation instead of separately for each world.  
   **Scenario:** Build a city/base in world A, then build at different coordinates in world B. Returning to A loads B’s locations through `War.java:128`. Wars now gather troops, spawn militia, check the flag, and navigate using the wrong locations.

3. **`WarMachines.java:290` — serious; high confidence**  
   **Defect:** Leaving a world does not reset `War.active`, so another world can enter war without a launch command.  
   **Scenario:** Leave world A during an active war and open world B in the same Minecraft process. Startup resets `WarManager.running`, but not `War.active` (`War.java:20`). The manager starts a new attack automatically, while other war systems retain their previous state.

4. **`entity/Soldier.java:370` — medium; high confidence**  
   **Defect:** Reloading a fast-roping soldier loses the rope state but leaves gravity disabled.  
   **Scenario:** Save and reload immediately after a soldier takes a rope. `startRope` sets `NoGravity` at `:206`, but saving/loading omits `ropeFrom`, `jumpedAt`, and the rope attachment. The soldier no longer runs the cleanup that restores gravity at `:228`, potentially remaining suspended instead of completing the drop.

5. **`WarManager.java:1886` — medium; high confidence**  
   **Defect:** Transport passengers are counted twice, inflating the army’s starting strength and triggering reinforcements prematurely.  
   **Scenario:** Forty registered troops aboard transports plus five tanks count as 85 attackers, then only 45 after unloading without losses. After seven deaths, the reinforcement rule sees 38/85, or 44.7%, instead of 38/45, or 84.4%. After three minutes, with the other conditions satisfied, it calls the wave.

6. **`Smoke.java:96` — medium; high confidence**  
   **Defect:** Smoke from a closed world can remain permanently in memory and block sight in subsequently opened worlds.  
   **Scenario:** Create smoke, exit before it expires, then reopen a world without quitting Minecraft. The static cloud list retains the old level, whose clock no longer advances. Expiry never happens, and `blocks()` at `:52` checks those clouds without checking their world, creating an invisible sight obstruction at matching coordinates.

7. **`entity/Helicopter.java:1095` — medium; high confidence**  
   **Defect:** Replacement paratroopers loaded into reinforcement helicopters do not inherit the reinforcement cleanup tag.  
   **Scenario:** A reinforcement gunship drops its original squad, returns, reloads, and drops another squad. Only the original passengers receive `war_reinf` (`WarManager.java:1665`). Surviving replacements receive ordinary war-unit tags when joining the attack, escape cleanup, and enlarge the army in later wars.

8. **`WarManager.java:1729` — medium; high confidence**  
   **Defect:** Reinforcement cleanup permanently skips units marked home before the nearby player leaves.  
   **Scenario:** Stay near the base while reinforcements return after a war. Returning soldiers become `done` at `:1247`, and parked helicopters become `done` at `:2060`. Cleanup subsequently skips them even after you leave; they remain until the next war’s initial cleanup.

9. **`Militia.java:43` — medium; high confidence**  
   **Defect:** The militia’s 60-fighter limit forgets surviving militia after unloading or restarting because it tracks entity objects only in memory.  
   **Scenario:** End a war with 55 militia survivors, quit Minecraft, reload, and launch another war. Those defenders remain saved, but `FIGHTERS` starts empty. The next 11-person wave raises the surviving militia population to 66 without triggering the cap.

10. **`Flag.java:111` — low; high confidence**  
    **Defect:** Players who capture from the keep’s hall are excluded from the Flag Taker medal.  
    **Scenario:** Stand in the hall directly beneath the banner and finish capturing. The capture check permits positions up to 36 blocks below it (`:89–90`), but the medal requires being within 18 blocks in three dimensions. The hall approximately 33 blocks below qualifies for victory but not the medal.

Done check: PASS — source paths and failure conditions traced; known issues excluded; no edits. NOT TRIED — in-game reproduction.