package ethan.warmachines;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

/** Instant-hit shots: bullets (spark and puff, no explosion), the pistol (one block) and the tank cannon (explosion). */
public final class Shooting {
    private Shooting() {}

    /** An explosion that never hurts the one who fired it. */
    /** Blocks no blast may break (phase 11: while the war runs, nothing deeper than 6 under the ground around the city). */
    public static java.util.function.Predicate<net.minecraft.core.BlockPos> keepBlock;
    /** Phase 14 (the battle plan): the gatehouse while the army holds it for the assault; spared by the AI's blasts only,
     *  never by his own (he may blow the gate whenever he likes). */
    public static java.util.function.Predicate<net.minecraft.core.BlockPos> keepGate;

    /** Phase 14: the most an army blast hurts the city's fighters in a war, as a blast of this power (see NoSelfHarm). */
    public static final float CITY_BLAST_CAP = 7f;
    /** Self-test / log: city fighters an army blast hurt less than its full power would. */
    public static int cityBlastCapped;

    public static final class NoSelfHarm extends ExplosionDamageCalculator {
        private final Entity owner;
        private final boolean soft;
        public NoSelfHarm(Entity owner) { this(owner, false); }
        /** soft: every breakable block (even stone, obsidian) is treated as weak, so the blast tears through everything. */
        public NoSelfHarm(Entity owner, boolean soft) { this.owner = owner; this.soft = soft; }
        @Override
        public java.util.Optional<Float> getBlockExplosionResistance(Explosion ex, net.minecraft.world.level.BlockGetter g,
                net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState st,
                net.minecraft.world.level.material.FluidState fs) {
            var r = super.getBlockExplosionResistance(ex, g, pos, st, fs);
            if (soft && r.isPresent() && st.getDestroySpeed(g, pos) >= 0f) return java.util.Optional.of(Math.min(r.get(), 0.6f));
            return r;
        }
        @Override
        public boolean shouldBlockExplode(Explosion ex, net.minecraft.world.level.BlockGetter g, net.minecraft.core.BlockPos pos,
                                          net.minecraft.world.level.block.state.BlockState st, float power) {
            if (keepBlock != null && keepBlock.test(pos)) return false;
            if (keepGate != null && !(owner instanceof net.minecraft.world.entity.player.Player) && keepGate.test(pos)) return false;
            return super.shouldBlockExplode(ex, g, pos, st, power);
        }
        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            // never hurt the shooter, and never blow up the items and XP an animal just dropped
            if (entity instanceof net.minecraft.world.entity.item.ItemEntity
                    || entity instanceof net.minecraft.world.entity.ExperienceOrb) return false;
            // war spec 05: a unit never hurts its own side (MILITARY blasts spare MILITARY, CITY blasts spare CITY)
            if (owner != null && Side.friendly(owner, entity)) return false;
            return !own(entity);
        }
        /**
         * Phase 14 (complaint 20, the city "absolutely slaughtered"; fair runs 1 and 2: the city lost 104 and 110 of 142
         * fighters in the first 3 minutes, most of them to tank shells, 26 to 33 to the big tank's first shots at the crowd
         * at the gate; its power 16 shell killed every defender within about 17 blocks, a tank's about 11): in a war, a blast
         * of the army's machines and men (not his own) hurts the city's fighters as a blast of power {@link #CITY_BLAST_CAP}
         * at most would (fair run 1 again at 10: still 104 lost in 3 minutes, 70 to tanks; at 7 a defender dies within 2 to 5 blocks). The blocks still fly as before (complaint 21).
         */
        @Override
        public float getEntityDamageAmount(Explosion ex, Entity en, float seen) {
            float full = super.getEntityDamageAmount(ex, en, seen);
            if (owner == null || owner instanceof net.minecraft.world.entity.player.Player || ex.radius() <= CITY_BLAST_CAP
                    || !War.active() || Side.of(owner) != Side.Team.MILITARY || Side.of(en) != Side.Team.CITY) return full;
            float f = CITY_BLAST_CAP * 2f;
            double d = Math.sqrt(en.distanceToSqr(ex.center())) / f;
            if (d > 1.0) { cityBlastCapped++; return 0f; }
            double impact = (1.0 - d) * seen;
            float capped = (float) ((impact * impact + impact) / 2.0 * 7.0 * f + 1.0);
            if (capped < full) cityBlastCapped++;
            return Math.min(full, capped);
        }
        /** The shooter, its vehicle and everyone riding with it. */
        private boolean own(Entity entity) {
            return entity == owner || (owner != null && entity.getRootVehicle() == owner.getRootVehicle());
        }
        @Override
        public float getKnockbackMultiplier(Entity entity) {
            return own(entity) ? 0f : super.getKnockbackMultiplier(entity);
        }
    }

    /** Tank shells fired and the last one's numbers (self-test). */
    public static int shellsFired;
    public static Vec3 lastShellImpact;
    /** Set by a tank around its own shell: called where the shell landed, just before its blasts (the big tank notes the ground). */
    public static java.util.function.BiConsumer<ServerLevel, Vec3> beforeShellBlast;

    /**
     * A tank shell (instant hit): direct damage to what it hits (counted as an explosion, so tanks take x0.5), a soft
     * blast of mainPower where it lands and extra blasts of extraPower within extraRadius around it (they dig the
     * crater deeper and wider). Never hurts the shooter, its vehicle or anyone riding with it.
     */
    /** Time spent in {@link #shell} so far (ns), and the last shell's ray length: the war manager's slow-step lines. */
    public static long shellNanos;
    public static double lastShellRange;

    public static Vec3 shell(LivingEntity shooter, Vec3 from, Vec3 dir, double range, float spreadDeg, float direct,
                             float mainPower, int extraBlasts, float extraPower, double extraRadius) {
        long st = System.nanoTime();
        try { return shell0(shooter, from, dir, range, spreadDeg, direct, mainPower, extraBlasts, extraPower, extraRadius); }
        finally { shellNanos += System.nanoTime() - st; }
    }

    private static Vec3 shell0(LivingEntity shooter, Vec3 from, Vec3 dir, double range, float spreadDeg, float direct,
                               float mainPower, int extraBlasts, float extraPower, double extraRadius) {
        ServerLevel level = (ServerLevel) shooter.level();
        shellsFired++;
        var rnd = shooter.getRandom();
        if (spreadDeg > 0) {
            double s = Math.tan(Math.toRadians(spreadDeg));
            Vec3 up = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 right = dir.cross(up).normalize();
            Vec3 realUp = right.cross(dir).normalize();
            dir = dir.add(right.scale((rnd.nextDouble() - 0.5) * 2 * s)).add(realUp.scale((rnd.nextDouble() - 0.5) * 2 * s)).normalize();
        }
        // only through loaded ground: a ray into chunks that are not loaded made the server load them on the spot (phase 11:
        // AI tank shells that missed stalled the server 300-580 ms)
        for (double d = 0; d <= range; d += 8) {
            Vec3 p = from.add(dir.scale(d));
            if (level.getChunkSource().getChunkNow(Mth.floor(p.x) >> 4, Mth.floor(p.z) >> 4) == null) { range = Math.max(0, d - 8); break; }
        }
        lastShellRange = range;
        Vec3 to = from.add(dir.scale(range));
        Entity ignore = shooter.getRootVehicle();
        BlockHitResult blockHit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        Vec3 end = blockHit.getType() == HitResult.Type.MISS ? to : blockHit.getLocation();
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, shooter, from, end, new AABB(from, end).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable() && e != shooter && e != ignore && e.getRootVehicle() != ignore
                        && !Side.friendly(shooter, e), 0.5f);   // a shell flies past its own side (friendly fire is off)
        Vec3 impact = entityHit != null ? entityHit.getLocation() : end;
        boolean hit = entityHit != null || blockHit.getType() != HitResult.Type.MISS;
        if (entityHit != null) {
            Entity target = entityHit.getEntity();
            if (target instanceof LivingEntity le) le.damageCooldownTime = 0;
            target.hurtServer(level, level.damageSources().explosion(shooter, shooter), direct);
        }
        // smoke trail
        double len = from.distanceTo(impact);
        for (double d = 1.0; d < len; d += d < 60 ? 3.0 : 10.0) {
            Vec3 p = from.add(dir.scale(d));
            level.sendParticles(ParticleTypes.SMOKE, true, true, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.0);
        }
        level.playSound(null, from.x, from.y, from.z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.5f, 0.7f);
        if (!hit) return null;
        lastShellImpact = impact;
        if (beforeShellBlast != null) beforeShellBlast.accept(level, impact);
        blast(level, shooter, impact, mainPower, true);
        for (int i = 0; i < extraBlasts; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = extraRadius * (0.4 + 0.6 * rnd.nextDouble());
            Vec3 o = new Vec3(Math.cos(a) * r, -rnd.nextDouble() * 2.0, Math.sin(a) * r);
            blast(level, shooter, impact.add(o), extraPower, true);
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, impact.x, impact.y + 1, impact.z, 40, 2.5, 1.5, 2.5, 0.03);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, impact.x, impact.y + 1, impact.z, 12, 2.0, 1.0, 2.0, 0.02);
        return impact;
    }

    /** True while a gun is applying its damage, so vehicles can tell bullets from a punch. */
    public static boolean SHOOTING;
    /** Where the bullet being applied struck (set with SHOOTING), so armour can spark at the spot. */
    public static Vec3 lastHitAt;

    /**
     * Phase 11E: how far a ray from here may go through loaded ground only (in steps of 8; the whole range if all of it is
     * loaded). A block ray into a chunk that is not loaded makes the server load (or generate) it on the spot.
     */
    public static double loadedRange(ServerLevel level, Vec3 from, Vec3 dir, double range) {
        for (double d = 0; d <= range; d += 8) {
            Vec3 p = from.add(dir.scale(d));
            if (level.getChunkSource().getChunkNow(Mth.floor(p.x) >> 4, Mth.floor(p.z) >> 4) == null) return Math.max(0, d - 8);
        }
        Vec3 e = from.add(dir.scale(range));
        return level.getChunkSource().getChunkNow(Mth.floor(e.x) >> 4, Mth.floor(e.z) >> 4) == null ? Math.max(0, range - 8) : range;
    }

    /** Returns where the shot landed, or null if it hit nothing. */
    public static Vec3 shoot(ServerPlayer shooter, Vec3 from, Vec3 dir, double range, float spreadDeg,
                             float damage, float blastPower, SoundEvent sound, float pitch, float volume) {
        return shoot((LivingEntity) shooter, from, dir, range, spreadDeg, damage, blastPower, sound, pitch, volume, 0);
    }

    /** Same, for any shooter (players, soldiers, jets). */
    public static Vec3 shoot(LivingEntity shooter, Vec3 from, Vec3 dir, double range, float spreadDeg,
                             float damage, float blastPower, SoundEvent sound, float pitch, float volume) {
        return shoot(shooter, from, dir, range, spreadDeg, damage, blastPower, sound, pitch, volume, 0);
    }

    /** Kept so callers built against the player-only version still work. */
    public static Vec3 shoot(ServerPlayer shooter, Vec3 from, Vec3 dir, double range, float spreadDeg,
                             float damage, float blastPower, SoundEvent sound, float pitch, float volume, int flash) {
        return shoot((LivingEntity) shooter, from, dir, range, spreadDeg, damage, blastPower, sound, pitch, volume, flash);
    }

    private static final net.minecraft.core.particles.DustParticleOptions ORANGE = new net.minecraft.core.particles.DustParticleOptions(0xFF8A1E, 1.0f);
    private static final net.minecraft.core.particles.DustParticleOptions YELLOW = new net.minecraft.core.particles.DustParticleOptions(0xFFE066, 0.8f);
    private static final net.minecraft.core.particles.DustParticleOptions TRACER = new net.minecraft.core.particles.DustParticleOptions(0xFFA030, 0.7f);

    // ---- a light at the muzzle for a moment (one light per shooter, moved with every shot) ----
    private static final java.util.Map<java.util.UUID, Object[]> FLASH_LIGHT = new java.util.concurrent.ConcurrentHashMap<>();

    private static void pulseLight(ServerLevel level, Entity p, Vec3 at) {
        net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(at);
        Object[] cur = FLASH_LIGHT.get(p.getUUID());
        if (cur != null && cur[0] == level && pos.equals(cur[1])) { cur[2] = level.getGameTime() + 3; return; }
        clearLight(p.getUUID());
        if (!level.getBlockState(pos).isAir()) return;
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 6), 2);
        FLASH_LIGHT.put(p.getUUID(), new Object[]{level, pos, level.getGameTime() + 3});
    }

    private static void clearLight(java.util.UUID id) {
        Object[] cur = FLASH_LIGHT.remove(id);
        if (cur == null) return;
        ServerLevel l = (ServerLevel) cur[0];
        net.minecraft.core.BlockPos pos = (net.minecraft.core.BlockPos) cur[1];
        if (l.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.LIGHT)) l.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
    }

    /** Takes the muzzle lights away a moment after the last shot. Called every server tick. */
    public static void tickLights() {
        for (var e : FLASH_LIGHT.entrySet()) {
            Object[] cur = e.getValue();
            if (((ServerLevel) cur[0]).getGameTime() >= (long) cur[2]) clearLight(e.getKey());
        }
    }

    /** Movie muzzle flash: a cone of fire, orange glare, smoke and a real light for a moment. */
    private static void muzzleFlash(ServerLevel l, Entity p, Vec3 muzzle, Vec3 dir, int flash) {
        var rnd = p.getRandom();
        int cone = flash >= 2 ? 2 : 1;
        for (int i = 0; i < cone; i++) {
            double sp = 0.2 + rnd.nextDouble() * 0.2;
            Vec3 v = dir.scale(sp).add((rnd.nextDouble() - 0.5) * 0.18, (rnd.nextDouble() - 0.5) * 0.18, (rnd.nextDouble() - 0.5) * 0.18);
            l.sendParticles(ParticleTypes.FLAME, true, true, muzzle.x, muzzle.y, muzzle.z, 0, v.x, v.y, v.z, 1.0);
        }
        l.sendParticles(ORANGE, true, true, muzzle.x + dir.x * 0.3, muzzle.y + dir.y * 0.3, muzzle.z + dir.z * 0.3, 1, 0.08, 0.08, 0.08, 0.0);
        l.sendParticles(YELLOW, true, true, muzzle.x + dir.x * 0.6, muzzle.y + dir.y * 0.6, muzzle.z + dir.z * 0.6, flash >= 2 ? 1 : 0, 0.05, 0.05, 0.05, 0.0);
        if (flash >= 2) {
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, muzzle.x + dir.x, muzzle.y + dir.y, muzzle.z + dir.z, 1, 0.15, 0.15, 0.15, 0.1);
        }
        // a real light for a moment at the player's own muzzle only: soldiers' guns draw their flash in 3D, and a light block
        // per soldier shot (24 men firing) costs the server a lighting update every shot
        if (p instanceof net.minecraft.world.entity.player.Player) pulseLight(l, p, muzzle.add(dir.scale(0.4)));
    }

    /** Shots fired so far by every shooter (for the self-test). */
    public static int shotsFired;
    /** War phase 8 sniper rifle: set by the caller around one shoot() call. A hit in the top 20 percent of a living target
     *  does x headshotMult; whiteTracer draws a thin white line the whole way (instead of the orange one). */
    public static float headshotMult = 1f;
    public static boolean whiteTracer;
    /** Self-test: headshots so far, and the damage the last bullet did after its scaling (the target's armour comes after). */
    public static int headshots;
    public static float lastBulletDamage;
    private static final net.minecraft.core.particles.DustParticleOptions WHITE = new net.minecraft.core.particles.DustParticleOptions(0xF2F2F2, 0.45f);

    /**
     * One instant-hit shot. blastPower > 0: an explosion where it lands (nothing uses this now: tanks use shell());
     * 0: a bullet, a small spark and puff and a hit sound, no block damage, no explosion; negative: the pistol,
     * breaks exactly the one block it hits and nothing else.
     */
    public static Vec3 shoot(LivingEntity shooter, Vec3 from, Vec3 dir, double range, float spreadDeg,
                             float damage, float blastPower, SoundEvent sound, float pitch, float volume, int flash) {
        ServerLevel level = (ServerLevel) shooter.level();
        shotsFired++;
        var rnd = shooter.getRandom();
        if (shooter instanceof net.minecraft.world.entity.player.Player pl && PlayerBalance.flying(pl)) spreadDeg += PlayerBalance.JET_SPREAD;   // Ethan, 16 Oct 2026 (the jetpack)
        if (spreadDeg > 0) {
            double s = Math.tan(Math.toRadians(spreadDeg));
            Vec3 up = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 right = dir.cross(up).normalize();
            Vec3 realUp = right.cross(dir).normalize();
            dir = dir.add(right.scale((rnd.nextDouble() - 0.5) * 2 * s)).add(realUp.scale((rnd.nextDouble() - 0.5) * 2 * s)).normalize();
        }
        range = loadedRange(level, from, dir, range);   // phase 11E: never a ray into ground that is not loaded
        Vec3 to = from.add(dir.scale(range));
        Entity ignore = shooter.getRootVehicle();
        BlockHitResult blockHit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        Vec3 end = blockHit.getType() == HitResult.Type.MISS ? to : blockHit.getLocation();
        AABB box = new AABB(from, end).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, shooter, from, end, box,
                e -> !e.isSpectator() && e.isPickable() && e != shooter && e != ignore && !e.isPassengerOfSameVehicle(shooter)
                        && !passesThrough(shooter, e), 0.3f);
        Vec3 impact = end;
        boolean hit = blockHit.getType() != HitResult.Type.MISS;
        if (entityHit != null) {
            impact = entityHit.getLocation();
            hit = true;
            Entity target = entityHit.getEntity();
            if (target instanceof LivingEntity || target.isAttackable()) {
                if (target instanceof LivingEntity le) le.damageCooldownTime = 0;   // every bullet counts, even rapid fire
                DamageSource src = shooter instanceof net.minecraft.world.entity.player.Player pl
                        ? level.damageSources().playerAttack(pl) : level.damageSources().mobAttack(shooter);
                // war spec 05 T-S2 balance: a soldier's rounds do x0.15 to an iron golem (10 soldiers must not kill a 500 HP golem in 60 s)
                float dmg = shooter instanceof ethan.warmachines.entity.Soldier && target instanceof net.minecraft.world.entity.animal.golem.IronGolem
                        ? damage * ModItems.SOLDIER_VS_GOLEM : damage;
                if (shooter instanceof net.minecraft.world.entity.player.Player pl) dmg = PlayerBalance.dealt(pl, target, dmg);   // Ethan, 16 Oct 2026 (the sweet spot)
                if (headshotMult > 1f && target instanceof LivingEntity && impact.y >= target.getY() + target.getBbHeight() * 0.8) { dmg *= headshotMult; headshots++; }
                lastBulletDamage = dmg;
                SHOOTING = true;
                lastHitAt = impact;
                try { target.hurtServer(level, src, dmg); } finally { SHOOTING = false; lastHitAt = null; }
            }
        }
        // tracer + muzzle flash
        double len = from.distanceTo(impact);
        Vec3 muzzle = from.add(dir.scale(1.2)).add(0, -0.15, 0);
        // a soldier's tracer is drawn for its first 48 blocks only (a squad fires 20 rounds a second: a packet per 8 blocks
        // of a 300-block miss was most of a shot's cost)
        double tracer = shooter instanceof ethan.warmachines.entity.Soldier ? Math.min(len, 48) : len;
        if (whiteTracer) {
            if (flash > 0) muzzleFlash(level, shooter, muzzle, dir, flash);
            for (double d = 2.0; d < len; d += d < 100 ? 2.0 : 4.0) {
                Vec3 p = from.add(dir.scale(d));
                level.sendParticles(WHITE, true, true, p.x, p.y - 0.08, p.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
        } else if (flash > 0) {
            muzzleFlash(level, shooter, muzzle, dir, flash);
            for (double d = 2.0; d < tracer; d += d < 100 ? 8.0 : 20.0) {
                Vec3 p = from.add(dir.scale(d));
                level.sendParticles(TRACER, true, true, p.x, p.y - 0.1, p.z, 1, 0.02, 0.02, 0.02, 0.0);
            }
        } else {
            level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, 0.03, 0.03, 0.03, 0.01);
            level.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 2, 0.05, 0.05, 0.05, 0.01);
            for (double d = 2.0; d < len; d += d < 100 ? 2.5 : 8.0) {
                Vec3 p = from.add(dir.scale(d));
                level.sendParticles(ParticleTypes.CRIT, p.x, p.y - 0.1, p.z, 1, 0, 0, 0, 0);
            }
        }
        level.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
        if (hit && blastPower > 0f) {
            if (flash > 0) {
                level.sendParticles(ParticleTypes.FLAME, true, true, impact.x, impact.y, impact.z, 1, 0.15, 0.15, 0.15, 0.02);
                level.sendParticles(ORANGE, true, true, impact.x, impact.y, impact.z, 1, 0.2, 0.2, 0.2, 0.0);
            }
            blast(level, shooter, impact, blastPower);
        } else if (hit) {
            bulletImpact(level, impact, entityHit == null ? blockHit : null);
        }
        // negative power = the pistol: breaks exactly the one block it hits, nothing else
        if (blastPower < 0f && entityHit == null && blockHit.getType() != HitResult.Type.MISS) {
            net.minecraft.core.BlockPos bp = blockHit.getBlockPos();
            var st = level.getBlockState(bp);
            if (!st.isAir() && st.getDestroySpeed(level, bp) >= 0f) level.destroyBlock(bp, true, shooter, 512);
        }
        return hit ? impact : null;
    }

    /**
     * War spec 05: bullets fly through friends. A soldier's bullets pass through everything MILITARY (the player, other
     * soldiers, the machines); the player's bullets pass through his soldiers (he can still shoot his own empty vehicles,
     * as before). A CITY shooter's bullets pass through CITY units.
     */
    static boolean passesThrough(LivingEntity shooter, Entity e) {
        // SPEC-04B: a player walking inside a big tank shoots out through its glass (and past its docked small tanks)
        ethan.warmachines.entity.BigTank in = Inside.serverTank(shooter);
        if (in != null && (e == in || e.getRootVehicle() == in)) return true;
        // and its crew at the pintle guns shoot out past their own tank and everyone aboard it
        Entity root = shooter.getRootVehicle();
        if (root instanceof ethan.warmachines.entity.BigTank && (e == root || e.getRootVehicle() == root)) return true;
        // his rounds and every unit's fly past their own side (Ethan, 15 Oct 2026: friendly fire off): soldiers, machines, him
        return Side.friendly(shooter, e);
    }

    /** Jet cannon rounds fired and how many hit an entity (self-test). Not counted in shotsFired (that is the hand guns). */
    public static int cannonRounds, cannonHits;

    /** Particles only for players within 128 blocks of the point (SPEC-12: nothing sent further). */
    private static <T extends net.minecraft.core.particles.ParticleOptions> void near(ServerLevel l, T p, double x, double y, double z,
                                                                                      int n, double dx, double dy, double dz, double sp) {
        for (ServerPlayer pl : l.players())
            if (pl.distanceToSqr(x, y, z) < 128.0 * 128.0) l.sendParticles(pl, p, true, false, x, y, z, n, dx, dy, dz, sp);
    }

    /**
     * One fighter jet cannon round (SPEC-03): instant hit, the damage counts as a bullet (vehicles scale it as bullets), a
     * spark and a puff where it lands, nothing broken, no explosion, no crater. Orange tracer every round for the first
     * 80 blocks, the rest of the way only when longTracer (the jet passes it every third round). Returns the impact or null.
     */
    public static Vec3 cannonRound(LivingEntity shooter, Vec3 from, Vec3 dir, double range, float spreadDeg, float damage, boolean longTracer) {
        ServerLevel level = (ServerLevel) shooter.level();
        cannonRounds++;
        var rnd = shooter.getRandom();
        if (spreadDeg > 0) {
            double s = Math.tan(Math.toRadians(spreadDeg));
            Vec3 up = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 right = dir.cross(up).normalize();
            Vec3 realUp = right.cross(dir).normalize();
            dir = dir.add(right.scale((rnd.nextDouble() - 0.5) * 2 * s)).add(realUp.scale((rnd.nextDouble() - 0.5) * 2 * s)).normalize();
        }
        range = loadedRange(level, from, dir, range);   // phase 11E: never a ray into ground that is not loaded
        Vec3 to = from.add(dir.scale(range));
        Entity ignore = shooter.getRootVehicle();
        BlockHitResult blockHit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        Vec3 end = blockHit.getType() == HitResult.Type.MISS ? to : blockHit.getLocation();
        AABB box = new AABB(from, end).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, shooter, from, end, box,
                // phase 14: the jet's rounds fly past its own side too (friendly fire off): before, a soldier or tank of
                // his in the line stopped the round (the damage guard kept it harmless, but the enemy behind was never hit)
                e -> !e.isSpectator() && e.isPickable() && e != shooter && e != ignore && !e.isPassengerOfSameVehicle(shooter)
                        && !passesThrough(shooter, e), 0.3f);
        Vec3 impact = end;
        boolean hit = blockHit.getType() != HitResult.Type.MISS;
        if (entityHit != null) {
            impact = entityHit.getLocation();
            hit = true;
            Entity target = entityHit.getEntity();
            if (target instanceof LivingEntity || target.isAttackable()) {
                if (target instanceof LivingEntity le) le.damageCooldownTime = 0;   // 20 rounds a second: every round counts
                DamageSource src = shooter instanceof net.minecraft.world.entity.player.Player pl
                        ? level.damageSources().playerAttack(pl) : level.damageSources().mobAttack(shooter);
                SHOOTING = true;
                lastHitAt = impact;
                try { target.hurtServer(level, src, damage); } finally { SHOOTING = false; lastHitAt = null; }
                cannonHits++;
            }
        }
        double len = from.distanceTo(impact);
        near(level, ParticleTypes.FLAME, from.x, from.y, from.z, 1, 0.04, 0.04, 0.04, 0.01);
        for (double d = 3.0; d < len; d += 6.0) {
            if (d > 80 && !longTracer) break;
            Vec3 p = from.add(dir.scale(d));
            near(level, TRACER, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (hit) {
            near(level, ParticleTypes.ELECTRIC_SPARK, impact.x, impact.y, impact.z, 1, 0.08, 0.08, 0.08, 0.06);
            near(level, ParticleTypes.SMOKE, impact.x, impact.y, impact.z, 1, 0.05, 0.05, 0.05, 0.01);
            if (entityHit == null) {
                var st = level.getBlockState(blockHit.getBlockPos());
                if (!st.isAir()) near(level, new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, st),
                        impact.x, impact.y, impact.z, 2, 0.05, 0.05, 0.05, 0.05);
            }
            if (cannonRounds % 3 == 0) level.playSound(null, impact.x, impact.y, impact.z, net.minecraft.sounds.SoundEvents.ARROW_HIT, SoundSource.PLAYERS, 0.5f, 1.4f);
        }
        return hit ? impact : null;
    }

    /** Where a bullet lands: a small spark, a puff of dust and a hit sound. Nothing is broken. */
    private static void bulletImpact(ServerLevel level, Vec3 at, BlockHitResult block) {
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, at.x, at.y, at.z, 2, 0.08, 0.08, 0.08, 0.08);
        level.sendParticles(ParticleTypes.SMOKE, true, true, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.01);
        net.minecraft.sounds.SoundEvent hitSound = net.minecraft.sounds.SoundEvents.ARROW_HIT;
        if (block != null) {
            var st = level.getBlockState(block.getBlockPos());
            if (!st.isAir()) {
                level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, st), true, true,
                        at.x, at.y, at.z, 3, 0.05, 0.05, 0.05, 0.05);
                hitSound = st.getSoundType().getHitSound();
            }
        }
        level.playSound(null, at.x, at.y, at.z, hitSound, SoundSource.PLAYERS, 0.7f, 1.3f);
    }

    /** An explosion at a point: breaks blocks, every block gives back all of its materials, never hurts the shooter, keeps dropped items. */
    public static void blast(ServerLevel level, Entity owner, Vec3 at, float power) { blast(level, owner, at, power, false); }

    public static void blast(ServerLevel level, Entity owner, Vec3 at, float power, boolean soft) {
        // Ethan, 15 Oct 2026: while the fight waits for him, no unit's blast breaks anything (only his own)
        if (War.active() && !War.fighting() && owner != null && !(owner instanceof net.minecraft.world.entity.player.Player) && Side.of(owner) != Side.Team.NONE) { if (WarManager.inFlight(level.getGameTime())) WarManager.heldInFlight++; else { WarManager.heldBlasts++; WarManager.heldBy(owner.getType().toShortString() + " blast"); } return; }
        // look and sound only: no damage, no blocks
        level.explode(owner, null, new ExplosionDamageCalculator() {
            @Override public boolean shouldDamageEntity(Explosion e, Entity en) { return false; }
            // phase 11E: no push either (the real blast below pushes every mob and machine; this one pushed them a second
            // time). A player keeps this one's push: only this blast's message carries it to his game (the real one sends none)
            @Override public float getKnockbackMultiplier(Entity en) { return en instanceof net.minecraft.world.entity.player.Player ? super.getKnockbackMultiplier(en) : 0f; }
        }, at.x, at.y, at.z, power, false, Level.ExplosionInteraction.NONE);
        // the real blast (DESTROY = no drop decay)
        new net.minecraft.world.level.ServerExplosion(level, owner, null, new NoSelfHarm(owner, soft), at, power, false,
                warDropDecay && !(owner instanceof net.minecraft.world.entity.player.Player) ? Explosion.BlockInteraction.DESTROY_WITH_DECAY
                        : Explosion.BlockInteraction.DESTROY).explode();
    }

    /**
     * Phase 12 measurement switch, OFF (the game never turns it on): when on, blasts that no player caused drop their blocks
     * the vanilla way (a share of them, like a creeper's) instead of all of them. Only the phase 12 test turns it on, to
     * measure what the war's thousands of dropped items cost; whether to keep it is Ethan's call.
     */
    public static boolean warDropDecay;

    /** Rocket launcher: a real missile that flies far (see Projectiles) and blows up where it lands. */
    public static void rocket(ServerPlayer p, Vec3 from, Vec3 dir) {
        Vec3 aim = Projectiles.aimPoint(p, 600);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_LAUNCH,
                SoundSource.PLAYERS, 2.5f, 0.7f);
        Projectiles.launch(p, Projectiles.Kind.ROCKET, Projectiles.hand(p, 0.5), aim);
    }
}
