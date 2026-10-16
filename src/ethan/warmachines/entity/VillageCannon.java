package ethan.warmachines.entity;

import ethan.warmachines.PerfStats;
import ethan.warmachines.Projectiles;
import ethan.warmachines.Side;
import ethan.warmachines.War;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The city's cannon (war spec 06): a cast iron barrel 3 blocks long on a wooden carriage with two spoked wheels. HP 120,
 * bullets do nothing, blasts x1.
 * <p>In war, every 5 ticks (staggered): the nearest visible unit of the other side within 90 blocks; it turns to it and
 * raises the barrel, aimed with a lead for the target's motion and the ball's drop. Reload 80 ticks, then a 10 tick
 * fuse (sparks at the touch hole), then the shot: a CANNONBALL (3 blocks a tick, gravity 0.01, direct 30, blast 3 with
 * vanilla block resistance), black smoke and flame at the muzzle, the bang (GENERIC_EXPLODE, pitch 0.9, volume 2), and
 * the barrel and carriage kick back for 8 ticks. Flak: a fighter jet within 70 blocks is shot at with a burst at its
 * position after the shell's flight time; exactly one shot in every three (at a random place in each three) bursts on
 * it for 15, the others burst a few blocks off.
 */
public class VillageCannon extends SiegeEngine {
    private static final EntityDataAccessor<Byte> DATA_FUSE = SynchedEntityData.defineId(VillageCannon.class, EntityDataSerializers.BYTE);
    public static final double RANGE = 90, FLAK_RANGE = 70, MUZZLE = 2.1, TRUNNION_Y = 0.95, TRUNNION_Z = 0.15;
    public static final int RELOAD = 80, FUSE = 10, RECOIL = 8;
    public static final float FLAK_DAMAGE = 15f;
    public static final float MAX_ELEVATION = 40f, MIN_ELEVATION = -8f, TURN = 6f;

    private long fuseEnd = -1;
    private Vec3 fuseAim;
    // the flak "bag": in each group of three shots, one bursts on the jet (which one is shuffled)
    private int flakIndex, flakHitSlot = -1;
    private final List<long[]> bursts = new ArrayList<>();   // {due tick, hit 1/0, jet id}
    /** Self-test: flak shots and hits, the last cannonball's aim point. */
    public int flakShots, flakHits;
    public Vec3 lastAim;

    public VillageCannon(EntityType<? extends VillageCannon> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() { return attributes(120.0); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_FUSE, (byte) 0);
    }

    public boolean fuseLit() { return entityData.get(DATA_FUSE) != 0; }

    /** A city cannon at pos facing yaw (the city builder's call). */
    public static VillageCannon spawn(ServerLevel level, BlockPos pos, float yaw) { return spawn(level, Vec3.atBottomCenterOf(pos), yaw, Side.Team.CITY); }

    public static VillageCannon spawn(ServerLevel level, Vec3 pos, float yaw, Side.Team team) {
        VillageCannon c = ethan.warmachines.ModEntities.VILLAGE_CANNON.create(level, EntitySpawnReason.COMMAND);
        if (c == null) return null;
        c.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        c.setYBodyRot(yaw); c.setYHeadRot(yaw);
        c.setTeam(team);
        level.addFreshEntity(c);
        return c;
    }

