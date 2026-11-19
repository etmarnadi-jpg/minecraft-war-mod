package ethan.warmachines;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The Mask of Doom power: armour skin, lots of health, flight, green balls, a 10 second beam and the dive quake. */
public final class Doom {
    private Doom() {}

    public static final String TAG = "warmachines_doom";
    public static final int BEAM_SECONDS = 10;
    private static final Identifier HP_ID = Identifier.fromNamespaceAndPath("warmachines", "doom_health");
    private static final double BONUS_HP = 180;                 // 20 + 180 = 200 health
    private static final DustParticleOptions AURA = new DustParticleOptions(0x22FF55, 1.2f);
    private static final DustParticleOptions BEAM_CORE = new DustParticleOptions(0x66FF88, 1.5f);
    private static final DustParticleOptions BEAM_EDGE = new DustParticleOptions(0x11CC44, 2.8f);

    /** Self test counters. */
    public static int beamTicksFired, beamStops, slams, singles, doubles;

    private static final Map<UUID, long[]> BEAM = new ConcurrentHashMap<>();   // {ticks used, last tick, blocked until}
    private static final Map<UUID, Long> NEXT_ATTACK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> NEXT_SLAM = new ConcurrentHashMap<>();

    public static boolean isDoom(net.minecraft.world.entity.player.Player p) {
        return p.entityTags().contains(TAG);
    }

    public static boolean isArmour(ItemStack s) {
        return s.is(ModItems.DOOM_HELMET) || s.is(ModItems.DOOM_CHESTPLATE) || s.is(ModItems.DOOM_LEGGINGS) || s.is(ModItems.DOOM_BOOTS);
    }

    public static void toggle(ServerPlayer p) {
        if (isDoom(p)) deactivate(p, true); else activate(p, true);
    }

    private static void give(ServerPlayer p, EquipmentSlot slot, Item item) {
        ItemStack old = p.getItemBySlot(slot);
        if (!old.isEmpty() && !isArmour(old)) {
            if (!p.getInventory().add(old) && !old.isEmpty()) p.spawnAtLocation(p.level(), old);
        }
        p.setItemSlot(slot, new ItemStack(item));
    }

