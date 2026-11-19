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
            l.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, p.getX(), p.getY() + 1, p.getZ(), 120, 1.2, 1.2, 1.2, 0.0);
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
                p.level().sendParticles(AURA, true, true, p.getX(), p.getY() + 1.0, p.getZ(), 4, 0.45, 0.8, 0.45, 0.0);
            }
        }
    }

    /** The aim point, the hands, then the launch. */
    private static void volley(ServerPlayer p) {
        Vec3 aim = Projectiles.aimPoint(p, 600);
        double[] sides = {-1, 1, 0};
        for (double s : sides) {
            Projectiles.launch(p, Projectiles.Kind.DOOM_BALL, Projectiles.hand(p, s), aim);
        }
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.5f, 0.7f);
    }

    private static void giant(ServerPlayer p) {
        Vec3 aim = Projectiles.aimPoint(p, 600);
        Vec3 from = p.getEyePosition().add(p.getLookAngle().scale(3.2)).add(0, -0.4, 0);
        Projectiles.launch(p, Projectiles.Kind.DOOM_GIANT, from, aim);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 2f, 0.5f);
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
                if (t < NEXT_ATTACK.getOrDefault(p.getUUID(), 0L)) return;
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
                Shooting.blast(l, p, at, 14f, true);
                Shockwaves.start(p, l, at, 26);
                l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, at.x, at.y + 0.5, at.z, 2, 1.0, 0.2, 1.0, 0.0);
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, at.x, at.y + 1, at.z, 160, 4.0, 1.0, 4.0, 0.0);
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
        l.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, aim.x, aim.y, aim.z, 12, 1.5, 1.5, 1.5, 0.0);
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
