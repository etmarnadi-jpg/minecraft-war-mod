package ethan.warmachines;

import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/**
 * War phase 11F: counts rotations that were not finite numbers (NaN, Infinity) and were ignored by
 * {@code RotationGuardMixin}. The first 3 times for each calling place it logs the entity and where the value came from;
 * once a minute one summary line (only when there were any). Tests read {@link #count}.
 */
public final class RotationGuard {
    private RotationGuard() {}

    /** Every non-finite rotation ignored since the game started (server and client). */
    public static volatile int count;
    private static int sinceLine;
    private static long lineAt;
    private static final Map<String, Integer> SITES = new HashMap<>();

    public static synchronized void bad(Entity e, String what, float v) {
        count++;
        sinceLine++;
        StackTraceElement[] st = new Throwable().getStackTrace();
        // the first frame outside the guard and the mixin's own method
        String site = "?";
        StringBuilder chain = new StringBuilder();
        int shown = 0;
        for (StackTraceElement s : st) {
            String c = s.getClassName();
            if (c.equals(RotationGuard.class.getName()) || c.equals("net.minecraft.world.entity.Entity") && (s.getMethodName().equals("setYRot") || s.getMethodName().equals("setXRot"))) continue;
            if (site.equals("?")) site = c + "." + s.getMethodName() + ":" + s.getLineNumber();
            if (shown++ < 8) chain.append(shown == 1 ? "" : " <- ").append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(s.getMethodName()).append(':').append(s.getLineNumber());
        }
        int n = SITES.merge(site, 1, Integer::sum);
        if (n <= 3) System.out.println("[nanguard] " + what + " " + v + " ignored for " + e.getType().toShortString() + " at " + e.blockPosition().toShortString()
                + (e.level().isClientSide() ? " (client)" : " (server)") + ": " + chain);
        long now = System.currentTimeMillis();
        if (now - lineAt > 60_000) {
            if (lineAt != 0 && sinceLine > 0) System.out.println("[nanguard] " + sinceLine + " non-finite rotations ignored in the last minute (" + count + " in all, " + SITES.size() + " places)");
            lineAt = now;
            sinceLine = 0;
        }
    }
}
