package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/**
 * The big tank's crew at work (SPEC-04B 4a): where each crew member's hands go, worked out from the tank's own moving
 * parts so they really hold them: the driver's fists on the tops of his two levers (and his feet on the pedals), the
 * gunner's on the cranks of his two hand wheels, the loader carrying a shell from the ready rack to the breech after
 * every shot and patting it, the commander with binoculars up, the medic bandaging when someone hurt stands in his
 * corner. Model space: px, y down from the neck (1.5 blocks above the feet), -z forward, +x the soldier's left.
 */
public final class TankCrewPose {
    private TankCrewPose() {}

    public static final int NONE = 0, DRIVER = 1, GUNNER = 2, LOADER = 3, COMMANDER = 4, MEDIC = 5, CODRIVER = 6;
    public static final int HELD_NONE = 0, HELD_BINOCULARS = 1, HELD_SHELL = 2, HELD_BANDAGE = 3;
    static final float NECK = 1.501f;

    /** Self-test: crew poses worked out, by role. */
    public static final int[] posed = new int[7];

    static void set(float[] a, float x, float y, float z) { a[0] = x; a[1] = y; a[2] = z; }

    static void lerp3(float[] out, float[] a, float[] b, float t) {
        for (int i = 0; i < 3; i++) out[i] = a[i] + (b[i] - a[i]) * t;
    }

    private static final float[] A = new float[3], B = new float[3], C = new float[3], D = new float[3];

