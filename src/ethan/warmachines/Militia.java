package ethan.warmachines;

import ethan.warmachines.entity.VillageDefender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * War spec 08: the city's militia. In war, a wave every {@link #period} ticks (75 s since 15 Oct 2026; the first one after
 * 45 s), at most {@link #MAX_WAVES} waves, waiting while the fight waits for him: each is {@link #SWORDS} swordsmen,
 * {@link #ARCHERS} archers and {@link #KNIGHTS} knights, half at the keep (the city centre) and half at the barracks
 * ({@link #setBarracks}; the gate if none). Never more than {@link #CAP} wave fighters alive at once. Waves stop when
 * the war ends. Every player sees "City militia: wave N" (MilitiaPayload) while a war has had a wave.
 */
public final class Militia {
    private Militia() {}

    // Ethan, 15 Oct 2026 ("the villagers are getting absolutely slaughtered"): more waves, bigger waves, a higher cap (was 6 waves, cap 60, 6+4+1)
    public static final int MAX_WAVES = 10, CAP = 110, SWORDS = 9, ARCHERS = 6, KNIGHTS = 2;
    /** Ticks between waves (and before the first); the self-test shortens it. */
    // phase 11 fairness: round 1 1800 -> 2700 (the city won seed 1 with 47 fighters to 24); round 2 2700 -> 2100 (the
    // city was wiped out at 5:26 in seed 3 and lost the keep at 5:57 in seed 1, under the 6-minute floor)
    public static final int PERIOD = 1500;
    public static int period = PERIOD;

    private static int wave;
    private static long nextAt = -1;
    private static boolean wasWar;
    private static BlockPos barracks;
    private static final List<VillageDefender> FIGHTERS = new ArrayList<>();
    /** Self-test: fighters made, waves made, units not made because of the cap, the game time of each wave. */
    public static int spawned, waves, capped;
    public static final List<Long> WAVE_TIMES = new ArrayList<>();

    public static void setBarracks(BlockPos p) { barracks = p; }
    /** War phase 10: the city's 4 militia spawn spots (from warwar.sites); empty = the keep and the barracks. */
    public static final List<BlockPos> SPOTS = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static int wave() { return wave; }
    public static int alive() { FIGHTERS.removeIf(d -> !d.isAlive() || d.isRemoved()); return FIGHTERS.size(); }
    public static List<VillageDefender> fighters() { alive(); return FIGHTERS; }

    /** Self-test: forget everything (the fighters stay in the world). */
    public static void reset() { wave = 0; nextAt = -1; wasWar = false; FIGHTERS.clear(); spawned = waves = capped = 0; WAVE_TIMES.clear(); }

    public static void tick(MinecraftServer server) {
        long t0 = System.nanoTime();
        ServerLevel level = server.overworld();
        long now = level.getGameTime();
        boolean war = War.active();
        if (war && !wasWar) { wave = 0; nextAt = now + Math.min(period, 900); send(server, 0); }
        if (!war && wasWar) { wave = 0; nextAt = -1; send(server, 0); }
        wasWar = war;
        // the waves wait while the fight waits for him (Ethan, 15 Oct 2026)
        if (war && !War.fighting() && nextAt >= 0) nextAt++;
        if (War.fighting() && War.cityCentre() != null && nextAt >= 0 && now >= nextAt && wave < MAX_WAVES) {
            spawnWave(server, level, now);
            nextAt = wave < MAX_WAVES ? now + period : -1;
        }
        if (now % 20 == 0) alive();
        PerfStats.SERVER.add("militia", t0);
    }

    /** Phase 11E: every militia fighter carries this tag, so the cap can count the ones still in the world after a reload. */
    public static final String TAG = "war_militia";

    /** Phase 11E: the militia still standing in the world (saved from an earlier war or game) join the count for the cap. */
    private static void adopt(ServerLevel level) {
        BlockPos c = War.cityCentre();
        if (c == null) return;
        var box = new net.minecraft.world.phys.AABB(c).inflate(300, 192, 300);
        for (VillageDefender d : level.getEntitiesOfClass(VillageDefender.class, box, d -> d.isAlive() && d.entityTags().contains(TAG)))
            if (!FIGHTERS.contains(d)) FIGHTERS.add(d);
    }

    private static void spawnWave(MinecraftServer server, ServerLevel level, long now) {
        adopt(level);
        wave++;
        waves++;
        WAVE_TIMES.add(now);
        BlockPos keep = War.cityCentre();
        BlockPos bar = barracks != null ? barracks : War.cityGate() != null ? War.cityGate() : keep;
        BlockPos post = War.cityGate() != null ? War.cityGate() : keep;
        boolean him = CityGuard.withHim(server);
        int times = him ? CityGuard.WAVE_TIMES : 1, cap = him ? CityGuard.CAP : CAP;
        List<VillageDefender.Rank> ranks = new ArrayList<>();
        for (int i = 0; i < KNIGHTS * times; i++) ranks.add(VillageDefender.Rank.KNIGHT);
        for (int i = 0; i < SWORDS * times; i++) ranks.add(VillageDefender.Rank.SWORDSMAN);
        for (int i = 0; i < ARCHERS * times; i++) ranks.add(VillageDefender.Rank.ARCHER);
        var r = level.getRandom();
        for (int i = 0; i < ranks.size(); i++) {
            if (alive() >= cap) { capped += ranks.size() - i; break; }
            BlockPos at = !SPOTS.isEmpty() ? SPOTS.get(i % SPOTS.size()) : i % 2 == 0 ? keep : bar;
            Vec3 p = standAt(level, at.offset(r.nextInt(7) - 3, 0, r.nextInt(7) - 3));
            if (p == null) p = Vec3.atBottomCenterOf(at);
            VillageDefender d = VillageDefender.spawn(level, p, ranks.get(i), ranks.get(i) == VillageDefender.Rank.KNIGHT ? keep : post, r.nextFloat() * 360f);
            if (d == null) continue;
            d.addTag(TAG);
            FIGHTERS.add(d);
            spawned++;
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, p.x, p.y + 1, p.z, 6, 0.3, 0.5, 0.3, 0.02);
            // Ethan, 15 Oct 2026 (loves the ground blasting up with the reinforcements): the reinforcements arrive in a burst of earth and blocks
            if (i % 3 == 0) burst(level, p);
        }
        // Ethan, 16 Oct 2026 (more to guard the villagers, golems too): in his war each wave brings golems (CityGuard)
        // (tagged as the guard's, and never more than the guard's golems and one war's waves' worth alive: they last from war to war)
        int golemsUp = him ? level.getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new net.minecraft.world.phys.AABB(keep).inflate(160, 80, 160),
                g -> g.isAlive() && g.entityTags().contains(CityGuard.GUARD)).size() : 0;
        if (him) for (int i = 0; i < CityGuard.WAVE_GOLEMS && golemsUp + i < CityGuard.GOLEMS + CityGuard.WAVE_GOLEMS * MAX_WAVES; i++) {
            Vec3 p = standAt(level, keep.offset(r.nextInt(13) - 6, 0, r.nextInt(13) - 6));
            if (p == null) continue;
            var g = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (g == null) continue;
            g.snapTo(p.x, p.y, p.z, r.nextFloat() * 360f, 0f);
            g.setPlayerCreated(false);
            g.setPersistenceRequired();
            g.addTag(CityGuard.GUARD);
            level.addFreshEntity(g);
            burst(level, p);
        }
        level.playSound(null, keep, net.minecraft.sounds.SoundEvents.RAID_HORN.value(), net.minecraft.sounds.SoundSource.HOSTILE, 3.0f, 1.0f);
        System.out.println("[war] city militia: wave " + wave + " (" + alive() + " wave fighters alive)");
        send(server, wave);
    }

    /** The ground blasting up with blocks flying where a fighter arrives. */
    static void burst(ServerLevel level, Vec3 p) {
        var below = level.getBlockState(net.minecraft.core.BlockPos.containing(p.x, p.y - 0.5, p.z));
        if (!below.isAir()) level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, below), true, true, p.x, p.y + 0.3, p.z, 70, 1.6, 0.4, 1.6, 0.35);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, true, true, p.x, p.y + 0.5, p.z, 1, 0.4, 0.2, 0.4, 0.0);
        level.playSound(null, p.x, p.y, p.z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.HOSTILE, 1.5f, 0.8f);
    }

    /** A spot to stand near p: the first two air blocks over solid ground, from 3 below to 8 above. */
    static Vec3 standAt(ServerLevel level, BlockPos p) {
        if (!level.hasChunkAt(p)) return null;
        for (int dy = -3; dy <= 8; dy++) {
            BlockPos b = p.above(dy);
            if (level.getBlockState(b.below()).isSolidRender() && level.getBlockState(b).isAir() && level.getBlockState(b.above()).isAir())
                return Vec3.atBottomCenterOf(b);
        }
        return null;
    }

    private static void send(MinecraftServer server, int w) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) ServerPlayNetworking.send(p, new MilitiaPayload(w));
    }
}
