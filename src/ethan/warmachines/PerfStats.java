package ethan.warmachines;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tick cost of every war system (SPEC-12 "Rule for EVERY phase", R33). A system adds the nanoseconds it spent with
 * {@link #add(String, long)}; at the end of each tick {@link #endTick()} folds that tick's total per system into its
 * average and worst; once a minute (1200 ticks) one line per system is printed:
 * {@code [perf] name avg=x.xx ms max=y.yy ms n=ticks} and the numbers start again.
 * Two books: SERVER (the server thread) and CLIENT (the game's own thread: the pilot's flight and the jet drawing).
 * Not thread safe on purpose: each book is only touched by its own thread.
 */
public final class PerfStats {
    public static final PerfStats SERVER = new PerfStats("server");
    public static final PerfStats CLIENT = new PerfStats("client");

    /** The book for the side this level runs on. */
    public static PerfStats of(net.minecraft.world.level.Level level) {
        return level.isClientSide() ? CLIENT : SERVER;
    }

    private static final class Sys {
        long tickNanos;      // this tick so far
        boolean ran;
        long sumNanos, maxNanos;
        long cleanMaxNanos;  // phase 12: the worst tick with no garbage-collection pause in it
        int ticks;
        // last finished minute, for tests and reports
        double lastAvgMs = -1, lastMaxMs = -1, lastCleanMaxMs = -1;
        int lastTicks;
    }

    private final String side;
    private final Map<String, Sys> systems = new LinkedHashMap<>();
    private int ticks;
    /** Phase 12: garbage collections so far (all collectors), read once a tick; a tick in which one ran is tagged. */
    private long gcSeen = -1;
    private static final java.util.List<java.lang.management.GarbageCollectorMXBean> GCS = java.lang.management.ManagementFactory.getGarbageCollectorMXBeans();

    private static long gcCount() {
        long n = 0;
        for (var b : GCS) n += Math.max(0, b.getCollectionCount());
        return n;
    }

    private PerfStats(String side) { this.side = side; }

    /** Adds the time since startNanos (System.nanoTime()) to a system's cost this tick. */
    public void add(String name, long startNanos) {
        Sys s = systems.computeIfAbsent(name, k -> new Sys());
        s.tickNanos += System.nanoTime() - startNanos;
        s.ran = true;
    }

    /** Call once per tick (server: END_SERVER_TICK; client: end of the client tick). */
    public void endTick() {
        // phase 12: a garbage-collection pause stops every thread wherever it is; the system that happened to be running
        // carries it. Ticks with a collection are left out of the "clean" worst (the T-C golem spike of phase 11D).
        long g = gcCount();
        boolean gc = gcSeen >= 0 && g != gcSeen;
        gcSeen = g;
        for (Sys s : systems.values()) {
            if (!s.ran) continue;
            s.sumNanos += s.tickNanos;
            if (s.tickNanos > s.maxNanos) s.maxNanos = s.tickNanos;
            if (!gc && s.tickNanos > s.cleanMaxNanos) s.cleanMaxNanos = s.tickNanos;
            s.ticks++;
            s.tickNanos = 0;
            s.ran = false;
        }
        if (++ticks >= 1200) print();
    }

    private void print() {
        ticks = 0;
        for (Map.Entry<String, Sys> e : systems.entrySet()) {
            Sys s = e.getValue();
            if (s.ticks == 0) continue;
            s.lastAvgMs = s.sumNanos / 1e6 / s.ticks;
            s.lastMaxMs = s.maxNanos / 1e6;
            s.lastCleanMaxMs = s.cleanMaxNanos / 1e6;
            s.lastTicks = s.ticks;
            System.out.println(String.format(java.util.Locale.ROOT, "[perf] %s avg=%.3f ms max=%.3f ms n=%d (%s)%s",
                    e.getKey(), s.lastAvgMs, s.lastMaxMs, s.ticks, side,
                    s.cleanMaxNanos < s.maxNanos ? String.format(java.util.Locale.ROOT, " worst without a GC pause %.3f ms", s.lastCleanMaxMs) : ""));
            s.sumNanos = 0;
            s.maxNanos = 0;
            s.cleanMaxNanos = 0;
            s.ticks = 0;
        }
    }

    /** Average ms per tick so far this minute (or the last minute's if none yet); -1 if never ran. For tests. */
    public double avgMs(String name) {
        Sys s = systems.get(name);
        if (s == null) return -1;
        return s.ticks > 0 ? s.sumNanos / 1e6 / s.ticks : s.lastAvgMs;
    }

    /** Worst ms in one tick so far this minute (or the last minute's). For tests. */
    public double maxMs(String name) {
        Sys s = systems.get(name);
        if (s == null) return -1;
        return s.ticks > 0 ? s.maxNanos / 1e6 : s.lastMaxMs;
    }

    /** Worst ms in one tick with no garbage collection in it, so far this minute (or the last minute's). For tests. */
    public double cleanMaxMs(String name) {
        Sys s = systems.get(name);
        if (s == null) return -1;
        return s.ticks > 0 ? s.cleanMaxNanos / 1e6 : s.lastCleanMaxMs;
    }

    /** Prints the lines now (end of a test). */
    public void flush() { print(); }
}