    /** Fills the crew fields of the state for a soldier in seat `seat` of the big tank (renderer thread). */
    public static void extract(BigTank t, int seat, Soldier e, SoldierRenderState s, float partial) {
        s.tankRole = NONE;
        s.tankHeld = HELD_NONE;
        s.crewLean = 0f;
        s.crewHead = 0f;
        switch (seat) {
            case BigTank.DRIVER -> {
                s.tankRole = DRIVER;
                float lL = Mth.lerp(partial, t.leverLO, t.leverL), lR = Mth.lerp(partial, t.leverRO, t.leverR);
                lever(s.crewL, -1, lL);
                lever(s.crewR, 1, lR);
                s.crewLean = -4f;
                s.crewHead = 2f;
            }
            case BigTank.CODRIVER -> {
                s.tankRole = CODRIVER;
                set(s.crewR, -2.6f, 11.0f, -6.0f);
                set(s.crewL, 2.6f, 11.0f, -6.0f);
            }
            case BigTank.GUNNER -> {
                s.tankRole = GUNNER;
                float spin = Mth.lerp(partial, t.wheelSpinO, t.wheelSpin);
                wheel(s.crewL, 0, spin);
                wheel(s.crewR, 1, spin);
                s.crewLean = -6f;
                s.crewHead = 6f;
            }
            case BigTank.LOADER -> {
                s.tankRole = LOADER;
                s.isPassenger = false;   // he stands at the breech
                loader(s, Mth.lerp(partial, t.loadTO, t.loadT), t.loadT, e.tickCount + partial);
            }
            case BigTank.COMMANDER -> {
                s.tankRole = COMMANDER;
                s.tankHeld = HELD_BINOCULARS;
                // his swivel seat turns with his look; the binoculars stay at his eyes
                s.bodyRot = Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot);
                s.yRot = 0f;
                set(s.crewR, -2.0f, -3.2f, -6.2f);
                set(s.crewL, 2.0f, -3.2f, -6.2f);
            }
            case BigTank.MEDIC -> {
                s.tankRole = MEDIC;
                s.isPassenger = false;   // he stands by the bed
                if (t.medicBusy()) {
                    s.tankHeld = HELD_BANDAGE;
                    float a = (e.tickCount + partial) * 0.35f;
                    set(s.crewR, -1.2f + 2.2f * Mth.cos(a), 11.0f + 2.0f * Mth.sin(a), -8.5f);
                    set(s.crewL, 2.4f, 11.5f, -8.0f);
                    s.crewLean = -14f;
                    s.crewHead = 22f;
                } else {
                    set(s.crewR, -1.4f, 10.5f, -3.4f);
                    set(s.crewL, 1.4f, 10.5f, -3.4f);
                }
            }
            default -> { return; }
        }
        posed[s.tankRole]++;
    }

    /** The grip of the lever on side sd (-1 left, +1 right) pushed by `lever` (-1..1), from the driver's feet. */
    static void lever(float[] out, int sd, float lever) {
        double th = Math.toRadians(lever * 22f);
        double g = BigTank.LEVER_LEN - 0.08;
        double dx = sd * BigTank.LEVER_X;
        double dy = BigTank.LEVER_Y - BigTank.DECK_Y + g * Math.cos(th);
        double dz = BigTank.LEVER_Z - BigTank.DRIVER_FEET[2] - g * Math.sin(th);
        set(out, (float) (-dx * 16), (float) ((NECK - dy) * 16), (float) (dz * 16));
    }

    /** The crank of hand wheel i (0 left, 1 right) turned by spin (degrees), from the gunner's feet, turret frame. */
    static void wheel(float[] out, int i, float spin) {
        float[] w = BigTankMesh.HANDWHEELS[i];
        double phi = Math.toRadians(i == 0 ? spin : -spin);
        double r = BigTankMesh.HANDWHEEL_R;
        double dx = w[0] - BigTank.GUNNER_REL[0] + r * Math.cos(phi);
        double dy = w[1] - BigTank.DECK_Y + r * Math.sin(phi);
        double dz = w[2] - BigTank.GUNNER_REL[2] + 0.1;
        set(out, (float) (-dx * 16), (float) ((NECK - dy) * 16), (float) (dz * 16));
    }

    /** The breech's face, from the loader's feet (he faces it): {distance ahead, height}. */
    static final float BREECH_AHEAD, BREECH_UP;

    static {
        double[] b = BigTank.BREECH_REL, l = BigTank.LOADER_REL;
        double fx = b[0] + 0.35 - l[0], fz = b[2] - l[2];
        BREECH_AHEAD = (float) Math.hypot(fx, fz);
        BREECH_UP = (float) (b[1] - BigTank.DECK_Y);
    }

    /**
     * The loader: idle, one hand on the breech handle and one on the breech; after a shot (load 0..1): down to the ready
     * rack by his right side, the shell up and into the breech, a shove, then two pats.
     */
    static void loader(SoldierRenderState s, float load, float raw, float age) {
        float z = -BREECH_AHEAD * 16f + 1.0f, y = (NECK - BREECH_UP) * 16f;
        set(A, -2.2f, y, z);            // right hand on the breech
        set(B, 2.4f, y - 1.0f, z);      // left hand on the breech handle
        if (raw <= 0f) {
            System.arraycopy(A, 0, s.crewR, 0, 3);
            System.arraycopy(B, 0, s.crewL, 0, 3);
            s.crewHead = 12f;
            return;
        }
        set(C, -6.5f, 15.0f, 3.0f);     // right hand down at the rack
        set(D, -3.0f, 15.5f, 4.0f);     // left hand under the shell's nose
        if (load < 0.25f) {
            float k = load / 0.25f;
            lerp3(s.crewR, A, C, k);
            lerp3(s.crewL, B, D, k);
            s.crewLean = -18f * k;
            s.crewHead = 12f + 18f * k;
            if (k > 0.6f) s.tankHeld = HELD_SHELL;
        } else if (load < 0.65f) {
            float k = (load - 0.25f) / 0.4f;
            k = k * k * (3 - 2 * k);
            float[] r2 = {-1.0f, y + 0.5f, z + 2.0f}, l2 = {1.0f, y + 0.5f, z + 4.5f};
            lerp3(s.crewR, C, r2, k);
            lerp3(s.crewL, D, l2, k);
            s.crewLean = -18f * (1 - k);
            s.crewHead = 30f - 18f * k;
            s.tankHeld = HELD_SHELL;
        } else if (load < 0.78f) {
            float k = (load - 0.65f) / 0.13f;   // the shove home: both hands forward
            set(s.crewR, -1.0f, y + 0.5f, z + 2.0f - 3.0f * k);
            set(s.crewL, 1.0f, y + 0.5f, z + 4.5f - 3.0f * k);
            s.crewLean = -6f * k;
            s.crewHead = 12f;
            s.tankHeld = k < 0.7f ? HELD_SHELL : HELD_NONE;
        } else {
            float k = (load - 0.78f) / 0.22f;   // two pats on the breech
            float pat = Math.abs(Mth.sin(k * (float) Math.PI * 2f)) * 2.2f;
            set(s.crewR, A[0], A[1] - pat, A[2]);
            System.arraycopy(B, 0, s.crewL, 0, 3);
            s.crewHead = 12f;
        }
    }

    // ------------------------------------------------------------------ what is in the hands (drawn by SoldierGunLayer)
    static final JetMesh.Part BINOCULARS, SHELL, BANDAGE;

    static {
        JetMesh.B b = new JetMesh.B(false);
        for (int sd = -1; sd <= 1; sd += 2) {
            b.tube(new float[]{sd * 0.07f, 0, 0}, new float[]{sd * 0.07f, 0, -0.2f}, 0.05f, 0.06f, 10, JetMesh.patch(Kit.GUNMETAL), true, false);
            b.tube(new float[]{sd * 0.07f, 0, -0.2f}, new float[]{sd * 0.07f, 0, -0.22f}, 0.06f, 0.06f, 10, JetMesh.patch(Kit.LENS), false, true);
        }
        b.box(new float[]{-0.05f, -0.03f, -0.14f}, new float[]{0.05f, 0.03f, -0.06f}, JetMesh.patch(Kit.GUNMETAL));
        BINOCULARS = b.done();
        JetMesh.B sh = new JetMesh.B(false);
        sh.tube(new float[]{0, 0, 0.3f}, new float[]{0, 0, -0.18f}, 0.11f, 0.11f, 12, JetMesh.patch(Kit.BRASS), true, false);
        sh.tube(new float[]{0, 0, -0.18f}, new float[]{0, 0, -0.32f}, 0.1f, 0.09f, 12, JetMesh.patch(Kit.CAMO_D), false, false);
        sh.tube(new float[]{0, 0, -0.32f}, new float[]{0, 0, -0.52f}, 0.09f, 0.005f, 12, JetMesh.patch(Kit.CAMO_D), false, false);
        SHELL = sh.done();
        JetMesh.B bd = new JetMesh.B(false);
        bd.tube(new float[]{-0.06f, 0, 0}, new float[]{0.06f, 0, 0}, 0.05f, 0.05f, 10, JetMesh.patch(Kit.CANOPY_W), true, true);
        BANDAGE = bd.done();
    }

    /** Draws what this crew member holds, between his hands (model space, the pose at the model's root). */
    static void drawHeld(PoseStack pose, SubmitNodeCollector out, SoldierRenderState s, int light) {
        JetMesh.Part part = switch (s.tankHeld) {
            case HELD_BINOCULARS -> BINOCULARS;
            case HELD_SHELL -> SHELL;
            case HELD_BANDAGE -> BANDAGE;
            default -> null;
        };
        if (part == null) return;
        float mx, my, mz;
        if (s.tankHeld == HELD_BANDAGE) { mx = s.handR[0]; my = s.handR[1] - 1.2f; mz = s.handR[2] - 0.5f; }
        else { mx = (s.handR[0] + s.handL[0]) / 2; my = (s.handR[1] + s.handL[1]) / 2 - 1.0f; mz = (s.handR[2] + s.handL[2]) / 2; }
        pose.pushPose();
        pose.translate(mx / 16f, my / 16f, mz / 16f);
        if (s.tankHeld == HELD_SHELL) {
            // along the line from the right hand to the left (base at the right)
            float dx = s.handL[0] - s.handR[0], dy = s.handL[1] - s.handR[1], dz = s.handL[2] - s.handR[2];
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            if (len > 1e-3f) pose.rotate(new org.joml.Quaternionf().rotationTo(0, 0, -1, dx / len, dy / len, dz / len));
        }
        final JetMesh.Part pp = part;
        out.submitCustomGeometry(pose, SoldierGunLayer.SOLID, (p, vc) -> JetRenderer.draw(pp, p, vc, light, OverlayTexture.NO_OVERLAY));
        pose.popPose();
    }
}
