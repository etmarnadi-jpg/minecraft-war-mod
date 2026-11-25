package ethan.warmachines;

import ethan.warmachines.entity.Howitzer;
import ethan.warmachines.entity.Ordnance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * War spec 09: the radio's ARTILLERY STRIKE. The player marks a spot up to 600 blocks away (his crosshair); at once a red
 * smoke column rises there; the base's howitzers (up to 4, any military howitzer within 420 blocks of the spot) swing
 * round and fire; 3 s before impact the incoming shells whistle (the firework launch sound, falling in pitch); 8 s after
 * the call 6 shells land, a few ticks apart, spread within 14 blocks of the spot (blast 5 each, as the howitzer's; the
 * ground shakes: dust and a deep rumble). Cooldown 45 s per player; refused in peace.
 * <p>The shells are flown on a fixed steep path for their last 3 s so they land on time wherever the guns stand; if no
 * howitzer is in range, a battery off the map fires (the same shells, no muzzle to see). They fly through their own side
 * and their blasts spare it (the side rule): the player and his units inside the area are safe.
 */
public final class Artillery {
    private Artillery() {}

    public static final double MAX_RANGE = 600, SPREAD = 14, LAND_SPREAD = 13.5;
    public static final int SHELLS = 6, IMPACT = 160, INBOUND = 60, COOLDOWN = 900, GUNS = 4;

    public static final class Strike {
        public final ServerLevel level;
        public final UUID owner;
        public final Vec3 at;
        public final long t0;
        public final List<Howitzer> guns;
        public final Vec3 dir;
        public final List<Vec3> landings = new CopyOnWriteArrayList<>();
        public final List<Long> landedAt = new CopyOnWriteArrayList<>();
        public int spawned, whistles;
        /** The army HQ's own fire mission ({@link #hq}): the shells are its (no player called it). */
        LivingEntity stand;
        final ChunkPos chunk;
        Strike(ServerLevel level, UUID owner, Vec3 at, long t0, List<Howitzer> guns, Vec3 dir) {
            this.level = level; this.owner = owner; this.at = at; this.t0 = t0; this.guns = guns; this.dir = dir;
            this.chunk = ChunkPos.containing(BlockPos.containing(at));
        }
    }

    public static final List<Strike> STRIKES = new CopyOnWriteArrayList<>();
    private static final Map<UUID, Long> READY = new ConcurrentHashMap<>();
    /** Phase 11E: the world closed: its strikes in flight and the cooldowns (game times of that world) go. */
    public static void serverReset() { STRIKES.clear(); READY.clear(); last = null; }
    /** Self-test: the last strike, strikes refused in peace and for the cooldown, the last spot (also the ambience's). */
    public static volatile Strike last;
    public static int refusedPeace, refusedCooldown, called;
    public static volatile Vec3 lastTarget;

    private static final DustParticleOptions RED = new DustParticleOptions(0xD42020, 3.0f);
    private static final DustParticleOptions RED_LIGHT = new DustParticleOptions(0xFF5A40, 2.2f);

    /** Seconds left before this player may call another strike (0 = ready). */
    public static int cooldownLeft(ServerPlayer p) {
        long r = READY.getOrDefault(p.getUUID(), 0L) - p.level().getGameTime();
        return r > 0 ? (int) ((r + 19) / 20) : 0;
    }

