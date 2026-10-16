Found **9 source-supported bugs**, ranked below. This was a read-only review; I did not reproduce them in Minecraft.

1. **Helicopter restart can crash the world**  
   **File:** [Helicopter.java:1367](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Helicopter.java:1367)  
   **Defect:** Loading restores `TRANSIT` mode without restoring its destination, which `ai()` dereferences at line 937.  
   **Scenario:** Call the Captain, order it home, and save while it is travelling. Reopen the world: its pilot resumes `TRANSIT`, `flat(target)` receives null, and the helicopter tick throws `NullPointerException`. The Captain is excluded from the war-manager roster, so its restart recovery does not repair this.  
   **Severity:** serious. **Confidence:** high.

2. **Interrupted construction resumes against the closed world**  
   **File:** [WarBuild.java:136](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/WarBuild.java:136)  
   **Defect:** The static construction queue, `running` flag, and world reference survive server shutdown, and the next tick retains the old world reference.  
   **Scenario:** Leave during `/warbuild`, then reopen without closing Minecraft. Pending operations resume against the previous, closed `ServerLevel`, not the reopened save. Meanwhile, `/warbuild` initially refuses recovery because `running` remains true. No lifecycle handler clears this state.  
   **Severity:** serious. **Confidence:** high.

3. **Saved vehicle crews overwrite each other’s seat assignments**  
   **Files:** [SeatTable.java:35](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/SeatTable.java:35), [Transport.java:101](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Transport.java:101), [Helicopter.java:282](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/entity/Helicopter.java:282)  
   **Defect:** Seat restoration checks occupancy through the world’s entity lookup before restored passengers have entered that lookup.  
   **Scenario:** Save and reload a gunship containing four gunners. Each restored gunner sees the first gun seat as empty and overwrites its occupant ID. Only the last remains assigned to that gun; the others remain passengers without valid gun seats. Trucks and big-tank crews have the same failure. Minecraft 26.3’s loading order was checked directly.  
   **Severity:** serious. **Confidence:** high.

4. **Building another world overwrites the first world’s site records**  
   **Files:** [WarBuild.java:472](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/WarBuild.java:472), [War.java:128](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/War.java:128)  
   **Defect:** City, base, flag, and control locations share one `warwar.sites` file in the game directory instead of belonging to individual saves.  
   **Scenario:** Build in world A, then build at different coordinates in world B. Reopening A loads B’s locations: A’s original buttons stop matching, and war management targets the wrong places.  
   **Severity:** serious. **Confidence:** high.

5. **War remains active when switching worlds through the menu**  
   **Files:** [WarMachines.java:290](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/WarMachines.java:290), [WarManager.java:2255](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/WarManager.java:2255)  
   **Defect:** Server startup resets the manager but never resets the process-wide `War.active` flag.  
   **Scenario:** Leave an active war and open another save without exiting Minecraft. The new world starts in war mode without a launch command. Reopening the original world also skips the intended peaceful return-home recovery because `onLoad()` rejects active wars.  
   **Severity:** serious. **Confidence:** high.

6. **City-only rebuilding makes a road toward a nonexistent replacement base**  
   **File:** [WarBuild.java:535](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/WarBuild.java:535)  
   **Defect:** `/warbuild city` reads but ignores `oldBase`, chooses a fresh layout, and builds its road toward a base it never constructs.  
   **Scenario:** With both sites present, rebuild only the city where the new selection differs. The existing base stays put, but the new road ends at the newly calculated base position. If rotation changes, base movement coordinates also become wrong because `world(true, …)` uses `cityRot`, not the preserved base rotation.  
   **Severity:** medium. **Confidence:** high.

7. **Rebuilding the base adds another army without removing the previous one**  
   **File:** [BaseBuilder.java:857](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/BaseBuilder.java:857)  
   **Defect:** Every base rebuild unconditionally spawns fresh persistent vehicles and soldiers without replacing existing units.  
   **Scenario:** Run `/warbuild base` twice at the same site. Surviving jets, gunships, tanks, and soldiers remain while another set appears at their posts, producing overlapping vehicles and inflated battle forces.  
   **Severity:** medium. **Confidence:** high.

8. **Normal deep mining triggers an unwanted village teleport**  
   **File:** [Village.java:249](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/Village.java:249)  
   **Defect:** Rescue treats any player below `minY + 4` as falling, without checking support or proximity to the village.  
   **Scenario:** With a saved village site, stand safely at Y = −61 in an ordinary overworld. Within ten ticks, the player is teleported to the village despite standing on solid ground.  
   **Severity:** medium. **Confidence:** high.

9. **War buttons remain active after replacement and across dimensions**  
   **File:** [WarBuild.java:794](/Users/prabhakar/builds/minecraft-java-mods/astra/snap-11d/src/ethan/warmachines/WarBuild.java:794)  
   **Defect:** The interaction handler checks coordinates but neither the dimension nor whether the clicked block is the button.  
   **Scenario:** Replace the red button with a chest and open it: war launches. Right-clicking a block at those same coordinates in the Nether also launches the overworld war. The blue control similarly stops it.  
   **Severity:** medium. **Confidence:** high.

**Done check:** PASS: source paths and failure chains checked, independently reviewed, excluded issues omitted, no files edited. NOT TRIED: in-game reproduction.