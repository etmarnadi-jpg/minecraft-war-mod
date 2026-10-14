# JET VIEW FIX (phase 8B, part 1, do it FIRST because it is small and Ethan hates the current view; part 2 is war/SPEC-07B-open-vehicles.md, same builder, one report PHASE-8B-REPORT.md)

Ethan, 13 Oct: "the visibility of stuff outside the jet should be much better, right now it is horrible."
Problem to remove: from the pilot's seat the view of the outside is blocked or murky. Likely causes (check each, fix all that apply): the tinted canopy glass and its frame rails and the nose/radome inside the first-person view; the pilot-seat eye too low or too far back; third-person camera (CAMERA_DISTANCE 17) with the jet body filling the screen; the big grey HUD panel (left, about a quarter of the screen) covering the world; the jet's shadow/dark overlay; far-plane/fog; low field of view.

## Do
1. FIRST PERSON: nothing of the jet's own mesh that is in front of the camera may be drawn except at most two thin frame rails at the very screen edges: no tint, no glass, no nose cone in the middle. Draw the canopy glass and frame only when the camera is NOT the rider's first person (the outside view). Move the eye up/forward so the pilot sees over the nose and sees well below the horizon (look down 60 degrees at the ground without the jet in the way) and fully left and right.
2. Field of view: add a speed-based widening (up to +15 degrees at max speed, eased) and a plain wide default for the jet seat (about 90). Restore on exit.
3. THIRD PERSON (F5): camera higher and further back with the jet a smaller part of the view, a key (C) toggles first person, chase, and a wide chase; the camera must not clip into terrain or the jet. The jet body never covers the crosshair or the target.
4. HUD: shrink the grey panel to a narrow, mostly transparent strip at the bottom-left, smaller text, readable but covering under 4% of the screen; no solid backgrounds.
5. Clear air: the jet draws no particles, smoke or exhaust into its own first-person view; afterburner glow stays behind the camera plane.
6. Verify by screenshots the builder LOOKS at (Read the PNG): first person level flight, looking down at the ground, in a 60-degree bank, in a dive, at a target ahead, on the runway; chase view, wide chase. Add a measured number in the self-test: the share of screen pixels in the centre 60% that are jet mesh in first person must be under 3%. Say in plain words what he will see.
7. Keep every other jet test passing (T-J1..J11); update them if the eye moved.
