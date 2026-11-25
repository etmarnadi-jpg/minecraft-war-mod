package ethan.bctest;

import ethan.warmachines.Shooting;
import ethan.warmachines.Side;
import ethan.warmachines.War;
import ethan.warmachines.WarBuild;
import ethan.warmachines.WarManager;
import ethan.warmachines.entity.Helicopter;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Phase 14 (Ethan, 15 Oct 2026: "the biggest problem I have is me being left out and everything happening without me ...
 * approach the game like me: if this happens and you are left out, fail"). BCTEST_ONLY=withme, in "War world"; also in full runs.
 * The test plays the war the way he does, as a survival player (unhurt, so the test is the same every time):
 * <ul>
 * <li>T-WH1 he presses the red button in the base with the use key: within 3 s of the army moving out he sits at the
 *     Captain's centre gun (seat 1), and the war is on;</li>
 * <li>T-WH2 the Captain takes him to the front (within 4 minutes);</li>
 * <li>T-WH3 until he gets there nothing happens: no city fighter or soldier killed, the gate not breached, no unit tried to fire;</li>
 * <li>T-WH4 with him at the front the fight is on (shots and casualties within 60 s);</li>
 * <li>T-WH5 he walks off to the base (on foot): the fight stops within 3 s, the Captain comes and lands by him, he gets in
 *     with a right-click, and the fight starts again when he is back at the front;</li>
 * <li>T-WH6 he dies and comes back at the spawn: the same;</li>
 * <li>T-WH7 the whole war, checked every second: nothing of the war happened without him (no casualty, no breach, no shot
 *     while he was away; the fight never on while he was not at the front; never left waiting for 4 minutes; no army machine
 *     inside the city while the fight waited); pictures withme-*.png from his seat.</li>
 * <li>T-WH8 the riders he sees on his screen match the server's (two looks 2 s apart at the machines within 100).</li>
 * <li>T-WH9 in the war his radio's REINFORCE sends its 6 soldiers.</li>
 * <li>T-WH11 in his war the city calls its guard (CityGuard): 90 more soldiers and 16 golems by the villagers.</li>
 * <li>T-WH10 put at the Captain's centre gun he looks out along his gun (within 35 degrees), not into the cabin.</li>
 * </ul>
 */
public final class WithHimTests {
    private WithHimTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }

    /** While true the war waits for the test player (the other tests run their wars with WarManager.aiOnly). */
    public static volatile boolean active;
    private static volatile int step = 0;
    private static volatile long at = -1, launchAt = -1, frontAt = -1, awayAt = -1, boardAt = -1, sawTo = -1;
    private static volatile boolean busy, registered, doneAll;
    private static int ct, useAt = -1;
    private static Vec3 lookAt;

    // the monitor
    private static final List<String> bad = Collections.synchronizedList(new ArrayList<>());
    private static volatile int cityDeathsHeld, armyDeathsHeld, cityDeathsFight, armyDeathsFight, otherDeathsHeld;
    private static volatile long heldStart = -1, lastHeldEnd = -1;
    private static int attempts0 = -1, maxHeldSecs, shots0, cityDeaths0, armyDeaths0;
    private static boolean breachedHeld;
    private static int jf0, jl0, jt0, jd0;
    private static String why = "";

    private static final Set<String> riderFirst = Collections.synchronizedSet(new HashSet<>());
    private static final List<String> riderBad = Collections.synchronizedList(new ArrayList<>());
    private static volatile int riderChecked;

    /** On the server: what each machine near him carries; then on the client: the same machine there and its riders. */
    private static void riderLook(Minecraft mc, ServerLevel l, ServerPlayer p, boolean first) {
        Map<Integer, Set<Integer>> server = new HashMap<>();
        for (Entity e : l.getEntities((Entity) null, p.getBoundingBox().inflate(128), x -> x instanceof ethan.warmachines.entity.Machine && x.isAlive()))
            if (p.distanceTo(e) < 100) { Set<Integer> r = new HashSet<>(); for (Entity q : e.getPassengers()) r.add(q.getId()); server.put(e.getId(), r); }
        mc.execute(() -> {
            if (mc.level == null) return;
            int n = 0;
            for (var en : server.entrySet()) {
                Entity c = mc.level.getEntity(en.getKey());
                String what = (c == null ? "#" + en.getKey() : c.getType().toShortString() + " #" + en.getKey());
                Set<Integer> r = new HashSet<>();
                if (c != null) for (Entity q : c.getPassengers()) r.add(q.getId());
                n++;
                if (c != null && r.equals(en.getValue())) continue;
                String k = what + (c == null ? " not on his screen" : " riders " + r.size() + " on his screen, " + en.getValue().size() + " on the server");
                if (first) riderFirst.add(what);
                else if (riderFirst.contains(what)) riderBad.add(k);
            }
            riderChecked = Math.max(riderChecked, n);
            log("dbg T-WH8 look " + (first ? 1 : 2) + ": " + n + " machines, wrong now " + (first ? riderFirst.size() : riderBad.size()));
        });
    }

    private static MinecraftServer srv(Minecraft mc) { return mc.getSingleplayerServer(); }
    private static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    private static long now(Minecraft mc) { return srv(mc).overworld().getGameTime(); }

    private static void onDeath(LivingEntity e, net.minecraft.world.damagesource.DamageSource src) {
        if (!active || !War.active() || e instanceof net.minecraft.world.entity.player.Player) return;
        Side.Team t = Side.of(e);
        if (t == Side.Team.NONE) return;
        long n = e.level().getGameTime();
        boolean held = !War.fighting();
        String what = e.getType().toShortString() + " at " + e.blockPosition().toShortString() + " (" + src.getMsgId()
                + (src.getEntity() != null ? " by " + src.getEntity().getType().toShortString() : "") + ")";
        if (held) {
            // a shell already in the air when the fight stopped: 3 s of grace
            boolean grace = heldStart >= 0 && n - heldStart < 60;
            if (t == Side.Team.CITY) cityDeathsHeld++; else armyDeathsHeld++;
            if (!grace) bad.add("a " + (t == Side.Team.CITY ? "city" : "army") + " " + what + " died while the fight waited for him");
            else log("dbg T-WH7 in the 3 s grace: " + what + " died");
        } else {
            if (t == Side.Team.CITY) cityDeathsFight++; else armyDeathsFight++;
        }
    }

    /** Every second on the server while the war runs: the left-out checks. */
    private static void monitor(ServerLevel l, ServerPlayer p, long n) {
        if (!War.active() || !WarManager.running()) return;
        boolean held = !War.fighting();
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        double d = p == null ? 1e9 : Math.hypot(p.getX() - c.x, p.getZ() - c.z);
        if (held) {
            if (heldStart < 0) { heldStart = n; attempts0 = -1; }
            int secs = (int) ((n - heldStart) / 20);
            maxHeldSecs = Math.max(maxHeldSecs, secs);
            if (n - heldStart >= 60 && attempts0 < 0) attempts0 = WarManager.heldHits + WarManager.heldBlasts;
            if (attempts0 >= 0 && WarManager.heldHits + WarManager.heldBlasts > attempts0) {
                bad.add("while the fight waited (" + secs + " s in) a unit still tried to hurt the other side: " + (WarManager.heldHits + WarManager.heldBlasts - attempts0) + " hits or blasts stopped by the guard " + WarManager.HELD_BY);
                attempts0 = WarManager.heldHits + WarManager.heldBlasts;
            }
            if (WarManager.breached && WarManager.breachAt > heldStart + 60 && !breachedHeld) { breachedHeld = true; bad.add("the gate was breached while he was away"); }
            if (secs == 240) bad.add("he was left waiting 4 minutes: the fight never got to him (" + WarManager.himState + ", " + (int) d + " from the city)");
            if (secs == 90 || secs == 180) {
                List<String> in = WarManager.machinesNearCity(WarManager.HOLD_R - 30);
                if (!in.isEmpty()) bad.add(secs + " s into a wait the army still had " + in.size() + " machine(s) inside the city: " + String.join(", ", in.subList(0, Math.min(5, in.size()))));
            }
        } else {
            if (heldStart >= 0) { lastHeldEnd = n; heldStart = -1; }
            if (p != null && (!p.isAlive() || d > WarManager.FRONT_OUT + 5)) bad.add("the fight went on while he was not at the front (" + (p.isAlive() ? (int) d + " from the city" : "dead") + ")");
        }
    }

    private static void aim(Minecraft mc) {
        if (lookAt == null || mc.player == null || mc.player.getVehicle() != null) return;
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, lookAt);
    }

    private static Vec3 standAt(ServerLevel l, BlockPos button) {
        Direction f = l.getBlockState(button).getValue(ButtonBlock.FACING);
        BlockPos s = button.relative(f, 1).below(1);
        return new Vec3(s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
    }

    private static Helicopter captain(ServerLevel l) {
        List<Helicopter> hs = Helicopter.captainsLoaded(l);
        return hs.isEmpty() ? null : hs.get(0);
    }

    private static void next(int s, long n) { step = s; at = n; prevT = -1; }
    /** The step's clock runs on the client's tick and can jump a tick or more: a check "at t = x" fires the first time t reaches x. */
    private static long prevT = -1, pt = -1;
    private static boolean reached(long t, long x) { return t >= x && pt < x; }

    /** Every client tick; true when done. */
    public static boolean tick(Minecraft mc) {
        if (doneAll) { active = false; return true; }
        ct++;
        aim(mc);
        if (!registered) {
            registered = true;
            net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register(WithHimTests::onDeath);
        }
        if (busy) return false;
        busy = true;
        srv(mc).execute(() -> {
            try { serverStep(mc); } catch (RuntimeException e) { log("FAIL T-WH step " + step + " threw " + e); e.printStackTrace(); finish(mc); }
            finally { busy = false; }
        });
        // the client half: the use key on the red button (like him)
        // (counted in this game's own ticks: the server's clock read from here can jump past a 4-tick window in a busy full
        // run, full run 2: the key never went down)
        if (step == 2 && at >= 0) {
            if (useAt < 0) useAt = ct;
            long t = ct - useAt;
            mc.options.keyUse.setDown(t >= 10 && t < 14);
        } else if (useAt >= 0) { useAt = -1; mc.options.keyUse.setDown(false); }
        // a picture right after he got in waits until his own screen shows him aboard (1.5 s)
        if (pendingShot != null && shotNotBefore < 0) shotNotBefore = now(mc) + (pendingShot.contains("came-back") || pendingShot.contains("after-respawn") ? 30 : 0);
        if (pendingShot != null && now(mc) >= shotNotBefore) { JetViewTests.hideHud(mc, false); JetViewTests.shot(mc, pendingShot); pendingShot = null; shotNotBefore = -1; }
        return false;
    }

    private static volatile String pendingShot;
    private static volatile long shotNotBefore = -1;
    private static long droppedAt = -1;
    private static boolean stopChecked;

    private static void serverStep(Minecraft mc) {
        ServerLevel l = srv(mc).overworld();
        long n = l.getGameTime();
        ServerPlayer p = gp(mc);
        if (n % 20 == 0 && active) monitor(l, p, n);
        if (at < 0) at = n;
        long t = n - at;
        pt = prevT; prevT = t;
        switch (step) {
            case 0 -> {
                jf0 = ethan.warmachines.entity.Soldier.jetFlights; jl0 = ethan.warmachines.entity.Soldier.jetLandings; jt0 = ethan.warmachines.entity.Soldier.jetTimeouts; jd0 = ethan.warmachines.entity.Soldier.jetShotDown;
                // peace first, him at the red button, a survival player (unhurt: the test is the same every time)
                if (WarBuild.cityCentre == null || WarBuild.redButton() == null) { pass(false, "T-WH1 no city or no red button in this world"); finish(mc); return; }
                if (War.active()) { JetViewTests.cmd(mc, "war stop"); next(1, n); return; }
                next(1, n);
            }
            case 1 -> {
                if (t < 100) return;
                active = true;
                WarManager.aiOnly = false;
                p.stopRiding();
                if (ethan.warmachines.Doom.isDoom(p)) ethan.warmachines.Doom.deactivate(p, false);
                p.setGameMode(GameType.SURVIVAL);
                p.setPermanentlyInvulnerable(true);
                BlockPos red = WarBuild.redButton();
                Vec3 s = standAt(l, red);
                p.teleportTo(s.x, s.y, s.z);
                p.setDeltaMovement(Vec3.ZERO);
                lookAt = Vec3.atCenterOf(red);
                cityDeaths0 = 0; armyDeaths0 = 0; shots0 = Shooting.shotsFired;
                bad.clear(); cityDeathsHeld = armyDeathsHeld = cityDeathsFight = armyDeathsFight = 0; heldStart = -1; maxHeldSecs = 0; breachedHeld = false;
                log("dbg T-WH he stands at the red button at " + red.toShortString() + " (from " + BlockPos.containing(s).toShortString() + ")");
                next(2, n);
            }
            case 2 -> {
                // the use key goes down on the client at 10..14
                if (reached(t, 8)) { BlockPos red = WarBuild.redButton(); Vec3 s = standAt(l, red); p.teleportTo(s.x, s.y, s.z); }
                if (War.active() && launchAt < 0) { launchAt = n; log("dbg T-WH the red button launched the war"); }
                if (launchAt >= 0 && WarManager.running()) { next(3, n); return; }
                if (reached(t, 120) && !War.active()) { log("dbg T-WH the red button did not launch the war: /war launch instead"); pass(false, "T-WH1 the red button (use key) did not launch the war"); JetViewTests.cmd(mc, "war launch"); launchAt = n; }
                if (t > 600) { pass(false, "T-WH1 the war never started"); finish(mc); }
            }
            case 3 -> {
                if (reached(t, 60)) {
                    lookAt = null;
                    Entity v = p.getVehicle();
                    boolean capt = v instanceof Helicopter h && h.isCaptain() && h.seatOf(p) == 1;
                    pass(capt && War.active(), "T-WH1 he pressed the red button: 3 s after the army moved out he sits " + (v == null ? "NOWHERE (left out)" : capt ? "at the Captain's centre gun (seat 1)" : "in a " + v.getType().toShortString())
                            + "; the fight " + (War.fighting() ? "is on" : "waits for him") + " (" + WarManager.himState + ")");
                    if (capt) {
                        // phase 14 (complaint 7): put at his gun he looks out along it (not into the cabin at the crew's backs)
                        Helicopter hc = (Helicopter) v;
                        float off = Math.abs(net.minecraft.util.Mth.wrapDegrees(p.getYRot() - hc.gunOutYaw(1)));
                        pass(off < 35f, "T-WH10 at the Captain's centre gun he looks out along his gun: " + String.format(java.util.Locale.ROOT, "%.0f", off)
                                + " degrees off it (want under 35), turned out " + Helicopter.facedOut + " time(s), again in the first 3 s " + Helicopter.refacedTimes + (Helicopter.refacedTimes > 0 ? " (" + Helicopter.lastReface + ")" : "")
                                + "; his game's yaw " + String.format(java.util.Locale.ROOT, "%.0f", mc.player.getYRot()) + ", the server's " + String.format(java.util.Locale.ROOT, "%.0f", p.getYRot()));
                    }
                    pendingShot = "withme-1-aboard.png";
                    next(4, n);
                }
            }
            case 4 -> {
                Helicopter h = captain(l);
                if (sawTo < 0 && h != null && h.mode() == Helicopter.Mode.HOVER && p.getVehicle() == h && WarManager.captainStaging() != null
                        && Math.hypot(h.getX() - WarManager.captainStaging().x, h.getZ() - WarManager.captainStaging().z) < 15) {
                    sawTo = n;
                    pendingShot = "withme-2-waiting-with-army.png";
                    log("dbg T-WH the Captain waits with him behind the army's line, " + (n - launchAt) / 20 + " s after the launch");
                }
                if (WarManager.frontAt >= 0) {
                    frontAt = WarManager.frontAt;
                    long secs = (frontAt - launchAt) / 20;
                    pass(secs <= 240, "T-WH2 the Captain took him to the front " + secs + " s after he pressed the red button (want 240 or less); he is " + WarManager.himState);
                    boolean quiet = cityDeathsHeld == 0 && armyDeathsHeld == 0 && !WarManager.breached && bad.isEmpty();
                    pass(quiet, "T-WH3 until he got there nothing happened: city fighters killed " + cityDeathsHeld + ", soldiers killed " + armyDeathsHeld + ", the gate breached " + WarManager.breached
                            + ", hits and blasts the guard stopped " + (WarManager.heldHits + WarManager.heldBlasts) + (bad.isEmpty() ? "" : "; " + String.join("; ", bad)));
                    shots0 = Shooting.shotsFired; cityDeaths0 = cityDeathsFight; armyDeaths0 = armyDeathsFight;
                    next(5, n);
                    return;
                }
                if (t > 20 * 300) { pass(false, "T-WH2 he never got to the front in 5 minutes: he is " + WarManager.himState + " at " + p.blockPosition().toShortString() + ", the Captain " + (h == null ? "none" : h.mode() + " at " + h.blockPosition().toShortString())); finish(mc); }
            }
            case 5 -> {
                if (p.getVehicle() == null && droppedAt < 0) { droppedAt = t; log("dbg T-WH4 he is OFF the Captain's helicopter " + t / 20 + " s into the fight at " + p.blockPosition().toShortString() + " (Captain " + (captain(l) == null ? "gone" : "alive") + ")"); }
                if (reached(t, 100)) pendingShot = "withme-3-front.png";
                if (reached(t, 600)) pendingShot = "withme-4-fight.png";
                // T-WH9 (phase 14): in the war his radio's REINFORCE comes (it was refused in every war: the limit counted the army)
                if (reached(t, 300)) {
                    var sq = ethan.warmachines.Radio.reinforce(p);
                    pass(sq.size() == 6, "T-WH9 in the war his radio's REINFORCE sends its squad: " + sq.size() + " soldiers (want 6)");
                }
                if (t >= 1200) {
                    int shots = Shooting.shotsFired - shots0, cd = cityDeathsFight - cityDeaths0, ad = armyDeathsFight - armyDeaths0;
                    pass(War.fighting() && shots > 20 && cd + ad > 0 && droppedAt < 0, "T-WH4 with him at the front the fight is on: 60 s, shots " + shots + ", city fighters killed " + cd + ", soldiers killed " + ad + ", the fight on now " + War.fighting()
                            + "; he stayed in the Captain's helicopter the whole minute " + (droppedAt < 0) + " (it pulled back to patch up " + Helicopter.patches + " times)");
                    // Ethan, 16 Oct 2026 ("much much much more soldiers protecting the villagers ... iron golems too"): in his war
                    // the city's guard came, by the villagers
                    int want = ethan.warmachines.CityGuard.SWORDS + ethan.warmachines.CityGuard.ARCHERS + ethan.warmachines.CityGuard.KNIGHTS;
                    pass(ethan.warmachines.CityGuard.calls >= 1 && ethan.warmachines.CityGuard.madeDefenders + ethan.warmachines.CityGuard.keptDefenders >= want * 9 / 10 && ethan.warmachines.CityGuard.madeGolems + ethan.warmachines.CityGuard.keptGolems >= ethan.warmachines.CityGuard.GOLEMS * 9 / 10
                                    && ethan.warmachines.CityGuard.madeDefenders + ethan.warmachines.CityGuard.keptDefenders <= want,
                            "T-WH11 in his war the city called its guard to the villagers: " + ethan.warmachines.CityGuard.madeDefenders + " made and " + ethan.warmachines.CityGuard.keptDefenders + " still there of " + want + " soldiers (want 90%+, never more), "
                                    + ethan.warmachines.CityGuard.madeGolems + " made and " + ethan.warmachines.CityGuard.keptGolems + " still there of " + ethan.warmachines.CityGuard.GOLEMS
                                    + " golems; city fighters now " + ethan.warmachines.WarManager.cityFighters + " (most seen " + ethan.warmachines.WarManager.citySeenMax + ")");
                    // Ethan, 16 Oct 2026: select riflemen of his army wear jetpacks and fly to the front
                    int jf = ethan.warmachines.entity.Soldier.jetFlights - jf0, jl = ethan.warmachines.entity.Soldier.jetLandings - jl0, jt = ethan.warmachines.entity.Soldier.jetTimeouts - jt0, jd = ethan.warmachines.entity.Soldier.jetShotDown - jd0;
                    int jetNow = 0, jetUp = 0;
                    StringBuilder men = new StringBuilder();
                    for (Entity e : l.getAllEntities()) if (e instanceof ethan.warmachines.entity.Soldier so && so.isAlive() && so.jetpack()) {
                        jetNow++; if (so.jetFlying()) jetUp++;
                        men.append(" (").append(so.blockPosition().toShortString()).append(" flights ").append(so.jetMine).append(so.jetWhyNot.isEmpty() ? "" : ", not now: " + so.jetWhyNot).append(", ").append(so.mode()).append(")");
                    }
                    pass(WarManager.jetMenOut == WarManager.JET_MEN && jf >= WarManager.JET_MEN && jl + jd >= jf - jetUp && jt == 0,
                            "T-JP9: in his war " + WarManager.jetMenOut + " riflemen flew out on jetpacks (want " + WarManager.JET_MEN + "): " + jf + " flights (want " + WarManager.JET_MEN + "+), " + jl
                            + " landings, " + jd + " shot down in the air, " + jetUp + " in the air now, timed out " + jt + " (want 0); " + jetNow + " jetpack men alive:" + men);
                    // he walks off home: on foot, at the base's spawn
                    p.stopRiding();
                    BlockPos sp = WarBuild.baseCentre;
                    p.teleportTo(sp.getX() + 0.5, l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sp.getX(), sp.getZ()), sp.getZ() + 0.5);
                    p.setDeltaMovement(Vec3.ZERO);
                    awayAt = n; boardAt = -1; why = ""; stopChecked = false;
                    log("dbg T-WH he gets off and goes back to the base on foot (" + p.blockPosition().toShortString() + ")");
                    next(6, n);
                }
            }
            case 6, 9 -> {
                // away from the front: the fight stops, the Captain comes to him, he gets in, back to the front
                String tn = step == 6 ? "T-WH5 he walked off to the base" : "T-WH6 he died and came back";
                // (t can skip a value when the server runs behind the client: checked once, from 3 s on)
                if (t >= 60 && !stopChecked) { stopChecked = true; why = "3 s after: the fight " + (War.fighting() ? "STILL ON" : "stopped") + why; if (War.fighting()) bad.add(tn + ": the fight did not stop within 3 s"); }
                Helicopter h = captain(l);
                if (boardAt < 0 && h != null && t > 20 && p.isAlive()) {
                    double dh = Math.hypot(h.getX() - p.getX(), h.getZ() - p.getZ());
                    // by him, or (he is under a roof) landed on open ground at his level that he walks out to
                    if (dh < 10 && h.getY() - p.getY() < 6 || dh < 45 && Math.abs(h.getY() - p.getY()) < 4 && h.lowOrLanded()) {
                        if (dh >= 10) why += "; he was under a roof: it landed on open ground " + Math.round(dh) + " blocks away and he walked out to it";
                        // a right-click on it, like him
                        p.teleportTo(h.getX() + 2.5, p.getY(), h.getZ());
                        h.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, new Vec3(0.5, 1.0, 0.0));
                        boolean in = p.getVehicle() == h;
                        boardAt = n;
                        why += "; the Captain landed by him " + (n - awayAt) / 20 + " s after, the right-click put him " + (in ? "in seat " + h.seatOf(p) : "NOWHERE");
                        log("dbg " + tn + ": " + why);
                        if (!in) { pass(false, tn + ": " + why); finish(mc); return; }
                        pendingShot = step == 6 ? "withme-5-captain-came-back.png" : "withme-6-after-respawn.png";
                    }
                }
                if (boardAt >= 0 && War.fighting()) {
                    why += "; back at the front and the fight on again " + (n - boardAt) / 20 + " s after he got in";
                    boolean ok = !why.contains("STILL ON") && (boardAt - awayAt) / 20 <= 150 && (n - boardAt) / 20 <= 200;
                    pass(ok, tn + ": " + why + " (want: stopped within 3 s, the Captain by him within 150 s, back in the fight within 200 s)");
                    next(step == 6 ? 7 : 10, n);
                    return;
                }
                if (t > 20 * 400) { pass(false, tn + ": " + why + "; 400 s later he is still not back in the fight (" + WarManager.himState + ", the Captain " + (h == null ? "none" : h.mode() + " at " + h.blockPosition().toShortString()) + ")"); finish(mc); }
            }
            case 7 -> {
                // 30 s of fighting, then he dies
                if (reached(t, 600)) {
                    p.stopRiding();
                    p.setPermanentlyInvulnerable(false);
                    p.kill(l);
                    awayAt = n; boardAt = -1; why = ""; stopChecked = false;
                    log("dbg T-WH6 he is killed at " + p.blockPosition().toShortString() + " (dead " + !p.isAlive() + ")");
                    next(8, n);
                }
            }
            case 8 -> {
                // the test respawns him (the client presses respawn after 20 ticks)
                if (p.isAlive() && t > 30) {
                    p.setPermanentlyInvulnerable(true);
                    log("dbg T-WH6 he is back at " + p.blockPosition().toShortString() + " " + (n - awayAt) / 20 + " s after dying");
                    step = 9; // keep at and awayAt: the clock runs from his death
                }
                if (t > 1200) { pass(false, "T-WH6 he never came back after dying"); finish(mc); }
            }
            case 10 -> {
                // T-WH8: the riders he sees are where the server has them (the play log's "Received passengers for unknown
                // entity" lines: the client must not be left with soldiers off their machines); two looks 2 s apart, a
                // machine wrong in both is a fault
                if (reached(t, 360) || reached(t, 400)) riderLook(mc, l, p, t < 400);
                if (reached(t, 440)) {
                    pass(riderChecked > 0 && riderBad.isEmpty(), "T-WH8 the riders he sees match the server: " + riderChecked + " machines within 128 checked twice, "
                            + (riderBad.isEmpty() ? "none wrong" : riderBad.size() + " wrong both times: " + String.join(", ", riderBad.subList(0, Math.min(6, riderBad.size())))));
                }
                if (t >= 460) {
                    int heldSecs = (int) (WarManager.heldTicks / 20);
                    pass(bad.isEmpty(), "T-WH7 the whole war, checked every second: nothing happened without him: " + (bad.isEmpty() ? "nothing" : bad.size() + " problem(s): " + String.join("; ", bad.subList(0, Math.min(10, bad.size()))))
                            + "; the fight waited " + heldSecs + " s in " + WarManager.holds + " wait(s), the longest " + maxHeldSecs + " s; the Captain went to fetch him " + Helicopter.warFetches + " time(s); falls and fires kept off the units while it waited " + WarManager.heldEnv + ", shots already flying " + WarManager.heldInFlight + "; city fighters killed in the fight " + cityDeathsFight + ", soldiers " + armyDeathsFight);
                    JetViewTests.cmd(mc, "war stop");
                    finish(mc);
                }
            }
            default -> {}
        }
    }

    private static void finish(Minecraft mc) {
        active = false;
        WarManager.aiOnly = true;
        lookAt = null;
        try { gp(mc).setPermanentlyInvulnerable(true); } catch (RuntimeException ignored) {}
        doneAll = true;
    }
}
