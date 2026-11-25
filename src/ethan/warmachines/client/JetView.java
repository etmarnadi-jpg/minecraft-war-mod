package ethan.warmachines.client;

import ethan.warmachines.PerfStats;
import ethan.warmachines.entity.FighterJet;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * War spec 03B: the jet pilot's view. In first person nothing of the jet is drawn (the renderer skips it) and the eye sits
 * above and ahead of the seat, over the nose. The field of view is a plain 90 in the seat, widening by up to 15 at top speed,
 * eased in and out. In third person the chase camera sits high and far behind (C cycles first person / chase / wide chase)
 * and looks at the point the cannons converge on, so the jet sits below the crosshair and never covers it; terrain pulls the
 * camera in, and if that brings it near the jet the jet is not drawn. Camera-only: the seat, the aim and the server never change.
 */
public final class JetView {
    private JetView() {}

    /** Self-test: the old view (jet drawn, vanilla camera, vanilla fov) to measure the "before" share. */
    public static volatile boolean classicView;
    /** Self-test: nothing of the jet drawn in any view (frame B of the pixel share check). */
    public static volatile boolean hideForTest;
    /** Self-test: the speed part of the field of view follows at once (no easing), so frames taken apart in time match. */
    public static volatile boolean instantForTest;

    /** The pilot's eye in jet mesh space (x right, y up from the wheels, -z ahead). The seat is (0, 1.66, -3.3), the eye was about (0, 2.7, -3.3). */
    public static final double[] EYE = {0, 3.0, -3.9};
    public static final double CHASE_DIST = 24, CHASE_UP = 6, WIDE_DIST = 40, WIDE_UP = 8;
    public static final float FOV = 90f, FOV_SPEED = 15f;
    /** The camera closer than this to the jet's middle (terrain pulled it in): the jet is not drawn. */
    public static final double NEAR = 9.0;

    /** Third person back: false = chase, true = wide chase. */
    public static boolean wide;
    /** Self-test: frames the pilot's eye was pulled back out of a wall in front. */
    public static volatile int eyePulled;
    /** Last camera mode label (self-test): "first", "chase", "wide", "front", "". */
    public static volatile String modeShown = "";
    /** Last chase camera distance actually used (self-test). */
    public static volatile double lastDist;
    public static volatile boolean camNear;
    /** Frames in which the hand was not drawn because the player sat in the jet (self-test). */
    public static volatile int handHidden;

    private static float seat, seatO, fovK, fovKO;
    private static final Quaternionf q = new Quaternionf();
    private static final Vector3f tmp = new Vector3f();

    /** The jet the local player sits in (the jet has one seat: its rider is the pilot), or null. */
    public static FighterJet jet(Minecraft mc) {
        return mc != null && mc.player != null && mc.player.getVehicle() instanceof FighterJet j ? j : null;
    }

