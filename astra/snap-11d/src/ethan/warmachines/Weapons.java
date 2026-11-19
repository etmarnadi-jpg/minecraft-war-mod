package ethan.warmachines;

import ethan.warmachines.entity.Tank;
import ethan.warmachines.item.GunItem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server side of firing: checks the shooter, fire rate and magazine, then shoots.
 * Spare ammo is infinite, but every gun has a magazine: when it runs empty the gun reloads by itself (even while the
 * use key is still held, firing starts again by itself when the reload ends). V reloads a part-empty magazine.
 * Switching away from the gun cancels its reload.
 */
public final class Weapons {
    private Weapons() {}

    /** One gun's magazine for one player. */
    public static final class Ammo {
        public int inMag;
        /** Game time the reload finishes, 0 = not reloading. */
        public long reloadDoneAt;
        public long reloadStartedAt;
        boolean clicked;
        public boolean reloading() { return reloadDoneAt > 0; }
    }

    private static final Map<UUID, Long> NEXT_SHOT = new ConcurrentHashMap<>();
    /** Game time of the last fire packet: the trigger counts as held for TRIGGER_GRACE ticks after it, so the fire rate
     *  is set by the server's ticks and not by when the client's packets happen to arrive. */
    private static final Map<UUID, Long> TRIGGER = new ConcurrentHashMap<>();
    private static final int TRIGGER_GRACE = 2;
    private static final Map<UUID, Map<Item, Ammo>> AMMO = new ConcurrentHashMap<>();
    /** What the player's ammo display last showed, so it is only sent again when it changes. */
    private static final Map<UUID, AmmoPayload> SHOWN = new ConcurrentHashMap<>();

    // counters the self-test reads
    public static int reloadsStarted, reloadsDone, reloadsCancelled, dryClicks;
    public static long lastReloadTicks, lastShotAt;

    /** A gun the player may fire with a magazine (the old rocket launcher is not one any more). */
    public static GunItem gunOf(ItemStack st) {
        return st.getItem() instanceof GunItem g && !(g instanceof ethan.warmachines.item.RocketLauncherItem) && g.magazine > 0 ? g : null;
    }

    /** The gun this player fires: the door (or ramp) machine gun in a helicopter gun seat, none for its pilot, else the gun in hand. */
    public static GunItem heldGun(ServerPlayer p) {
        if (p.getVehicle() instanceof ethan.warmachines.entity.GunMount h) {
            if (h.isGunSeat(p)) return ModItems.MACHINE_GUN;
            if (h.isDriverSeat(p)) return null;
        }
        return gunOf(p.getMainHandItem());
    }

    public static Ammo ammo(ServerPlayer p, GunItem gun) {
        return AMMO.computeIfAbsent(p.getUUID(), k -> new ConcurrentHashMap<>()).computeIfAbsent(gun, k -> {
            Ammo a = new Ammo();
            a.inMag = gun.magazine;
            return a;
        });
    }

    /** All magazines full again (join and respawn). */
    public static void refill(ServerPlayer p) {
        AMMO.remove(p.getUUID());
        SHOWN.remove(p.getUUID());
        NEXT_SHOT.remove(p.getUUID());
        TRIGGER.remove(p.getUUID());
    }

    /** True if any of this player's magazines is not full (SPEC-04B: the big tank's ammunition rack fills them). */
    public static boolean needsAmmo(ServerPlayer p) {
        Map<Item, Ammo> m = AMMO.get(p.getUUID());
        if (m == null) return false;
        for (var e : m.entrySet())
            if (e.getKey() instanceof GunItem g && (e.getValue().inMag < g.magazine || e.getValue().reloading())) return true;
        return false;
    }

    /** A fire packet (sent every tick the use key is held). */
    public static void handleFire(ServerPlayer p) {
        if (p.isSpectator() || !p.isAlive()) return;
        if (p.getVehicle() instanceof Tank tank && tank.firesCannon(p)) {
            tank.fireCannon(p);
            return;
        }
        if (p.getVehicle() instanceof ethan.warmachines.entity.FighterJet jet) {
            if (jet.getControllingPassenger() == p) jet.triggerHeld(p);   // the twin cannons; no hand guns from the cockpit
            return;
        }
        TRIGGER.put(p.getUUID(), p.level().getGameTime());
        tryFire(p);
    }

