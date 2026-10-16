package ethan.warmachines;

import ethan.warmachines.entity.*;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BooleanSupplier;

/**
 * War phase 10 (SPEC-10): builds the villagers' city Stonehaven and the army's base Fort Iron, block by block, out of
 * {@link CityBuilder} and {@link BaseBuilder}. One budgeted queue drained every server tick (R33: at most about 3000 blocks
 * or 14 ms of work a tick, flags 2|16, connections of fences, panes, bars, walls and stairs fixed in a pass at the end);
 * only the ground being built is force-loaded, in stages, and released when done. Started by the marker file
 * {@code warbuild.once} (consumed on joining), or {@code /warbuild [city|base|both]}. {@code /warcheck} reports what is
 * there. Writes {@code warwar.sites} (read by {@link War#loadSites}). The command centre's red and blue buttons launch and
 * call off the war; its status sign shows PEACE or WAR. Log lines "[war] ...", the last one "[war] DONE".
 */
public final class WarBuild {
    private WarBuild() {}

    // ------------------------------------------------------------------ state the self test reads
    public static volatile String status = "idle";
    public static volatile boolean running, done;
    public static volatile long startedMs, finishedMs;
    public static int blocksSet, blocksSame, lightsPlaced, shapesFixed;
    public static double maxWorkMs, maxGapMs;
    public static int stalls, longTicks, over25;
    /** What was spawned, by name (the counts the build made). */
    public static final Map<String, Integer> BUILT = new TreeMap<>();
    /** The last /warcheck, by name. */
    public static final Map<String, Object> CHECK = new LinkedHashMap<>();
    public static volatile boolean checkDone;
    /** Plain-text summary of the last check (log and chat). */
    public static final List<String> CHECK_LINES = new ArrayList<>();

    private static MinecraftServer server;
    private static ServerLevel level;
    static ServerLevel level() { return level; }

    // ------------------------------------------------------------------ the queue
    private static long[] P = new long[1 << 15];
    private static Object[] W = new Object[1 << 15];
    private static int n, at;
    private static final ArrayDeque<Runnable> JOBS = new ArrayDeque<>();
    private static final List<Runnable> INSERT = new ArrayList<>();
    private static boolean inJob, hold;
    private static final LongArrayList SHAPES = new LongArrayList();
    private static final BlockPos.MutableBlockPos MP = new BlockPos.MutableBlockPos();
    private static long lastTickNs;
    public static final int BUDGET = 3000;
    public static final double BUDGET_MS = 14;

    static void put(BlockPos p, BlockState s) { add(p.asLong(), s); }
    static void later(Runnable r) { add(0L, r); }
    private static void add(long p, Object w) {
        if (n == P.length) { P = Arrays.copyOf(P, n * 2); W = Arrays.copyOf(W, n * 2); }
        P[n] = p; W[n] = w; n++;
    }

    /** A step of the build, run when the queue reaches it (steps it adds run right after it, in order). */
    static void job(Runnable r) { if (inJob) INSERT.add(r); else JOBS.add(r); }

    /** Waits (one check a tick) until cond is true, at most `ticks`; says in the log if it gave up. */
    static void waitUntil(String what, int ticks, BooleanSupplier cond) {
        int[] left = {ticks};
        Runnable[] self = new Runnable[1];
        self[0] = () -> {
            if (cond.getAsBoolean()) return;
            if (left[0]-- <= 0) { log("gave up waiting for " + what + " after " + ticks + " ticks (going on)"); return; }
            INSERT.add(self[0]);
            hold = true;
        };
        job(self[0]);
    }
    static void pause(int ticks) { int[] k = {ticks}; waitUntil("a pause", ticks + 5, () -> k[0]-- <= 0); }

    static void log(String s) { System.out.println("[war] " + s); }
    private static void say(String s) { log(s); status = s; }

    private static boolean shaped(BlockState s) {
        Block b = s.getBlock();
        return b instanceof CrossCollisionBlock || b instanceof WallBlock || b instanceof StairBlock || b instanceof FenceGateBlock;
    }

    private static int slowLogged;
    /** Logs a single step or job of the build that took over 20 ms (the first 40). */
    private static void slow(long t0, String what) {
        double ms = (System.nanoTime() - t0) / 1e6;
        if (ms > 20 && slowLogged++ < 40) log("slow " + what + ": " + String.format(Locale.ROOT, "%.1f", ms) + " ms (" + status + ")");
    }