    /** True when the local player sits in this jet and looks out of it in first person: the jet is not drawn. */
    public static boolean hideMesh(FighterJet j) {
        if (hideForTest) return true;
        if (classicView) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !j.hasPassenger(mc.player) || mc.getCameraEntity() != mc.player) return false;
        return mc.options.getCameraType().isFirstPerson() || camNear;
    }

    /** End of each client tick: ease the seat and speed parts of the field of view. */
    public static void tick(Minecraft mc) {
        seatO = seat; fovKO = fovK;
        FighterJet j = jet(mc);
        float want = j != null ? 1f : 0f;
        seat += Mth.clamp(want - seat, -0.1f, 0.1f);   // half a second in, half a second out
        float f = j == null ? 0f : (float) Mth.clamp((j.speedShown() - FighterJet.STALL) / (FighterJet.MAX - FighterJet.STALL), 0.0, 1.0);
        float eased = f * f * (3f - 2f * f);
        fovK += instantForTest ? eased - fovK : (eased - fovK) * 0.08f;
        if (j == null) modeShown = "";
    }

    /** The field of view: the game's own, blended toward 90 (+15 at top speed) while in the jet seat. */
    public static float fov(float partial, float vanilla) {
        float s = Mth.lerp(partial, seatO, seat);
        if (s <= 0.0005f || classicView) return vanilla;
        float k = Mth.lerp(partial, fovKO, fovK);
        return Mth.lerp(s, vanilla, FOV + FOV_SPEED * k);
    }

    /** Results of {@link #align}. */
    public static Vec3 outPos;
    public static float outYaw, outPitch;

    /**
     * Called after the game placed the camera. Returns 0 = leave it, 1 = move it to outPos, 2 = move it and turn it to outYaw/outPitch.
     */
    public static int align(Entity camEntity, float camYaw, float camPitch, float partial) {
        long t0 = System.nanoTime();
        camNear = false;
        if (classicView || !(camEntity instanceof LocalPlayer p) || !(p.getVehicle() instanceof FighterJet j)) return 0;
        Minecraft mc = Minecraft.getInstance();
        CameraType type = mc.options.getCameraType();
        double jx = Mth.lerp(partial, j.xo, j.getX()), jy = Mth.lerp(partial, j.yo, j.getY()), jz = Mth.lerp(partial, j.zo, j.getZ());
        int r;
        if (type.isFirstPerson()) {
            float yaw = Mth.rotLerp(partial, j.yRotO, j.getYRot()), pitch = Mth.lerp(partial, j.xRotO, j.getXRot()), roll = Mth.lerp(partial, j.rollO, j.roll);
            q.identity().rotateY((float) Math.toRadians(180f - yaw)).rotateX((float) Math.toRadians(-pitch)).rotateZ((float) Math.toRadians(-roll));
            q.transform(tmp.set((float) EYE[0], (float) (EYE[1] - FighterJet.PIVOT_Y), (float) EYE[2]));
            outPos = new Vec3(jx + tmp.x, jy + FighterJet.PIVOT_Y + tmp.y, jz + tmp.z);
            // phase 14 (drive run 3: he rolled a hangar jet nose first into the base's wall; the eye, over the nose, went
            // into the wall and his whole screen was black): a wall in front pulls the eye back toward the seat
            Vec3 pivot = new Vec3(jx, jy + FighterJet.PIVOT_Y, jz);
            var hit = mc.level.clip(new ClipContext(pivot, outPos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS) {
                Vec3 d = outPos.subtract(pivot);
                double len = d.length(), got = Math.max(0, hit.getLocation().distanceTo(pivot) - 0.4);
                if (len > 1e-6) { outPos = pivot.add(d.scale(got / len)); eyePulled++; }
            }
            modeShown = "first";
            r = 1;
        } else if (type.isMirrored()) {
            modeShown = "front";
            r = 0;
        } else {
            double dist = wide ? WIDE_DIST : CHASE_DIST, up = wide ? WIDE_UP : CHASE_UP;
            Vec3 pivot = new Vec3(jx, jy + FighterJet.PIVOT_Y, jz);
            Vec3 look = Vec3.directionFromRotation(camPitch, camYaw);
            Vec3 want = pivot.subtract(look.scale(dist)).add(0, up, 0);
            // terrain: pull the camera in toward the jet, half a block short of the first block in the way
            var hit = mc.level.clip(new ClipContext(pivot, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            Vec3 cam = want;
            if (hit.getType() != HitResult.Type.MISS) {
                Vec3 d = want.subtract(pivot);
                double len = d.length(), got = Math.max(0.5, hit.getLocation().distanceTo(pivot) - 0.5);
                cam = pivot.add(d.scale(got / len));
            }
            lastDist = cam.distanceTo(pivot);
            camNear = lastDist < NEAR;
            // look at the point the cannons converge on: the crosshair is where the rounds go, the jet sits below it
            Vec3 target = pivot.add(look.scale(FighterJet.CONVERGE));
            Vec3 d = target.subtract(cam);
            double h = Math.sqrt(d.x * d.x + d.z * d.z);
            outYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            outPitch = (float) -Math.toDegrees(Math.atan2(d.y, h));
            outPos = cam;
            modeShown = wide ? "wide" : "chase";
            r = 2;
        }
        PerfStats.CLIENT.add("jet-view", t0);
        return r;
    }

    /** Key C in the jet: first person, then chase, then wide chase, then first person again. */
    public static void cycle(Minecraft mc) {
        CameraType t = mc.options.getCameraType();
        if (t.isFirstPerson()) { wide = false; mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
        else if (t == CameraType.THIRD_PERSON_BACK && !wide) wide = true;
        else { wide = false; mc.options.setCameraType(CameraType.FIRST_PERSON); }
    }
}
