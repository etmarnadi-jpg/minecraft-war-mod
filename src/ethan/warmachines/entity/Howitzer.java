package ethan.warmachines.entity;

import ethan.warmachines.PerfStats;
import ethan.warmachines.Projectiles;
import ethan.warmachines.Side;
import ethan.warmachines.War;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * War spec 08: the army's field howitzer ({@code warmachines:howitzer}): a long-barrelled gun on a two-wheeled split-trail
 * carriage that never moves. MILITARY. In war only, every {@link #RELOAD} ticks (each gun on its own beat, staggered by
 * id) it lobs an ARTY_SHELL (speed 4.0, gravity, a high arc found for the distance, about 60 degrees at mid range) at a
 * random city unit or a random point of the city 140 to 420 blocks away, with a spread of up to 10 blocks. Direct hit
 * 30, blast 5 (no fire). {@link #salvo} (one gun) and {@link #salvoAll} (every gun in range) are the radio's hooks.
 */
public class Howitzer extends SiegeEngine {
    public static final double MIN_RANGE = 140, RANGE = 420, SPREAD = 10;
    public static final int RELOAD = 240, RECOIL = 14;
    public static final float TURN = 2f, LO = 45f, HI = 85f;
    /** The barrel's trunnion (the elevation pivot) above the feet and behind the centre, and the barrel's length past it. */
    public static final double TRUNNION_Y = 1.35, TRUNNION_Z = 0.35, BARREL = 4.3;

    private Vec3 aim;          // the point this round goes to (null = choose one when loaded)
    private Vec3 ordered;      // a radio salvo's point
    private long orderAt;
    private boolean wasWar;
    /** Self-test: rounds fired by all howitzers, and the last aim point (before the spread) and the last landing aim. */
    public static int fired, firedInPeace;
    public Vec3 lastAim, lastSpreadAim;
    public double lastAngle;

    public Howitzer(EntityType<? extends Howitzer> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() { return attributes(300.0); }

    @Override public Side.Team team() { return Side.Team.MILITARY; }

    public static Howitzer spawn(ServerLevel level, Vec3 pos, float yaw) {
        Howitzer h = ethan.warmachines.ModEntities.HOWITZER.create(level, EntitySpawnReason.COMMAND);
        if (h == null) return null;
        h.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        h.setYBodyRot(yaw); h.setYHeadRot(yaw);
        h.setTeam(Side.Team.MILITARY);
        level.addFreshEntity(h);
        return h;
    }

    /** The muzzle for this heading and elevation (degrees up). */
    public Vec3 muzzle(float yaw, float pitchUp) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitchUp);
        double fx = -Math.sin(y), fz = Math.cos(y);
        Vec3 trunnion = position().add(-fx * TRUNNION_Z, TRUNNION_Y, -fz * TRUNNION_Z);
        return trunnion.add(fx * Math.cos(p) * BARREL, Math.sin(p) * BARREL, fz * Math.cos(p) * BARREL);
    }

    /** The radio's order: this gun's next round goes at this point (in war; fires as soon as it is loaded and turned). */
    public void salvo(Vec3 at) { ordered = at; orderAt = level().getGameTime(); readyAt = Math.min(readyAt, level().getGameTime()); }

    /** Every military howitzer within RANGE of the point fires at it, one after another (10 ticks apart). Returns how many. */
    public static int salvoAll(ServerLevel level, Vec3 at) {
        List<Howitzer> guns = level.getEntitiesOfClass(Howitzer.class, new AABB(at, at).inflate(RANGE, 200, RANGE),
                h -> h.isAlive() && h.team() == Side.Team.MILITARY && h.distanceToSqr(at) <= RANGE * RANGE);
        long now = level.getGameTime();
        for (int i = 0; i < guns.size(); i++) { guns.get(i).ordered = at; guns.get(i).readyAt = now + i * 10L; }
        return guns.size();
    }

    /** War spec 09, the radio's artillery strike: this gun swings toward the point and fires its round now (the look and
     *  sound of the shot; Artillery flies the incoming shells so they land on time). Returns the muzzle. */
    public Vec3 radioFire(Vec3 at) {
        ServerLevel level = (ServerLevel) level();
        float yaw = (float) (Mth.atan2(at.z - getZ(), at.x - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(yaw); setYBodyRot(yaw); setYHeadRot(yaw);
        float ang = 62f;
        setAimPitch(ang);
        Vec3 muzzle = muzzle(yaw, ang);
        double rad = Math.toRadians(ang), hy = Math.toRadians(yaw);
        Vec3 dir = new Vec3(-Math.sin(hy) * Math.cos(rad), Math.sin(rad), Math.cos(hy) * Math.cos(rad));
        long now = level.getGameTime();
        countShot(now);
        fired++;
        readyAt = Math.max(readyAt, now + RELOAD / 2);
        VillageCannon.near(level, ParticleTypes.FLAME, muzzle, 12, 0.25, 0.08);
        VillageCannon.near(level, ParticleTypes.EXPLOSION, muzzle.add(dir.scale(0.6)), 2, 0.3, 0);
        VillageCannon.near(level, ParticleTypes.LARGE_SMOKE, muzzle, 18, 0.7, 0.05);
        VillageCannon.near(level, ParticleTypes.CLOUD, position().add(0, 0.2, 0), 14, 1.4, 0.06);
        level.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 4.0f, 0.55f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 1.5f, 0.6f);
        return muzzle;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        long t0 = System.nanoTime();
        think(level);
        PerfStats.SERVER.add("howitzer", t0);
    }

    private void think(ServerLevel level) {
        long now = level.getGameTime();
        boolean war = War.fighting();
        if (war && !wasWar) readyAt = now + 20 + Math.floorMod(getId() * 53L, RELOAD);   // each gun on its own beat
        wasWar = war;
        if (!war) { aim = null; ordered = null; return; }   // never fires in peace
        if (now < readyAt) {
            if (aim != null) aimAt(aim);
            return;
        }
        if (aim == null) {
            if (ordered != null) { aim = ordered; ordered = null; }
            else aim = pickTarget(level);
            if (aim == null) { readyAt = now + 40; return; }
        }
        if (aimAt(aim)) fire(level, now);
    }

    /** Turns toward a point and raises the barrel; true when it points there. */
    private boolean aimAt(Vec3 p) {
        Vec3 m = position().add(0, TRUNNION_Y, 0);
        double dist = Math.hypot(p.x - m.x, p.z - m.z);
        double ang = Projectiles.arcAngle(Projectiles.SHELL_SPEED, Projectiles.SHELL_GRAVITY, dist, p.y - m.y, LO, HI);
        if (Double.isNaN(ang)) ang = dist > MIN_RANGE ? LO : HI;
        float cur = aimPitch();
        setAimPitch(cur + Mth.clamp((float) ang - cur, -1.5f, 1.5f));
        boolean onIt = turnToward(p, TURN);
        return onIt && Math.abs(aimPitch() - ang) < 0.6;
    }

    /** A random city unit 140..420 blocks away (any living city unit or siege engine), else a random point of the city. */
    private Vec3 pickTarget(ServerLevel level) {
        var r = getRandom();
        List<Entity> found = new ArrayList<>(level.getEntities(this, getBoundingBox().inflate(RANGE, 120, RANGE),
                e -> e instanceof LivingEntity && e.isAlive() && Side.of(e) == Side.Team.CITY
                        && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)));
        found.removeIf(e -> { double d = Math.hypot(e.getX() - getX(), e.getZ() - getZ()); return d < MIN_RANGE || d > RANGE; });
        if (!found.isEmpty()) return found.get(r.nextInt(found.size())).position();
        BlockPos c = War.cityCentre();
        if (c == null) return null;
        for (int i = 0; i < 6; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = r.nextDouble() * 40;
            int x = (int) Math.floor(c.getX() + Math.cos(a) * d), z = (int) Math.floor(c.getZ() + Math.sin(a) * d);
            if (!level.hasChunkAt(new BlockPos(x, c.getY(), z))) continue;
            Vec3 p = new Vec3(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5);
            double dist = Math.hypot(p.x - getX(), p.z - getZ());
            if (dist >= MIN_RANGE && dist <= RANGE) return p;
        }
        return null;
    }

    private void fire(ServerLevel level, long now) {
        var r = getRandom();
        double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * SPREAD;
        Vec3 p = aim.add(Math.cos(a) * d, 0, Math.sin(a) * d);
        Vec3 m0 = position().add(0, TRUNNION_Y, 0);
        double dist = Math.hypot(p.x - m0.x, p.z - m0.z);
        double ang = Projectiles.arcAngle(Projectiles.SHELL_SPEED, Projectiles.SHELL_GRAVITY, dist, p.y - m0.y, LO, HI);
        lastAim = aim;
        aim = null;
        readyAt = now + RELOAD;
        if (Double.isNaN(ang)) return;
        lastSpreadAim = p;
        lastAngle = ang;
        float yaw = (float) (Mth.atan2(p.z - getZ(), p.x - getX()) * Mth.RAD_TO_DEG) - 90f;
        // the shell leaves the muzzle: solve the arc again from there (twice is enough, the muzzle moves little)
        for (int it = 0; it < 2; it++) {
            Vec3 mz = muzzle(yaw, (float) ang);
            double a2 = Projectiles.arcAngle(Projectiles.SHELL_SPEED, Projectiles.SHELL_GRAVITY, Math.hypot(p.x - mz.x, p.z - mz.z), p.y - mz.y, LO, HI);
            if (!Double.isNaN(a2)) ang = a2;
        }
        lastAngle = ang;
        Vec3 muzzle = muzzle(yaw, (float) ang);
        double rad = Math.toRadians(ang), hy = Math.toRadians(yaw);
        Vec3 dir = new Vec3(-Math.sin(hy) * Math.cos(rad), Math.sin(rad), Math.cos(hy) * Math.cos(rad));
        Vec3 vel = dir.scale(Projectiles.SHELL_SPEED);
        Vec3 from = muzzle;
        countShot(now);
        fired++;
        if (!War.active()) firedInPeace++;
        Ordnance shell = Ordnance.spawn(level, Ordnance.SHELL, muzzle);
        Projectiles.launchShell(this, from, vel, shell);
        // the blast at the muzzle: a flash, a smoke ring, dust off the ground, the boom
        VillageCannon.near(level, ParticleTypes.FLAME, muzzle, 12, 0.25, 0.08);
        VillageCannon.near(level, ParticleTypes.EXPLOSION, muzzle.add(dir.scale(0.6)), 2, 0.3, 0);
        VillageCannon.near(level, ParticleTypes.LARGE_SMOKE, muzzle, 18, 0.7, 0.05);
        VillageCannon.near(level, ParticleTypes.CLOUD, position().add(0, 0.2, 0), 14, 1.4, 0.06);
        level.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 4.0f, 0.55f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 1.5f, 0.6f);
    }

    // ------------------------------------------------------------------ client: recoil
    public float recoil, recoilO;
    private int seenShots, recoilAge = 99;

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            int s = shotsSynced();
            if (s != seenShots) { if (tickCount > 5) recoilAge = 0; seenShots = s; }
            recoilO = recoil;
            recoil = recoilAge < RECOIL ? (recoilAge < 2 ? 1f : 1f - (float) (recoilAge - 2) / (RECOIL - 2)) : 0f;
            recoilAge++;
        }
    }
}