    public static void tick(MinecraftServer srv) {
        long t0 = System.nanoTime();
        if (running && lastTickNs != 0) {
            double gap = (t0 - lastTickNs) / 1e6;
            if (gap > maxGapMs) maxGapMs = gap;
            if (gap > 2000) { stalls++; log("the server stalled " + (int) gap + " ms between ticks"); }
            if (gap > 100) longTicks++;
        }
        lastTickNs = running ? t0 : 0;
        if (srv.overworld().getGameTime() % 40 == 7) statusSign(srv);
        if (!running && JOBS.isEmpty() && at >= n) return;
        server = srv;
        if (level == null) level = srv.overworld();
        int work = 0;
        hold = false;
        try {
            while (true) {
                if (at < n) {
                    Object w = W[at];
                    long p = P[at];
                    W[at] = null;
                    at++;
                    if (w instanceof BlockState s) {
                        MP.set(p);
                        if (level.getBlockState(MP) != s) {
                            level.setBlock(MP, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                            blocksSet++; work += 4;
                            if (shaped(s)) SHAPES.add(p);
                        } else { blocksSame++; work++; }
                    } else if (w instanceof Runnable r) {
                        long r0 = System.nanoTime();
                        try { r.run(); } catch (RuntimeException e) { log("a build step failed: " + e); e.printStackTrace(); }
                        slow(r0, "step");
                        work += 60;
                    }
                    if (work >= BUDGET * 4 || (((work & 63) < 4 || w instanceof Runnable) && (System.nanoTime() - t0) / 1e6 > BUDGET_MS)) break;
                    continue;
                }
                n = 0; at = 0;
                if (hold) break;
                Runnable j = JOBS.poll();
                if (j == null) break;
                inJob = true;
                long j0 = System.nanoTime();
                try { j.run(); } catch (RuntimeException e) { log("a build job failed: " + e); e.printStackTrace(); }
                finally {
                    slow(j0, "job");
                    inJob = false;
                    for (int i = INSERT.size() - 1; i >= 0; i--) JOBS.addFirst(INSERT.get(i));
                    INSERT.clear();
                }
                if ((System.nanoTime() - t0) / 1e6 > BUDGET_MS) break;
            }
        } catch (RuntimeException e) {
            log("the build stopped on an error: " + e);
            e.printStackTrace();
            JOBS.clear(); n = 0; at = 0; running = false; status = "FAILED: " + e;
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        if (ms > maxWorkMs && running) maxWorkMs = ms;
        if (ms > 25 && running) { over25++; if (over25 <= 20) log("a building tick took " + String.format(Locale.ROOT, "%.1f", ms) + " ms (" + status + ")"); }
        PerfStats.SERVER.add("warbuild", t0);
    }

    // ------------------------------------------------------------------ commands run as the server
    static int cmd(String c) {
        try {
            int r = server.getCommands().getDispatcher().execute(c, server.createCommandSourceStack().withLevel(level).withSuppressedOutput());
            log("command ok (" + r + "): " + c);
            return r;
        } catch (Exception e) {
            log("command FAILED: " + c + " -> " + e.getMessage());
            return 0;
        }
    }

    /** Force-loads the block rectangle (in pieces of at most 240 chunks), retrying a refused command; remembers it. */
    private static final List<int[]> FORCED = new ArrayList<>();
    static void forceload(int x1, int z1, int x2, int z2) {
        // The chunk source's forced flag, as /forceload sets it, but without /forceload's load-it-now (ServerLevel.setChunkForced
        // calls getChunk, which generates the chunk on the server thread: about 20 ms a chunk, a 5 s stall for the city).
        // The chunks then come in on the worker threads; loadArea waits for them.
        int ax = Math.min(x1, x2) >> 4, bx = Math.max(x1, x2) >> 4, az = Math.min(z1, z2) >> 4, bz = Math.max(z1, z2) >> 4;
        int k = 0;
        for (int cx = ax; cx <= bx; cx++) for (int cz = az; cz <= bz; cz++) if (level.getChunkSource().updateChunkForced(new ChunkPos(cx, cz), true)) k++;
        FORCED.add(new int[]{ax, az, bx, bz});
        log("held " + k + " chunks loaded (" + (bx - ax + 1) * (bz - az + 1) + " asked, chunks " + ax + "," + az + " to " + bx + "," + bz + ")");
    }
    static void releaseAll() {
        int k = 0;
        for (int[] r : FORCED) for (int cx = r[0]; cx <= r[2]; cx++) for (int cz = r[1]; cz <= r[3]; cz++) if (level.getChunkSource().updateChunkForced(new ChunkPos(cx, cz), false)) k++;
        if (!FORCED.isEmpty()) log("let go of " + k + " held chunks");
        FORCED.clear();
    }
    /** releaseAll in steps of 16 chunks (letting go of the city's 300 at once took 33 ms in one tick). */
    static void releaseInSteps() {
        List<ChunkPos> all = new ArrayList<>();
        for (int[] r : FORCED) for (int cx = r[0]; cx <= r[2]; cx++) for (int cz = r[1]; cz <= r[3]; cz++) all.add(new ChunkPos(cx, cz));
        FORCED.clear();
        int[] k = {0};
        for (int i = 0; i < all.size(); i += 16) {
            List<ChunkPos> part = all.subList(i, Math.min(all.size(), i + 16));
            later(() -> { for (ChunkPos c : part) if (level.getChunkSource().updateChunkForced(c, false)) k[0]++; });
        }
        if (!all.isEmpty()) later(() -> log("let go of " + k[0] + " held chunks"));
    }
    static boolean loaded(int x1, int z1, int x2, int z2) {
        for (int cx = Math.min(x1, x2) >> 4; cx <= Math.max(x1, x2) >> 4; cx++)
            for (int cz = Math.min(z1, z2) >> 4; cz <= Math.max(z1, z2) >> 4; cz++) if (level.getChunkSource().getChunkNow(cx, cz) == null) return false;
        return true;
    }
    static int loadedShare(int x1, int z1, int x2, int z2) {
        int all = 0, in = 0;
        for (int cx = Math.min(x1, x2) >> 4; cx <= Math.max(x1, x2) >> 4; cx++)
            for (int cz = Math.min(z1, z2) >> 4; cz <= Math.max(z1, z2) >> 4; cz++) { all++; if (level.getChunkSource().getChunkNow(cx, cz) != null) in++; }
        return all == 0 ? 100 : in * 100 / all;
    }
    /** Force-loads the rectangle and waits until every chunk of it is in. */
    static void loadArea(String what, int x1, int z1, int x2, int z2) {
        job(() -> { say("loading the ground for " + what); forceload(x1, z1, x2, z2); });
        int[] last = {-1};
        waitUntil(what + " ground loaded", 20 * 300, () -> {
            int s = loadedShare(x1, z1, x2, z2);
            if (s / 10 != last[0] / 10) { last[0] = s; log(what + ": ground " + s + "% loaded"); }
            return s >= 100;
        });
        pause(20);
    }

    // ------------------------------------------------------------------ the ground
    static int height(int x, int z) {
        return level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
    }
    static boolean grassy(int x, int z) {
        var h = level.getUncachedNoiseBiome(x >> 2, 16, z >> 2);
        return h.is(net.minecraft.world.level.biome.Biomes.PLAINS) || h.is(net.minecraft.world.level.biome.Biomes.SUNFLOWER_PLAINS)
                || h.is(net.minecraft.world.level.biome.Biomes.MEADOW) || h.is(net.minecraft.world.level.biome.Biomes.SAVANNA)
                || h.is(net.minecraft.world.level.biome.Biomes.FOREST) || h.is(net.minecraft.world.level.biome.Biomes.BIRCH_FOREST)
                || h.is(net.minecraft.world.level.biome.Biomes.CHERRY_GROVE);
    }
    static boolean wet(int x, int z) {
        var h = level.getUncachedNoiseBiome(x >> 2, 16, z >> 2);
        return h.is(BiomeTagsHolder.OCEAN) || h.is(BiomeTagsHolder.RIVER) || h.is(net.minecraft.world.level.biome.Biomes.SWAMP)
                || h.is(net.minecraft.world.level.biome.Biomes.MANGROVE_SWAMP) || h.is(BiomeTagsHolder.BEACH);
    }
    private static final class BiomeTagsHolder {
        static final net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> OCEAN = net.minecraft.tags.BiomeTags.IS_OCEAN, RIVER = net.minecraft.tags.BiomeTags.IS_RIVER, BEACH = net.minecraft.tags.BiomeTags.IS_BEACH;
    }

    /** {score, median height} of a patch: half-sizes hx, hz (world axes), sampled every step blocks. Lower is better. */
    static double[] score(int cx, int cz, int hx, int hz, int step) {
        PatchScore ps = new PatchScore(cx, cz, hx, hz, step);
        ps.run(Long.MAX_VALUE);
        return ps.result();
    }

    /** A patch's score worked out a few samples at a time (each sample asks the world generator: about 0.1-0.3 ms). */
    static final class PatchScore {
        final int cx, cz, hx, hz, step;
        final List<Integer> hs = new ArrayList<>();
        int bad, wetN, dx, dz;
        PatchScore(int cx, int cz, int hx, int hz, int step) { this.cx = cx; this.cz = cz; this.hx = hx; this.hz = hz; this.step = step; dx = -hx; dz = -hz; }
        /** Samples until the deadline (System.nanoTime); true when every sample is in. */
        boolean run(long deadline) {
            while (dx <= hx) {
                if (System.nanoTime() > deadline) return false;
                int h = height(cx + dx, cz + dz);
                hs.add(h);
                if (!grassy(cx + dx, cz + dz)) bad++;
                if (h < 64 || wet(cx + dx, cz + dz)) wetN++;
                dz += step;
                if (dz > hz) { dz = -hz; dx += step; }
            }
            return true;
        }
        double[] result() {
            List<Integer> l = new ArrayList<>(hs);
            Collections.sort(l);
            int med = l.get(l.size() / 2), lo = l.get(0), hi = l.get(l.size() - 1);
            double s = (hi - lo) + bad * 0.4 + wetN * 40;
            if (hi - med > 12 || med - lo > 12) s += 300;
            return new double[]{s, med};
        }
    }

    /** Scores the patch over as many ticks as it needs (at most about 6 ms a tick), then hands the result on. */
    static void scoreSlowly(PatchScore ps, java.util.function.Consumer<double[]> then) {
        Runnable[] self = new Runnable[1];
        self[0] = () -> {
            if (ps.run(System.nanoTime() + 6_000_000L)) then.accept(ps.result());
            else { INSERT.add(self[0]); hold = true; }
        };
        job(self[0]);
    }

    static boolean ground(BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && s.isSolidRender()
                && !s.is(Blocks.PUMPKIN) && !s.is(Blocks.MELON) && !s.is(Blocks.BROWN_MUSHROOM_BLOCK) && !s.is(Blocks.RED_MUSHROOM_BLOCK)
                && !s.is(Blocks.MUSHROOM_STEM) && !s.is(Blocks.BEE_NEST);
    }
    static int groundTop(int x, int z) {
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        while (y > level.getMinY() + 1 && !ground(level.getBlockState(MP.set(x, y, z)))) y--;
        return y;
    }

    static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();

    /** One column cut or filled to have its top block at t (grass on dirt on stone), cave holes under it filled. */
    static void column(int x, int z, int t, boolean clearAbove) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        int g = groundTop(x, z);
        if (clearAbove) for (int y = top; y > t; y--) if (!level.getBlockState(MP.set(x, y, z)).isAir()) put(new BlockPos(x, y, z), AIR);
        put(new BlockPos(x, t, z), GRASS);
        for (int y = t - 1; y >= t - 3; y--) put(new BlockPos(x, y, z), DIRT);
        for (int y = t - 4; y > Math.max(level.getMinY() + 2, t - 60); y--) {
            BlockState s = level.getBlockState(MP.set(x, y, z));
            if (y <= g && ground(s)) break;
            put(new BlockPos(x, y, z), y >= g - 1 ? DIRT : STONE);
        }
    }

    /**
     * Levels the rectangle (world blocks) to floor f, blending to the natural ground over `margin` blocks around it.
     * Queued as strips of 4 rows.
     */
    static void level(String what, int x1, int z1, int x2, int z2, int f, int margin) {
        job(() -> say("levelling the ground for " + what + " at y " + f));
        for (int zs = z1 - margin; zs <= z2 + margin; zs += 4) {
            final int za = zs, zb = Math.min(z2 + margin, zs + 3);
            job(() -> {
                for (int z = za; z <= zb; z++) for (int x = x1 - margin; x <= x2 + margin; x++) {
                    int dx = Math.max(0, Math.max(x1 - x, x - x2)), dz = Math.max(0, Math.max(z1 - z, z - z2));
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d == 0) { column(x, z, f, true); continue; }
                    if (d > margin) continue;
                    int g = groundTop(x, z);
                    double s = d / margin; s = s * s * (3 - 2 * s);
                    int t = (int) Math.round(f + (g - f) * s);
                    if (t != g) column(x, z, t, t < g);
                }
            });
        }
    }

    /**
     * Hidden light blocks (level 15) on a lattice (every 4 blocks, and between, offset by 2) at every spot one can stand on
     * from y0 to y1 inside the rectangle, so every walkable block gets light 12 or more at night.
     */
    static void lights(String what, int x1, int z1, int x2, int z2, int y0, int y1) {
        BlockState L = Plot.light(15);
        job(() -> say("lighting " + what));
        for (int xs = x1; xs <= x2; xs += 4) {
            final int xa = xs, xb = Math.min(x2, xs + 3);
            job(() -> {
                for (int x = xa; x <= xb; x++) for (int z = z1; z <= z2; z++) {
                    boolean a = Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0, b = Math.floorMod(x, 4) == 2 && Math.floorMod(z, 4) == 2;
                    if (!a && !b) continue;
                    for (int y = y0; y <= y1; y++) {
                        BlockState s = level.getBlockState(MP.set(x, y, z));
                        if (!s.isAir()) continue;
                        BlockState below = level.getBlockState(MP.set(x, y - 1, z));
                        if (!below.isFaceSturdy(level, MP, Direction.UP) && !(below.getBlock() instanceof SlabBlock) && !(below.getBlock() instanceof StairBlock)) continue;
                        put(new BlockPos(x, y, z), L);
                        lightsPlaced++;
                    }
                }
            });
        }
    }

