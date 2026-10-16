Eight source-backed findings, ranked by severity. No files changed; these scenarios were **not reproduced in-game**.

1. **Helicopter restart can crash the server**
   
   **File:** [Helicopter.java:937](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Helicopter.java:937), persistence at line 1368.  
   **Severity:** serious. **Confidence:** high.  
   **Defect:** Loading restores `TRANSIT` mode without restoring `target`, which the next AI tick dereferences.  
   **Failure scenario:** Order the Captain helicopter to return to base, then save while it is travelling home → reopening restores `TRANSIT` with `target == null` → `flat(target)` throws `NullPointerException`.

2. **Reloading occupied vehicles overwrites passenger seat assignments**
   
   **Files:** [SeatTable.java:35](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/SeatTable.java:35), [Transport.java:101](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Transport.java:101), [Helicopter.java:282](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Helicopter.java:282).  
   **Severity:** serious. **Confidence:** high.  
   **Defect:** Seat allocation treats previously restored passengers as absent because it looks them up in the world before Minecraft registers them there.  
   **Failure scenario:** Save and reload a helicopter carrying four door gunners → every gunner takes the first door-seat entry, overwriting the previous gunner → only the last retains a valid gun seat; the other three stop firing. Minecraft’s passenger-loading order confirms this path.

3. **Weapon aiming synchronously loads distant chunks**
   
   **File:** [Projectiles.java:225](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/Projectiles.java:225), called by [Tank.java:154](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Tank.java:154).  
   **Severity:** medium. **Confidence:** high.  
   **Defect:** The unrestricted aiming ray accesses unloaded chunks on the server thread before the shell’s loaded-chunk limit takes effect.  
   **Failure scenario:** Fire a tank across open terrain toward ungenerated land with a short viewing distance → the 600-block aiming ray requests those chunks synchronously → terrain loading/generation delays the server tick. `Shooting.java:251` and `:366` also contain unrestricted firing rays.

4. **Saving during a rope drop can leave soldiers permanently without gravity**
   
   **File:** [Soldier.java:206](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Soldier.java:206), loading at line 370.  
   **Severity:** medium. **Confidence:** high.  
   **Defect:** Minecraft persists `NoGravity=true`, but the mod saves neither the rope state nor a recovery step that restores gravity.  
   **Failure scenario:** Save during the initial slow descent, several blocks above ground → reload restores disabled gravity but resets `ropeFrom` and `jumpedAt` → neither descent routine runs, and the soldier can remain suspended as residual movement fades.

5. **Cleric shields provide no absorption**
   
   **File:** [VillageCleric.java:181](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/VillageCleric.java:181).  
   **Severity:** medium. **Confidence:** high.  
   **Defect:** The shield sets absorption without increasing maximum absorption, so Minecraft clamps the requested four points to zero.  
   **Failure scenario:** During war, a cleric heals an injured defender without an absorption effect → shield particles appear and the shield counter increases → the defender receives no protection and is nevertheless marked as already shielded.

6. **Crater settling deletes explosion-proof blocks**
   
   **File:** [Tank.java:260](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Tank.java:260), also line 293.  
   **Severity:** medium. **Confidence:** high.  
   **Defect:** Settling replaces every affected non-air block with air without checking unbreakability or the explosion’s block-protection rule.  
   **Failure scenario:** Place a bedrock cap over destructible blocks, within the settling box and with air above it → shoot the supporting blocks from the side → the explosion spares the bedrock, but settling deletes it.

7. **One blast applies knockback twice**
   
   **File:** [Shooting.java:428](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/Shooting.java:428).  
   **Severity:** medium. **Confidence:** high.  
   **Defect:** The “look and sound only” explosion disables damage but retains knockback, immediately followed by another explosion that also applies knockback.  
   **Failure scenario:** A shell detonates beside an exposed soldier other than its shooter → both explosions push that soldier during the same call → one blast produces two impulses. Minecraft calculates knockback independently of `shouldDamageEntity`.

8. **The static helicopter fleet retains unloaded entities and worlds**
   
   **File:** [Helicopter.java:685](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Helicopter.java:685), insertion at line 918.  
   **Severity:** medium. **Confidence:** high.  
   **Defect:** Fleet cleanup relies on `remove()`, but chunk unloading uses `setRemoved()` directly, and no server lifecycle handler clears the static fleet.  
   **Failure scenario:** Fly AI helicopters, leave the world, then repeatedly reopen worlds without quitting Minecraft → old fleet entries retain their entities and world references → memory accumulates, and active helicopters continue scanning stale entries.