    public static void activate(ServerPlayer p, boolean show) {
        p.addTag(TAG);
        equip(p);
        AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.addOrUpdateTransientModifier(new AttributeModifier(HP_ID, BONUS_HP, AttributeModifier.Operation.ADD_VALUE));
        p.setHealth(p.getMaxHealth());
        flightOn(p);
        if (show) {
            ServerLevel l = p.level();
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.2f, 0.6f);
            Projectiles.doomBlast(l, p.position().add(0, 1, 0), 3f, 9f);
            ethan.warmachines.entity.Ordnance.spawnFx(l, ethan.warmachines.entity.Ordnance.DOOM_CIRCLE, p.position().add(0, 0.1, 0), 2.6f, 22, 0f, -90f);
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("DOOM"), true);
        }
    }

    private static void equip(ServerPlayer p) {
        give(p, EquipmentSlot.HEAD, ModItems.DOOM_HELMET);
        give(p, EquipmentSlot.CHEST, ModItems.DOOM_CHESTPLATE);
        give(p, EquipmentSlot.LEGS, ModItems.DOOM_LEGGINGS);
        give(p, EquipmentSlot.FEET, ModItems.DOOM_BOOTS);
    }

    private static void flightOn(ServerPlayer p) {
        p.getAbilities().mayfly = true;
        p.getAbilities().setFlyingSpeed(0.12f);
        p.onUpdateAbilities();
    }

    public static void deactivate(ServerPlayer p, boolean show) {
        BeamFx.stop(p);
        p.removeTag(TAG);
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (isArmour(p.getItemBySlot(s))) p.setItemSlot(s, ItemStack.EMPTY);
        }
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isArmour(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
        AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.removeModifier(HP_ID);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        p.gameMode().updatePlayerAbilities(p.getAbilities());
        p.getAbilities().setFlyingSpeed(0.05f);
        p.onUpdateAbilities();
        BEAM.remove(p.getUUID());
        if (show) {
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1f, 0.8f);
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Doom off"), true);
        }
    }

    /** Runs every server tick. */
    public static void tick(MinecraftServer server) {
        Projectiles.tick();
        BeamFx.tick(server.overworld().getGameTime());
        Shooting.tickLights();
        Shockwaves.tick();
        fireShots(server);
        chargeTick(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!isDoom(p)) continue;
            long t = p.level().getGameTime();
            if (t % 20 == 0) {
                for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    if (!isArmour(p.getItemBySlot(s))) { equip(p); break; }
                }
                if (!p.getAbilities().mayfly && !p.isCreative() && !p.isSpectator()) flightOn(p);
                AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
                if (hp != null && !hp.hasModifier(HP_ID)) hp.addOrUpdateTransientModifier(new AttributeModifier(HP_ID, BONUS_HP, AttributeModifier.Operation.ADD_VALUE));
                if (p.getHealth() < p.getMaxHealth()) p.heal(4f);
            }
            if (t % 2 == 0) {
                // Phase 14: the aura round his whole body for everyone else; for him only round his legs, so it never drifts in front of his eyes
                for (ServerPlayer v : p.level().players()) {
                    if (v == p) p.level().sendParticles(v, AURA, true, true, p.getX(), p.getY() + 0.45, p.getZ(), 2, 0.4, 0.2, 0.4, 0.0);
                    else p.level().sendParticles(v, AURA, true, true, p.getX(), p.getY() + 1.0, p.getZ(), 4, 0.45, 0.8, 0.45, 0.0);
                }
            }
        }
    }

    // Ethan, 16 Oct 2026 ("the balls of doom and the attacks of doom should look like in Fortnite"): Arcane Missiles fired
    // hand after hand out of magic circles, the Mystical Gigabomb conjured over his head and then thrown
    private record Shot(UUID who, long at, double side) {}
    private static final java.util.List<Shot> SHOTS = new java.util.ArrayList<>();
    private static final Map<UUID, Object[]> CHARGE = new ConcurrentHashMap<>();   // {the ball over his head, the tick it began}
    public static final int GIGA_CHARGE = 14;
    /** Self-test: arcane missiles fired, Gigabombs conjured and thrown. */
    public static int missiles, conjured, thrown;

    /** Arcane Missiles: a circle at each hand, then three missiles a few ticks apart (right, left, right), each at the crosshair. */
    private static void volley(ServerPlayer p) {
        ServerLevel l = p.level();
        for (double s : new double[]{-1, 1})
            ethan.warmachines.entity.Ordnance.spawnFx(l, ethan.warmachines.entity.Ordnance.DOOM_CIRCLE, Projectiles.hand(p, s), 0.8f, 9, p.getYRot(), p.getXRot());
        long t = l.getGameTime();
        synchronized (SHOTS) {
            SHOTS.add(new Shot(p.getUUID(), t, -1));
            SHOTS.add(new Shot(p.getUUID(), t + 3, 1));
            SHOTS.add(new Shot(p.getUUID(), t + 6, -1));
        }
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.5f, 0.7f);
    }

    private static void fireShots(MinecraftServer server) {
        synchronized (SHOTS) {
            var it = SHOTS.iterator();
            while (it.hasNext()) {
                Shot s = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(s.who());
                if (p == null || !isDoom(p) || !p.isAlive()) { it.remove(); continue; }
                if (p.level().getGameTime() < s.at()) continue;
                it.remove();
                Projectiles.launch(p, Projectiles.Kind.DOOM_BALL, Projectiles.hand(p, s.side()), Projectiles.aimPoint(p, 600));
                missiles++;
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 1.2f, 0.6f);
            }
        }
    }

    private static Vec3 overHead(ServerPlayer p) { return p.getEyePosition().add(0, 2.9, 0).add(p.getLookAngle().scale(0.6)); }

    /** The Mystical Gigabomb: a colossal ball of arcane energy grows over his head, then he throws it at the crosshair. */
    private static void giant(ServerPlayer p) {
        ServerLevel l = p.level();
        Vec3 at = overHead(p);
        var ball = ethan.warmachines.entity.Ordnance.spawnFx(l, ethan.warmachines.entity.Ordnance.DOOM_GIGA, at, 0.6f, 0, p.getYRot(), p.getXRot());
        if (ball == null) return;
        ethan.warmachines.entity.Ordnance.spawnFx(l, ethan.warmachines.entity.Ordnance.DOOM_CIRCLE, at.add(0, -2.4, 0), 3.2f, GIGA_CHARGE + 4, 0f, -90f);
        CHARGE.put(p.getUUID(), new Object[]{ball, l.getGameTime()});
        conjured++;
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.PLAYERS, 2f, 0.6f);
    }

    private static void chargeTick(MinecraftServer server) {
        var it = CHARGE.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            var ball = (ethan.warmachines.entity.Ordnance) e.getValue()[0];
            long t0 = (Long) e.getValue()[1];
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || !isDoom(p) || !p.isAlive() || ball.isRemoved()) { ball.discard(); it.remove(); continue; }
            long age = p.level().getGameTime() - t0;
            Vec3 at = overHead(p);
            float f = Math.min(1f, age / (float) GIGA_CHARGE);
            ball.setSize(0.6f + (Projectiles.GIGA_SIZE - 0.6f) * f * f * (3 - 2 * f));
            ball.snapTo(at.x, at.y, at.z, p.getYRot(), p.getXRot());   // facing where he looks, so it does not swing round when thrown
            if (age % 4 == 0) p.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, at.x, at.y, at.z, 6, 2.0, 2.0, 2.0, 0.2);
            if (age >= GIGA_CHARGE) {
                it.remove();
                Projectiles.launchDoom(p, Projectiles.Kind.DOOM_GIANT, at, Projectiles.aimPoint(p, 600), ball);
                thrown++;
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 2f, 0.5f);
            }
        }
    }

    public static void handle(ServerPlayer p, int action) {
        if (!isDoom(p) || !p.isAlive() || p.isSpectator()) return;
        ServerLevel l = p.level();
        long t = l.getGameTime();
        switch (action) {
            case DoomPayload.SINGLE -> {
                if (t < NEXT_ATTACK.getOrDefault(p.getUUID(), 0L)) return;
                NEXT_ATTACK.put(p.getUUID(), t + 8);
                singles++;
                volley(p);
            }
            case DoomPayload.DOUBLE -> {
                if (t < NEXT_ATTACK.getOrDefault(p.getUUID(), 0L) || CHARGE.containsKey(p.getUUID())) return;
                NEXT_ATTACK.put(p.getUUID(), t + 30);
                doubles++;
                giant(p);
            }
            case DoomPayload.BEAM -> beam(p, t);
            case DoomPayload.SLAM -> {
                if (t < NEXT_SLAM.getOrDefault(p.getUUID(), 0L)) return;
                NEXT_SLAM.put(p.getUUID(), t + 20);
                slams++;
                p.fallDistance = 0;
                Vec3 at = p.position();
                // Fortnite's Foot Stomp: the green shockwave running out over the ground (made before the crater, which
                // otherwise lowers the ground so far that the ring thinks he is in the air)
                Projectiles.doomBlast(l, at.add(0, 0.5, 0), 6f, 26f);
                Shooting.blast(l, p, at, 14f, true);
                Shockwaves.start(p, l, at, 26);
            }
            default -> {}
        }
    }

    /** One tick of the held beam. It lasts 10 seconds, then stops until you let go of F and press again. */
    private static void beam(ServerPlayer p, long t) {
        long[] b = BEAM.computeIfAbsent(p.getUUID(), k -> new long[]{0, -100, 0});   // {ticks used, last tick, used up}
        if (t - b[1] > 8) { b[0] = 0; b[2] = 0; }          // let go for a moment: a fresh 10 seconds
        b[1] = t;
        if (b[2] == 1) return;                             // the 10 seconds are used: let go of F first
        if (b[0] >= BEAM_SECONDS * 20L) {
            b[2] = 1;
            beamStops++;
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.5f, 0.6f);
            return;
        }
        b[0]++;
        beamTicksFired++;
        ServerLevel l = p.level();
        Vec3 from = Projectiles.hand(p, 0.0).add(0, 0.05, 0);
        Vec3 aim = Projectiles.aimPoint(p, 90);
        Vec3 dir = aim.subtract(from);
        double len = dir.length();
        dir = dir.scale(1.0 / Math.max(len, 1e-3));
        BeamFx.show(p, from, dir, len, t);
        // gritty green sparks spitting off the beam
        for (int i = 0; i < 6; i++) {
            double d = 6 + p.getRandom().nextDouble() * Math.max(1, len - 6);
            Vec3 q = from.add(dir.scale(d));
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, q.x, q.y, q.z, 1, 0.9, 0.9, 0.9, 0.2);
        }
        if (b[0] % 5 == 1)   // the Scorch Beam pours out of a magic circle at his hand
            ethan.warmachines.entity.Ordnance.spawnFx(l, ethan.warmachines.entity.Ordnance.DOOM_CIRCLE, from, 1.15f, 7, p.getYRot(), p.getXRot());
        l.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, aim.x, aim.y, aim.z, 8, 1.2, 1.2, 1.2, 0.3);
        if (b[0] % 3 == 1) {
            // burn what the beam touches
            Vec3 end = aim;
            var box = new net.minecraft.world.phys.AABB(from, end).inflate(1.2);
            var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(l, p, from, end, box,
                    e -> !e.isSpectator() && e.isPickable() && e != p && e != p.getRootVehicle(), 0.8f);
            if (hit != null && hit.getEntity() instanceof LivingEntity le) {
                le.damageCooldownTime = 0;
                Shooting.SHOOTING = true;
                try { le.hurtServer(l, l.damageSources().playerAttack(p), 14f); } finally { Shooting.SHOOTING = false; }
            }
            Shooting.blast(l, p, aim, b[0] % 20 == 1 ? 12f : 5.5f, true);
        }
        if (b[0] % 10 == 1) {
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.0f, 1.4f);
        }
    }

    /** Dying ends the doom power so the armour is not dropped; the mask comes back with the kit. */
    public static void onDeath(ServerPlayer p) {
        if (isDoom(p)) deactivate(p, false);
    }
}
