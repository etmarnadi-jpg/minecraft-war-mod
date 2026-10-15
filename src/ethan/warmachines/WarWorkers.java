package ethan.warmachines;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * War phase 12: three helper threads for pure planning work, so the server thread does less.
 * <p>
 * The rule (SPEC-12 item 3): a job gets COPIES of the data it needs, taken on the server thread; it never touches the
 * world, an entity or a map from its own thread. It returns a small "apply" step, and that step runs back on the server
 * thread at the start of a later tick ({@link #applyResults()}, called from START_SERVER_TICK). The queue is bounded: when it
 * is full the job runs on the server thread there and then, so nothing is ever dropped or late by more than a tick.
 */
public final class WarWorkers {
    private WarWorkers() {}

    private static final AtomicInteger N = new AtomicInteger();
    private static final ThreadPoolExecutor POOL = new ThreadPoolExecutor(3, 3, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(32), r -> {
        Thread t = new Thread(r, "war-worker-" + N.incrementAndGet());
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    }, new ThreadPoolExecutor.AbortPolicy());

    /** Apply steps waiting for the server thread. */
    private static final ConcurrentLinkedQueue<Runnable> RESULTS = new ConcurrentLinkedQueue<>();

    /** Self-test and reports: jobs done on the helpers, jobs that ran on the server thread because the queue was full, helper time. */
    public static final AtomicLong offThread = new AtomicLong(), inline = new AtomicLong(), workerNanos = new AtomicLong();
    /** Self-test (T-P4): the names of the threads that ran plan steps (never "Server thread"). */
    public static final java.util.Set<String> planThreads = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Runs {@code plan} on a helper thread; the Runnable it returns is run on the server thread at the start of a later tick.
     * The plan must only read the copies it was given (no world, no entities, no maps).
     */
    public static void submit(Supplier<Runnable> plan) {
        try {
            POOL.execute(() -> {
                long t0 = System.nanoTime();
                planThreads.add(Thread.currentThread().getName());
                Runnable apply;
                try { apply = plan.get(); }
                catch (RuntimeException e) { System.out.println("[war] worker job failed: " + e); return; }
                finally { workerNanos.addAndGet(System.nanoTime() - t0); }
                if (apply != null) RESULTS.add(apply);
                offThread.incrementAndGet();
            });
        } catch (RejectedExecutionException full) {
            inline.incrementAndGet();
            Runnable apply = plan.get();
            if (apply != null) apply.run();
        }
    }

    /** Server thread, start of every tick: the finished jobs' apply steps. */
    public static void applyResults() {
        Runnable r;
        while ((r = RESULTS.poll()) != null) {
            try { r.run(); }
            catch (RuntimeException e) { System.out.println("[war] worker apply failed: " + e); }
        }
    }

    /** Server stopping: results for a world that is going away are dropped. */
    public static void clear() { RESULTS.clear(); }

    /** One line for reports. */
    public static String stats() {
        return "war workers: " + offThread.get() + " jobs on the helper threads (" + String.format(java.util.Locale.ROOT, "%.1f", workerNanos.get() / 1e6)
                + " ms of their time), " + inline.get() + " on the server thread because the queue was full";
    }
}
