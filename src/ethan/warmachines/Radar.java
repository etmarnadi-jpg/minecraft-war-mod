package ethan.warmachines;

import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.Machine;
import ethan.warmachines.entity.SiegeEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * War spec 09: the radar. Every 10 ticks each player who has the radar on (K) and a Command Radio in his hand or bag gets
 * the dots within 200 blocks of him ({@link RadarPayload}); the client draws the scope (RadarHud). Every 40 ticks the command
 * centre's 3 x 3 wall of maps (if phase 10 built it: {@link War#radarWall}) is painted with the same dots over the whole
 * battlefield.
 */
public final class Radar {
    private Radar() {}

    public static final double RANGE = 200;
    public static final int MAX_DOTS = 300, EVERY = 10, WALL_EVERY = 40;
    /** Dot classes. */
    public static final byte SOLDIER = 0, VEHICLE = 1, BIG_VEHICLE = 2, DEFENDER = 3, GOLEM = 4, ENGINE = 5, FLAG = 6, PLAYER = 7;
    /** Phase 11D: or'd into a dot's class when the unit is spotted (Tactics.revealed); the HUD rings it, the wall paints it orange. */
    public static final byte REVEALED = 0x10;
    /** Self-test: spotted dots in the last snapshot, and on the wall's last paint. */
    public static volatile int lastRevealed, wallRevealed;
    public static final String[] CLASS_NAMES = {"soldier", "vehicle", "big vehicle", "defender", "golem", "engine", "flag", "player"};

    private static final Set<UUID> ON = ConcurrentHashMap.newKeySet();
    /** Self-test: snapshots sent, the last one's class counts, when the last two were sent, map wall paints. */
    public static int sent, wallPaints, wallPixels;
    public static final int[] lastCounts = new int[8];
    public static volatile long lastSentAt = -1, prevSentAt = -1;
    public static volatile String wallStatus = "no radar wall (phase 10 builds it)";

    public static void toggle(ServerPlayer p, boolean on) {
        if (on) ON.add(p.getUUID()); else ON.remove(p.getUUID());
        System.out.println("[war] radar " + (on ? "on" : "off") + " for " + p.getName().getString());
    }

    public static boolean on(ServerPlayer p) { return ON.contains(p.getUUID()); }

    public static void forget(UUID id) { ON.remove(id); }

