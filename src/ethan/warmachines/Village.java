package ethan.warmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** A big village on flat land with plenty of iron golems, and the rule that hitting one makes them all come for you. */
public final class Village {
    private Village() {}

    private static final ArrayDeque<Runnable> TASKS = new ArrayDeque<>();
    private static final Map<UUID, Long> PROVOKED = new HashMap<>();
    /** What the self test and the log read. */
    public static String status = "idle";
    public static int golemCount, villagerCount;

    private static void log(String s) { System.out.println("[village] " + s); status = s; }

    /** Runs a command as the server and says in the log whether it worked (and why not). */
    private static int cmd(MinecraftServer server, ServerLevel level, String c) {
        try {
            int r = server.getCommands().getDispatcher().execute(c, server.createCommandSourceStack().withLevel(level).withSuppressedOutput());
            System.out.println("[village] command ok (" + r + "): " + c);
            return r;
        } catch (Exception e) {
            System.out.println("[village] command FAILED: " + c + " -> " + e.getMessage());
            return 0;
        }
    }

    private static int height(ServerLevel l, int x, int z) {
        return l.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, l, l.getChunkSource().randomState());
    }

    private static boolean plains(ServerLevel l, int x, int z) {
        var h = l.getUncachedNoiseBiome(x >> 2, 16, z >> 2);
        return h.is(net.minecraft.world.level.biome.Biomes.PLAINS) || h.is(net.minecraft.world.level.biome.Biomes.SUNFLOWER_PLAINS)
                || h.is(net.minecraft.world.level.biome.Biomes.MEADOW);
    }

    /** Score of a 160-by-160 patch centred here: how flat, dry and grassy it is (lower is better, under 12 is good). */
    private static double patch(ServerLevel l, int cx, int cz) {
        int lo = 999, hi = -999, pl = 0, n = 0;
        for (int dx = -80; dx <= 80; dx += 20) for (int dz = -80; dz <= 80; dz += 20) {
            int h = height(l, cx + dx, cz + dz);
            lo = Math.min(lo, h); hi = Math.max(hi, h);
            if (plains(l, cx + dx, cz + dz)) pl++;
            n++;
        }
        return (hi - lo) + (lo < 64 ? 100 : 0) + (n - pl) * 0.6;
    }

    private static void place(MinecraftServer server, ServerLevel level, int x, int h, int z, int tries) {
        if (cmd(server, level, "place structure minecraft:village_plains " + x + " " + h + " " + z) == 0 && tries > 0) {
            TASKS.addFirst(() -> place(server, level, x, h, z, tries - 1));
            for (int i = 0; i < 20; i++) TASKS.addFirst(() -> {});
        }
    }

    private static void wait(int ticks) { for (int i = 0; i < ticks; i++) TASKS.add(() -> {}); }

    /** How flat, dry and grassy a 120-by-120 patch is, centred here (lower is better; under 12 is very good). */
    private static double patch120(ServerLevel l, int cx, int cz) {
        int lo = 999, hi = -999, pl = 0, n = 0;
        for (int dx = -60; dx <= 60; dx += 15) for (int dz = -60; dz <= 60; dz += 15) {
            int h = height(l, cx + dx, cz + dz);
            lo = Math.min(lo, h); hi = Math.max(hi, h);
            if (plains(l, cx + dx, cz + dz)) pl++;
            n++;
        }
        return (hi - lo) + (lo < 64 ? 100 : 0) + (n - pl) * 0.6;
    }

    /**
     * Builds the village on the flattest natural land (the structure command builds at the natural ground height, so the land is
     * left alone). One small step per server tick so the game never stalls. Spawns the golems and moves the player in.
     */
    public static void start(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        UUID who = player.getUUID();
        ServerLevel level = server.overworld();
        TASKS.clear();
        status = "working";
        site = null;
        try { java.nio.file.Files.deleteIfExists(siteFile()); } catch (Exception ignored) {}
        // 1. score patches on a 150-block grid, 25 per tick
        final List<double[]> scored = new ArrayList<>();
        List<int[]> grid = new ArrayList<>();
        for (int gx = -2400; gx <= 2400; gx += 150) for (int gz = -2400; gz <= 2400; gz += 150) grid.add(new int[]{gx, gz});
        grid.sort((u, v) -> Integer.compare(Math.abs(u[0]) + Math.abs(u[1]), Math.abs(v[0]) + Math.abs(v[1])));
        for (int i = 0; i < grid.size(); i += 25) {
            final int from = i;
            TASKS.add(() -> { for (int k = from; k < Math.min(from + 25, grid.size()); k++) {
                int[] g = grid.get(k); scored.add(new double[]{g[0], g[1], patch120(level, g[0], g[1]) + (Math.abs(g[0]) + Math.abs(g[1])) * 0.002}); } });
        }
        final List<int[]> sites = new ArrayList<>();
        TASKS.add(() -> {
            scored.sort((u, v) -> Double.compare(u[2], v[2]));
            double[] first = scored.get(0);
            sites.add(new int[]{(int) first[0], (int) first[1]});
            for (double[] c : scored) {
                if (sites.size() >= 4) break;
                boolean ok = Math.abs(c[0] - first[0]) <= 450 && Math.abs(c[1] - first[1]) <= 450;
                for (int[] o : sites) if (Math.abs(o[0] - c[0]) < 140 && Math.abs(o[1] - c[1]) < 140) ok = false;
                if (ok) sites.add(new int[]{(int) c[0], (int) c[1]});
            }
            StringBuilder sb = new StringBuilder();
            for (int[] o : sites) sb.append(o[0]).append(",").append(o[1]).append(" ");
            log("sites " + sb + "(best flatness score " + String.format("%.1f", first[2]) + " of " + scored.size() + " patches)");
        });
        wait(5);
        // 2. one village per site; ground is loaded first, structure retried until it takes
        for (int v = 0; v < 4; v++) {
            final int idx = v;
            TASKS.add(() -> {
                if (idx >= sites.size()) return;
                int vx = sites.get(idx)[0], vz = sites.get(idx)[1];
                cmd(server, level, "forceload add " + (vx - 110) + " " + (vz - 110) + " " + (vx + 110) + " " + (vz + 110));
            });
            wait(40);
            TASKS.add(() -> { if (idx < sites.size()) place(server, level, sites.get(idx)[0], 70, sites.get(idx)[1], 5); });
            wait(30);
        }
        wait(60);
        // 3. the iron golems, next to the villagers
        TASKS.add(() -> {
            int mx = sites.get(0)[0], mz = sites.get(0)[1];
            AABB area = new AABB(mx - 700, level.getMinY(), mz - 700, mx + 700, level.getMaxY(), mz + 700);
            List<Villager> vs = level.getEntitiesOfClass(Villager.class, area);
            villagerCount = vs.size();
            Random r = new Random(7);
            int made = 0;
            for (int i = 0; i < 80 && made < 20; i++) {
                int x, z;
                if (!vs.isEmpty()) {
                    Villager v = vs.get(r.nextInt(vs.size()));
                    x = (int) v.getX() + r.nextInt(9) - 4; z = (int) v.getZ() + r.nextInt(9) - 4;
                } else { int[] st = sites.get(r.nextInt(sites.size())); x = st[0] + r.nextInt(100) - 50; z = st[1] + r.nextInt(100) - 50; }
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (!level.getBlockState(new BlockPos(x, y - 1, z)).isSolid()) continue;
                IronGolem g = EntityTypes.IRON_GOLEM.spawn(level, new BlockPos(x, y, z), EntitySpawnReason.COMMAND);
                if (g == null) continue;
                g.setPlayerCreated(false);
                g.setPersistenceRequired();
                made++;
            }
            golemCount = level.getEntitiesOfClass(IronGolem.class, area).size();
            log("villagers " + villagerCount + ", iron golems here " + golemCount + " (spawned " + made + ")");
        });
        // 4. spawn on a village street (dirt path) next to the middle of the first village, then move the player
        TASKS.add(() -> {
            int cx = sites.get(0)[0], cz = sites.get(0)[1];
            int bx = cx, bz = cz, bd = Integer.MAX_VALUE;
            BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
            for (int dx = -45; dx <= 45; dx++) for (int dz = -45; dz <= 45; dz++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + dx, cz + dz);
                if (level.getBlockState(q.set(cx + dx, y - 1, cz + dz)).is(net.minecraft.world.level.block.Blocks.DIRT_PATH) && dx * dx + dz * dz < bd) { bd = dx * dx + dz * dz; bx = cx + dx; bz = cz + dz; }
            }
            int sx = bx, sz = bz;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
            cmd(server, level, "setworldspawn " + sx + " " + y + " " + sz);
            ServerPlayer p = server.getPlayerList().getPlayer(who);
            if (p != null) {
                cmd(server, level, "spawnpoint " + p.getGameProfile().name() + " " + sx + " " + y + " " + sz);
                p.teleportTo(level, sx + 0.5, y + 1.0, sz + 0.5, java.util.Set.of(), p.getYRot(), p.getXRot(), true);
            }
            for (int[] o : sites) cmd(server, level, "forceload remove " + (o[0] - 110) + " " + (o[1] - 110) + " " + (o[0] + 110) + " " + (o[1] + 110));
            saveSite(-1000, sx, y, sz);
            log("DONE village at " + sx + "," + y + "," + sz + " (street found " + (bd != Integer.MAX_VALUE) + "), golems " + golemCount + ", villagers " + villagerCount + ", player moved " + (p != null));
        });
    }

    /** /villagecheck: writes what the village really looks like (heights, buildings, golems) to the log and the chat. */
    public static void check(ServerPlayer p) {
        ServerLevel l = p.level();
        int px = (int) p.getX(), pz = (int) p.getZ();
        StringBuilder col = new StringBuilder();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        String last = "";
        for (int y = (int) p.getY() + 6; y >= (int) p.getY() - 12; y--) {
            String n = l.getBlockState(q.set(px, y, pz)).getBlock().getDescriptionId().replace("block.minecraft.", "");
            if (!n.equals(last)) { col.append(y).append(":").append(n).append(" "); last = n; }
        }
        int lo = 999, hi = -999, built = 0, n = 0;
        java.util.Map<String, Integer> kinds = new java.util.TreeMap<>();
        for (int dx = -190; dx <= 190; dx += 10) for (int dz = -190; dz <= 190; dz += 10) {
            int x = px + dx, z = pz + dz;
            if (!l.hasChunk(x >> 4, z >> 4)) continue;
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            lo = Math.min(lo, y); hi = Math.max(hi, y); n++;
            String b = l.getBlockState(q.set(x, y - 1, z)).getBlock().getDescriptionId().replace("block.minecraft.", "");
            kinds.merge(b, 1, Integer::sum);
        }
        AABB box = new AABB(px - 250, l.getMinY(), pz - 250, px + 250, l.getMaxY(), pz + 250);
        String msg = "player " + px + "," + (int) p.getY() + "," + pz + " | column " + col + "| surface heights " + lo + ".." + hi + " over " + n + " samples | top blocks " + kinds
                + " | villagers " + l.getEntitiesOfClass(Villager.class, box).size() + " golems " + l.getEntitiesOfClass(IronGolem.class, box).size();
        System.out.println("[village] CHECK " + msg);
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(msg));
    }

    /** After joining (and only if no village is being built) write the /villagecheck report to the log once. */
    public static void checkLater(ServerPlayer p) {
        if (!TASKS.isEmpty()) return;
        UUID who = p.getUUID();
        MinecraftServer server = p.level().getServer();
        for (int i = 0; i < 300; i++) TASKS.add(() -> {});
        TASKS.add(() -> { ServerPlayer q = server.getPlayerList().getPlayer(who); if (q != null) check(q); });
    }

    /** Called when a player hits an iron golem: every golem nearby comes for that player for a couple of minutes. */
    public static void provoke(ServerPlayer p) {
        PROVOKED.put(p.getUUID(), p.level().getGameTime() + 20 * 120L);
    }

    /** {lowest safe y, spawn x, y, z} of the finished village, kept in the game folder so a restart remembers it. */
    private static int[] site;
    private static java.nio.file.Path siteFile() { return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("warvillage.site"); }
    private static void saveSite(int floor, int x, int y, int z) {
        site = new int[]{floor, x, y, z};
        try { java.nio.file.Files.writeString(siteFile(), floor + " " + x + " " + y + " " + z); } catch (Exception ignored) {}
    }

    /** Anyone who drops through the ground (or out of the world) goes back to the village spawn. */
    private static void rescue(MinecraftServer server) {
        if (site == null) {
            try { String[] a = java.nio.file.Files.readString(siteFile()).trim().split(" "); site = new int[]{Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])}; }
            catch (Exception e) { return; }
        }
        ServerLevel l = server.overworld();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() != l || p.isSpectator() || p.getAbilities().flying) continue;
            boolean nearVillage = Math.abs(p.getX() - site[1]) < 400 && Math.abs(p.getZ() - site[3]) < 400;
            // phase 11F (Astra C #8): only someone really falling (off the ground, 6+ blocks of fall), or already below the
            // world's floor; a player standing deep in a mine or a cave under the village stays where he is
            boolean falling = !p.onGround() && p.fallDistance > 6 && p.getVehicle() == null;
            if (p.getY() < l.getMinY() || falling && ((nearVillage && p.getY() < site[0]) || p.getY() < l.getMinY() + 4)) {
                p.teleportTo(l, site[1] + 0.5, site[2] + 1.0, site[3] + 0.5, java.util.Set.of(), p.getYRot(), p.getXRot(), true);
                p.resetFallDistance();
                System.out.println("[village] rescued " + p.getGameProfile().name() + " from falling");
            }
        }
    }

    public static void tick(MinecraftServer server) {
        Runnable t = TASKS.poll();
        if (t != null) t.run();
        long now = server.overworld().getGameTime();
        if (now % 10 == 5 && TASKS.isEmpty()) rescue(server);
        if (PROVOKED.isEmpty() || now % 10 != 0) return;
        for (var it = new ArrayList<>(PROVOKED.entrySet()).iterator(); it.hasNext(); ) {
            var en = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
            if (p == null || now > en.getValue() || !p.isAlive()) { PROVOKED.remove(en.getKey()); continue; }
            ServerLevel l = p.level();
            for (IronGolem g : l.getEntitiesOfClass(IronGolem.class, p.getBoundingBox().inflate(128, 64, 128))) {
                if (g.getTarget() != p) g.setTarget(p);
                g.setPersistentAngerTarget(EntityReference.of(p));
                g.setPersistentAngerEndTime(now + 20 * 120L);
            }
        }
    }
}