    /** Where the ball leaves the barrel, for a barrel at this yaw and elevation. */
    public Vec3 muzzle(float yaw, float pitchUp) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitchUp);
        Vec3 fwd = new Vec3(-Math.sin(y), 0, Math.cos(y));
        Vec3 trunnion = position().add(0, TRUNNION_Y, 0).add(fwd.scale(-TRUNNION_Z));
        return trunnion.add(fwd.scale(MUZZLE * Math.cos(p))).add(0, MUZZLE * Math.sin(p), 0);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        long t0 = System.nanoTime();
        think(level);
        PerfStats.SERVER.add("cannon", t0);
    }

    private void think(ServerLevel level) {
        long now = level.getGameTime();
        flakBursts(level, now);
        if (!War.fighting()) {
            target = null;
            if (fuseEnd >= 0) { fuseEnd = -1; entityData.set(DATA_FUSE, (byte) 0); }
            return;
        }
        if (target != null && (!target.isAlive() || target.isRemoved() || distanceToSqr(target) > RANGE * RANGE || !Side.enemies(this, target))) target = null;
        if ((now + getId()) % 5 == 0 && fuseEnd < 0) {
            Entity t = findTarget(level, 0, RANGE, true);
            if (t instanceof FighterJet && distanceToSqr(t) > FLAK_RANGE * FLAK_RANGE) t = null;   // jets only within flak range
            target = t;
        }
        if (target == null && fuseEnd < 0) return;
        Vec3 aim = target != null ? aimPoint(target) : fuseAim;
        boolean onIt = turnToward(aim, TURN);
        float pitch = elevation(aim);
        setAimPitch(aimPitch() + Mth.clamp(pitch - aimPitch(), -4f, 4f));
        if (fuseEnd >= 0) {
            fuseAim = aim;
            // sparks at the touch hole while the fuse burns
            Vec3 hole = muzzle(getYRot(), aimPitch()).add(new Vec3(Math.sin(Math.toRadians(getYRot())), 0, -Math.cos(Math.toRadians(getYRot()))).scale(MUZZLE + 0.75)).add(0, 0.28, 0);
            near(level, ParticleTypes.SMALL_FLAME, hole, 1, 0.02, 0.0);
            if (now % 2 == 0) near(level, ParticleTypes.SMOKE, hole, 1, 0.02, 0.01);
            if (now >= fuseEnd) fire(level, now, aim);
            return;
        }
        if (now >= readyAt && onIt && Math.abs(pitch - aimPitch()) < 1.5f) {
            fuseEnd = now + FUSE;
            fuseAim = aim;
            entityData.set(DATA_FUSE, (byte) 1);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 0.7f, 1.4f);
        }
    }

    /** The target's middle, led by its motion over the ball's flight, raised by the ball's drop. */
    private Vec3 aimPoint(Entity t) {
        Vec3 c = t.getBoundingBox().getCenter();
        if (t instanceof FighterJet) return c;   // flak bursts where the jet is when the shell gets there (see fire)
        double n = Math.sqrt(distanceToSqr(c)) / Projectiles.CANNONBALL_SPEED;
        Vec3 lead = t.getDeltaMovement().multiply(1, 0, 1).scale(n);
        return c.add(lead);
    }

    /** Barrel elevation for a straight-ish shot at p: the line to it raised by the drop over the flight. */
    private float elevation(Vec3 p) {
        Vec3 m = position().add(0, TRUNNION_Y, 0);
        double dx = Math.hypot(p.x - m.x, p.z - m.z), dy = p.y - m.y;
        double n = Math.max(1, Math.hypot(dx, dy) / Projectiles.CANNONBALL_SPEED);
        double drop = Projectiles.CANNONBALL_GRAVITY * n * (n + 1) / 2;
        return Mth.clamp((float) Math.toDegrees(Math.atan2(dy + drop, dx)), MIN_ELEVATION, MAX_ELEVATION);
    }

    private void fire(ServerLevel level, long now, Vec3 aim) {
        fuseEnd = -1;
        entityData.set(DATA_FUSE, (byte) 0);
        readyAt = now + RELOAD;
        countShot(now);
        lastAim = aim;
        Vec3 mz = muzzle(getYRot(), aimPitch());
        double y = Math.toRadians(getYRot()), p = Math.toRadians(aimPitch());
        Vec3 dir = new Vec3(-Math.sin(y) * Math.cos(p), Math.sin(p), Math.cos(y) * Math.cos(p));
        // the bang: black smoke and flame out of the muzzle, the boom
        Vec3 puff = mz.add(dir.scale(0.6));
        near(level, ParticleTypes.FLAME, puff, 14, 0.25, 0.08);
        near(level, ParticleTypes.LARGE_SMOKE, puff, 26, 0.5, 0.06);
        near(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, puff, 6, 0.4, 0.02);
        near(level, ParticleTypes.EXPLOSION, puff, 1, 0.0, 0.0);
        level.playSound(null, mz.x, mz.y, mz.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2f, 0.9f);
        if (target instanceof FighterJet jet) {
            flak(level, now, jet, mz);
            return;
        }
        Ordnance ball = Ordnance.spawn(level, Ordnance.CANNONBALL, mz);
        Projectiles.launchBall(this, Projectiles.Kind.CANNONBALL, mz, dir.scale(Projectiles.CANNONBALL_SPEED), ball);
    }

    /** Flak at a jet: the burst comes after the shell's flight; one shot in every three is a hit. */
    private void flak(ServerLevel level, long now, FighterJet jet, Vec3 mz) {
        if (flakIndex % 3 == 0) flakHitSlot = getRandom().nextInt(3);
        boolean hit = flakIndex % 3 == flakHitSlot;
        // war spec 09: a burning flare within 40 blocks of the jet draws the shot off half the time
        if (hit && ethan.warmachines.Flares.near(jet.position(), ethan.warmachines.Flares.FLAK_RANGE) && getRandom().nextBoolean()) { hit = false; ethan.warmachines.Flares.flakDrawn++; }
        flakIndex++;
        flakShots++;
        long flight = Math.max(2, Math.round(mz.distanceTo(jet.getBoundingBox().getCenter()) / Projectiles.CANNONBALL_SPEED));
        bursts.add(new long[]{now + flight, hit ? 1 : 0, jet.getId()});
        // the shell's line, drawn to the sky
        Vec3 to = jet.getBoundingBox().getCenter();
        Vec3 d = to.subtract(mz);
        double len = d.length();
        for (double s = 3; s < len; s += 6) near(level, ParticleTypes.SMOKE, mz.add(d.scale(s / len)), 1, 0.02, 0.0);
    }

    private void flakBursts(ServerLevel level, long now) {
        if (bursts.isEmpty()) return;
        // phase 14 (T-WH7): flak still to burst when the fight stopped to wait for him never bursts
        if (War.active() && !War.fighting()) { bursts.clear(); return; }
        var it = bursts.iterator();
        while (it.hasNext()) {
            long[] b = it.next();
            if (now < b[0]) continue;
            it.remove();
            Entity e = level.getEntity((int) b[2]);
            if (!(e instanceof FighterJet jet) || !jet.isAlive()) continue;
            Vec3 at = jet.getBoundingBox().getCenter();
            if (b[1] == 1) {
                jet.damageCooldownTime = 0;
                if (jet.hurtServer(level, level.damageSources().explosion(this, this), FLAK_DAMAGE)) flakHits++;
            } else {
                var r = getRandom();
                at = at.add((r.nextDouble() - 0.5) * 10, (r.nextDouble() - 0.5) * 6 + 2, (r.nextDouble() - 0.5) * 10);
            }
            // the black burst in the sky
            near(level, ParticleTypes.EXPLOSION, at, 2, 0.6, 0.0);
            near(level, ParticleTypes.LARGE_SMOKE, at, 30, 1.2, 0.03);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3f, 1.3f);
        }
    }

    /** Particles only for players within 128 blocks (SPEC-12). */
    static <T extends net.minecraft.core.particles.ParticleOptions> void near(ServerLevel l, T p, Vec3 at, int n, double spread, double speed) {
        for (ServerPlayer pl : l.players())
            if (pl.distanceToSqr(at) < 128.0 * 128.0) l.sendParticles(pl, p, true, false, at.x, at.y, at.z, n, spread, spread, spread, speed);
    }

    // ------------------------------------------------------------------ client: recoil and fuse sparks
    /** Client: the kick back (0..1), eased out over RECOIL ticks after each shot. */
    public float recoil, recoilO;
    private int seenShots, recoilAge = 99;

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            int s = shotsSynced();
            if (s != seenShots) { if (tickCount > 5) recoilAge = 0; seenShots = s; }
            recoilO = recoil;
            recoil = recoilAge < RECOIL ? (recoilAge == 0 ? 1f : 1f - (float) recoilAge / RECOIL) : 0f;
            recoilAge++;
        }
    }
}
