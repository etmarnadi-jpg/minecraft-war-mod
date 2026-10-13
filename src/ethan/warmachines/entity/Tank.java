package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import ethan.warmachines.Projectiles;
import ethan.warmachines.Shooting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The tank (SPEC-00 table): HP 600, climbs 7 blocks, cannon = soft blast 12 + two blasts of 6 around it, direct hit 60,
 * 24 ticks; F = salvo of 2 rockets (direct 25, blast 5, 300 blocks), 50 ticks. Takes x0.2 from bullets, x0.5 from
 * explosions and from iron golems. The numbers are methods so the big tank (phase 4) only overrides them.
 */
public class Tank extends Machine {
    private long nextShot, nextSalvo;
    /** Self-test counters: salvos fired and the game time of the last one. */
    public static int salvos;
    public static long lastSalvoAt;

    public Tank(EntityType<? extends Tank> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 600.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override protected float topSpeed() { return 0.37f; }
    @Override protected float turnPerTick() { return 3.2f; }
    @Override protected int seats() { return 1; }
    @Override protected Item dropItem() { return ModItems.TANK; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.12 ? 18f : 0f; }
    @Override protected float deathBlast() { return 5f; }
    @Override public int maxClimb() { return 7; }

    @Override protected float bulletScale() { return 0.2f; }
    @Override protected float explosionScale() { return 0.5f; }
    @Override protected float golemScale() { return 0.5f; }
    @Override protected float otherScale() { return 0.2f; }

    // cannon and rockets (big tank: 16 + 3 x 7, direct 100, 36 ticks; salvo of 4, 60 ticks)
    public float cannonPower() { return 12f; }
    public int cannonExtraBlasts() { return 2; }
    public float cannonExtraPower() { return 6f; }
    public float cannonDirect() { return 60f; }
    public int cannonCooldown() { return 24; }
    public int rocketSalvo() { return 2; }
    public int rocketCooldown() { return 50; }
    public float rocketDirect() { return 25f; }
    public float rocketPower() { return 5f; }
    public double rocketRange() { return 300.0; }
    /** Height of the gun above the machine's bottom. */
    protected double gunHeight() { return 1.9; }

    /** Fires the cannon where the driver is looking (the use key). */
    public void fireCannon(ServerPlayer p) {
        fireCannonAt(p, Projectiles.aimPoint(p, 600));
    }

    /** Fires the cannon at a point (a player's crosshair, or an AI gunner's target). False while reloading. */
    public boolean fireCannonAt(LivingEntity shooter, Vec3 aimPoint) {
        ServerLevel level = (ServerLevel) level();
        long now = level.getGameTime();
        if (now < nextShot) return false;
        // infinite ammo: shells are never used up
        nextShot = now + cannonCooldown();
        shots++;
        lastShotAt = now;
        Vec3 base = new Vec3(getX(), getY() + gunHeight(), getZ());
        Vec3 look = aimPoint.subtract(base);
        look = look.lengthSqr() < 1e-4 ? shooter.getLookAngle() : look.normalize();
        Vec3 muzzle = muzzleAt(base, look);
        Vec3 from = shellFrom(base, look, muzzle);
        Vec3 dir = aimPoint.subtract(from);
        dir = (dir.lengthSqr() < 1.0 || dir.dot(look) <= 0) ? look : dir.normalize();
        Vec3 impact;
        Shooting.beforeShellBlast = this::beforeShellBlast;
        try {
            impact = Shooting.shell(shooter, from, dir, 600, 0.15f, cannonDirect(), cannonPower(), cannonExtraBlasts(), cannonExtraPower(), cannonExtraRadius());
        } finally {
            Shooting.beforeShellBlast = null;
        }
        if (impact != null) afterShell(level, impact);
        muzzleEffects(level, muzzle, look);
        onCannonFired();
        // recoil push
        setDeltaMovement(getDeltaMovement().add(look.x * -0.15, 0, look.z * -0.15));
        return true;
    }

    /** Shots fired by any tank and the game time of the last one (self-test). */
    public static int shots;
    public static long lastShotAt;

    /** Where this tank's shell landed, just before its blasts go off (the big tank notes the ground there). */
    protected void beforeShellBlast(ServerLevel level, Vec3 impact) { }
    /** After a shell has landed and blown its crater (the big tank settles its crater). */
    protected void afterShell(ServerLevel level, Vec3 impact) { }

    /** Where the barrel ends (smoke and flash there). */
    protected Vec3 muzzleAt(Vec3 base, Vec3 look) { return base.add(look.scale(2.4)); }
    /** Where the shell starts its flight (the small tank: the muzzle). */
    protected Vec3 shellFrom(Vec3 base, Vec3 look, Vec3 muzzle) { return muzzle; }
    /** The extra blasts land within this distance of the impact. */
    protected double cannonExtraRadius() { return 6.0; }
    protected void muzzleEffects(ServerLevel level, Vec3 muzzle, Vec3 look) {
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 3f, 0.5f);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 12, 0.2, 0.2, 0.2, 0.05);
    }
    protected void onCannonFired() {}
    /** Where rocket i of a salvo leaves (the small tank: left and right of the turret, pairs stacked). */
    protected Vec3 rocketFrom(int i, Vec3 base, Vec3 dir, Vec3 right) {
        double side = (i % 2 == 0 ? -1 : 1) * (0.9 + (i / 2) * 0.45);
        return base.add(dir.scale(2.0)).add(right.scale(side)).add(0, 0.25 + (i / 2) * 0.35, 0);
    }

    /** F while driving: a salvo of rockets where the driver is looking. */
    public void fireRockets(ServerPlayer p) {
        fireRocketsAt(p, Projectiles.aimPoint(p, rocketRange()));
    }

    /** A salvo of rockets from the left and right launchers at a point. False while the launchers reload. */
    public boolean fireRocketsAt(LivingEntity shooter, Vec3 aimPoint) {
        ServerLevel level = (ServerLevel) level();
        long now = level.getGameTime();
        if (now < nextSalvo) return false;
        nextSalvo = now + rocketCooldown();
        salvos++;
        lastSalvoAt = now;
        Vec3 base = new Vec3(getX(), getY() + gunHeight(), getZ());
        Vec3 dir = aimPoint.subtract(base);
        dir = dir.lengthSqr() < 1e-4 ? shooter.getLookAngle() : dir.normalize();
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        int n = rocketSalvo();
        for (int i = 0; i < n; i++) {
            double side = (i % 2 == 0 ? -1 : 1) * (0.9 + (i / 2) * 0.45);
            Vec3 from = rocketFrom(i, base, dir, right);
            Projectiles.launchRocket(shooter, from, aimPoint.add(right.scale(side * 0.5)), rocketDirect(), rocketPower(), rocketRange());
        }
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 3f, 0.6f);
        return true;
    }
}
