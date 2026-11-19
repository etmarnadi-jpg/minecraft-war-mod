package ethan.bctest;

import ethan.warmachines.ModEntities;
import ethan.warmachines.Smoke;
import ethan.warmachines.War;
import ethan.warmachines.WarBuild;
import ethan.warmachines.entity.Helicopter;
import ethan.warmachines.entity.Soldier;
import ethan.warmachines.entity.Transport;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.*;

/**
 * War phase 11E (the fix round after Astra's bug hunt), the checks that are cheap to make. Full runs (at the end) and
 * BCTEST_ONLY=fix11e (in "War world"). Saving and loading is checked in the game itself: the entity is written the way the
 * world saves it and read back the way a chunk loads it (riders first, before the world knows them).
 * T-E1 the places file is the open world's own (an old installation-wide file adopted only by the world it was built in);
 * T-E2 closing a world leaves nothing of its war behind; T-E3 a helicopter saved in TRANSIT loads with its destination,
 * and one without a destination does not stay in TRANSIT; T-E4 a war helicopter's four door gunners load into four gun
 * seats (not all into the first); T-E5 a troop truck's riders load into seats of their own; T-E6 a man saved on a
 * fast-rope slides on down after loading and has his weight back on the ground; T-E7 a cleric's shield gives absorption;
 * T-E8 a settling crater spares bedrock; T-E9 a smoke cloud blocks sight only in its own world; T-E10 a shot's reach stops
 * at ground that is not loaded; T-E11 (Ethan, 15 Oct) a jet on a runway with only W held (no mouse input) lifts off by
 * itself and is 20+ blocks up within 20 seconds (picture phase11e-jet-takeoff.png); T-E16 (Ethan, 15 Oct) friendly fire off; T-E12 (Ethan, 15 Oct) the hunger bar
 * is always full: food set to 3 is back to 20 (saturation full) within 2 seconds; T-E13 (Ethan, 15 Oct 21:10: never the
 * driver or pilot) getting into a troop Humvee, tank, helicopter, troop truck or big tank, with an AI driver or with the
 * driver's seat empty, leaves him a passenger with an AI soldier at the controls; the jet refuses him.
 */
