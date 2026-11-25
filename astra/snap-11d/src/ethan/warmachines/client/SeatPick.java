package ethan.warmachines.client;

import ethan.warmachines.entity.Machine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * War spec 07B: the crosshair finds a machine at any of its seats and over its whole long body (the helicopter's nose and
 * cabin, a Humvee's or the truck's bed), not only inside its square box. The game only looks at entities whose box is near
 * the look line, so a seat at the far end of a long machine was missed; this runs after the game's own pick (every frame,
 * from MinecraftMixin) and replaces a block or empty result with the machine when the look line meets it first, inside the
 * player's reach. Right-click then sends the normal interaction, and the server picks the seat he points at.
 */
public final class SeatPick {
    private SeatPick() {}

    /** Self-test: time spent (ns), frames looked at, frames the crosshair was moved onto a machine. */
    public static long nanos, calls, hits;

    public static void apply(Minecraft mc, float pt) {
        long t0 = System.nanoTime();
        try { run(mc, pt); } finally { nanos += System.nanoTime() - t0; calls++; }
    }

    private static void run(Minecraft mc, float pt) {
        Entity cam = mc.getCameraEntity();
        LocalPlayer p = mc.player;
        if (cam == null || p == null || mc.level == null || mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.ENTITY) return;
        double reach = p.entityInteractionRange();
        Vec3 eye = cam.getEyePosition(pt), dir = cam.getViewVector(pt);
        double limit = reach;
        if (mc.hitResult.getType() == HitResult.Type.BLOCK) limit = Math.min(limit, eye.distanceTo(mc.hitResult.getLocation()));
        Machine best = null;
        double bestT = limit;
        Entity mine = p.getVehicle();
        for (Machine m : mc.level.getEntitiesOfClass(Machine.class, new AABB(eye, eye).inflate(reach + 9), m -> m.isPickable() && m != mine)) {
            double t = m.pickAlong(eye, dir, bestT);
            // the server takes a right-click within reach + 3 of the box: stay inside that
            if (t >= 0 && t <= bestT && Math.sqrt(m.getBoundingBox().distanceToSqr(eye)) <= reach + 2.9) { bestT = t; best = m; }
        }
        // walking inside a big tank (it is hidden from his crosshair there): its seats still answer the crosshair
        Machine in = InsideTank.tank();
        if (in != null && mine == null) {
            double t = in.pickAlong(eye, dir, Math.min(bestT, 4.5));
            if (t >= 0 && t <= bestT) { bestT = t; best = in; }
        }
        if (best != null) {
            mc.hitResult = new EntityHitResult(best, eye.add(dir.scale(bestT)));
            mc.crosshairPickEntity = best;
            hits++;
        }
    }
}