    /** The class of a unit on the radar, or -1 if it is not shown. */
    public static int classOf(Entity e) {
        if (!(e instanceof LivingEntity le) || !le.isAlive()) return -1;
        if (e.getVehicle() instanceof Machine) return -1;   // riders show as their machine
        Side.Team t = Side.of(e);
        if (t == Side.Team.MILITARY) {
            if (e instanceof net.minecraft.world.entity.player.Player) return PLAYER;
            if (e instanceof BigTank) return BIG_VEHICLE;
            if (e instanceof Machine || e instanceof SiegeEngine) return VEHICLE;
            return SOLDIER;
        }
        if (t == Side.Team.CITY) {
            if (e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager) return -1;
            if (e instanceof net.minecraft.world.entity.animal.golem.IronGolem) return GOLEM;
            if (e instanceof SiegeEngine) return ENGINE;
            return DEFENDER;
        }
        return -1;
    }

    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        if (now % EVERY == 0 && !ON.isEmpty()) {
            long t0 = System.nanoTime();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!ON.contains(p.getUUID()) || !Radio.has(p)) continue;
                byte[] dots = snapshot(p);
                if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, RadarPayload.TYPE))
                    net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new RadarPayload(dots));
                sent++;
                prevSentAt = lastSentAt;
                lastSentAt = now;
            }
            PerfStats.SERVER.add("radar", t0);
        }
        if (now % WALL_EVERY == 5 && War.radarWall() != null) {
            long t0 = System.nanoTime();
            paintWall(server.overworld());
            PerfStats.SERVER.add("radar-wall", t0);
        }
    }

    /** The dots around this player: class, x, z (127 = 200 blocks). */
    public static byte[] snapshot(ServerPlayer p) {
        ServerLevel l = (ServerLevel) p.level();
        List<byte[]> out = new ArrayList<>();
        java.util.Arrays.fill(lastCounts, 0);
        BlockPos flag = War.flag();
        if (flag != null) add(out, FLAG, flag.getX() + 0.5 - p.getX(), flag.getZ() + 0.5 - p.getZ());
        long now = l.getGameTime();
        lastRevealed = 0;
        for (Entity e : l.getEntities((Entity) null, new AABB(p.position(), p.position()).inflate(RANGE, 120, RANGE), e -> e != p)) {
            if (out.size() >= MAX_DOTS) break;
            int c = classOf(e);
            if (c < 0) continue;
            // phase 11D: a city unit a jet, a sniper or a flare has spotted is marked (the HUD rings it)
            boolean rev = (c == DEFENDER || c == GOLEM || c == ENGINE) && Tactics.revealed(e, now);
            if (rev) lastRevealed++;
            add(out, (byte) (c | (rev ? REVEALED : 0)), e.getX() - p.getX(), e.getZ() - p.getZ());
        }
        byte[] b = new byte[out.size() * 3];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, b, i * 3, 3);
        return b;
    }

    private static void add(List<byte[]> out, byte c, double dx, double dz) {
        if (dx * dx + dz * dz > RANGE * RANGE) return;
        out.add(new byte[]{c, (byte) Math.round(dx * 127 / RANGE), (byte) Math.round(dz * 127 / RANGE)});
        lastCounts[c & 0x0f]++;
    }

    // ------------------------------------------------------------------ the command centre's map wall
    private static final Map<Integer, byte[]> SHOWN = new ConcurrentHashMap<>();

    private static byte[] BG;

    private static byte col(MapColor c, int shade) { return (byte) (c.id * 4 + shade); }

    /** Paints the 3 x 3 maps: the battlefield (base and city, or 300 blocks round the first player) with every unit as a dot. */
    public static void paintWall(ServerLevel l) {
        BlockPos tl = War.radarWall();
        Direction facing = War.radarWallFacing();
        Direction right = facing.getCounterClockWise();
        List<ItemFrame> frames = new ArrayList<>();
        for (int row = 0; row < 3; row++)
            for (int c = 0; c < 3; c++) {
                BlockPos at = tl.relative(right, c).below(row);
                if (!l.hasChunkAt(at)) { wallStatus = "radar wall not loaded"; return; }
                List<ItemFrame> f = l.getEntitiesOfClass(ItemFrame.class, new AABB(at), fr -> MapItem.getSavedData(fr.getItem(), l) != null);
                if (f.isEmpty()) { wallStatus = "radar wall: frame " + (row * 3 + c + 1) + " has no map"; return; }
                frames.add(f.get(0));
            }
        // the area: between the base and the city, else round the first player
        Vec3 a = War.baseCentre() != null ? Vec3.atCenterOf(War.baseCentre()) : null, b = War.cityCentre() != null ? Vec3.atCenterOf(War.cityCentre()) : null;
        Vec3 centre;
        double half = 300;
        if (a != null && b != null) { centre = a.add(b).scale(0.5); half = Math.max(200, a.distanceTo(b) * 0.65); }
        else if (a != null || b != null) centre = a != null ? a : b;
        else if (!l.players().isEmpty()) centre = l.players().get(0).position();
        else { wallStatus = "radar wall: nothing to centre on"; return; }
        int W = 384;
        if (BG == null) {   // the scope's face is drawn once
            BG = new byte[W * W];
            byte bg = col(MapColor.COLOR_GREEN, 0), grid = col(MapColor.COLOR_GREEN, 1), ring = col(MapColor.COLOR_LIGHT_GREEN, 0);
            for (int y = 0; y < W; y++)
                for (int x = 0; x < W; x++) {
                    int dx = x - W / 2, dy = y - W / 2;
                    double r = Math.sqrt(dx * dx + dy * dy);
                    BG[y * W + x] = r % 64 < 1.0 ? ring : x % 32 == 0 || y % 32 == 0 ? grid : bg;
                }
        }
        byte[] img = BG.clone();
        double scale = W / (2 * half);
        long now = l.getGameTime();
        int rev = 0;
        for (Entity e : l.getEntities((Entity) null, new AABB(centre, centre).inflate(half, 160, half), e -> e instanceof LivingEntity)) {
            int c = classOf(e);
            if (c < 0) continue;
            int px = (int) ((e.getX() - centre.x) * scale) + W / 2, py = (int) ((e.getZ() - centre.z) * scale) + W / 2;
            byte color = switch (c) {
                case SOLDIER, VEHICLE, BIG_VEHICLE -> col(MapColor.COLOR_BLUE, 2);
                case PLAYER -> col(MapColor.SNOW, 2);
                default -> col(MapColor.COLOR_RED, 2);
            };
            int size = c == BIG_VEHICLE || c == GOLEM ? 3 : c == VEHICLE || c == ENGINE ? 2 : 1;
            // phase 11D: spotted by a jet, a sniper or a flare: an orange ring round the red dot
            if ((c == DEFENDER || c == GOLEM || c == ENGINE) && Tactics.revealed(e, now)) { dot(img, W, px, py, size + 1, col(MapColor.COLOR_ORANGE, 2)); rev++; }
            dot(img, W, px, py, size, color);
        }
        wallRevealed = rev;
        if (War.flag() != null)
            dot(img, W, (int) ((War.flag().getX() - centre.x) * scale) + W / 2, (int) ((War.flag().getZ() - centre.z) * scale) + W / 2, 3, col(MapColor.COLOR_YELLOW, 2));
        int changed = 0;
        for (int i = 0; i < 9; i++) {
            ItemFrame fr = frames.get(i);
            var data = MapItem.getSavedData(fr.getItem(), l);
            int ox = (i % 3) * 128, oy = (i / 3) * 128;
            for (int y = 0; y < 128; y++)
                for (int x = 0; x < 128; x++) {
                    byte v = img[(oy + y) * W + ox + x];
                    if (data.colors[x + y * 128] != v) { data.setColor(x, y, v); changed++; }
                }
        }
        wallPaints++;
        wallPixels = changed;
        wallStatus = "radar wall painted (" + changed + " pixels changed)";
    }

    private static void dot(byte[] img, int W, int px, int py, int r, byte c) {
        for (int y = py - r; y <= py + r; y++)
            for (int x = px - r; x <= px + r; x++)
                if (x >= 0 && y >= 0 && x < W && y < W) img[y * W + x] = c;
    }
}
