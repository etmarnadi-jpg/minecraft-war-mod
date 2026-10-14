package ethan.warmachines;

import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.Tank;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Players walking inside a big tank (SPEC-04B). The server keeps who is inside which tank; the player's own game carries
 * him with the tank (client/InsideTank) and the server follows. Inside: no damage (bullets, arrows, blows, blasts, falls),
 * Regeneration about 1 HP a second (3 in the medical corner, where the medic works on him), never hungry, fire put out,
 * and the ammunition rack fills every magazine. While inside the player moves without block collision
 * (PlayerInsideMixin): the tank's own walls, floor and furniture hold him instead.
 */
public final class Inside {
    private Inside() {}

    private static final class Rec {
        int tank;
        double lx, ly, lz;
        double wx, wy, wz;
        int still, far, lastMirror, rackAt = -100;
        boolean atRack;
    }

    private static final Map<UUID, Rec> IN = new HashMap<>();
    /** Client: true if the local player walks inside a big tank (set by client/InsideTank). */
    public static Predicate<Player> clientInside = p -> false;

    // self-test counters
    public static int entered, left, damageBlocked, healed, resupplied, mirrored, outsideFixes;

    /** True if this player walks inside a big tank (either side). */
    public static boolean isInside(Player p) {
        if (p.level().isClientSide()) return clientInside.test(p);
        return IN.containsKey(p.getUUID());
    }

    /** The big tank this player walks in (server), or null. */
    public static BigTank serverTank(Entity e) {
        if (!(e instanceof ServerPlayer p)) return null;
        Rec r = IN.get(p.getUUID());
        if (r == null) return null;
        return p.level().getEntity(r.tank) instanceof BigTank bt ? bt : null;
    }

    /** Server: the player now walks inside the tank, standing at mesh point (x, y, z). */
    public static void enter(ServerPlayer p, BigTank t, double x, double y, double z) {
        Rec r = IN.get(p.getUUID());
        if (r == null) { r = new Rec(); IN.put(p.getUUID(), r); entered++; }
        r.tank = t.getId();
        r.lx = x; r.ly = y; r.lz = z;
        r.wx = p.getX(); r.wy = p.getY(); r.wz = p.getZ();
        r.still = 0; r.far = 0;
        p.resetFallDistance();
        p.noPhysics = true;
        ServerPlayNetworking.send(p, new InsideTankPayload(t.getId(), (float) x, (float) y, (float) z));
    }

    /** Server: the player is out (walked out, sat down, the tank is gone). */
    public static void leave(ServerPlayer p, boolean tell) {
        if (IN.remove(p.getUUID()) == null) return;
        left++;
        p.resetFallDistance();
        p.noPhysics = p.isSpectator();
        ServerPlayNetworking.send(p, new InsideTankPayload(-1, 0f, 0f, 0f));
    }

    /** How many players walk inside this tank. */
    public static int countIn(BigTank t) {
        int n = 0;
        for (Rec r : IN.values()) if (r.tank == t.getId()) n++;
        return n;
    }

    /** The players walking inside this tank (a new list). */
    public static List<ServerPlayer> playersIn(BigTank t) {
        List<ServerPlayer> out = new ArrayList<>();
        if (!(t.level() instanceof ServerLevel sl)) return out;
        for (ServerPlayer p : sl.players()) {
            Rec r = IN.get(p.getUUID());
            if (r != null && r.tank == t.getId()) out.add(p);
        }
        return out;
    }

    /** Someone inside stands in the back of the bay (he wants the ramp down to walk out). */
    public static boolean wantsRamp(BigTank t) {
        for (Rec r : IN.values()) if (r.tank == t.getId() && r.lz > 6.5 && r.ly < BigTank.DECK_Y - 0.5) return true;
        return false;
    }

    /** Where this player stands inside (mesh), or null. */
    public static double[] local(Player p) {
        Rec r = IN.get(p.getUUID());
        return r == null ? null : new double[]{r.lx, r.ly, r.lz};
    }

    /** Server: a message from the player's game about the bay (TankBayPayload). */
    public static void handle(ServerPlayer p, TankBayPayload msg) {
        Entity e = p.level().getEntity(msg.tank());
        if (!(e instanceof BigTank t) || !t.isAlive()) return;
        switch (msg.action()) {
            case TankBayPayload.ENTER -> {
                if (p.getVehicle() != null || IN.containsKey(p.getUUID()) || p.distanceToSqr(t) > 30 * 30) return;
                Vec3 m = t.worldToMesh(p.position());
                // he walked up the lowered ramp into the bay (a little slack for the network)
                if (Math.abs(m.x) < BigTank.BAY_X + 0.5 && m.z > BigTank.STAIR_Z1 && m.z < BigTank.RAMP_END_Z + 1.5 && m.y > -1.0 && m.y < 3.0)
                    enter(p, t, m.x, Math.max(m.y, 0), m.z);
            }
            case TankBayPayload.LEAVE -> {
                Rec r = IN.get(p.getUUID());
                if (r != null && r.tank == t.getId()) { leave(p, false); p.resetFallDistance(); }
            }
            case TankBayPayload.UNDOCK -> {
                if (p.getVehicle() instanceof Tank small && small.getVehicle() == t && small.getControllingPassenger() == p) t.launchTank(small);
            }
            case TankBayPayload.DRIVE_ORDER -> {
                if (serverTank(p) == t || p.getVehicle() == t) t.driveOrderFrom(p);
            }
            default -> {}
        }
    }