    /** From the radio or /war artillery: at the crosshair spot. */
    public static Strike call(ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 far = eye.add(p.getLookAngle().scale(MAX_RANGE));
        var hit = p.level().clip(new net.minecraft.world.level.ClipContext(eye, far, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.ANY, p));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
            p.sendSystemMessage(Component.literal("Artillery: no ground under the crosshair within 600 blocks"), true);
            return null;
        }
        return strike(p, hit.getLocation());
    }

    /** A strike at this spot, called by this player. Null if refused (peace, cooldown, too far). */
    public static Strike strike(ServerPlayer p, Vec3 spot) {
        ServerLevel l = (ServerLevel) p.level();
        if (!War.active()) {
            refusedPeace++;
            p.sendSystemMessage(Component.literal("Artillery: no strikes in peace (launch the war first)"), true);
            return null;
        }
        int cd = cooldownLeft(p);
        if (cd > 0) {
            refusedCooldown++;
            p.sendSystemMessage(Component.literal("Artillery: the guns are reloading, " + cd + " s"), true);
            return null;
        }
        if (spot.distanceTo(p.position()) > MAX_RANGE + 2) {
            p.sendSystemMessage(Component.literal("Artillery: out of range (600 blocks)"), true);
            return null;
        }
        long now = l.getGameTime();
        int gx = (int) Math.floor(spot.x), gz = (int) Math.floor(spot.z);
        Vec3 top = new Vec3(spot.x, l.hasChunkAt(BlockPos.containing(spot)) ? l.getHeight(Heightmap.Types.MOTION_BLOCKING, gx, gz) : spot.y, spot.z);
        final Vec3 at = Math.abs(top.y - spot.y) > 6 ? spot : top;   // under a roof or an overhang: the spot he marked
        List<Howitzer> guns = new ArrayList<>(l.getEntitiesOfClass(Howitzer.class, new AABB(at, at).inflate(Howitzer.RANGE, 200, Howitzer.RANGE),
                h -> h.isAlive() && h.team() == Side.Team.MILITARY && h.distanceToSqr(at) <= Howitzer.RANGE * Howitzer.RANGE));
        guns.sort(java.util.Comparator.comparingDouble(h -> h.distanceToSqr(at)));
        if (guns.size() > GUNS) guns = new ArrayList<>(guns.subList(0, GUNS));
        Vec3 from = guns.isEmpty() ? p.position() : guns.get(0).position();
        Vec3 d = new Vec3(at.x - from.x, 0, at.z - from.z);
        Vec3 dir = d.lengthSqr() < 1 ? new Vec3(0, 0, 1) : d.normalize();
        Strike s = new Strike(l, p.getUUID(), at, now, guns, dir);
        STRIKES.add(s);
        last = s;
        lastTarget = at;
        called++;
        READY.put(p.getUUID(), now + COOLDOWN);
        l.getChunkSource().addTicketWithRadius(TicketType.FORCED, s.chunk, 2);
        p.sendSystemMessage(Component.literal("Artillery: fire mission at " + (int) at.x + " " + (int) at.y + " " + (int) at.z
                + (guns.isEmpty() ? " (the battery off the map fires)" : " (" + guns.size() + " howitzer" + (guns.size() > 1 ? "s" : "") + ")")
                + ", impact in 8 s").withStyle(net.minecraft.ChatFormatting.RED), false);
        l.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 2f, 0.5f);
        System.out.println("[war] artillery strike by " + p.getName().getString() + " at " + fmt(at) + ", guns " + guns.size());
        return s;
    }

    /** Self-test: the army HQ's own fire missions ({@link WarPlan}'s barrage). */
    public static int hqCalled;
    private static final UUID HQ = new UUID(0x4851L, 0x4851L);

    /** Ethan, 16 Oct 2026: the army HQ's barrage ({@link WarPlan}): a strike at this spot that no player called (no cooldown,
     *  no message); the base's howitzers in range fire it, else the battery off the map (the shells are stand's, an army unit). */
    public static Strike hq(ServerLevel l, Vec3 spot, LivingEntity stand) {
        if (!War.active()) return null;
        long now = l.getGameTime();
        int gx = (int) Math.floor(spot.x), gz = (int) Math.floor(spot.z);
        Vec3 top = new Vec3(spot.x, l.hasChunkAt(BlockPos.containing(spot)) ? l.getHeight(Heightmap.Types.MOTION_BLOCKING, gx, gz) : spot.y, spot.z);
        final Vec3 at = Math.abs(top.y - spot.y) > 6 ? spot : top;
        List<Howitzer> guns = new ArrayList<>(l.getEntitiesOfClass(Howitzer.class, new AABB(at, at).inflate(Howitzer.RANGE, 200, Howitzer.RANGE),
                h -> h.isAlive() && h.team() == Side.Team.MILITARY && h.distanceToSqr(at) <= Howitzer.RANGE * Howitzer.RANGE));
        guns.sort(java.util.Comparator.comparingDouble(h -> h.distanceToSqr(at)));
        if (guns.size() > GUNS) guns = new ArrayList<>(guns.subList(0, GUNS));
        Vec3 from = guns.isEmpty() ? Vec3.atCenterOf(WarBuild.baseCentre) : guns.get(0).position();
        Vec3 d = new Vec3(at.x - from.x, 0, at.z - from.z);
        Vec3 dir = d.lengthSqr() < 1 ? new Vec3(0, 0, 1) : d.normalize();
        Strike s = new Strike(l, HQ, at, now, guns, dir);
        s.stand = stand;
        STRIKES.add(s);
        lastTarget = at;   // (not last: that is the player's own call)
        hqCalled++;
        l.getChunkSource().addTicketWithRadius(TicketType.FORCED, s.chunk, 2);
        l.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 2f, 0.5f);
        System.out.println("[war] artillery: the army HQ's fire mission at " + fmt(at) + ", guns " + guns.size());
        return s;
    }

    static String fmt(Vec3 v) { return String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", v.x, v.y, v.z); }

    /** A strike's shell landed (Projectiles). */
    public static void landed(Object tag, Vec3 where) {
        if (!(tag instanceof Strike s)) return;
        s.landings.add(where);
        s.landedAt.add(s.level.getGameTime() - s.t0);
        // the ground shakes: dust thrown off the ground in a ring, a deep rumble
        BlockPos g = BlockPos.containing(where).below();
        var st = s.level.getBlockState(g);
        if (st.isAir()) st = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        s.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st), true, true, where.x, where.y + 0.3, where.z, 60, 3.5, 0.3, 3.5, 0.4);
        s.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, where.x, where.y + 1, where.z, 6, 1.5, 0.6, 1.5, 0.03);
        s.level.playSound(null, where.x, where.y, where.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.8f, 0.5f);
    }

    public static void tick(MinecraftServer server) {
        if (STRIKES.isEmpty()) return;
        long t0n = System.nanoTime();
        for (Strike s : STRIKES) {
            ServerLevel l = s.level;
            long t = l.getGameTime() - s.t0;
            var r = l.getRandom();
            // the red smoke column, from the call until a little after the impacts
            if (t <= IMPACT + 30 && t % 3 == 0) {
                for (int i = 0; i < 9; i++) {
                    double h = r.nextDouble() * Math.min(14, 2 + t * 0.2);
                    l.sendParticles(i % 2 == 0 ? RED : RED_LIGHT, true, true, s.at.x, s.at.y + 0.5 + h, s.at.z, 1, 0.5 + h * 0.1, 0.3, 0.5 + h * 0.1, 0.0);
                }
                if (t % 6 == 0) l.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, s.at.x, s.at.y + 0.5, s.at.z, 1, 0.3, 0.1, 0.3, 0.01);
            }
            // the guns fire, one after another
            for (int i = 0; i < s.guns.size(); i++) if (t == 20 + i * 8L && s.guns.get(i).isAlive()) s.guns.get(i).radioFire(s.at);
            // the incoming shells: launched on their last 3 s of flight, landing from 8 s on, 3 ticks apart
            for (int i = 0; i < SHELLS; i++) if (t == IMPACT - INBOUND + i * 3L) launch(s, i);
            // the whistle, falling in pitch, over the spot
            if (t >= IMPACT - INBOUND && t <= IMPACT && (t - (IMPACT - INBOUND)) % 8 == 0) {
                float pitch = (float) (0.9 - 0.4 * (t - (IMPACT - INBOUND)) / (double) INBOUND);
                l.playSound(null, s.at.x, s.at.y + 18, s.at.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 5.0f, Math.max(0.5f, pitch));
                s.whistles++;
            }
            if (t > IMPACT + INBOUND + 40) {
                STRIKES.remove(s);
                l.getChunkSource().removeTicketWithRadius(TicketType.FORCED, s.chunk, 2);
            }
        }
        PerfStats.SERVER.add("artillery", t0n);
    }

    /** Shell i: lands INBOUND ticks from now at a random point within LAND_SPREAD blocks of the spot. */
    private static void launch(Strike s, int i) {
        ServerLevel l = s.level;
        LivingEntity owner = l.getServer().getPlayerList().getPlayer(s.owner);
        if (owner == null || !owner.isAlive() || owner.level() != l) {
            owner = null;
            for (Howitzer h : s.guns) if (h.isAlive()) { owner = h; break; }
        }
        if (owner == null && s.stand != null && s.stand.isAlive()) owner = s.stand;
        if (owner == null) { System.out.println("[war] artillery: shell " + i + " not fired (the caller and the guns are gone)"); return; }
        var r = l.getRandom();
        double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * LAND_SPREAD;
        double tx = s.at.x + Math.cos(a) * d, tz = s.at.z + Math.sin(a) * d;
        double ty = l.hasChunkAt(BlockPos.containing(tx, s.at.y, tz)) ? l.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(tx), (int) Math.floor(tz)) : s.at.y;
        double g = Projectiles.SHELL_GRAVITY, T = INBOUND, vy = -0.3, vh = 0.55;
        Vec3 vel = new Vec3(s.dir.x * vh, vy, s.dir.z * vh);
        // after T ticks (gravity taken off before each move): x = x0 + T vx, y = y0 + T vy - g T (T+1) / 2
        Vec3 from = new Vec3(tx - T * vel.x, ty - T * vy + g * T * (T + 1) / 2, tz - T * vel.z);
        Ordnance shell = Ordnance.spawn(l, Ordnance.SHELL, from);
        Projectiles.launchShell(owner, from, vel, shell, s);
        s.spawned++;
    }
}