public final class FixTests {
    private FixTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }

    private static int step = 0, t = 0;
    private static Soldier roper;
    private static UUID roperId;
    private static int resumed0;
    private static double roperY0;
    private static boolean busy;

    public static boolean tick(Minecraft mc) {
        t++;
        try {
            switch (step) {
                case 0 -> { if (t == 20) { run(mc, () -> { try { places(mc); world(mc); } catch (Throwable e) { fail("T-E1/2", e); } }); } if (t > 40) next(); }
                case 1 -> { if (t == 1) run(mc, () -> { try { heliTransit(mc); seats(mc); } catch (Throwable e) { fail("T-E3/4/5", e); } }); if (t > 30) next(); }
                case 2 -> { if (t == 1) run(mc, () -> { try { small(mc); } catch (Throwable e) { fail("T-E7..10", e); } }); if (t > 20) next(); }
                case 3 -> { if (rope(mc)) next(); }
                case 4 -> { if (jet(mc)) next(); }
                case 5 -> { if (hunger(mc)) next(); }
                case 6 -> { if (wheel(mc)) next(); }
                default -> { return true; }
            }
        } catch (RuntimeException e) {
            log("FAIL T-E step " + step + " threw " + e);
            e.printStackTrace();
            next();
        }
        return false;
    }

    private static void next() { step++; t = 0; }
    private static void fail(String what, Throwable e) { log("FAIL " + what + " threw " + e); e.printStackTrace(); }

    private static ServerLevel level(Minecraft mc) { return mc.getSingleplayerServer().overworld(); }

    /** A clear spot near the player (the ground there). */
    private static Vec3 spot(Minecraft mc, double dx, double dz) {
        ServerLevel l = level(mc);
        var p = JetViewTests.gp(mc);
        double x = p.getX() + dx, z = p.getZ() + dz;
        int g = l.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
        return new Vec3(Math.floor(x) + 0.5, g, Math.floor(z) + 0.5);
    }

    // ------------------------------------------------------------------ T-E1, T-E2
    private static void places(Minecraft mc) throws Exception {
        var dir = WarBuild.worldDir();
        // phase 11F: judged only in the War world (a plain test world has no city and no places file of its own)
        if (dir == null || !dir.getFileName().toString().equals("War world")) {
            log("SKIP T-E1 the places file check runs in the War world only (this world: " + (dir == null ? "none" : dir.getFileName()) + ")");
            return;
        }
        var f = WarBuild.sitesFile();
        var old = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("warwar.sites");
        boolean inWorld = dir != null && f.toAbsolutePath().normalize().startsWith(dir) && !f.toAbsolutePath().normalize().equals(old.toAbsolutePath().normalize());
        boolean exists = Files.exists(f);
        BlockPos fileCity = null;
        if (exists) for (String l : Files.readAllLines(f)) {
            String[] w = l.trim().split("\\s+");
            if (w.length >= 4 && w[0].equals("city")) fileCity = new BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3]));
        }
        String legacy = WarBuild.legacySites;
        boolean legacyOk = !legacy.startsWith("error") && !legacy.startsWith("kept out");
        boolean ok = inWorld && exists && fileCity != null && fileCity.equals(War.cityCentre()) && legacyOk;
        pass(ok, "T-E1 the places file is this world's own: " + f.getParent().getFileName() + "/" + f.getFileName() + " (in the world folder " + inWorld + ", there " + exists
                + "), its city " + (fileCity == null ? "none" : fileCity.toShortString()) + " = the war's city " + (War.cityCentre() == null ? "none" : War.cityCentre().toShortString())
                + "; the old game-folder file: " + legacy + (Files.exists(old) ? " (it is there)" : " (none)"));
    }

    private static void world(Minecraft mc) {
        ServerLevel l = level(mc);
        boolean wasActive = War.active();
        BlockPos city0 = War.cityCentre(), red0 = WarBuild.redButton();
        // a war in the middle: the flag on, a smoke cloud, the helipad
        War.setActive(true);
        var c = Smoke.burst(l, spot(mc, 6, 6), false);
        Helicopter.helipad = new Vec3(1, 2, 3);
        War.serverReset();   // what closing the world (and opening the next) does
        boolean ok = !War.active() && War.cityCentre() == null && War.baseCentre() == null && War.flag() == null && WarBuild.redButton() == null
                && !Smoke.CLOUDS.contains(c) && Helicopter.helipad == null && WarBuild.cityCentre == null && War.baseGates().isEmpty();
        String after = "war " + War.active() + ", city " + War.cityCentre() + ", base " + War.baseCentre() + ", flag " + War.flag() + ", red button " + WarBuild.redButton()
                + ", the cloud kept " + Smoke.CLOUDS.contains(c) + ", helipad " + Helicopter.helipad;
        // the world opened again: its places come back from its own file
        War.loadSites();
        WarBuild.loadExtra();
        boolean back = Objects.equals(War.cityCentre(), city0) && Objects.equals(WarBuild.redButton(), red0);
        pass(ok && back && !War.active(), "T-E2 closing a world mid-war leaves nothing behind for the next world: after the reset " + after
                + "; read again from the world's file: city " + (War.cityCentre() == null ? "none" : War.cityCentre().toShortString()) + " (was " + (city0 == null ? "none" : city0.toShortString())
                + "), red button back " + Objects.equals(WarBuild.redButton(), red0) + "; the war was " + wasActive + " before the check");
    }

    // ------------------------------------------------------------------ T-E3, T-E4, T-E5
    private static CompoundTag save(Entity e) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, e.level().registryAccess());
        if (!e.saveAsPassenger(out)) throw new IllegalStateException(e + " not saved");
        return out.buildResult();
    }

    /** Reads it back the way a chunk does: the riders first (aboard before the world knows them), then into the world. */
    private static Entity load(ServerLevel l, CompoundTag tag) {
        Entity e = EntityType.loadEntityRecursive(TagValueInput.create(ProblemReporter.DISCARDING, l.registryAccess(), tag), l, EntitySpawnReason.LOAD, EntityProcessor.NOP);
        if (e == null) throw new IllegalStateException("nothing loaded");
        if (!l.tryAddFreshEntityWithPassengers(e)) throw new IllegalStateException("not added back");
        return e;
    }

    private static void gone(Entity e) {
        for (Entity p : new ArrayList<>(e.getPassengers())) { p.stopRiding(); p.discard(); }
        e.discard();
    }

    private static Helicopter heli(ServerLevel l, Vec3 p) {
        var h = ModEntities.HELICOPTER.create(l, EntitySpawnReason.COMMAND);
        h.snapTo(p.x, p.y, p.z, 0f, 0f);
        l.addFreshEntity(h);
        return h;
    }

    private static void heliTransit(Minecraft mc) {
        ServerLevel l = level(mc);
        Vec3 p = spot(mc, 30, 0).add(0, 40, 0);
        var h = heli(l, p);
        Vec3 to = p.add(200, 0, 50);
        h.transit(to, 40, Helicopter.Mode.ORBIT);
        CompoundTag tag = save(h);
        gone(h);
        var h2 = (Helicopter) load(l, tag);
        boolean ok1 = h2.mode() == Helicopter.Mode.TRANSIT && h2.target() != null && h2.target().distanceTo(to) < 0.01;
        String a = "mode " + h2.mode() + ", destination " + (h2.target() == null ? "none" : String.format(Locale.ROOT, "%.0f %.0f %.0f", h2.target().x, h2.target().y, h2.target().z));
        gone(h2);
        // one saved in TRANSIT with no destination (what an older build saved): not left in TRANSIT
        var h3 = heli(l, p);
        h3.transit(null, 40, null);
        CompoundTag tag3 = save(h3);
        gone(h3);
        var h4 = (Helicopter) load(l, tag3);
        boolean ok2 = h4.mode() != Helicopter.Mode.TRANSIT;
        String b = "mode " + h4.mode();
        gone(h4);
        pass(ok1 && ok2, "T-E3 a helicopter saved in TRANSIT loads with its destination (" + a + ", want TRANSIT to "
                + String.format(Locale.ROOT, "%.0f %.0f %.0f", to.x, to.y, to.z) + "); one saved in TRANSIT with no destination loads as " + b + " (want not TRANSIT)");
    }

    private static void seats(Minecraft mc) {
        ServerLevel l = level(mc);
        // T-E4: four door gunners
        Vec3 p = spot(mc, -30, 0).add(0, 30, 0);
        var h = heli(l, p);
        int boarded = 0;
        for (int i = 0; i < 4; i++) {
            var s = Soldier.spawn(l, p.add(0, -2, 0), Soldier.Kind.GUNNER, BlockPos.containing(p), 0);
            if (h.board(s, -1)) boarded++;
        }
        List<Integer> before = new ArrayList<>();
        for (Entity e : h.getPassengers()) before.add(h.seatOf(e));
        CompoundTag tag = save(h);
        gone(h);
        var h2 = (Helicopter) load(l, tag);
        Set<Integer> gun = new TreeSet<>();
        List<Integer> after = new ArrayList<>();
        for (Entity e : h2.getPassengers()) { int s = h2.seatOf(e); after.add(s); if (h2.isGunSeat(s)) gun.add(s); }
        int ridersBack = h2.getPassengers().size();
        gone(h2);
        pass(boarded == 4 && ridersBack == 4 && gun.size() == 4, "T-E4 a helicopter's 4 door gunners load into 4 gun seats: boarded " + boarded + " in seats " + before
                + ", after loading " + ridersBack + " aboard in seats " + after + ", " + gun.size() + " different gun seats (want 4)");
        // T-E5: a troop truck's riders
        Vec3 q = spot(mc, 0, 30);
        Transport tr = ModEntities.TROOP_TRUCK.create(l, EntitySpawnReason.COMMAND);
        tr.snapTo(q.x, q.y + 0.5, q.z, 0f, 0f);
        l.addFreshEntity(tr);
        int want = 4, on = 0;   // a troop truck has 10 seats
        for (int i = 0; i < want; i++) {
            var s = Soldier.spawn(l, q.add(2, 0, 0), Soldier.Kind.RIFLEMAN, BlockPos.containing(q), 0);
            if (tr.board(s, -1)) on++;
        }
        List<Integer> tb = new ArrayList<>();
        for (Entity e : tr.getPassengers()) tb.add(tr.seatOf(e));
        CompoundTag tt = save(tr);
        gone(tr);
        var tr2 = (Transport) load(l, tt);
        Set<Integer> ts = new TreeSet<>();
        List<Integer> ta = new ArrayList<>();
        for (Entity e : tr2.getPassengers()) { int s = tr2.seatOf(e); ta.add(s); if (s >= 0) ts.add(s); }
        int back = tr2.getPassengers().size();
        gone(tr2);
        pass(on == want && back == want && ts.size() == want, "T-E5 a troop truck's " + want + " riders load into seats of their own: boarded " + on + " in seats " + tb
                + ", after loading " + back + " aboard in seats " + ta + " (" + ts.size() + " different, want " + want + ")");
    }

    // ------------------------------------------------------------------ T-E7 .. T-E10
    private static void small(Minecraft mc) throws Exception {
        ServerLevel l = level(mc);
        // T-E7: the cleric's shield on a mob (no absorption of its own)
        var z = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(l, EntitySpawnReason.COMMAND);
        Vec3 zp = spot(mc, 8, -8);
        z.snapTo(zp.x, zp.y, zp.z, 0f, 0f);
        z.setNoAi(true);
        l.addFreshEntity(z);
        float a0 = z.getAbsorptionAmount();
        var m = ethan.warmachines.entity.VillageCleric.class.getDeclaredMethod("shield", net.minecraft.world.entity.LivingEntity.class);
        m.setAccessible(true);
        boolean said = (boolean) m.invoke(null, z);
        float a1 = z.getAbsorptionAmount();
        z.discard();
        pass(said && a1 >= ethan.warmachines.entity.VillageCleric.SHIELD - 0.01f, "T-E7 a cleric's shield gives absorption: a zombie's absorption " + a0 + " -> " + a1
                + " (want " + ethan.warmachines.entity.VillageCleric.SHIELD + "), the cleric counts it " + said);
        // T-E8: a crater settling spares bedrock (and moves ordinary ground)
        var sp = ethan.warmachines.entity.Tank.class.getDeclaredMethod("spared", ServerLevel.class, BlockPos.class, net.minecraft.world.level.block.state.BlockState.class);
        sp.setAccessible(true);
        BlockPos bp = BlockPos.containing(zp);
        boolean bed = (boolean) sp.invoke(null, l, bp, Blocks.BEDROCK.defaultBlockState()), stone = (boolean) sp.invoke(null, l, bp, Blocks.STONE.defaultBlockState()),
                barrier = (boolean) sp.invoke(null, l, bp, Blocks.BARRIER.defaultBlockState());
        pass(bed && barrier && !stone, "T-E8 a settling crater spares unbreakable blocks: bedrock spared " + bed + ", barrier spared " + barrier + ", stone spared " + stone + " (want true, true, false)");
        // T-E9: smoke blocks sight only in its own world
        Vec3 sc = spot(mc, -10, -10);
        var c = Smoke.burst(l, sc, false);
        Vec3 a = sc.add(-10, 1.5, 0), b = sc.add(10, 1.5, 0);
        ServerLevel nether = mc.getSingleplayerServer().getLevel(Level.NETHER);
        boolean here = Smoke.blocks(l, a, b), there = nether != null && Smoke.blocks(nether, a, b);
        Smoke.CLOUDS.remove(c);
        pass(here && !there && nether != null, "T-E9 a smoke cloud blocks sight in its own world only: through it here " + here + " (want true), the same line in the Nether " + there + " (want false)");
        // T-E10: a shot's reach ends where the loaded ground ends
        var pl = JetViewTests.gp(mc);
        Vec3 from = pl.getEyePosition();
        double far = ethan.warmachines.Shooting.loadedRange(l, from, new Vec3(1, 0, 0), 6000), near = ethan.warmachines.Shooting.loadedRange(l, from, new Vec3(1, 0, 0), 20);
        Vec3 end = from.add(far + 8, 0, 0);
        boolean endUnloaded = l.getChunkSource().getChunkNow((int) Math.floor(end.x) >> 4, (int) Math.floor(end.z) >> 4) == null;
        pass(near == 20 && far > 20 && far < 6000 && endUnloaded, "T-E10 a shot's reach stops at ground that is not loaded: 20 blocks out " + f1(near) + " (want 20), 6000 out "
                + f1(far) + " (want less: the loaded ground ends; the next step's chunk is not loaded " + endUnloaded + ")");
        friendly(mc, l, pl);
    }

    /** T-E16 (Ethan, 15 Oct 22:55: "turn off the friendly fire"): nothing hurts its own side; the enemy still gets hurt. */
    private static void friendly(Minecraft mc, ServerLevel l, net.minecraft.server.level.ServerPlayer pl) {
        Vec3 fp = spot(mc, -8, 8);
        Soldier s1 = Soldier.spawn(l, fp, Soldier.Kind.RIFLEMAN, BlockPos.containing(fp)), s2 = Soldier.spawn(l, fp.add(2, 0, 0), Soldier.Kind.RIFLEMAN, BlockPos.containing(fp));
        var R = ethan.warmachines.entity.VillageDefender.Rank.SWORDSMAN;
        var d1 = ethan.warmachines.entity.VillageDefender.spawn(l, fp.add(0, 0, 4), R, BlockPos.containing(fp), 0f);
        var d2 = ethan.warmachines.entity.VillageDefender.spawn(l, fp.add(2, 0, 4), R, BlockPos.containing(fp), 0f);
        var d3 = ethan.warmachines.entity.VillageDefender.spawn(l, fp.add(4, 0, 4), R, BlockPos.containing(fp), 0f);
        List<String> wrong = new ArrayList<>();
        try {
            for (var e : new net.minecraft.world.entity.Mob[]{s1, s2, d1, d2, d3}) e.setNoAi(true);
            var ds = l.damageSources();
            Object[][] friends = {
                    {"his gun on a soldier", s1, ds.playerAttack(pl)},
                    {"his rocket's blast on a soldier", s1, ds.explosion(pl, pl)},
                    {"a soldier's shot on a soldier", s2, ds.mobAttack(s1)},
                    {"a tank shell's blast on a soldier", s2, ds.explosion(s1, s1)},
                    {"a city archer's arrow on a city fighter", d2, ds.mobAttack(d1)},
                    {"a city boulder's blast on a city fighter", d2, ds.explosion(d1, d1)}};
            for (Object[] f : friends) {
                var v = (net.minecraft.world.entity.LivingEntity) f[1];
                float h0 = v.getHealth();
                v.hurtServer(l, (net.minecraft.world.damagesource.DamageSource) f[2], 6f);
                if (v.getHealth() < h0) wrong.add(f[0] + " took " + f1(h0 - v.getHealth()));
            }
            // the city's own villagers and golems (vanilla mobs, kept off by the war's guard itself)
            var vil = net.minecraft.world.entity.EntityTypes.VILLAGER.create(l, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            var gol = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(l, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            int fb0 = ethan.warmachines.WarMachines.friendlyBlocked;
            if (vil != null && gol != null) {
                vil.setPos(fp.add(0, 0, -4)); gol.setPos(fp.add(3, 0, -4)); vil.setNoAi(true); gol.setNoAi(true);
                l.addFreshEntity(vil); l.addFreshEntity(gol);
                float hv = vil.getHealth();
                vil.hurtServer(l, ds.mobAttack(gol), 6f);
                if (vil.getHealth() < hv) wrong.add("an iron golem's hit on a villager took " + f1(hv - vil.getHealth()));
                vil.discard(); gol.discard();
            } else wrong.add("no villager or golem made");
            boolean guard = ethan.warmachines.WarMachines.friendlyBlocked > fb0;
            // a real blast of his among his own soldiers
            float hb = s2.getHealth();
            ethan.warmachines.Shooting.blast(l, pl, s2.position().add(0, 0.5, 0), 2.5f);
            if (s2.getHealth() < hb) wrong.add("his real blast on a soldier took " + f1(hb - s2.getHealth()));
            // the enemy is still hurt
            float e1 = d1.getHealth(), e3 = d3.getHealth();
            d1.hurtServer(l, ds.playerAttack(pl), 6f);
            d3.hurtServer(l, ds.mobAttack(s1), 6f);
            boolean enemy = d1.getHealth() < e1 && d3.getHealth() < e3;
            // his bullet flies past two of his soldiers and hits the city fighter behind them
            d3.setPos(s1.position().add(4, 0, 0));
            s2.setPos(s1.position().add(2, 0, 0));
            d3.setInvulnerableTime(0); s1.setInvulnerableTime(0); s2.setInvulnerableTime(0);   // (the hits just above leave each half a second of no-hurt: the 4 bullet came inside it)
            float p3 = d3.getHealth(), ps1 = s1.getHealth(), ps2 = s2.getHealth();
            ethan.warmachines.Shooting.shoot((net.minecraft.world.entity.LivingEntity) pl, s1.position().add(-3, 1.0, 0), new Vec3(1, 0, 0), 12, 0f, 4f, 0f,
                    net.minecraft.sounds.SoundEvents.ARROW_HIT, 1f, 0.2f, 0);
            boolean past = d3.getHealth() < p3 && s1.getHealth() >= ps1 && s2.getHealth() >= ps2;
            if (!past) wrong.add("his bullet past two soldiers: the city fighter lost " + f1(p3 - d3.getHealth()) + ", the soldiers " + f1(ps1 - s1.getHealth()) + " and " + f1(ps2 - s2.getHealth()));
            pass(wrong.isEmpty() && enemy && guard, "T-E16 (Ethan) friendly fire is off: " + (wrong.isEmpty() ? "no hit on its own side did damage (8 kinds), his bullet flew past 2 soldiers and hit the city fighter behind" : String.join("; ", wrong))
                    + "; the enemy is still hurt " + enemy + " (his gun on a city fighter " + f1(e1 - d1.getHealth()) + ", a soldier's shot " + f1(e3 - d3.getHealth()) + "); the war's guard kept off the golem's hit " + guard + " (" + ethan.warmachines.WarMachines.friendlyBlocked + " in all)");
        } finally { s1.discard(); s2.discard(); d1.discard(); d2.discard(); d3.discard(); }
    }

    // ------------------------------------------------------------------ T-E6
    private static boolean rope(Minecraft mc) {
        if (t == 1) {
            busy = true;
            run(mc, () -> {
                try {
                    ServerLevel l = level(mc);
                    Vec3 p = spot(mc, 20, 20).add(0, 30, 0);
                    var h = heli(l, p);
                    var s = Soldier.spawn(l, p.add(0, -3, 0), Soldier.Kind.RIFLEMAN, BlockPos.containing(p), 0);
                    s.startRope(h, 1, l.getGameTime());
                    CompoundTag tag = save(s);
                    roperY0 = s.getY();
                    s.discard();
                    gone(h);   // the helicopter is not there when he loads (it is known only later, if at all)
                    resumed0 = Soldier.ropeResumed;
                    roper = (Soldier) load(l, tag);
                    roperId = roper.getUUID();
                    log("dbg T-E6 the man loaded mid-rope at y " + f1(roper.getY()) + " (ground " + (int) (p.y - 30) + "), floating " + roper.isNoGravity());
                } catch (Throwable e) { fail("T-E6", e); roper = null; }
                busy = false;
            });
            return false;
        }
        if (busy) return false;
        if (roper == null) return true;
        boolean landed = roper.onGround() && !roper.onRope();
        if ((landed && t > 40) || t > 600) {
            boolean ok = landed && !roper.isNoGravity() && Soldier.ropeResumed > resumed0 && roper.isAlive();
            pass(ok, "T-E6 a man saved on a fast-rope slides on down after loading: took his rope again " + (Soldier.ropeResumed - resumed0) + " time, from y " + f1(roperY0)
                    + " down to y " + f1(roper.getY()) + " in " + t + " ticks, on the ground " + roper.onGround() + ", off the rope " + !roper.onRope() + ", his weight back " + !roper.isNoGravity()
                    + ", alive " + roper.isAlive());
            Soldier r = roper;
            run(mc, r::discard);
            roper = null;
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ T-E12
    private static int food0;
    private static float sat0;
    private static boolean hunger(Minecraft mc) {
        if (t == 10) run(mc, () -> { var f = JetViewTests.gp(mc).getFoodData(); f.setFoodLevel(3); f.setSaturation(0f); food0 = f.getFoodLevel(); sat0 = f.getSaturationLevel(); });
        if (t == 55) run(mc, () -> {
            var f = JetViewTests.gp(mc).getFoodData();
            pass(food0 == 3 && f.getFoodLevel() == 20 && f.getSaturationLevel() >= 20f, "T-E12 (Ethan) the hunger bar is always full: food set to " + food0 + " (saturation " + f1(sat0)
                    + "), 2 s later food " + f.getFoodLevel() + " saturation " + f1(f.getSaturationLevel()) + " (want 20 and 20)");
        });
        return t > 60;
    }

    // ------------------------------------------------------------------ T-E11
    private static BlockPos jR;
    private static Vec3 jBack;
    private static net.minecraft.world.level.GameType jMode;
    private static int jLift = -1, j20 = -1, jLifts0;
    private static double jTop;
    private static float jMouse0, jMaxPitch;
    private static boolean jShot;

    private static boolean jet(Minecraft mc) {
        var c = mc.player != null && mc.player.getVehicle() instanceof ethan.warmachines.entity.FighterJet j ? j : null;
        if (t == 1) {
            busy = true;
            // the one-button take-off (complaint 8; since 16 Oct he flies any jet himself, T-E13, T-DR1); the test hook
            // puts him straight in here
            ethan.warmachines.entity.Machine.TEST_PLAYER_MAY_DRIVE = true;
            run(mc, () -> {
                try {
                    ServerLevel l = level(mc);
                    var np = JetViewTests.gp(mc);
                    if (np.getVehicle() != null) np.stopRiding();
                    jBack = np.position(); jMode = np.gameMode.getGameModeForPlayer();
                    int top = 0;
                    for (int x = -100; x <= 100; x += 10) for (int z = -7; z <= 7; z += 7) top = Math.max(top, l.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) np.getX() + x, (int) np.getZ() + z));
                    jR = BlockPos.containing(np.getX(), top + 30, np.getZ());
                    for (int x = -100; x <= 100; x++) for (int z = -7; z <= 7; z++) {
                        l.setBlock(jR.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                        for (int y = 0; y <= 6; y++) if (!l.getBlockState(jR.offset(x, y, z)).isAir()) l.setBlock(jR.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    np.setPermanentlyInvulnerable(true);
                    var j = ModEntities.FIGHTER_JET.create(l, EntitySpawnReason.COMMAND);
                    j.snapTo(jR.getX() - 89.5, jR.getY(), jR.getZ() + 0.5, -90f, 0f);   // nose east, along the runway
                    l.addFreshEntity(j);
                    np.teleportTo(j.getX(), j.getY() + 2, j.getZ());
                    np.startRiding(j);
                    jLifts0 = ethan.warmachines.entity.FighterJet.autoLiftoffs;
                    log("dbg T-E11 runway at " + jR.toShortString() + " (30 above the highest ground under it)");
                } catch (Throwable e) { fail("T-E11", e); jR = null; }
                busy = false;
            });
            return false;
        }
        if (busy) return false;
        if (jR == null) return true;
        if (t < 40) {
            // set the view once, level and along the runway; from now on no mouse input at all
            if (c != null && t == 30) { mc.player.setYRot(-90f); mc.player.setXRot(0f); jMouse0 = mc.player.getXRot(); jLift = -1; j20 = -1; jTop = 0; jMaxPitch = 0; jShot = false; }
            return false;
        }
        int tw = t - 40;   // ticks since W went down
        if (c == null) { if (tw > 100) { pass(false, "T-E11 the player is not in the jet"); return jetDone(mc); } return false; }
        mc.options.keyUp.setDown(true);
        double h = c.getY() - jR.getY();
        jTop = Math.max(jTop, h);
        jMaxPitch = Math.max(jMaxPitch, -c.getXRot());
        if (jLift < 0 && !c.onGround() && h > 0.3) { jLift = tw; log("dbg T-E11 lift-off at " + tw + " ticks, speed " + f1(c.spd) + ", throttle " + f1(c.throttle) + ", the mouse " + f1(-mc.player.getXRot()) + " up"); }
        if (tw % 40 == 0) log("dbg T-E11 t=" + tw + " speed " + f1(c.spd) + " throttle " + String.format(Locale.ROOT, "%.2f", c.throttle) + " height " + f1(h) + " nose " + f1(-c.getXRot()) + " the mouse " + f1(-mc.player.getXRot()));
        // the picture: the chase camera behind the jet (set from 6 up so it has settled), the chat cleared so it hides nothing
        if (!jShot && h >= 6) { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); mc.gui.hud.getChat().clearMessages(false); }
        if (!jShot && h >= 15) { jShot = true; JetViewTests.shot(mc, "phase11e-jet-takeoff.png"); }
        if (jShot && h >= 18) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (j20 < 0 && h >= 20) j20 = tw;
        if ((j20 >= 0 && tw >= j20 + 20) || tw >= 400) {
            boolean mouseStill = Math.abs(mc.player.getXRot() - jMouse0) < 0.01f;
            int lifts = ethan.warmachines.entity.FighterJet.autoLiftoffs - jLifts0;
            pass(jLift >= 0 && j20 >= 0 && j20 <= 400 && mouseStill && lifts == 1, "T-E11 (Ethan) W only takes off: lift-off by itself " + (jLift >= 0 ? "after " + f1(jLift / 20.0) + " s" : "NEVER")
                    + ", 20 blocks up " + (j20 >= 0 ? "after " + f1(j20 / 20.0) + " s" : "NOT reached") + " (want 20 s or less), highest " + f1(jTop) + ", nose up at most " + f1(jMaxPitch)
                    + " deg; the mouse never moved " + mouseStill + " (level), W-only lift-offs " + lifts);
            return jetDone(mc);
        }
        return false;
    }

    private static boolean jetDone(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        BlockPos r = jR;
        Vec3 back = jBack;
        var mode = jMode;
        run(mc, () -> {
            ServerLevel l = level(mc);
            var np = JetViewTests.gp(mc);
            Entity v = np.getVehicle();
            if (v != null) { np.stopRiding(); v.discard(); }
            for (int x = -100; x <= 100; x++) for (int z = -7; z <= 7; z++) l.setBlock(r.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 2);
            if (back != null) np.teleportTo(back.x, back.y, back.z);
            if (mode != null) np.setGameMode(mode);
        });
        return true;
    }

    // ------------------------------------------------------------------ T-E13
    // Ethan, 15 Oct 2026 (21:10): "I should never be the pilot or the driver for any vehicle, I should be part of the guys
    // sitting down for the ride, ready to get off." Each machine twice: with an AI soldier in the driver's seat, and with
    // the driver's seat empty. A right-click gets him in as a passenger; an AI soldier is at the controls (an empty seat 0
    // gets one); 1 s later he is still a passenger. The jet (one seat, the pilot's) refuses him.
    private static int dIdx = -1, dT0, dLoop;
    private static BlockPos dR;
    private static Vec3 dBack;
    private static net.minecraft.world.level.GameType dMode;
    private static Entity dVeh, dAi;
    private static boolean dTook;
    private static String dWhat = "";
    private static final String[] D_NAME = {"troop Humvee", "tank", "helicopter", "troop truck", "big tank", "jet"};
    private static int dPass, dRuns;

    private static boolean wheel(Minecraft mc) {
        if (dIdx < 0) {
            dIdx = 0; dT0 = t; busy = true; dPass = 0; dRuns = 0;
            ethan.warmachines.entity.Machine.TEST_PLAYER_MAY_DRIVE = false;
            run(mc, () -> {
                try {
                    ServerLevel l = level(mc);
                    var np = JetViewTests.gp(mc);
                    if (np.getVehicle() != null) np.stopRiding();
                    dBack = np.position(); dMode = np.gameMode.getGameModeForPlayer();
                    int top = 0;
                    for (int x = -40; x <= 40; x += 10) for (int z = -40; z <= 40; z += 10) top = Math.max(top, l.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) np.getX() + x, (int) np.getZ() + z));
                    dR = BlockPos.containing(np.getX(), top + 40, np.getZ());
                    for (int x = -40; x <= 40; x++) for (int z = -40; z <= 40; z++) {
                        l.setBlock(dR.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                        for (int y = 0; y <= 12; y++) if (!l.getBlockState(dR.offset(x, y, z)).isAir()) l.setBlock(dR.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    np.setPermanentlyInvulnerable(true);
                } catch (Throwable e) { fail("T-E13", e); dR = null; }
                busy = false;
            });
            return false;
        }
        if (busy) return false;
        if (dR == null) { ethan.warmachines.entity.Machine.TEST_PLAYER_MAY_DRIVE = true; return true; }
        if (dLoop == 0) {   // the next machine (an AI driver in it on the first go, the driver's seat empty on the second); he gets in
            if (dIdx >= D_NAME.length * 2) {
                pass(dPass == dRuns && dRuns == D_NAME.length * 2, "T-E13 (Ethan: he drives the small tank and flies the jet, rides everything else) " + dPass + " of " + dRuns + " machines right: the small tank and the jet his to drive and fly, every other machine an AI soldier at the controls and him a passenger");
                wheelDone(mc); return true;
            }
            dLoop = 1; dT0 = t; busy = true; dTook = false;
            final int idx = dIdx % D_NAME.length;
            final boolean withAi = dIdx < D_NAME.length;
            run(mc, () -> {
                try {
                    ServerLevel l = level(mc);
                    var np = JetViewTests.gp(mc);
                    if (np.getVehicle() != null) np.stopRiding();
                    Vec3 at = new Vec3(dR.getX() + 0.5, dR.getY(), dR.getZ() + 0.5);
                    var mt = switch (idx) {
                        case 0 -> ModEntities.HUMVEE_TROOP;
                        case 1 -> ModEntities.TANK;
                        case 2 -> ModEntities.HELICOPTER;
                        case 3 -> ModEntities.TROOP_TRUCK;
                        case 4 -> ModEntities.BIG_TANK;
                        default -> ModEntities.FIGHTER_JET;
                    };
                    var v = (ethan.warmachines.entity.Machine) mt.create(l, EntitySpawnReason.COMMAND);
                    v.snapTo(at.x, at.y, at.z, 0f, 0f);
                    l.addFreshEntity(v);
                    Soldier ai = null;
                    if (withAi) {
                        ai = Soldier.spawn(l, at, idx == 2 || idx == 5 ? Soldier.Kind.PILOT : Soldier.Kind.RIFLEMAN, dR);
                        boolean in = idx == 5 ? ai.startRiding(v) : v.takeSeat(ai, 0);
                        if (!in) log("dbg T-E13 " + D_NAME[idx] + ": the AI soldier did not get into the driver's seat");
                    }
                    dVeh = v; dAi = ai;
                    // he stands beside it, looking at its middle (the driver's seat for the small ones), and right-clicks
                    Vec3 stand = at.add(v.getBbWidth() / 2 + 2.5, 0, 0);
                    np.teleportTo(stand.x, stand.y, stand.z);
                    np.setYRot(90f); np.setXRot(20f);
                    v.interact(np, net.minecraft.world.InteractionHand.MAIN_HAND, new Vec3(v.getBbWidth() / 2, 1.0, 0.0));
                    // the big tank: a right-click from outside takes him in through the side hatch onto its deck (he walks
                    // about inside it, ethan.warmachines.Inside), which is how it carries him; its seats are right-clicked from there
                    boolean in = np.getVehicle() == v || idx == 4 && ethan.warmachines.Inside.serverTank(np) == v;
                    // Ethan, 16 Oct 2026: the small tank he drives, the jet he flies; every other machine he rides
                    dTook = idx == 1 || idx == 5 ? np.getVehicle() == v && v.getControllingPassenger() == np
                            : in && v.getControllingPassenger() != np && v.driverOccupant() instanceof Soldier && v.driverOccupant() != np;
                    dWhat = idx == 1 || idx == 5 ? "he is " + (np.getVehicle() == v ? "aboard" : "not aboard") + ", at the controls " + (v.getControllingPassenger() == np) + (ai != null ? ", its AI " + (idx == 5 ? "pilot " : "driver ") + (ai.getVehicle() == v ? "in seat " + v.seatNumberOf(ai) : "out") : "")
                            : "aboard " + (np.getVehicle() == v) + (idx == 4 ? ", inside on its deck " + (ethan.warmachines.Inside.serverTank(np) == v) : "") + ", at the controls " + (v.getControllingPassenger() == np) + ", seat " + v.seatNumberOf(np)
                              + ", the driver's seat holds " + (v.driverOccupant() == null ? "nobody" : v.driverOccupant() instanceof Soldier ? "an AI soldier" + (v.driverOccupant() == ai ? " (the one put there)" : " (new)") : v.driverOccupant().getType().toShortString());
                } catch (Throwable e) { fail("T-E13 " + D_NAME[idx], e); dTook = false; dVeh = null; }
                busy = false;
            });
            return false;
        }
        if (busy) return false;
        if (dVeh == null) { dRuns++; dIdx++; dLoop = 0; return false; }
        int w = t - dT0;
        if (w == 20) {   // 1 s later: still only a passenger (the server moves a player out of seat 0 every tick)
            final int idx = dIdx % D_NAME.length;
            final boolean withAi = dIdx < D_NAME.length;
            final Entity v = dVeh;
            busy = true;
            run(mc, () -> {
                var np = JetViewTests.gp(mc);
                var m = (ethan.warmachines.entity.Machine) v;
                boolean in = np.getVehicle() == v || idx == 4 && ethan.warmachines.Inside.serverTank(np) == v;
                boolean still = idx == 1 || idx == 5 ? np.getVehicle() == v && m.getControllingPassenger() == np : in && m.getControllingPassenger() != np && m.driverOccupant() instanceof Soldier;
                boolean ok = dTook && still;
                dRuns++;
                if (ok) dPass++;
                pass(ok, "T-E13 the " + D_NAME[idx] + (withAi ? " with an AI driver" : " with the driver's seat empty") + ": " + (idx == 5 ? "he flies it: " : idx == 1 ? "he drives it: " : "he rides as a passenger: ") + dWhat
                        + "; 1 s later still " + (idx == 1 || idx == 5 ? (still ? "at the controls" : "not right: aboard " + (np.getVehicle() == v) + ", at the controls " + (m.getControllingPassenger() == np)) : (still ? "a passenger, an AI soldier at the controls" : "not right: aboard " + (np.getVehicle() == v) + ", at the controls " + (m.getControllingPassenger() == np))));
                busy = false;
            });
            return false;
        }
        if (w > 22) { dIdx++; dLoop = 0; cleanupWheel(mc); }
        return false;
    }

    private static void cleanupWheel(Minecraft mc) {
        Entity v = dVeh, a = dAi;
        dVeh = null; dAi = null;
        run(mc, () -> {
            var np = JetViewTests.gp(mc);
            if (np.getVehicle() != null) np.stopRiding();
            if (a != null) { a.stopRiding(); a.discard(); }
            if (v != null) {
                for (Entity r : new ArrayList<>(v.getPassengers())) { r.stopRiding(); if (!(r instanceof net.minecraft.world.entity.player.Player)) r.discard(); }
                v.discard();
            }
        });
    }

    private static void wheelDone(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        BlockPos r = dR; Vec3 back = dBack; var mode = dMode;
        run(mc, () -> {
            ServerLevel l = level(mc);
            var np = JetViewTests.gp(mc);
            if (np.getVehicle() != null) np.stopRiding();
            for (int x = -40; x <= 40; x++) for (int z = -40; z <= 40; z++) l.setBlock(r.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 2);
            if (back != null) np.teleportTo(back.x, back.y, back.z);
            if (mode != null) np.setGameMode(mode);
        });
        ethan.warmachines.entity.Machine.TEST_PLAYER_MAY_DRIVE = true;   // the older checks after this one drive
    }

    static String f1(double d) { return String.format(Locale.ROOT, "%.1f", d); }
}
