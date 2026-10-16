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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * War spec 08: the city's ballista ({@code warmachines:village_ballista}): a big crossbow on a turning post. HP 80,
 * range 110, flying targets first (helicopters, jets, paratroopers). Its bolt flies at 5 blocks a tick with a little drop,
 * aimed ahead of the target (lead from the target's own track) and a little high for the drop; reload 50 ticks. A bolt
 * does 45 to a helicopter, 30 to a jet, 35 to a ground machine (x0.5 on tanks), 20 to anyone else.
 */
public class VillageBallista extends SiegeEngine {
    private static final EntityDataAccessor<Byte> DATA_LOADED = SynchedEntityData.defineId(VillageBallista.class, EntityDataSerializers.BYTE);
    public static final double RANGE = 110, PIVOT_Y = 1.55, ARMS_FWD = 0.4;
    public static final int RELOAD = 58, SEARCH = 10;   // phase 11 fairness round 1: 50 -> 65; phase 11B: half way back, 58
    public static final float TURN = 9f, MAX_UP = 75f, MAX_DOWN = 15f;

    private Vec3 trackPos;
    private Vec3 trackVel = Vec3.ZERO;
    private long trackAt;
    /** Self-test: bolts shot, and at which target. */
    public int boltsShot;

    public VillageBallista(EntityType<? extends VillageBallista> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() { return attributes(80.0); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_LOADED, (byte) 1);
    }

    /** A bolt lies in the groove (synced: the client draws it and the drawn string). */
    public boolean loaded() { return entityData.get(DATA_LOADED) != 0; }

    public static VillageBallista spawn(ServerLevel level, BlockPos pos, float yaw) { return spawn(level, Vec3.atBottomCenterOf(pos), yaw, Side.Team.CITY); }

    public static VillageBallista spawn(ServerLevel level, Vec3 pos, float yaw, Side.Team team) {
        VillageBallista c = ethan.warmachines.ModEntities.VILLAGE_BALLISTA.create(level, EntitySpawnReason.COMMAND);
        if (c == null) return null;
        c.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        c.setYBodyRot(yaw); c.setYHeadRot(yaw);
        c.setTeam(team);
        level.addFreshEntity(c);
        return c;
    }

    /** Where the bolt leaves (the front of the groove) for this heading and elevation. */
    public Vec3 muzzle(float yaw, float pitchUp) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitchUp);
        return position().add(0, PIVOT_Y, 0).add(-Math.sin(y) * Math.cos(p) * 1.3, Math.sin(p) * 1.3, Math.cos(y) * Math.cos(p) * 1.3);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        long t0 = System.nanoTime();
        think(level);
        PerfStats.SERVER.add("ballista", t0);
    }

    private void think(ServerLevel level) {
        long now = level.getGameTime();
        if (!loaded() && now >= readyAt - 10) {
            entityData.set(DATA_LOADED, (byte) 1);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.HOSTILE, 0.9f, 0.7f);
        }
        if (!War.fighting()) { target = null; return; }
        if (target != null && (!target.isAlive() || target.isRemoved() || !Side.enemies(this, target) || distanceToSqr(target) > RANGE * RANGE)) { target = null; trackPos = null; }
        if ((now + getId()) % SEARCH == 0) {
            Entity t = search(level);
            if (t != target) { target = t; trackPos = null; }
        }
        if (target == null) return;
        // the target's own track: its velocity over the last ticks (smoothed), for the lead
        Vec3 c = target.getBoundingBox().getCenter();
        if (trackPos != null && now > trackAt) trackVel = trackVel.scale(0.4).add(c.subtract(trackPos).scale(0.6 / (now - trackAt)));
        trackPos = c;
        trackAt = now;
        Vec3 aim = lead(c);
        float yaw = (float) (Mth.atan2(aim.z - getZ(), aim.x - getX()) * Mth.RAD_TO_DEG) - 90f;
        Vec3 from = position().add(0, PIVOT_Y, 0);
        double h = Math.hypot(aim.x - from.x, aim.z - from.z);
        float pitch = (float) Math.toDegrees(Math.atan2(aim.y - from.y, h));
        setAimPitch(Mth.clamp(pitch, -MAX_DOWN, MAX_UP));
        boolean onIt = turnToward(aim, TURN);
        if (onIt && now >= readyAt && loaded() && pitch <= MAX_UP && pitch >= -MAX_DOWN) shoot(level, now, yaw, pitch);
    }

    /** Flying units first (helicopters, jets, anyone in the air), then the nearest; at most 3 sight rays. */
    private Entity search(ServerLevel level) {
        List<Entity> found = level.getEntities(this, getBoundingBox().inflate(RANGE, RANGE * 0.8, RANGE), e -> e instanceof LivingEntity && e.isAlive()
                && !e.isSpectator() && Side.enemies(this, e) && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)
                && (e.getVehicle() == null || e.getVehicle() instanceof Parachute) && fair(e) && distanceToSqr(e) <= RANGE * RANGE);
        found.sort(java.util.Comparator.comparingDouble(e -> (flying(e) ? 0 : 1e7) + distanceToSqr(e)));
        int rays = 0;
        for (Entity e : found) {
            if (rays++ >= 3) break;
            if (sees(e)) return e;
        }
        return null;
    }

    static boolean flying(Entity e) {
        return e instanceof Helicopter || e instanceof FighterJet || e.getVehicle() instanceof Parachute
                || (!e.onGround() && e.getY() - e.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, e.getBlockX(), e.getBlockZ()) > 4);
    }

    @Override
    protected boolean sees(Entity e) {
        Vec3 from = position().add(0, PIVOT_Y + 0.3, 0);
        Vec3 to = e.getBoundingBox().getCenter();
        if (ethan.warmachines.Smoke.blocks(level(), from, to)) return false;   // war spec 09: no seeing through smoke
        return level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** Where to aim: ahead of the target by its velocity times the bolt's flight time, and high by the bolt's drop. */
    private Vec3 lead(Vec3 c) {
        Vec3 from = position().add(0, PIVOT_Y, 0);
        Vec3 p = c;
        double t = 0;
        for (int i = 0; i < 3; i++) {
            t = p.distanceTo(from) / Projectiles.BOLT_SPEED;
            p = c.add(trackVel.scale(t));
        }
        double drop = Projectiles.BOLT_GRAVITY * t * (t + 1) / 2;
        return p.add(0, drop, 0);
    }

    private void shoot(ServerLevel level, long now, float yaw, float pitch) {
        Vec3 from = muzzle(yaw, pitch);
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        Vec3 dir = new Vec3(-Math.sin(y) * Math.cos(p), Math.sin(p), Math.cos(y) * Math.cos(p));
        var r = getRandom();
        // a still target is hit almost every time; a fast one can turn while the bolt flies: the error grows with its speed
        // (a jet circling at 1.4 blocks a tick, 70 off: about 2.7 blocks; a threat, not a certain kill)
        // (phase 11 fairness round 1: 0.016 -> 0.024 a block a tick; the ballistae shot down 6 of 10 jets in 5 minutes)
        // (phase 11B: half way back, 0.020: the army won 3 of 3 wars)
        double sd = 0.004 + 0.020 * Math.min(4.0, trackVel.length());
        dir = dir.add(r.nextGaussian() * sd, r.nextGaussian() * sd, r.nextGaussian() * sd).normalize();
        readyAt = now + RELOAD;
        entityData.set(DATA_LOADED, (byte) 0);
        countShot(now);
        boltsShot++;
        Ordnance bolt = Ordnance.spawn(level, Ordnance.BOLT, from);
        if (bolt != null) bolt.setYRot(yaw);
        Projectiles.launchBolt(this, from, dir.scale(Projectiles.BOLT_SPEED), bolt);
        VillageCannon.near(level, ParticleTypes.CRIT, from, 6, 0.2, 0.1);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 2.0f, 0.5f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.WOOD_HIT, SoundSource.HOSTILE, 1.2f, 0.6f);
    }

    /** Self-test: the bolt's lead for a target at c moving at vel (no state). */
    public Vec3 leadFor(Vec3 c, Vec3 vel) { trackVel = vel; return lead(c); }

}