    /** Server, every tick: keep insiders safe, healed, fed and supplied; let them out if the tank is gone. */
    public static void tick(MinecraftServer server) {
        if (IN.isEmpty()) return;
        long t0 = System.nanoTime();
        for (Iterator<Map.Entry<UUID, Rec>> it = IN.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Rec r = en.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
            if (p == null) { it.remove(); continue; }
            Entity e = p.level().getEntity(r.tank);
            if (!(e instanceof BigTank t) || !t.isAlive() || t.isRemoved() || !p.isAlive() || p.isSpectator()) {
                it.remove();
                left++;
                p.noPhysics = p.isSpectator();
                ServerPlayNetworking.send(p, new InsideTankPayload(-1, 0f, 0f, 0f));
                if (p.isAlive() && e instanceof BigTank gone) {
                    Vec3 at = gone.outsideSpot(p);
                    if (at != null) p.teleportTo(at.x, at.y, at.z);
                }
                p.resetFallDistance();
                continue;
            }
            if (p.isPassenger()) {
                // he sat down (a seat, a docked small tank): riding now, not walking
                it.remove();
                left++;
                p.noPhysics = false;
                ServerPlayNetworking.send(p, new InsideTankPayload(-1, 0f, 0f, 0f));
                continue;
            }
            Vec3 m = t.worldToMesh(p.position());
            boolean moved = p.getX() != r.wx || p.getY() != r.wy || p.getZ() != r.wz;
            r.wx = p.getX(); r.wy = p.getY(); r.wz = p.getZ();
            boolean inVolume = Math.abs(m.x) < BigTank.HALF_X + 0.5 && m.z > BigTank.NOSE_Z - 0.5 && m.z < BigTank.RAMP_END_Z + 0.8
                    && m.y > -1.2 && m.y < BigTank.CEIL_Y + 0.5;
            if (inVolume) {
                r.far = 0;
                if (moved) { r.lx = m.x; r.ly = m.y; r.lz = m.z; r.still = 0; }
                else r.still++;
            } else if (++r.far > 10) {
                // well outside for half a second (he walked out and his game did not say so): out
                it.remove();
                left++;
                p.noPhysics = false;
                p.resetFallDistance();
                ServerPlayNetworking.send(p, new InsideTankPayload(-1, 0f, 0f, 0f));
                continue;
            }
            // his game carries him; if it has not moved him for a second while the tank drives (his game lost the tank),
            // the server carries him (no more than every second) so he never ends up behind it
            Vec3 tv = t.getDeltaMovement();
            if (r.still >= 20 && tv.horizontalDistanceSqr() > 0.0004 && p.tickCount - r.lastMirror >= 20) {
                Vec3 w = t.meshToWorld(r.lx, r.ly, r.lz);
                p.teleportTo(w.x, w.y, w.z);
                r.wx = p.getX(); r.wy = p.getY(); r.wz = p.getZ();
                r.lastMirror = p.tickCount;
                mirrored++;
            }
            p.resetFallDistance();
            p.noPhysics = true;
            // fire out, never hungry
            if (p.isOnFire()) p.clearFire();
            if (p.getFoodData().getFoodLevel() < 18) p.getFoodData().setFoodLevel(18);
            // regeneration: 1 HP a second; in the medical corner 3 (the medic works on him)
            double dm = Math.hypot(r.lx - BigTank.MED_X, r.lz - BigTank.MED_Z);
            boolean med = dm < BigTank.MED_R && Math.abs(r.ly - BigTank.DECK_Y) < 0.6;
            boolean hurt = p.getHealth() < p.getMaxHealth();
            t.setMedicBusy(med && hurt && t.occupant(BigTank.MEDIC) != null);
            int every = med ? 7 : 20;
            if (hurt && p.tickCount % every == 0) { p.heal(1f); healed++; }
            // the ammunition rack: standing next to it fills every magazine
            boolean rack = Math.hypot(r.lx - BigTank.RACK_X, r.lz - BigTank.RACK_Z) < BigTank.RACK_R && Math.abs(r.ly - BigTank.DECK_Y) < 0.6;
            if (rack && (!r.atRack || p.tickCount - r.rackAt > 40) && Weapons.needsAmmo(p)) {
                Weapons.refill(p);
                r.rackAt = p.tickCount;
                resupplied++;
                p.sendOverlayMessage(Component.literal("Resupplied"));
            }
            r.atRack = rack;
        }
        PerfStats.SERVER.add("bigtank-inside", t0);
    }

    /** Server: drops a player who left the game. */
    public static void forget(UUID id) { IN.remove(id); SHELTER.remove(id); }

    /** Players just put out of a wrecked tank: until this game time its blast cannot hurt them. */
    private static final Map<UUID, Long> SHELTER = new HashMap<>();

    public static void shelter(ServerPlayer p, int ticks) { SHELTER.put(p.getUUID(), p.level().getGameTime() + ticks); }

    /** True while a blast must not hurt this player (he was just put out of a wrecked tank). */
    public static boolean sheltered(Entity e) {
        if (!(e instanceof ServerPlayer p) || SHELTER.isEmpty()) return false;
        Long until = SHELTER.get(p.getUUID());
        if (until == null) return false;
        if (p.level().getGameTime() > until) { SHELTER.remove(p.getUUID()); return false; }
        return true;
    }
}
