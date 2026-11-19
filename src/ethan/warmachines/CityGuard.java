package ethan.warmachines;

import ethan.warmachines.entity.SiegeEngine;
import ethan.warmachines.entity.VillageBallista;
import ethan.warmachines.entity.VillageCannon;
import ethan.warmachines.entity.VillageCatapult;
import ethan.warmachines.entity.VillageDefender;
import ethan.warmachines.entity.VillageTrebuchet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Ethan, 16 Oct 2026 ("there need to be much much much more soldiers protecting the villagers, all I have to do is get in a
 * tank and wipe them out, add iron golems too if needed"). Only in a war he fights in (a player in the world who is not a
 * spectator; the self-test's fairness wars are the AI alone, watched by a spectator, so their numbers stay as they were):
 * <ul>
 * <li>2 s into the fight (the city loaded) the city calls its guard: {@link #SWORDS} swordsmen, {@link #ARCHERS} archers, {@link #KNIGHTS}
 *     knights and {@link #GOLEMS} iron golems, each beside one of the villagers and posted there to guard them, coming up
 *     out of the ground ({@link #PER_TICK} a tick, so the server does not stall);</li>
 * <li>every militia wave is {@link #WAVE_TIMES} as big and brings {@link #WAVE_GOLEMS} golems, and the cap on wave fighters
 *     alive at once is {@link #CAP}.</li>
 * </ul>
 */
public final class CityGuard {
    private CityGuard() {}

    public static final int SWORDS = 150, ARCHERS = 100, KNIGHTS = 40, GOLEMS = 30, PER_TICK = 4;
    public static final int WAVE_TIMES = 3, WAVE_GOLEMS = 4, CAP = 360;
    /** Ethan, 17 Oct 2026 ("much much much more soldiers for the villagers, with the tanks it is over; more catapults, ballistas and stuff"):
     *  siege engines the guard puts on the open ground inside the walls on the gate's side, facing out at the army. */
    public static final int CATAPULTS = 12, BALLISTAS = 30, CANNONS = 12, TREBUCHETS = 4;

    private static boolean called;
    private static int fightingFor;
    private static final List<Object> QUEUE = new ArrayList<>();
    /** Self-test: the guard made this war (defenders, golems), and how many wars it was called in. */
    public static int madeDefenders, madeGolems, calls;
    /** Self-test: the guard still alive from an earlier war when it was called (only the rest is made). */
    public static int keptDefenders, keptGolems, keptSiege, madeSiege;
    static final String GUARD = Militia.TAG + "_guard";

    /** He is in the world and not a spectator. */
    public static boolean withHim(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!p.isSpectator() && p.isAlive()) return true;
        return false;
    }

    public static void tick(MinecraftServer server) {
        if (!War.active()) { called = false; fightingFor = 0; QUEUE.clear(); return; }
        ServerLevel l = server.overworld();
        fightingFor = War.fighting() ? fightingFor + 1 : 0;
        // withme run 1: called at the red button (the fight was on for a tick), with the city 400 blocks off and not loaded,
        // every one of them was dropped: now 2 s into the fight, the city loaded, and one not placed waits for the next tick
        // full run 1 (16 Oct evening): only in a real war (the war manager's); the test's staged fights (a golem and a soldier,
        // War.setActive alone) brought the guard in on top of them and T-C5c's soldier was hit by a guard, not the golem
        if (!called && fightingFor >= 40 && WarManager.running() && War.cityCentre() != null && l.hasChunkAt(War.cityCentre()) && withHim(server)) call(l);
        for (int i = 0; i < PER_TICK && !QUEUE.isEmpty(); i++) {
            Object w = QUEUE.remove(0);
            if (!make(l, w)) { QUEUE.add(w); break; }
        }
    }

    private static void call(ServerLevel l) {
        called = true; calls++;
        madeDefenders = madeGolems = madeSiege = 0;
        BlockPos c = War.cityCentre();
        // full run 1 (16 Oct evening): the guard of every earlier war was still there and each war added 106 more (576 city
        // fighters at the big war's first minute, the server 10-20 s behind); the guard is topped up to its numbers, never more
        AABB city = new AABB(c).inflate(160, 80, 160);
        int[] kept = new int[3];
        for (VillageDefender d : l.getEntitiesOfClass(VillageDefender.class, city, d -> d.isAlive() && d.entityTags().contains(GUARD)))
            kept[d.rank() == VillageDefender.Rank.KNIGHT ? 0 : d.rank() == VillageDefender.Rank.ARCHER ? 2 : 1]++;
        keptGolems = l.getEntitiesOfClass(IronGolem.class, city, g -> g.isAlive() && g.entityTags().contains(GUARD)).size();
        keptDefenders = kept[0] + kept[1] + kept[2];
        int[] siege = new int[4];   // topped up like the soldiers: the engines of earlier wars still standing count
        for (SiegeEngine e : l.getEntitiesOfClass(SiegeEngine.class, city, e -> e.isAlive() && e.entityTags().contains(GUARD)))
            siege[e instanceof VillageCatapult ? 0 : e instanceof VillageBallista ? 1 : e instanceof VillageCannon ? 2 : 3]++;
        keptSiege = siege[0] + siege[1] + siege[2] + siege[3];
        for (int i = siege[0]; i < CATAPULTS; i++) QUEUE.add("catapult");
        for (int i = siege[1]; i < BALLISTAS; i++) QUEUE.add("ballista");
        for (int i = siege[2]; i < CANNONS; i++) QUEUE.add("cannon");
        for (int i = siege[3]; i < TREBUCHETS; i++) QUEUE.add("trebuchet");
        for (int i = kept[0]; i < KNIGHTS; i++) QUEUE.add(VillageDefender.Rank.KNIGHT);
        for (int i = keptGolems; i < GOLEMS; i++) QUEUE.add("golem");
        for (int i = kept[1]; i < SWORDS; i++) QUEUE.add(VillageDefender.Rank.SWORDSMAN);
        for (int i = kept[2]; i < ARCHERS; i++) QUEUE.add(VillageDefender.Rank.ARCHER);
        java.util.Collections.shuffle(QUEUE, new java.util.Random(l.getGameTime()));
        l.playSound(null, c, net.minecraft.sounds.SoundEvents.RAID_HORN.value(), net.minecraft.sounds.SoundSource.HOSTILE, 4.0f, 0.8f);
        System.out.println("[war] the city calls its guard: " + SWORDS + " swordsmen, " + ARCHERS + " archers, " + KNIGHTS + " knights, " + GOLEMS + " golems to the villagers and " + CATAPULTS + " catapults, "
                + BALLISTAS + " ballistas, " + CANNONS + " cannons, " + TREBUCHETS + " trebuchets on the ground (" + keptSiege + " engines, "
                + keptDefenders + " soldiers and " + keptGolems + " golems of it still there, " + QUEUE.size() + " to make)");
    }

    /** Beside a villager of the city (any villager; with none, near the city centre), posted there. False: not now (try again). */
    private static boolean make(ServerLevel l, Object what) {
        BlockPos c = War.cityCentre();
        if (c == null || !l.hasChunkAt(c)) return false;
        var r = l.getRandom();
        if (what instanceof String s && !s.equals("golem")) return makeSiege(l, c, s);
        List<AbstractVillager> vs = l.getEntitiesOfClass(AbstractVillager.class, new AABB(c).inflate(110, 40, 110), AbstractVillager::isAlive);
        BlockPos near = vs.isEmpty() ? c.offset(r.nextInt(41) - 20, 0, r.nextInt(41) - 20) : vs.get(r.nextInt(vs.size())).blockPosition();
        Vec3 p = Militia.standAt(l, near.offset(r.nextInt(5) - 2, 0, r.nextInt(5) - 2));
        if (p == null) p = Militia.standAt(l, near);
        if (p == null) p = Militia.standAt(l, c.offset(r.nextInt(21) - 10, 0, r.nextInt(21) - 10));
        if (p == null) return false;
        if (what instanceof VillageDefender.Rank rank) {
            VillageDefender d = VillageDefender.spawn(l, p, rank, near, r.nextFloat() * 360f);
            if (d == null) return false;
            d.addTag(GUARD);
            madeDefenders++;
        } else {
            IronGolem g = EntityTypes.IRON_GOLEM.create(l, EntitySpawnReason.COMMAND);
            if (g == null) return false;
            g.snapTo(p.x, p.y, p.z, r.nextFloat() * 360f, 0f);
            g.setPlayerCreated(false);
            g.setPersistenceRequired();
            g.addTag(GUARD);
            l.addFreshEntity(g);   // the war buff comes as it loads (Golems)
            madeGolems++;
        }
        if (r.nextInt(3) == 0) Militia.burst(l, p);
        return true;
    }

    /** A siege engine on open ground inside the walls on the gate's side, facing out. Never blocks the queue: with no spot after
     *  400 tries it is dropped (true). */
    private static boolean makeSiege(ServerLevel l, BlockPos c, String kind) {
        BlockPos g = War.cityGate() != null ? War.cityGate() : c;
        double dx = g.getX() - c.getX(), dz = g.getZ() - c.getZ(), len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1) { dx = 0; dz = 1; len = 1; }
        dx /= len; dz /= len;
        double vx = -dz, vz = dx;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        var r = l.getRandom();
        boolean treb = kind.equals("trebuchet");
        int half = treb ? 3 : 1;
        for (int tries = 0; tries < 400; tries++) {
            double along = 8 + r.nextDouble() * 85, across = (r.nextDouble() - 0.5) * 130;
            int x = (int) Math.round(c.getX() + dx * along + vx * across), z = (int) Math.round(c.getZ() + dz * along + vz * across);
            if (!l.hasChunkAt(new BlockPos(x, 64, z))) continue;
            int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            // open ground, not a roof: the highest block there is natural ground, and the ground round it is level
            boolean ok = naturalGround(l, x, y - 1, z);
            for (int sx = -half; ok && sx <= half; sx += half) for (int sz = -half; ok && sz <= half; sz += half) {
                int h = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x + sx, z + sz);
                ok = Math.abs(h - y) <= (treb ? 2 : 1) && !l.getBlockState(new BlockPos(x + sx, h - 1, z + sz)).isAir();
            }
            if (!ok) continue;
            Vec3 p = new Vec3(x + 0.5, y, z + 0.5);
            double room = kind.equals("trebuchet") ? 8 : 4;
            if (!l.getEntitiesOfClass(SiegeEngine.class, new AABB(p, p).inflate(room, 4, room)).isEmpty()) continue;
            SiegeEngine e = switch (kind) {
                case "catapult" -> VillageCatapult.spawn(l, p, yaw, Side.Team.CITY);
                case "ballista" -> VillageBallista.spawn(l, p, yaw, Side.Team.CITY);
                case "cannon" -> VillageCannon.spawn(l, p, yaw, Side.Team.CITY);
                default -> VillageTrebuchet.spawn(l, p, yaw, Side.Team.CITY);
            };
            if (e == null) continue;
            e.setPersistenceRequired();
            e.addTag(GUARD);
            madeSiege++;
            return true;
        }
        return true;
    }

    private static boolean naturalGround(ServerLevel l, int x, int y, int z) {
        var b = l.getBlockState(new BlockPos(x, y, z));
        return b.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || b.is(net.minecraft.world.level.block.Blocks.DIRT)
                || b.is(net.minecraft.world.level.block.Blocks.COARSE_DIRT) || b.is(net.minecraft.world.level.block.Blocks.PODZOL)
                || b.is(net.minecraft.world.level.block.Blocks.GRAVEL) || b.is(net.minecraft.world.level.block.Blocks.SAND)
                || b.is(net.minecraft.world.level.block.Blocks.STONE);
    }
}