    /** Connects fences, panes, bars, walls and stairs to what is now next to them (placed without shape updates). */
    static void fixShapes() {
        job(() -> {
            say("joining fences, panes, walls and stairs (" + SHAPES.size() + ")");
            LongArrayList todo = new LongArrayList(SHAPES);
            SHAPES.clear();
            // a few hundred a tick, by the clock (a whole 2000 at once took 250 ms in quick run 2)
            int[] next = {0};
            Runnable[] self = new Runnable[1];
            self[0] = () -> {
                long t1 = System.nanoTime();
                while (next[0] < todo.size() && System.nanoTime() - t1 < 8_000_000L) {
                    for (int k = next[0], e = Math.min(todo.size(), next[0] + 50); k < e; k++) {
                        BlockPos p = BlockPos.of(todo.getLong(k));
                        if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) continue;   // never load a chunk for this
                        BlockState s = level.getBlockState(p);
                        BlockState u = Block.updateFromNeighbourShapes(s, level, p);
                        if (u != s) { put(p, u); shapesFixed++; }
                    }
                    next[0] = Math.min(todo.size(), next[0] + 50);
                }
                if (next[0] < todo.size()) { INSERT.add(self[0]); hold = true; }
            };
            job(self[0]);
        });
    }

    // ------------------------------------------------------------------ helpers for the builders
    static void writeSign(BlockPos p, DyeColor ink, boolean glow, String... lines) {
        if (!(level.getBlockEntity(p) instanceof SignBlockEntity be)) return;
        List<Component> l = new ArrayList<>();
        for (int i = 0; i < 4; i++) l.add(Component.literal(i < lines.length ? lines[i] : ""));
        SignText t = new SignText(l, l, ink, glow);
        be.setText(t, SignTextSlot.FRONT);
        be.setText(t, SignTextSlot.BACK);
        be.setWaxed(true);
        be.setChanged();
        level.sendBlockUpdated(p, level.getBlockState(p), level.getBlockState(p), 3);
    }

    @SuppressWarnings("unchecked")
    static void patterns(BlockPos p, DyeColor base, Object... layers) {
        if (!(level.getBlockEntity(p) instanceof BannerBlockEntity be) || layers.length == 0) return;
        HolderGetter<BannerPattern> g = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
        BannerPatternLayers.Builder b = new BannerPatternLayers.Builder();
        for (int i = 0; i + 1 < layers.length; i += 2)
            b.addIfRegistered(g, (net.minecraft.resources.ResourceKey<BannerPattern>) layers[i], (DyeColor) layers[i + 1]);
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BANNER.pick(base));
        stack.set(net.minecraft.core.component.DataComponents.BANNER_PATTERNS, b.build());
        be.applyComponentsFromItemStack(stack);
        be.setChanged();
        level.sendBlockUpdated(p, level.getBlockState(p), level.getBlockState(p), 3);
    }

    static void count(String what) { BUILT.merge(what, 1, Integer::sum); }
    static void count(String what, Object made) { if (made != null) count(what); else count(what + " (failed)"); }
    /** Makes a spawned mob stay (never despawns). */
    static <T extends Entity> T keep(T e) { if (e instanceof Mob m) m.setPersistenceRequired(); return e; }

    // ------------------------------------------------------------------ the places, saved for the war
    private static final Map<String, List<String>> SITES = new LinkedHashMap<>();
    static void site(String name, BlockPos p, String... extra) {
        String line = name + " " + p.getX() + " " + p.getY() + " " + p.getZ() + (extra.length > 0 ? " " + String.join(" ", extra) : "");
        SITES.computeIfAbsent(name, k -> new ArrayList<>()).add(line);
    }
    /** An enterable building's inside, for /warcheck: a box in the plot's frame, saved as a croom (city) or broom (base) line. */
    static void room(boolean base, String name, Plot p, int x1, int y1, int z1, int x2, int y2, int z2) {
        BlockPos a = p.pos(x1, y1, z1), b = p.pos(x2, y2, z2);
        site(base ? "broom" : "croom", new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
                "" + Math.max(a.getX(), b.getX()), "" + Math.max(a.getY(), b.getY()), "" + Math.max(a.getZ(), b.getZ()), name);
    }
    /** A spot for the self test's inside pictures: where the eye stands (feet block) and the block it looks at. */
    static void camera(boolean base, String name, Plot p, int x, int y, int z, int tx, int ty, int tz) {
        BlockPos t = p.pos(tx, ty, tz);
        site(base ? "bcamera" : "ccamera", p.pos(x, y, z), "" + t.getX(), "" + t.getY(), "" + t.getZ(), name);
    }
    /** Phase 11E: the open world's own folder (set at server start, null between worlds). The places file and the
     *  unfinished-build note live there, so each world keeps its own city and base (before, one file served every world
     *  of the installation, and a build in world B moved world A's city). */
    private static volatile Path worldDir;
    public static void setWorld(MinecraftServer srv) {
        worldDir = srv == null ? null : srv.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
    }
    public static Path worldDir() { return worldDir; }
    private static Path worldFile(String name) {
        Path d = worldDir;
        return (d != null ? d : net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()).resolve(name);
    }
    static Path runningFile() { return worldFile("warbuild.running"); }
    public static Path sitesFile() { return worldFile("warwar.sites"); }
    /** Self-test (phase 11E): what the start did with the old installation-wide file ("adopted", "kept out: ...", "none"). */
    public static volatile String legacySites = "none";

    /**
     * Phase 11E: the places file of the builds before 11E sat in the game folder, for every world. A world without its own
     * file takes that old file only if it is the world it was built in: the build set the world's spawn to the line
     * "spawn x y z", so the world spawn must be within 8 blocks of it. Any other world starts with no city and no base.
     * The old file is left where it is (copied, not moved).
     */
    public static void adoptOldSites(MinecraftServer srv) {
        try {
            Path mine = sitesFile(), old = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("warwar.sites");
            if (worldDir == null || Files.exists(mine) || !Files.exists(old) || mine.toAbsolutePath().normalize().equals(old.toAbsolutePath().normalize())) { legacySites = "none"; return; }
            BlockPos sp = null;
            for (String l : Files.readAllLines(old)) {
                String[] w = l.trim().split("\\s+");
                if (w.length >= 4 && w[0].equals("spawn")) try { sp = new BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3])); } catch (Exception ignored) {}
            }
            BlockPos ws = srv.overworld().getRespawnData().pos();
            if (sp != null && Math.abs(sp.getX() - ws.getX()) <= 8 && Math.abs(sp.getZ() - ws.getZ()) <= 8) {
                Files.copy(old, mine);
                legacySites = "adopted";
                log("this world was built before the places moved into the world folder: the old warwar.sites (spawn " + sp.toShortString() + ") is now this world's");
            } else {
                legacySites = "kept out: its spawn " + (sp == null ? "unknown" : sp.toShortString()) + ", this world's spawn " + ws.toShortString();
                log("the old warwar.sites in the game folder belongs to another world (" + legacySites + "): this world has no city or base yet");
            }
        } catch (Exception e) { legacySites = "error " + e; log("the old warwar.sites could not be checked: " + e); }
    }

    /** Phase 11E: forgets the last world's command centre (buttons, sign, spawn) and the militia's spots before the next world loads its own. */
    public static void clearSites() {
        red = blue = sign = null; spawn = null; cityCentre = baseCentre = null; cityRot = 0; lastSign = "";
        Militia.SPOTS.clear();
        Militia.setBarracks(null);
    }

    /**
     * Phase 11E: the world is closing. A build still running stops here (its queue would otherwise go on in the next world
     * opened, on this world's closed level), its held chunks are let go (they are saved with the world as forced), and its
     * note stays in this world's folder, so on the next join the player is told to /warbuild again.
     */
    public static void serverStopping(MinecraftServer srv) {
        if (running || !JOBS.isEmpty() || at < n) {
            log("the world is closing in the middle of a build: the build stops (/warbuild builds it again)");
            try { if (level != null) releaseAll(); } catch (Exception e) { log("the held chunks could not be let go: " + e); }
            running = false;
            status = "stopped: the world closed";
        }
        JOBS.clear(); INSERT.clear(); FORCED.clear();
        for (int i = 0; i < n; i++) W[i] = null;
        n = 0; at = 0;
        server = null; level = null;
        worldDir = null;
    }

    /** Writes warwar.sites: the lines of what was built now, plus the old lines of what was not rebuilt. */
    private static void saveSites(boolean city, boolean base) {
        List<String> out = new ArrayList<>();
        Set<String> cityKeys = Set.of("city", "citygate", "citypostern", "flag", "barracks", "militia", "cityfloor", "cityrot", "croom", "ccamera"),
                baseKeys = Set.of("base", "basegate", "radarwall", "helipad", "redbutton", "bluebutton", "statussign", "spawn", "basefloor", "baserot", "broom", "bcamera");
        try {
            if (Files.exists(sitesFile())) for (String l : Files.readAllLines(sitesFile())) {
                String k = l.trim().split("\\s+")[0];
                if (k.isEmpty() || k.startsWith("#") || k.equals("done")) continue;
                if (city && cityKeys.contains(k) || base && baseKeys.contains(k)) continue;
                out.add(l);
            }
        } catch (Exception ignored) {}
        for (List<String> ls : SITES.values()) out.addAll(ls);
        out.add("done " + System.currentTimeMillis() / 1000 + " 0 0");
        try { Files.write(sitesFile(), out); log("places written to warwar.sites (" + out.size() + " lines)"); }
        catch (Exception e) { log("warwar.sites could not be written: " + e); }
    }

    /** Lines of warwar.sites by name (empty if missing). */
    public static Map<String, List<String[]>> readSites() {
        Map<String, List<String[]>> m = new HashMap<>();
        try {
            if (Files.exists(sitesFile())) for (String l : Files.readAllLines(sitesFile())) {
                String[] w = l.trim().split("\\s+");
                if (w.length >= 4) m.computeIfAbsent(w[0], k -> new ArrayList<>()).add(w);
            }
        } catch (Exception ignored) {}
        return m;
    }
    static BlockPos sitePos(Map<String, List<String[]>> m, String k) {
        var l = m.get(k);
        if (l == null || l.isEmpty()) return null;
        String[] w = l.get(0);
        try { return new BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3])); } catch (Exception e) { return null; }
    }

    // ------------------------------------------------------------------ starting a build
    /** City: local half-size of the levelled square; base: local half-sizes. */
    public static final int CITY_HALF = 120, BASE_HX = 82, BASE_HZ = 108, MARGIN = 12;
    /** How far the base's centre is from the city's (along the road), and how far to the side (so the gates line up). */
    public static final int BASE_SIDE = 40;
    public static volatile BlockPos cityCentre, baseCentre, spawn;
    public static volatile int cityRot, cityFloor, baseFloor;

    public static boolean start(MinecraftServer srv, ServerPlayer who, String what) {
        if (running) { if (who != null) who.sendSystemMessage(Component.literal("Already building: " + status)); return false; }
        server = srv;
        level = srv.overworld();
        JOBS.clear(); n = 0; at = 0; SHAPES.clear(); SITES.clear(); BUILT.clear(); FORCED.clear();
        blocksSet = blocksSame = lightsPlaced = shapesFixed = stalls = longTicks = 0;
        maxWorkMs = maxGapMs = 0; over25 = 0; slowLogged = 0;
        running = true; done = false;
        startedMs = System.currentTimeMillis();
        UUID id = who == null ? null : who.getUUID();
        boolean city = !what.equals("base"), base = !what.equals("city");
        try { Files.writeString(runningFile(), what + " " + startedMs); } catch (Exception ignored) {}
        say("building " + (city && base ? "Stonehaven and Fort Iron" : city ? "Stonehaven" : "Fort Iron") + ": choosing the place");
        if (who != null) who.sendSystemMessage(Component.literal("Building " + (city && base ? "the city Stonehaven and the base Fort Iron" : city ? "the city Stonehaven" : "the base Fort Iron") + ". It takes a few minutes; the game keeps running."));
        // the old city place, if only the base is rebuilt (and the other way round)
        var old = readSites();
        BlockPos oldCity = sitePos(old, "city"), oldBase = sitePos(old, "base");
        int[] oldRot = {-1};
        try { if (old.containsKey("cityrot")) oldRot[0] = Integer.parseInt(old.get("cityrot").get(0)[1]); } catch (Exception ignored) {}
        int[] pick = new int[6];   // city x, z, floor, rot, base floor, ok
        if (!city && oldCity != null && oldRot[0] >= 0) {
            job(() -> {
                Plot cp = new Plot(oldCity.getX(), oldCity.getY(), oldCity.getZ(), oldRot[0]);
                int D = baseDistance(cp, 420);
                Plot bp = baseFrame(cp, D);
                scoreSlowly(new PatchScore(bp.ox, bp.oz, BASE_HX, BASE_HZ, 20), s -> {
                    pick[0] = oldCity.getX(); pick[1] = oldCity.getZ(); pick[2] = oldCity.getY(); pick[3] = oldRot[0]; pick[4] = (int) s[1] - 1; pick[5] = D;
                    log("base rebuilt beside the old city at " + oldCity.toShortString());
                });
            });
        } else if (!base && oldCity != null && oldBase != null && oldRot[0] >= 0) {
            // phase 11F (Astra C #6): the city alone is rebuilt where it was, turned as it was, so the road still meets the
            // base that stays (a fresh choice of place ran the road to a base that was never built, and turned the base's frame)
            job(() -> {
                Plot cp = new Plot(oldCity.getX(), oldCity.getY(), oldCity.getZ(), oldRot[0]);
                int bestD = 420; double bestOff = Double.MAX_VALUE;
                for (int D = 300; D <= 700; D += 10) {
                    Plot bp = baseFrame(cp, D);
                    double off = Math.hypot(bp.ox - oldBase.getX(), bp.oz - oldBase.getZ());
                    if (off < bestOff) { bestOff = off; bestD = D; }
                }
                pick[0] = oldCity.getX(); pick[1] = oldCity.getZ(); pick[2] = oldCity.getY(); pick[3] = oldRot[0]; pick[4] = oldBase.getY(); pick[5] = bestD;
                log("city rebuilt in its old place at " + oldCity.toShortString() + " (the base stays at " + oldBase.toShortString() + ", " + bestD + " blocks along the road)");
            });
        } else chooseSites(pick, base);
        job(() -> {
            cityRot = pick[3]; cityFloor = pick[2]; baseFloor = pick[4];
            Plot cp = new Plot(pick[0], pick[2], pick[1], pick[3]);
            Plot bp = baseFrame(cp, pick[5]);
            bp = new Plot(bp.ox, pick[4], bp.oz, bp.rot);
            cityCentre = new BlockPos(cp.ox, cp.oy, cp.oz);
            baseCentre = new BlockPos(bp.ox, bp.oy, bp.oz);
            log("Stonehaven centre " + cityCentre.toShortString() + " (ground y " + cp.oy + "), Fort Iron centre " + baseCentre.toShortString()
                    + " (ground y " + bp.oy + "), turned " + cp.rot * 90 + " degrees, " + pick[5] + " blocks apart");
            if (city) buildCity(cp);
            if (base) buildBase(bp);
            if (city || base) buildRoad(cp, bp, pick[5]);
            finish(id, city, base, bp);
        });
        return true;
    }

    /** The base's frame: same turn as the city's, centre D along the road and BASE_SIDE to the right (its gate on the road). */
    static Plot baseFrame(Plot cp, int D) { return new Plot(cp.wx(BASE_SIDE, D), cp.oy, cp.wz(BASE_SIDE, D), cp.rot); }
    static int baseDistance(Plot cp, int d) { return d; }

    /** Scores places on a 150-block grid (time-budgeted, a few hundred patches a tick), then picks the city and the base. */
    private static void chooseSites(int[] pick, boolean wantBase) {
        BlockPos avoid = null;
        try {
            Path vf = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("warvillage.site");
            if (Files.exists(vf)) { String[] a = Files.readString(vf).trim().split(" "); avoid = new BlockPos(Integer.parseInt(a[1]), 0, Integer.parseInt(a[3])); }
        } catch (Exception ignored) {}
        final BlockPos av = avoid;
        if (av != null) log("keeping 500 blocks away from the old village at " + av.getX() + ", " + av.getZ());
        BlockPos sp = server.overworld().getRespawnData().pos();
        int sx = sp.getX(), sz = sp.getZ();
        List<int[]> grid = new ArrayList<>();
        for (int gx = -2400; gx <= 2400; gx += 150) for (int gz = -2400; gz <= 2400; gz += 150) {
            int x = gx, z = gz;
            if (av != null && Math.hypot(x - av.getX(), z - av.getZ()) < 500 + 140) continue;
            grid.add(new int[]{x, z});
        }
        List<double[]> coarse = Collections.synchronizedList(new ArrayList<>());
        int[] idx = {0};
        job(() -> say("choosing the place: scoring " + grid.size() + " patches"));
        Runnable[] scorer = new Runnable[1];
        PatchScore[] cur = {null};
        scorer[0] = () -> {
            long deadline = System.nanoTime() + 8_000_000L;
            while (idx[0] < grid.size() && System.nanoTime() < deadline) {
                int[] g = grid.get(idx[0]);
                if (cur[0] == null) cur[0] = new PatchScore(g[0], g[1], 120, 120, 40);
                if (!cur[0].run(deadline)) break;
                double[] s = cur[0].result();
                cur[0] = null; idx[0]++;
                coarse.add(new double[]{g[0], g[1], s[0] + Math.hypot(g[0] - sx, g[1] - sz) * 0.002, s[1]});
            }
            if (idx[0] < grid.size()) { INSERT.add(scorer[0]); hold = true; }
            else log("scored " + coarse.size() + " patches");
        };
        job(scorer[0]);
        double[] bestTotal = {Double.MAX_VALUE};
        int[][] chosen = {null};
        List<double[]> top = new ArrayList<>();
        job(() -> {
            coarse.sort(Comparator.comparingDouble(a -> a[2]));
            for (int i = 0; i < Math.min(12, coarse.size()); i++) top.add(coarse.get(i));
            log("best patches: " + top.size() + " (coarse score of the best " + (top.isEmpty() ? "-" : String.format(Locale.ROOT, "%.1f", top.get(0)[2])) + ")");
            for (double[] c : top) {
                int cx = (int) c[0], cz = (int) c[1];
                double[][] fine = new double[1][];
                scoreSlowly(new PatchScore(cx, cz, CITY_HALF, CITY_HALF, 20), r -> fine[0] = r);
                for (int rot0 = 0; rot0 < 4; rot0++) {
                    final int rot = rot0;
                    for (int D0 : new int[]{420, 480, 540}) {
                        final int D = D0;
                        job(() -> {
                            Plot cp = new Plot(cx, (int) fine[0][1] - 1, cz, rot);
                            Plot bp = baseFrame(cp, D);
                            if (av != null && Math.hypot(bp.ox - av.getX(), bp.oz - av.getZ()) < 500 + 120) return;
                            boolean odd = (rot & 1) == 1;
                            java.util.function.Consumer<double[]> then = bs -> {
                                double road = 0;
                                int prev = height(cp.wx(0, CITY_HALF), cp.wz(0, CITY_HALF));
                                for (int z = CITY_HALF; z <= D - 100; z += 24) {
                                    int h = height(cp.wx(0, z), cp.wz(0, z));
                                    road += Math.abs(h - prev) * 0.3 + (h < 63 ? 8 : 0);
                                    prev = h;
                                }
                                double total = fine[0][0] + bs[0] + road + D * 0.01 + Math.hypot(cx - sx, cz - sz) * 0.002;
                                if (total < bestTotal[0]) { bestTotal[0] = total; chosen[0] = new int[]{cx, cz, (int) fine[0][1] - 1, rot, (int) bs[1] - 1, D}; }
                            };
                            if (wantBase) scoreSlowly(new PatchScore(bp.ox, bp.oz, odd ? BASE_HZ : BASE_HX, odd ? BASE_HX : BASE_HZ, 30), then);
                            else then.accept(new double[]{0, fine[0][1]});
                        });
                    }
                }
            }
        });
        job(() -> {
            int[] ch = chosen[0];
            if (ch == null) { double[] c = coarse.get(0); ch = new int[]{(int) c[0], (int) c[1], (int) c[3] - 1, 0, (int) c[3] - 1, 480}; }
            System.arraycopy(ch, 0, pick, 0, 6);
            log("place chosen: city " + pick[0] + ", " + pick[1] + " ground y " + pick[2] + ", turn " + pick[3] + ", base " + pick[5]
                    + " blocks away, ground y " + pick[4] + " (score " + String.format(Locale.ROOT, "%.1f", bestTotal[0]) + ", sampling took "
                    + (System.currentTimeMillis() - startedMs) / 1000 + " s)");
        });
    }

    private static int[] box(Plot p, int x1, int z1, int x2, int z2) {
        int ax = p.wx(x1, z1), az = p.wz(x1, z1), bx = p.wx(x2, z2), bz = p.wz(x2, z2);
        return new int[]{Math.min(ax, bx), Math.min(az, bz), Math.max(ax, bx), Math.max(az, bz)};
    }

    private static void buildCity(Plot cp) {
        int h = CITY_HALF, m = MARGIN;
        int[] b = box(cp, -h, -h, h, h);
        loadArea("Stonehaven", b[0] - m - 2, b[1] - m - 2, b[2] + m + 2, b[3] + m + 2);
        level("Stonehaven", b[0], b[1], b[2], b[3], cp.oy, m);
        job(() -> say("building Stonehaven"));
        site("city", new BlockPos(cp.ox, cp.oy, cp.oz));
        site("cityrot", new BlockPos(cp.rot, 0, 0));
        CityBuilder.build(cp);
        lights("Stonehaven", b[0], b[1], b[2], b[3], cp.oy - 5, cp.oy + 40);
        fixShapes();
        job(() -> say("Stonehaven's people and defenders"));
        CityBuilder.spawn(cp);
        pause(60);
        job(() -> { log("Stonehaven built; spawned " + BUILT); releaseInSteps(); });
    }

    private static void buildBase(Plot bp) {
        int m = MARGIN;
        int[] b = box(bp, -BASE_HX, -BASE_HZ, BASE_HX, BASE_HZ);
        loadArea("Fort Iron", b[0] - m - 2, b[1] - m - 2, b[2] + m + 2, b[3] + m + 2);
        // phase 11F (Astra C #7): a base rebuilt where one stands gets one army, not a second on top of the first: the old
        // base's machines and soldiers on this ground go first (none with a player aboard)
        job(() -> {
            int gone = 0;
            var area = new net.minecraft.world.phys.AABB(b[0] - m, level.getMinY(), b[1] - m, b[2] + m + 1, level.getMaxY(), b[3] + m + 1);
            for (Entity e : level.getEntities((Entity) null, area, e -> e.isAlive() && (e instanceof Machine || e instanceof Soldier || e instanceof Howitzer))) {
                boolean player = false;
                for (Entity r : e.getIndirectPassengers()) if (r instanceof net.minecraft.world.entity.player.Player) player = true;
                if (player || e.getVehicle() != null || e instanceof Helicopter h && h.isCaptain()) continue;
                e.ejectPassengers();
                e.discard();
                gone++;
            }
            if (gone > 0) log("the old army on Fort Iron's ground removed before the rebuild: " + gone + " machines and soldiers");
        });
        level("Fort Iron", b[0], b[1], b[2], b[3], bp.oy, m);
        job(() -> say("building Fort Iron"));
        site("base", new BlockPos(bp.ox, bp.oy, bp.oz));
        site("baserot", new BlockPos(bp.rot, 0, 0));
        BaseBuilder.build(bp);
        lights("Fort Iron", b[0], b[1], b[2], b[3], bp.oy - 2, bp.oy + 34);
        fixShapes();
        job(() -> say("Fort Iron's army"));
        BaseBuilder.spawn(bp);
        pause(60);
        job(() -> { log("Fort Iron built; spawned " + BUILT); releaseInSteps(); });
    }

    /** Phase 14: the steepest the road climbs, blocks up per block along (see {@link #buildRoad}). */
    static final double ROAD_SLOPE = 0.5;
    /** Phase 14: the road's version; a world built with an older road has it laid again once at the start. */
    static final int ROAD_VERSION = 2;
    /** Self-test: what the start did with the road ("laid again", "up to date", "nothing built", "building"). */
    public static volatile String roadGrade = "none";

    /**
     * Phase 14: a world whose city and base were built before the road's gentle ramp (war run 2: the last 14 blocks
     * climbed 23 to the base's gate, so after a war nothing could get back up) has the road laid again once, in the
     * background, when the world opens (a few seconds). The line "roadgrade 2" in the world's places file marks it done.
     */
    public static void regradeRoad(MinecraftServer srv) {
        if (running) { roadGrade = "building"; return; }
        var m = readSites();
        BlockPos c = sitePos(m, "city"), b = sitePos(m, "base");
        int rot;
        try { rot = Integer.parseInt(m.get("cityrot").get(0)[1]); } catch (Exception e) { rot = -1; }
        if (c == null || b == null || rot < 0) { roadGrade = "nothing built"; return; }
        try { if (m.containsKey("roadgrade") && Integer.parseInt(m.get("roadgrade").get(0)[1]) >= ROAD_VERSION) { roadGrade = "up to date"; return; } }
        catch (Exception ignored) {}
        server = srv;
        level = srv.overworld();
        Plot cp = new Plot(c.getX(), c.getY(), c.getZ(), rot);
        int bestD = 420; double bestOff = Double.MAX_VALUE;
        for (int D = 300; D <= 700; D++) {
            Plot f = baseFrame(cp, D);
            double off = Math.hypot(f.ox - b.getX(), f.oz - b.getZ());
            if (off < bestOff) { bestOff = off; bestD = D; }
        }
        if (bestOff > 2) { roadGrade = "the base is not on the road (" + (int) bestOff + " off)"; log("road: " + roadGrade + ", left as it is"); return; }
        Plot bp = new Plot(b.getX(), b.getY(), b.getZ(), rot);
        JOBS.clear(); n = 0; at = 0; SHAPES.clear(); FORCED.clear();
        running = true;
        roadGrade = "building";
        log("road: built before the gentle ramp, laid again (" + bestD + " blocks between the city and the base)");
        buildRoad(cp, bp, bestD);
        job(() -> {
            try { Files.writeString(sitesFile(), "roadgrade " + ROAD_VERSION + " 0 0\n", java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND); }
            catch (Exception e) { log("warwar.sites could not be written: " + e); }
            running = false;
            roadGrade = "laid again";
            log("road: laid again, " + blocksSet + " blocks set");
        });
    }

    /** The gravel road from the city's main gate to the base's main gate (7 wide, 17 with its shoulders, following the ground smoothly). */
    private static void buildRoad(Plot cp, Plot bp, int D) {
        int z0 = CITY_HALF - 6, z1 = D - BASE_HZ + 6;
        if (z1 <= z0) return;
        int[] b = box(cp, -8, z0, 8, z1);
        loadArea("the road", b[0], b[1], b[2], b[3]);
        job(() -> {
            say("laying the road");
            int len = z1 - z0 + 1;
            double[] g = new double[len];
            for (int i = 0; i < len; i++) {
                int x = cp.wx(0, z0 + i), z = cp.wz(0, z0 + i);
                g[i] = Math.max(groundTop(x, z), 62);
            }
            g[0] = cp.oy; g[len - 1] = bp.oy;
            // smooth (a long moving average), then pin the ends to the two floors
            double[] s = new double[len];
            for (int i = 0; i < len; i++) { double sum = 0; int k = 0; for (int j = Math.max(0, i - 10); j <= Math.min(len - 1, i + 10); j++) { sum += g[j]; k++; } s[i] = sum / k; }
            // phase 14 (war run 2: after the call-off the army's machines and men piled up under the base's gate: the
            // last 14 blocks climbed 23, so nothing could drive or walk back up; soldiers only got home by the 45 s hops):
            // the ends sit level with the two floors for 7 blocks, and the road never climbs more than 1 block in 2
            // (every machine steps 1 block, every man too), easing in from as far out as it needs (fill under it)
            for (int i = 0; i < len; i++) if (i < 7) s[i] = cp.oy; else if (i >= len - 7) s[i] = bp.oy;
            for (int pass = 0; pass < 4; pass++) {
                for (int i = 7; i < len - 7; i++) s[i] = Math.max(s[i - 1] - ROAD_SLOPE, Math.min(s[i - 1] + ROAD_SLOPE, s[i]));
                for (int i = len - 8; i >= 7; i--) s[i] = Math.max(s[i + 1] - ROAD_SLOPE, Math.min(s[i + 1] + ROAD_SLOPE, s[i]));
            }
            for (int i = 0; i < len; i++) {
                int y = (int) Math.round(s[i]);
                for (int lx = -8; lx <= 8; lx++) {   // 7 of gravel, grass shoulders to 8 each side (the big tank is 12 wide)
                    int x = cp.wx(lx, z0 + i), z = cp.wz(lx, z0 + i);
                    boolean road = Math.abs(lx) <= 3;
                    for (int yy = y + 1; yy <= y + 10; yy++) if (!level.getBlockState(MP.set(x, yy, z)).isAir()) put(new BlockPos(x, yy, z), AIR);   // 10 high: the big tank is 8
                    put(new BlockPos(x, y, z), road ? Plot.GRAVEL_ROAD.at(x, y, z) : GRASS);
                    for (int yy = y - 1; yy > y - 30; yy--) {
                        BlockState st = level.getBlockState(MP.set(x, yy, z));
                        if (ground(st) && yy < y - 1) break;
                        put(new BlockPos(x, yy, z), road ? (yy == y - 1 ? Blocks.COBBLESTONE.defaultBlockState() : STONE) : DIRT);
                    }
                    if (Math.abs(lx) == 8 && i % 16 == 8) {   // lamp posts along the road, clear of the big tank
                        put(new BlockPos(x, y + 1, z), Blocks.COBBLESTONE_WALL.defaultBlockState());
                        for (int k = 2; k <= 4; k++) put(new BlockPos(x, y + k, z), Blocks.DARK_OAK_FENCE.defaultBlockState());
                        put(new BlockPos(x, y + 5, z), Plot.lantern(false));
                    }
                }
            }
        });
        fixShapes();
        job(WarBuild::releaseInSteps);
    }

    private static void finish(UUID who, boolean city, boolean base, Plot bp) {
        job(() -> {
            saveSites(city, base);
            War.loadSites();
            BlockPos f = War.flag();
            if (f != null && city) War.setFlag(f);
            loadExtra();
            if (base && spawn != null) {
                cmd("setworldspawn " + spawn.getX() + " " + spawn.getY() + " " + spawn.getZ());
                ServerPlayer p = who == null ? null : server.getPlayerList().getPlayer(who);
                if (p != null) {
                    cmd("spawnpoint " + p.getGameProfile().name() + " " + spawn.getX() + " " + spawn.getY() + " " + spawn.getZ());
                    p.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), p.getYRot(), p.getXRot(), true);
                    WarMachines.giveKit(p);
                    p.sendSystemMessage(Component.literal("Fort Iron and Stonehaven are built. You are at the command centre: the red button launches the war, the blue one calls it off.").withStyle(net.minecraft.ChatFormatting.GOLD));
                }
            }
            try { Files.deleteIfExists(runningFile()); } catch (Exception ignored) {}
            finishedMs = System.currentTimeMillis();
            running = false;
            say("DONE in " + (finishedMs - startedMs) / 1000 + " s: " + blocksSet + " blocks set (" + blocksSame + " already right), "
                    + lightsPlaced + " hidden lights, " + shapesFixed + " shapes joined, spawned " + BUILT
                    + "; busiest tick " + String.format(Locale.ROOT, "%.1f", maxWorkMs) + " ms of building, longest gap between ticks "
                    + String.format(Locale.ROOT, "%.0f", maxGapMs) + " ms, " + over25 + " ticks of building over 25 ms, " + stalls + " stalls over 2 s");
            done = true;   // after the status line (the test reads both from another thread)
            long s0 = System.nanoTime();
            server.saveEverything(true, false, true);   // like the autosave (save-all is a dedicated-server command only)
            log("saved the world in " + (System.nanoTime() - s0) / 1000000 + " ms");
        });
    }

    /** Reads what War.loadSites does not: the militia's barracks and spots, the buttons and the status sign, the spawn. */
    private static BlockPos red, blue, sign;
    public static void loadExtra() {
        var m = readSites();
        red = sitePos(m, "redbutton"); blue = sitePos(m, "bluebutton"); sign = sitePos(m, "statussign"); spawn = sitePos(m, "spawn");
        BlockPos bar = sitePos(m, "barracks");
        if (bar != null) Militia.setBarracks(bar);
        Militia.SPOTS.clear();
        for (String[] w : m.getOrDefault("militia", List.of())) try { Militia.SPOTS.add(new BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3]))); } catch (Exception ignored) {}
        BlockPos c = sitePos(m, "city"), b = sitePos(m, "base");
        try { if (m.containsKey("cityrot")) cityRot = Integer.parseInt(m.get("cityrot").get(0)[1]); } catch (Exception ignored) {}
        if (c != null) cityCentre = c;
        if (b != null) baseCentre = b;
        if (red != null) log("command centre: red button " + red.toShortString() + ", blue button " + (blue == null ? "none" : blue.toShortString()) + ", status sign " + (sign == null ? "none" : sign.toShortString()) + ", militia spots " + Militia.SPOTS.size());
        lastSign = "";
    }
    public static BlockPos redButton() { return red; }
    public static BlockPos blueButton() { return blue; }
    public static BlockPos statusSignPos() { return sign; }

    // ------------------------------------------------------------------ the command centre's buttons and status sign
    public static int presses;
    public static InteractionResult onUse(net.minecraft.world.entity.player.Player player, net.minecraft.world.level.Level world, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (world.isClientSide() || hand != net.minecraft.world.InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        BlockPos p = hit.getBlockPos();
        // phase 11F (Astra C #9): only the overworld's own button blocks (a chest put in the red button's place, or the same
        // spot in the Nether, launched the war)
        if (red == null && blue == null || world != sp.level().getServer().overworld() || !world.getBlockState(p).is(BlockTags.BUTTONS)) return InteractionResult.PASS;
        if (red != null && p.equals(red)) {
            presses++;
            if (!War.launch(sp.level().getServer())) sp.sendSystemMessage(Component.literal("The war is already on."), true);
            statusSign(sp.level().getServer());
        } else if (blue != null && p.equals(blue)) {
            presses++;
            if (!War.callOff(sp.level().getServer())) sp.sendSystemMessage(Component.literal("There is no war to call off."), true);
            statusSign(sp.level().getServer());
        }
        return InteractionResult.PASS;
    }

    private static String lastSign = "";
    public static String signText() { return lastSign; }
    static void statusSign(MinecraftServer srv) {
        if (sign == null) return;
        ServerLevel l = srv.overworld();
        if (!l.isLoaded(sign)) return;
        String[] lines = War.active()
                ? new String[]{"STATUS", "WAR", "Army " + Medals.lastMilitaryUnits, "City " + Medals.lastCityFighters}
                : new String[]{"STATUS", "PEACE", War.lastResult.isEmpty() ? "" : "Last war:", War.lastResult};
        String j = String.join("|", lines);
        if (j.equals(lastSign)) return;
        ServerLevel keep = level;
        level = l;
        writeSign(sign, War.active() ? DyeColor.RED : DyeColor.LIME, true, lines);
        level = keep == null ? l : keep;
        lastSign = j;
    }

    // ------------------------------------------------------------------ /warcheck
    public static boolean check(MinecraftServer srv, ServerPlayer who) {
        if (running) { if (who != null) who.sendSystemMessage(Component.literal("Building: " + status)); return false; }
        server = srv; level = srv.overworld();
        var m = readSites();
        BlockPos c = sitePos(m, "city"), b = sitePos(m, "base");
        if (c == null && b == null) { if (who != null) who.sendSystemMessage(Component.literal("Nothing built yet (no warwar.sites).")); return false; }
        int crot = 0, brot = 0;
        try { crot = Integer.parseInt(m.get("cityrot").get(0)[1]); brot = Integer.parseInt(m.get("baserot").get(0)[1]); } catch (Exception ignored) {}
        checkDone = false;
        CHECK.clear(); CHECK_LINES.clear();
        running = false;
        UUID id = who == null ? null : who.getUUID();
        Plot cp = c == null ? null : new Plot(c.getX(), c.getY(), c.getZ(), crot), bp = b == null ? null : new Plot(b.getX(), b.getY(), b.getZ(), brot);
        if (cp != null) { int[] r = box(cp, -CITY_HALF, -CITY_HALF, CITY_HALF, CITY_HALF); loadArea("the city check", r[0], r[1], r[2], r[3]); }
        if (bp != null) { int[] r = box(bp, -BASE_HX, -BASE_HZ, BASE_HX, BASE_HZ); loadArea("the base check", r[0], r[1], r[2], r[3]); }
        pause(100);   // the entities come in after the ground
        job(() -> { try { doCheck(cp, bp, m); } catch (RuntimeException e) { log("check failed: " + e); e.printStackTrace(); } });
        // the insides: every enterable building's room, 12 rooms a tick
        List<String[]> rooms = new ArrayList<>();
        for (String k : new String[]{"croom", "broom"}) if (m.containsKey(k)) rooms.addAll(m.get(k));
        int[] tally = new int[6];   // rooms, furnished (6+ kinds), fewest kinds, walkable cells, dark cells, rooms with a dark cell
        String[] fewest = {""};
        Map<String, int[]> byKind = new TreeMap<>();
        tally[2] = 999;
        job(() -> { CHECK.remove("rooms"); });
        for (int i = 0; i < rooms.size(); i += 12) {
            List<String[]> part = rooms.subList(i, Math.min(rooms.size(), i + 12));
            job(() -> { for (String[] w : part) try { roomCheck(w, tally, fewest, byKind); } catch (RuntimeException e) { log("room check failed: " + e); } });
        }
        job(() -> {
            put("rooms", tally[0]); put("roomsFurnished", tally[1]); put("roomMinKinds", tally[0] == 0 ? 0 : tally[2]); put("roomMinName", fewest[0]);
            put("roomCells", tally[3]); put("roomDark", tally[4]); put("roomsWithDark", tally[5]);
            int houses = 0, shops = 0, inns = 0;
            for (var e : byKind.entrySet()) {
                String k = e.getKey();
                if (k.equals("small") || k.equals("house") || k.equals("large") || k.equals("townhouse")) houses += e.getValue()[0];
                if (k.equals("shop")) shops += e.getValue()[0];
                if (k.equals("inn")) inns += e.getValue()[0];
            }
            put("houses", houses); put("shops", shops); put("inns", inns);
            StringBuilder sb = new StringBuilder();
            for (var e : byKind.entrySet()) sb.append(sb.length() == 0 ? "" : ", ").append(e.getKey()).append(" ").append(e.getValue()[0]);
            CHECK_LINES.add("insides: " + tally[0] + " rooms (" + sb + "); " + tally[1] + " have 6 or more kinds of furnishing (fewest " + (tally[0] == 0 ? 0 : tally[2]) + ", " + fewest[0] + "); "
                    + tally[3] + " walkable inside spots, " + tally[4] + " with light under 8 (in " + tally[5] + " rooms)");
            CHECK_LINES.add("Stonehaven has " + houses + " houses, " + shops + " shops and " + inns + " inns");
            releaseAll();
            ServerPlayer p = id == null ? null : server.getPlayerList().getPlayer(id);
            for (String l : CHECK_LINES) { log("CHECK " + l); if (p != null) p.sendSystemMessage(Component.literal(l)); }
            checkDone = true;
            status = "checked";
        });
        return true;
    }

    private static void put(String k, Object v) { CHECK.put(k, v); }
    /** Air, or a hidden light block (air to the eye). */
    private static boolean open(BlockState s) { return s.isAir() || s.is(Blocks.LIGHT); }

    /** A point of the city's (base false) or the base's frame in the world (for the self test's pictures). */
    public static net.minecraft.world.phys.Vec3 world(boolean base, double lx, double ly, double lz) {
        BlockPos c = base ? baseCentre : cityCentre;
        return new Plot(c.getX(), c.getY(), c.getZ(), cityRot).at(lx, ly, lz);
    }
    public static float worldYaw(float localYaw) { return localYaw + 90f * cityRot; }

    private static void doCheck(Plot cp, Plot bp, Map<String, List<String[]>> m) {
        Random r = new Random(10);
        if (cp != null) {
            CHECK_LINES.add("Stonehaven at " + cp.ox + " " + cp.oy + " " + cp.oz + " (ground y " + cp.oy + ", main gate " + (m.containsKey("citygate") ? String.join(" ", m.get("citygate").get(0)) : "?") + ")");
            int[] gh = groundCheck(cp, CITY_HALF - 4, CITY_HALF - 4, r, true);
            put("cityGroundMin", gh[0]); put("cityGroundMax", gh[1]); put("cityHoles", gh[2]); put("cityColumns", gh[3]);
            CHECK_LINES.add("city ground: " + gh[3] + " columns, top " + gh[0] + ".." + gh[1] + ", columns with a hole within 3 below the floor: " + gh[2]);
            // wall height and ditch depth at 16 places round the wall
            int wallOk = 0, ditchOk = 0, minH = 99, maxH = 0, minD = 99, maxD = 0;
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8 + 0.2;
                int[] wp = CityBuilder.onWall(a, 1.5), dp = CityBuilder.onWall(a, 9);
                int hgt = 0;
                for (int y = 1; y <= 14; y++) if (!open(level.getBlockState(cp.pos(wp[0], y, wp[1])))) hgt = y; else if (y > 1 && hgt < y - 1) break;
                int depth = 0;
                for (int y = 0; y >= -6; y--) if (open(level.getBlockState(cp.pos(dp[0], y, dp[1])))) depth = 1 - y; else break;
                minH = Math.min(minH, hgt); maxH = Math.max(maxH, hgt); minD = Math.min(minD, depth); maxD = Math.max(maxD, depth);
                if (Math.abs(hgt - CityBuilder.WALL_H) <= 1) wallOk++;
                if (depth == CityBuilder.DITCH_D) ditchOk++;
            }
            put("wallOk", wallOk); put("wallMin", minH); put("wallMax", maxH); put("ditchOk", ditchOk); put("ditchMin", minD); put("ditchMax", maxD);
            CHECK_LINES.add("city wall height at 16 places " + minH + ".." + maxH + " (" + wallOk + " of 16 are " + CityBuilder.WALL_H + "+-1), ditch depth " + minD + ".." + maxD + " (" + ditchOk + " of 16 are " + CityBuilder.DITCH_D + ")");
            put("cityDark", dark(cp, CITY_HALF - 6, CITY_HALF - 6, r));
            AABB box = new AABB(cp.ox - CITY_HALF - 10, cp.oy - 20, cp.oz - CITY_HALF - 10, cp.ox + CITY_HALF + 10, cp.oy + 60, cp.oz + CITY_HALF + 10);
            Map<String, Integer> k = counts(box);
            put("city", k);
            CHECK_LINES.add("city dark spots: " + CHECK.get("cityDark") + " | units: " + k);
            List<Villager> vs = level.getEntitiesOfClass(Villager.class, box);
            int beds = 0, prof = 0;
            for (Villager v : vs) {
                if (v.getBrain().getMemory(MemoryModuleType.HOME).isPresent()) beds++;
                if (!v.getVillagerData().profession().is(VillagerProfession.NONE) && !v.getVillagerData().profession().is(VillagerProfession.NITWIT)) prof++;
            }
            put("villagersWithBed", beds); put("villagersWithJob", prof);
            CHECK_LINES.add("villagers " + vs.size() + ": with a bed " + beds + ", with a profession " + prof);
            BlockPos fl = sitePos(m, "flag");
            put("flagBanner", fl != null && level.getBlockState(fl).getBlock() instanceof BannerBlock);
        }
        if (bp != null) {
            CHECK_LINES.add("Fort Iron at " + bp.ox + " " + bp.oy + " " + bp.oz + " (command centre door, the spawn: " + (spawn == null ? "?" : spawn.toShortString()) + ")");
            int[] gh = groundCheck(bp, BASE_HX - 6, BASE_HZ - 6, r, false);
            put("baseGroundMin", gh[0]); put("baseGroundMax", gh[1]); put("baseHoles", gh[2]); put("baseColumns", gh[3]);
            CHECK_LINES.add("base ground: " + gh[3] + " columns, top " + gh[0] + ".." + gh[1] + ", holes within 3 below the floor: " + gh[2]);
            put("baseDark", dark(bp, BASE_HX - 6, BASE_HZ - 6, r));
            AABB box = new AABB(bp.ox - BASE_HZ - 10, bp.oy - 20, bp.oz - BASE_HZ - 10, bp.ox + BASE_HZ + 10, bp.oy + 60, bp.oz + BASE_HZ + 10);
            Map<String, Integer> k = counts(box);
            put("base", k);
            CHECK_LINES.add("base dark spots: " + CHECK.get("baseDark") + " | units: " + k);
            boolean rb = red != null && level.getBlockState(red).getBlock() instanceof ButtonBlock, bb = blue != null && level.getBlockState(blue).getBlock() instanceof ButtonBlock,
                    sg = sign != null && level.getBlockEntity(sign) instanceof SignBlockEntity;
            put("redButton", rb); put("blueButton", bb); put("statusSign", sg);
            BlockPos ws = level.getRespawnData().pos();
            put("spawnDist", spawn == null ? -1 : Math.sqrt(ws.distSqr(spawn)));
            CHECK_LINES.add("red button " + rb + ", blue button " + bb + ", status sign " + sg + " (\"" + lastSign + "\"), world spawn " + ws.toShortString() + " (" + String.format(Locale.ROOT, "%.1f", (double) CHECK.get("spawnDist")) + " from the command centre door)");
        }
    }

    /** Kinds of block that are not furnishing: the building itself (plain full blocks, logs, glass, panes, doors) and air. */
    private static boolean furnishing(BlockState s) {
        Block b = s.getBlock();
        if (s.isAir() || b == Blocks.LIGHT || b instanceof LiquidBlock || b instanceof DoorBlock || b instanceof IronBarsBlock) return false;
        if (b == Blocks.BOOKSHELF || b == Blocks.HAY_BLOCK || b == Blocks.DRIED_KELP_BLOCK || b == Blocks.SEA_LANTERN || b == Blocks.GLOWSTONE
                || b == Blocks.REDSTONE_LAMP || b == Blocks.TARGET || b == Blocks.BRICKS || b == Blocks.IRON_BLOCK || b == Blocks.COAL_BLOCK) return true;
        return b.getClass() != Block.class && !(b instanceof RotatedPillarBlock) && !(b instanceof TransparentBlock) && !(b instanceof StainedGlassBlock);
    }
    private static boolean walkOpen(BlockState s) { return s.isAir() || s.is(Blocks.LIGHT) || s.getBlock() instanceof CarpetBlock; }

    /** One room: the kinds of furnishing in it, and its walkable spots with block light under 8. */
    private static void roomCheck(String[] w, int[] tally, String[] fewest, Map<String, int[]> byKind) {
        int x1 = Integer.parseInt(w[1]), y1 = Integer.parseInt(w[2]), z1 = Integer.parseInt(w[3]),
                x2 = Integer.parseInt(w[4]), y2 = Integer.parseInt(w[5]), z2 = Integer.parseInt(w[6]);
        String name = w.length > 7 ? w[7] : "?";
        Set<Block> kinds = new HashSet<>();
        int cells = 0, darkN = 0;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) for (int y = y1; y <= y2; y++) {
            BlockState s = level.getBlockState(q.set(x, y, z));
            if (furnishing(s)) kinds.add(s.getBlock());
            if (!walkOpen(s)) continue;
            BlockState below = level.getBlockState(q.set(x, y - 1, z));
            boolean stand = s.getBlock() instanceof CarpetBlock || below.isFaceSturdy(level, q, Direction.UP);
            if (!stand || !open(level.getBlockState(q.set(x, y + 1, z)))) continue;
            cells++;
            int lv = level.getBrightness(LightLayer.BLOCK, q.set(x, y, z));
            if (lv < 8) { darkN++; if (tally[4] + darkN <= 8) log("dark inside " + name + " at " + x + " " + y + " " + z + " light " + lv); }
        }
        tally[0]++;
        if (kinds.size() >= 6) tally[1]++;
        else log("room " + name + " has only " + kinds.size() + " kinds: " + kinds);
        if (kinds.size() < tally[2]) { tally[2] = kinds.size(); fewest[0] = name; }
        tally[3] += cells; tally[4] += darkN; if (darkN > 0) tally[5]++;
        String kind = name.contains("-") ? name.substring(0, name.indexOf('-')) : name;
        byKind.computeIfAbsent(kind, k -> new int[1])[0]++;
    }

    /** {min top, max top, columns with air or water within 3 below the floor, columns}: 200 random open columns. */
    private static int[] groundCheck(Plot p, int hx, int hz, Random r, boolean city) {
        int lo = 999, hi = -999, holes = 0, cols = 0;
        for (int i = 0; i < 2000 && cols < 200; i++) {
            int lx = r.nextInt(2 * hx + 1) - hx, lz = r.nextInt(2 * hz + 1) - hz;
            if (city && CityBuilder.sd(lx, lz) > 4.5) continue;   // the ditch is dug on purpose
            BlockPos q = p.pos(lx, 0, lz);
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ()) - 1;
            if (top > p.oy + 1) continue;   // under a building: not open ground
            cols++;
            lo = Math.min(lo, top); hi = Math.max(hi, top);
            for (int y = p.oy - 1; y >= p.oy - 3; y--) {
                BlockState s = level.getBlockState(new BlockPos(q.getX(), y, q.getZ()));
                if (s.isAir()) { holes++; break; }   // water (the well, the farms' channels) is meant to be there
            }
        }
        return new int[]{lo, hi, holes, cols};
    }

    /** Walkable spots (air on a sturdy top, air above) sampled at random with block light under 10. */
    private static int dark(Plot p, int hx, int hz, Random r) {
        int darkN = 0, n = 0;
        for (int i = 0; i < 4000 && n < 400; i++) {
            int lx = r.nextInt(2 * hx + 1) - hx, lz = r.nextInt(2 * hz + 1) - hz;
            BlockPos q = p.pos(lx, 0, lz);
            for (int y = p.oy + 36; y >= p.oy - 4; y--) {
                BlockPos s = new BlockPos(q.getX(), y, q.getZ());
                BlockState st = level.getBlockState(s);
                if (!(st.isAir() || st.is(Blocks.LIGHT))) continue;
                BlockPos below = s.below();
                if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
                if (!level.getBlockState(s.above()).isAir() && !level.getBlockState(s.above()).is(Blocks.LIGHT)) continue;
                n++;
                if (level.getBrightness(LightLayer.BLOCK, s) < 10) { darkN++; if (darkN <= 5) log("dark spot " + s.toShortString() + " light " + level.getBrightness(LightLayer.BLOCK, s)); }
                break;
            }
        }
        CHECK.put("darkSampled", n);
        return darkN;
    }

    /** Units by kind in the box. */
    static Map<String, Integer> counts(AABB box) {
        Map<String, Integer> k = new TreeMap<>();
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, Entity::isAlive)) {
            String name;
            if (e instanceof Villager) name = "villager";
            else if (e instanceof IronGolem) name = "golem";
            else if (e instanceof VillageDefender d) name = d.rank().name().toLowerCase(Locale.ROOT);
            else if (e instanceof VillageCleric) name = "cleric";
            else if (e instanceof VillageCannon) name = "cannon";
            else if (e instanceof VillageCatapult) name = "catapult";
            else if (e instanceof VillageBallista) name = "ballista";
            else if (e instanceof VillageTrebuchet) name = "trebuchet";
            else if (e instanceof Soldier s) name = s.kind().name().toLowerCase(Locale.ROOT) + (s.getVehicle() != null ? " aboard" : "");
            else if (e instanceof Helicopter h) name = h.isCaptain() ? "captain heli" : "gunship";
            else if (e instanceof BigTank) name = "big tank";
            else if (e instanceof Tank) name = "tank";
            else if (e instanceof FighterJet) name = "jet";
            else if (e instanceof Humvee hv) name = e.getType() == ModEntities.HUMVEE_GUN ? "gun humvee" : "troop humvee";
            else if (e instanceof TroopTruck) name = "troop truck";
            else if (e instanceof Howitzer) name = "howitzer";
            else if (e instanceof Car) name = "car";
            else if (e instanceof net.minecraft.world.entity.animal.equine.Horse) name = "horse";
            else continue;
            k.merge(name, 1, Integer::sum);
        }
        return k;
    }

    // ------------------------------------------------------------------ the marker and the server start
    public static void onJoin(ServerPlayer p) {
        try {
            var marker = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("warbuild.once");
            if (Files.deleteIfExists(marker)) { log("marker warbuild.once found: building both"); start(p.level().getServer(), p, "both"); }
            else if (Files.exists(runningFile())) {
                log("an unfinished build is on record (the game closed while building); /warbuild builds it again");
                p.sendSystemMessage(Component.literal("The last build of the city and the base did not finish. Type /warbuild to build them again."));
            }
        } catch (Exception e) { log("marker check failed: " + e); }
    }
}