    /** Fires the gun in hand if it is ready and has a round. */
    private static void tryFire(ServerPlayer p) {
        if (p.isSpectator() || !p.isAlive() || (p.getVehicle() instanceof Tank tk && tk.firesCannon(p)) || p.getVehicle() instanceof ethan.warmachines.entity.FighterJet) return;
        GunItem gun = heldGun(p);
        if (gun == null) return;   // includes the old rocket launcher: rockets are only on tanks now
        long now = p.level().getGameTime();
        if (now < NEXT_SHOT.getOrDefault(p.getUUID(), 0L)) return;
        Ammo a = ammo(p, gun);
        if (a.reloading() || a.inMag <= 0) {
            if (!a.reloading()) startReload(p, gun, a);
            if (!a.clicked) {   // one dry click per reload, not one per tick
                a.clicked = true;
                dryClicks++;
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6f, 1.8f);
            }
            return;
        }
        NEXT_SHOT.put(p.getUUID(), now + gun.cooldownTicks);
        lastShotAt = now;
        a.inMag--;
        Vec3 look = p.getLookAngle(), from = p.getEyePosition();
        float damage = gun.damage;
        if (p.getVehicle() instanceof ethan.warmachines.entity.GunMount h) {
            Vec3[] g = h.playerGun(p);   // the pintle gun: from its muzzle toward his crosshair, inside its arc
            if (g != null) { from = g[0]; look = g[1]; }
            if (h.isGunSeat(p)) damage = ModItems.MOUNT_GUN_DAMAGE;
        }
        boolean sniper = gun == ModItems.SNIPER_RIFLE;   // war spec 08: x2 in the top fifth of the target, a thin white tracer
        if (sniper) { Shooting.headshotMult = 2f; Shooting.whiteTracer = true; }
        try {
            if (gun == ModItems.FLARE_GUN) Flares.fire(p);   // war spec 09: a flare straight up, not a bullet
            else Shooting.shoot(p, from, look, gun.range, gun.spreadDeg, damage, gun.blastPower,
                    gun.sound, gun.pitch, 1.4f, gun.flash);
        } finally {
            Shooting.headshotMult = 1f; Shooting.whiteTracer = false;
        }
        if (a.inMag <= 0) startReload(p, gun, a);   // empty: reloads by itself, no extra key press
        show(p);
    }

    /** The V key: reload the gun in hand if its magazine is not full. */
    public static void handleReload(ServerPlayer p) {
        if (p.isSpectator() || !p.isAlive()) return;
        if (Radio.holding(p)) { Radio.cycle(p); return; }   // war spec 09: V with the radio picks its next order
        GunItem gun = heldGun(p);
        if (gun == null) return;
        Ammo a = ammo(p, gun);
        if (a.reloading() || a.inMag >= gun.magazine) return;
        startReload(p, gun, a);
        show(p);
    }

    private static void startReload(ServerPlayer p, GunItem gun, Ammo a) {
        long now = p.level().getGameTime();
        a.reloadStartedAt = now;
        a.reloadDoneAt = now + gun.reloadTicks;
        a.clicked = false;
        reloadsStarted++;
        var l = p.level();
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.CROSSBOW_LOADING_MIDDLE, SoundSource.PLAYERS, 0.9f, 1.1f);
        Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(0.8)).add(0, -0.35, 0);
        l.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, at.x, at.y, at.z, 4, 0.08, 0.05, 0.08, 0.01);
    }

    /** Every server tick: finishes reloads, cancels a reload when the gun leaves the hand, keeps the ammo display right. */
    public static void tick(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Map<Item, Ammo> mine = AMMO.get(p.getUUID());
            GunItem held = heldGun(p);
            long now = p.level().getGameTime();
            if (mine != null) {
                for (Map.Entry<Item, Ammo> e : mine.entrySet()) {
                    Ammo a = e.getValue();
                    if (!a.reloading()) continue;
                    GunItem g = (GunItem) e.getKey();
                    if (e.getKey() != held) {          // switched away: the reload is cancelled
                        a.reloadDoneAt = 0;
                        reloadsCancelled++;
                    } else if (now >= a.reloadDoneAt) {
                        a.inMag = g.magazine;
                        a.reloadDoneAt = 0;
                        lastReloadTicks = now - a.reloadStartedAt;
                        reloadsDone++;
                        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.CROSSBOW_LOADING_END, SoundSource.PLAYERS, 0.9f, 1.2f);
                    }
                }
            }
            // an empty gun in the hand (for example after switching back to it) starts reloading by itself
            if (held != null && p.isAlive()) {
                Ammo a = ammo(p, held);
                if (a.inMag <= 0 && !a.reloading()) startReload(p, held, a);
            }
            // trigger still held: keep firing at the gun's own rate
            Long trig = TRIGGER.get(p.getUUID());
            if (held != null && trig != null && now - trig <= TRIGGER_GRACE) tryFire(p);
            show(p);
        }
    }

    /** Sends the ammo display (gun name, rounds, magazine, reloading) when it changed. */
    private static void show(ServerPlayer p) {
        GunItem held = heldGun(p);
        AmmoPayload now;
        if (held == null) now = AmmoPayload.NONE;
        else {
            Ammo a = ammo(p, held);
            now = new AmmoPayload(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held).toString(),
                    a.inMag, held.magazine, a.reloading());
        }
        if (now.equals(SHOWN.get(p.getUUID()))) return;
        SHOWN.put(p.getUUID(), now);
        if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, AmmoPayload.TYPE))
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, now);
    }

    public static void forget(UUID id) {
        TRIGGER.remove(id);
        AMMO.remove(id);
        SHOWN.remove(id);
        NEXT_SHOT.remove(id);
    }

    /** Removes n of an item from the player's inventory; false if there is not enough. */
    public static boolean take(ServerPlayer p, net.minecraft.world.item.Item item, int n) {
        var inv = p.getInventory();
        int have = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) have += s.getCount();
        }
        if (have < n) return false;
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) {
                int t = Math.min(n, s.getCount());
                s.shrink(t);
                n -= t;
            }
        }
        return true;
    }
}
