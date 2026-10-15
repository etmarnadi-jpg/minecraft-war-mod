package ethan.warmachines.client;

import ethan.warmachines.entity.Soldier;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;

/**
 * How a soldier holds his gun (war spec 05, "exact poses"). Worked out once a frame from the render state, used by the
 * model (arms reach the hands' targets, head), by the renderer (the body turned side-on and leaned back, through
 * setupRotations so the armour follows) and by the gun layer (the gun's place).
 * <p>Model space: px (1/16 block), y down, the face toward -z, the person's right toward -x; the shoulders' pivots are at
 * (-5, 2, 0) and (5, 2, 0), the neck at 0. "Stance" turns the whole body to the right by that many degrees (negative: to the
 * left); the gun still points where the soldier looks, so in the turned body's frame forward is (sin s, 0, -cos s).
 * <ul>
 * <li>AK, aiming: the stock in the LEFT shoulder, the LEFT hand on the grip (it shoots), the RIGHT arm forward on the
 * handguard, the body turned with the right shoulder forward, the head down to the sights and tilted to the stock.</li>
 * <li>AK, not aiming: across the chest on its sling, muzzle down to the right, left hand on the grip, right hand on the
 * handguard. Reloading: the rifle down and in, the right hand at the magazine.</li>
 * <li>Machine gun: right hand on the top carry handle, left hand on the front top handle, at belly height, the body
 * turned left shoulder forward and leaned back under the weight; shudders while firing.</li>
 * <li>Pistol: both hands together, arms straight forward when aiming; relaxed, the right hand down at the hip with the
 * pistol pointing at the ground and the left arm free.</li>
 * </ul>
 */
public final class SoldierPose {
    private SoldierPose() {}

    static final class P {
        float stance, lean, headPitch, headRoll;
        final float[] o = new float[3], f = new float[3], u = new float[3], hr = new float[3], hl = new float[3];
        boolean leftFree;
    }

    /** Forward when the body is turned by stance degrees, pitched down by pitch degrees. */
    static void fwd(float[] out, float stance, float pitch) {
        float s = stance * Mth.DEG_TO_RAD, p = pitch * Mth.DEG_TO_RAD;
        out[0] = Mth.sin(s) * Mth.cos(p);
        out[1] = Mth.sin(p);
        out[2] = -Mth.cos(s) * Mth.cos(p);
    }

    /** u = the hint made square to f and unit length (the gun's "down"). */
    static void down(float[] u, float[] f, float hx, float hy, float hz) {
        float d = hx * f[0] + hy * f[1] + hz * f[2];
        u[0] = hx - d * f[0]; u[1] = hy - d * f[1]; u[2] = hz - d * f[2];
        norm(u);
    }

    static void norm(float[] a) {
        float l = Mth.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        if (l < 1e-6f) { a[0] = 0; a[1] = 1; a[2] = 0; return; }
        a[0] /= l; a[1] /= l; a[2] /= l;
    }

    /** out = base + a*fa + b*ub (f and u of the pose). */
    static void at(float[] out, float[] base, P p, float along, float below) {
        for (int i = 0; i < 3; i++) out[i] = base[i] + p.f[i] * along + p.u[i] * below;
    }

    static void set(float[] a, float x, float y, float z) { a[0] = x; a[1] = y; a[2] = z; }

    // the AK's stock is 5.4 px behind its grip; the machine gun's front handle 3.9 px ahead of the rear one
    static final float AK_K = GunMesh.SOLDIER_AK_Z * 16f, AK_KY = GunMesh.SOLDIER_AK_XY * 16f;
    static final float AK_STOCK = GunMesh.AK_BUTT_Z * AK_K;
    static final float MG_FRONT = -GunMesh.MG_FRONT_HANDLE_Z * GunMesh.SOLDIER_MG_SCALE * 16f;
    /** The fists' targets on the AK (gun space, along -z = forward, then down): the pistol grip, and under the handguard. */
    static final float AK_GRIP_BACK = 0.075f, AK_GRIP_DOWN = 0.075f, AK_FRONT = 0.24f, AK_FRONT_DOWN = 0.03f;

    private static void akAim(P p, float pitch) {
        // bladed stance: the body turned 60 degrees, the stock in the left shoulder pocket (just inside and in front of the
        // left shoulder, high), the left fist on the pistol grip by the cheek, the right fist under the handguard; both
        // elbows bent (about 115 and 95 degrees), the head down on the stock
        p.stance = -60f;
        p.lean = -3f;
        fwd(p.f, p.stance, pitch);
        down(p.u, p.f, 0, 1, 0);
        float[] butt = {3.5f, 0.8f, -1.0f};
        at(p.o, butt, p, AK_STOCK, 0);
        at(p.hl, p.o, p, -AK_GRIP_BACK * AK_K, AK_GRIP_DOWN * AK_KY);
        at(p.hr, p.o, p, AK_FRONT * AK_K, AK_FRONT_DOWN * AK_KY);
        p.headPitch = 10f;
        p.headRoll = 14f;
    }

    private static void akCarry(P p, float walkBob) {
        p.stance = -12f;
        set(p.f, -0.45f, 0.75f, -0.48f);
        norm(p.f);
        down(p.u, p.f, 0.25f, 0.25f, -1f);
        float[] grip = {2.0f, 8.0f + walkBob, -5.0f};
        at(p.o, grip, p, AK_GRIP_BACK * AK_K, -AK_GRIP_DOWN * AK_KY);
        set(p.hl, grip[0], grip[1], grip[2]);
        at(p.hr, p.o, p, AK_FRONT * AK_K, AK_FRONT_DOWN * AK_KY);
    }

    private static void akReload(P p) {
        p.stance = -35f;
        fwd(p.f, p.stance, 38f);
        down(p.u, p.f, 0, 1, 0);
        float[] butt = {3.0f, 4.2f, -3.6f};
        at(p.o, butt, p, AK_STOCK, 0);
        at(p.hl, p.o, p, -AK_GRIP_BACK * AK_K, AK_GRIP_DOWN * AK_KY);
        at(p.hr, p.o, p, 0.13f * AK_K, 0.2f * AK_KY);   // at the magazine
        p.headPitch = 30f;
    }

    private static void mg(P p, float pitch, boolean aiming, float walkBob) {
        // left shoulder forward, the body turned 60 degrees and leaned back under the weight; the gun at the right side of the
        // chest with its motor past the right hip; the right fist closed on the carry handle, the left on the T handle, both
        // elbows bent; the sling over the left shoulder (SoldierGunLayer)
        p.stance = 60f;
        p.lean = aiming ? 7f : 5f;
        fwd(p.f, p.stance, aiming ? 3f + pitch * 0.5f : 10f);
        down(p.u, p.f, 0, 1, 0);
        // hung low at the right hip on the sling: the right fist closed on top of the carry handle (elbow back, upper arm
        // hanging), the left arm reaching across and down onto the front T handle; the bars run through the fists' lower
        // halves with their ends showing either side
        set(p.o, -2.5f, (aiming ? 8.8f : 9.2f) + walkBob, -2.0f);
        at(p.hr, p.o, p, 0f, -1.0f);
        at(p.hl, p.o, p, MG_FRONT, -1.0f);
    }

    private static void mgReload(P p) {
        mg(p, 0, false, 0);
        // the left hand down on the ammo box's lid (the box is on the gun's right: gun +x = u x f)
        float[] gx = {p.u[1] * p.f[2] - p.u[2] * p.f[1], p.u[2] * p.f[0] - p.u[0] * p.f[2], p.u[0] * p.f[1] - p.u[1] * p.f[0]};
        for (int i = 0; i < 3; i++) p.hl[i] = p.o[i] + gx[i] * 2.4f + p.u[i] * 1.6f - p.f[i] * 0.7f;
        p.headPitch = 25f;
    }

    private static void pistolAim(P p, float pitch) {
        p.stance = 0f;
        fwd(p.f, 0, pitch);
        down(p.u, p.f, 0, 1, 0);
        float[] m = {0, 2.8f, 0};
        for (int i = 0; i < 3; i++) m[i] += p.f[i] * 9.0f;
        set(p.hr, m[0] - 0.9f, m[1], m[2]);
        set(p.hl, m[0] + 0.9f, m[1], m[2]);
        at(p.o, m, p, -0.2f, -1.9f);   // the grip down in the two fists, the slide on top of them and out in front
    }

    private static void pistolLow(P p) {
        p.stance = 0f;
        set(p.f, 0f, 0.9f, -0.44f);
        norm(p.f);
        down(p.u, p.f, 0, -0.2f, 1f);
        set(p.hr, -5.6f, 10.4f, -2.2f);
        at(p.o, p.hr, p, 0, -1.0f);
        set(p.hl, 6.0f, 10.8f, 0.5f);
        p.leftFree = true;
    }

    private static void pistolReload(P p) {
        p.stance = 0f;
        set(p.f, 0f, -0.45f, -0.89f);
        norm(p.f);
        down(p.u, p.f, 0, 1, 0);
        float[] m = {0, 6.0f, -7.0f};
        set(p.hr, m[0] - 0.6f, m[1], m[2]);
        at(p.hl, m, p, 0, 2.6f);
        at(p.o, p.hr, p, 0, -1.0f);
        p.headPitch = 25f;
    }

    /** How far behind his pintle a door gunner sits (blocks; Helicopter.GUNNER_BACK) and the pintle's height above his feet. */
    static final float DOOR_BACK = (float) ethan.warmachines.entity.Helicopter.GUNNER_BACK,
            DOOR_UP = (float) (ethan.warmachines.entity.Helicopter.DOOR_GUN[0][1] - ethan.warmachines.entity.Helicopter.FEET_Y);

    /**
     * At a helicopter's door gun, seated: the gun turns on its pintle in front of him (the pintle fixed, the gun pitched
     * about it), the right fist on the rear carry handle and the left on the front T handle. Reloading: the left hand
     * down on the ammo box.
     */
    static void doorGun(P p, float pitch, boolean reload) {
        p.stance = 0f;
        p.lean = -5f;
        fwd(p.f, 0, Mth.clamp(pitch, -25f, 70f));
        down(p.u, p.f, 0, 1, 0);
        float[] pivot = {0, (1.5f - DOOR_UP) * 16f, -DOOR_BACK * 16f};
        float up = HeliRenderer.GUN_UP * 16f, back = HeliRenderer.GUN_BACK * 16f;
        for (int i = 0; i < 3; i++) p.o[i] = pivot[i] - p.u[i] * up - p.f[i] * back;
        at(p.hr, p.o, p, 0f, -1.0f);
        at(p.hl, p.o, p, MG_FRONT, -1.0f);
        if (reload) {
            float[] gx = {p.u[1] * p.f[2] - p.u[2] * p.f[1], p.u[2] * p.f[0] - p.u[0] * p.f[2], p.u[0] * p.f[1] - p.u[1] * p.f[0]};
            for (int i = 0; i < 3; i++) p.hl[i] = p.o[i] + gx[i] * 2.4f + p.u[i] * 1.6f - p.f[i] * 0.7f;
        }
        p.headPitch = Mth.clamp(pitch, -25f, 70f) * 0.3f;
    }

    /** Flying the helicopter: the right fist on the cyclic between the knees, the left on the collective by the seat. */
    static void heliPilot(P p) {
        p.stance = 0f;
        set(p.f, 0, 0, -1);
        set(p.u, 0, 1, 0);
        set(p.hr, -1.0f, 10.0f, -4.0f);
        set(p.hl, 6.5f, 10.5f, -2.0f);
        set(p.o, 0, 0, 0);
        p.headPitch = 6f;
    }

    /** Under the canopy: both fists up on the risers above the shoulders, looking down at the ground. */
    static void chute(P p) {
        p.stance = 0f;
        set(p.f, 0, 0, -1);
        set(p.u, 0, 1, 0);
        set(p.hr, -3.4f, -6.6f, 0.6f);
        set(p.hl, 3.4f, -6.6f, 0.6f);
        set(p.o, 0, 0, 0);
        p.headPitch = 25f;
    }

    /** Phase 11C, on the fast-rope: both fists on the rope in front of his face, one above the other, looking down past them. */
    static void rope(P p) {
        p.stance = 0f;
        set(p.f, 0, 0, -1);
        set(p.u, 0, 1, 0);
        set(p.hr, -0.4f, -10.0f, -4.6f);
        set(p.hl, 0.4f, -4.5f, -4.6f);
        set(p.o, 0, 0, 0);
        p.headPitch = 35f;
    }

    /** The Humvee roof gun's turning point ahead of and above the gunner's feet (blocks) and its scale. */
    static final float HV_FWD = (float) (ethan.warmachines.entity.Humvee.PIVOT_FWD + ethan.warmachines.entity.Humvee.GUNNER_BACK),
            HV_UP = (float) (ethan.warmachines.entity.Humvee.PIVOT_Y - ethan.warmachines.entity.Humvee.GUNNER_FEET);

    /**
     * Standing in the gun Humvee's hatch: the gun (drawn by the Humvee) turns with him and tilts about its pivot in front of
     * his chest; both fists on the two spade grips at the back of the gun, elbows out and down, the head over the sights.
     */
    static void humveeGun(P p, float pitch) {
        p.stance = 0f;
        p.lean = 0f;
        fwd(p.f, 0, pitch);
        down(p.u, p.f, 0, 1, 0);
        float k = MotorMesh.MG_SCALE * 16f;
        float[] pivot = {0, (1.5f - HV_UP) * 16f, -HV_FWD * 16f};
        // the gun's origin (the top of its carry handle) is above the barrel axis
        for (int i = 0; i < 3; i++) p.o[i] = pivot[i] + p.u[i] * GunMesh.MG_AXIS_Y * k;
        float[] gx = {p.u[1] * p.f[2] - p.u[2] * p.f[1], p.u[2] * p.f[0] - p.u[0] * p.f[2], p.u[0] * p.f[1] - p.u[1] * p.f[0]};
        for (int i = 0; i < 3; i++) {
            float base = p.o[i] - p.u[i] * GunMesh.SPADE_Y * k - p.f[i] * GunMesh.SPADE_Z * k;
            p.hr[i] = base + gx[i] * GunMesh.SPADE_X * k;
            p.hl[i] = base - gx[i] * GunMesh.SPADE_X * k;
        }
        p.headPitch = pitch * 0.5f;
    }

    /** Sitting on a bench facing in: the rifle upright between the knees, muzzle up, both hands on it. */
    static void benchSit(P p) {
        p.stance = 0f;
        p.lean = 0f;
        set(p.f, 0.12f, -1f, -0.1f);
        norm(p.f);
        down(p.u, p.f, 0, 0, -1f);
        set(p.o, 0.3f, 9.6f, -5.4f);
        set(p.hl, p.o[0], p.o[1], p.o[2]);
        at(p.hl, p.o, p, -AK_GRIP_BACK * AK_K, AK_GRIP_DOWN * AK_KY);
        at(p.hr, p.o, p, AK_FRONT * AK_K, AK_FRONT_DOWN * AK_KY);
        p.headPitch = 8f;
    }

    private static void lerp(P a, P b, float t) {
        a.stance += (b.stance - a.stance) * t;
        a.lean += (b.lean - a.lean) * t;
        a.headPitch += (b.headPitch - a.headPitch) * t;
        a.headRoll += (b.headRoll - a.headRoll) * t;
        for (int i = 0; i < 3; i++) {
            a.o[i] += (b.o[i] - a.o[i]) * t;
            a.f[i] += (b.f[i] - a.f[i]) * t;
            a.u[i] += (b.u[i] - a.u[i]) * t;
            a.hr[i] += (b.hr[i] - a.hr[i]) * t;
            a.hl[i] += (b.hl[i] - a.hl[i]) * t;
        }
        a.leftFree = t < 0.5f ? a.leftFree : b.leftFree;
        norm(a.f);
        down(a.u, a.f, a.u[0], a.u[1], a.u[2]);
    }

    private static float ease(float t) { return t * t * (3 - 2 * t); }

    /** Works out the pose into the state (after the vanilla fields are filled). */
    public static void compute(SoldierRenderState s) {
        float pitch = Mth.clamp(s.xRot, -60f, 60f);
        float bob = Mth.cos(s.walkAnimationPos * 0.6662f * 2f) * 0.35f * Math.min(1f, s.walkAnimationSpeed);
        P base = new P(), aim = new P(), rel = new P();
        float scale;
        s.noGun = false;
        if (s.tankRole != 0) {
            // the big tank's crew at their work (TankCrewPose): no gun in the hands
            s.posed = true;
            s.noGun = true;
            s.stance = 0f; s.lean = s.crewLean; s.headPitch = s.crewHead; s.headRoll = 0f; s.leftFree = false;
            System.arraycopy(s.crewR, 0, s.handR, 0, 3);
            System.arraycopy(s.crewL, 0, s.handL, 0, 3);
            boolean out = s.tankRole == TankCrewPose.DRIVER || s.tankRole == TankCrewPose.GUNNER;
            set(s.poleR, -0.6f, out ? 0.5f : 1f, out ? 0.6f : 0.2f);
            set(s.poleL, 0.6f, out ? 0.5f : 1f, out ? 0.6f : 0.2f);
            return;
        }
        if (s.chute || s.rope || s.heliPilot || s.kind == Soldier.Kind.PILOT) {
            // no gun: the pilot never carries one (SPEC-07); a paratrooper's rifle is slung while he hangs under the canopy
            // or slides down a fast-rope
            if (!s.chute && !s.rope && !s.heliPilot) { s.posed = false; s.noGun = true; return; }
            if (s.rope) rope(base); else if (s.chute) chute(base); else heliPilot(base);
            s.posed = true;
            s.noGun = true;
            s.stance = base.stance; s.lean = base.lean; s.headPitch = base.headPitch; s.headRoll = 0f; s.leftFree = false;
            System.arraycopy(base.hr, 0, s.handR, 0, 3);
            System.arraycopy(base.hl, 0, s.handL, 0, 3);
            set(s.poleR, -0.6f, 1f, 0.2f);
            set(s.poleL, 0.6f, 1f, 0.2f);
            return;
        }
        if (s.humveeGunner) {
            humveeGun(base, Mth.clamp(s.xRot, -ethan.warmachines.entity.Humvee.GUN_UP, ethan.warmachines.entity.Humvee.GUN_DOWN));
            s.posed = true;
            s.noGun = true;
            s.stance = 0f; s.lean = 0f; s.headPitch = base.headPitch; s.headRoll = 0f; s.leftFree = false;
            System.arraycopy(base.hr, 0, s.handR, 0, 3);
            System.arraycopy(base.hl, 0, s.handL, 0, 3);
            set(s.poleR, -0.9f, 0.8f, 0.4f);
            set(s.poleL, 0.9f, 0.8f, 0.4f);
            return;
        }
        boolean longGun = s.kind != Soldier.Kind.GUNNER && s.kind != Soldier.Kind.PISTOLEER && s.kind != Soldier.Kind.PILOT
                && s.kind != Soldier.Kind.MEDIC && s.kind != Soldier.Kind.ENGINEER;
        if (s.benchSit && longGun && s.aim < 0.5f && s.reload < 0.5f) {
            benchSit(base);
            s.posed = true;
            s.stance = 0f; s.lean = 0f; s.headPitch = base.headPitch; s.headRoll = 0f; s.leftFree = false;
            System.arraycopy(base.hr, 0, s.handR, 0, 3);
            System.arraycopy(base.hl, 0, s.handL, 0, 3);
            System.arraycopy(base.o, 0, s.gunO, 0, 3);
            s.gunScale = s.kind == Soldier.Kind.SNIPER ? 1f : GunMesh.SOLDIER_AK_XY;
            s.gunScaleZ = s.kind == Soldier.Kind.SNIPER ? 1f : GunMesh.SOLDIER_AK_Z;
            set(s.poleR, -0.6f, 1f, 0.2f);
            set(s.poleL, 0.6f, 1f, 0.2f);
            rotation(s, base.f, base.u);
            return;
        }
        switch (s.kind) {
            case GUNNER -> {
                if (s.doorGunner) {
                    doorGun(base, pitch, false);
                    doorGun(aim, pitch, false);
                    doorGun(rel, pitch, true);
                    scale = GunMesh.SOLDIER_MG_SCALE;
                    break;
                }
                mg(base, pitch, false, bob);
                mg(aim, pitch, true, bob * 0.5f);
                mgReload(rel);
                scale = GunMesh.SOLDIER_MG_SCALE;
            }
            case PISTOLEER, PILOT, MEDIC, ENGINEER -> {
                pistolLow(base);
                pistolAim(aim, pitch);
                pistolReload(rel);
                scale = GunMesh.SOLDIER_PISTOL_SCALE;
            }
            default -> {
                akCarry(base, bob);
                akAim(aim, pitch);
                akReload(rel);
                scale = GunMesh.SOLDIER_AK_XY;
            }
        }
        lerp(base, aim, ease(s.aim));
        lerp(base, rel, ease(s.reload));
        P p = base;
        // recoil: the gun kicks back along itself (the pistol's muzzle also flips up); the machine gun shudders
        float r = s.recoil;
        if (r > 0.01f) {
            float back = switch (s.kind) { case GUNNER -> 0.35f; case PISTOLEER, PILOT, MEDIC, ENGINEER -> 0.7f; case SNIPER -> 1.4f; default -> 0.9f; } * r;
            for (int i = 0; i < 3; i++) p.o[i] -= p.f[i] * back;
            if (s.kind == Soldier.Kind.PISTOLEER || s.kind == Soldier.Kind.PILOT || s.kind == Soldier.Kind.MEDIC || s.kind == Soldier.Kind.ENGINEER) {
                for (int i = 0; i < 3; i++) p.f[i] -= p.u[i] * 0.22f * r;
                norm(p.f);
                down(p.u, p.f, p.u[0], p.u[1], p.u[2]);
            }
            for (int i = 0; i < 3; i++) { p.hr[i] -= p.f[i] * back * 0.7f; p.hl[i] -= p.f[i] * back * 0.7f; }
        }
        if (s.kind == Soldier.Kind.GUNNER && s.firing) {
            float j = (s.flicker % 3 - 1) * 0.18f, k = ((s.flicker * 7) % 3 - 1) * 0.15f;
            p.o[0] += j; p.o[1] += k;
            p.hr[0] += j; p.hr[1] += k; p.hl[0] += j; p.hl[1] += k;
        }
        s.posed = true;
        s.stance = p.stance;
        s.lean = p.lean;
        s.headPitch = p.headPitch;
        s.headRoll = p.headRoll;
        s.leftFree = p.leftFree;
        System.arraycopy(p.hr, 0, s.handR, 0, 3);
        System.arraycopy(p.hl, 0, s.handL, 0, 3);
        System.arraycopy(p.o, 0, s.gunO, 0, 3);
        s.gunScale = s.kind == Soldier.Kind.SNIPER ? 1f : scale;
        s.gunScaleZ = s.kind == Soldier.Kind.SNIPER ? 1f : s.kind == Soldier.Kind.RIFLEMAN ? GunMesh.SOLDIER_AK_Z : scale;
        // the machine gunner's elbows go out and back (fists down onto the top handles); everyone else's down and out
        boolean mgHold = s.kind == Soldier.Kind.GUNNER && s.reload < 0.5f;
        set(s.poleR, -0.6f, mgHold ? 0f : 1f, mgHold ? 0.8f : 0.2f);
        set(s.poleL, mgHold ? 0.7f : 0.6f, mgHold ? -0.3f : 1f, mgHold ? -0.6f : 0.2f);
        if (s.doorGunner) { set(s.poleR, -0.8f, 1f, 0.3f); set(s.poleL, 0.8f, 1f, 0.3f); }
        rotation(s, p.f, p.u);
    }

    /** The rotation taking gun space (+x right, +y up, -z forward) to model space: columns u x f, -u, -f. */
    static void rotation(SoldierRenderState s, float[] f, float[] u) {
        float[] x = {u[1] * f[2] - u[2] * f[1], u[2] * f[0] - u[0] * f[2], u[0] * f[1] - u[1] * f[0]};
        Matrix3f m = new Matrix3f(x[0], x[1], x[2], -u[0], -u[1], -u[2], -f[0], -f[1], -f[2]);
        s.gunQ.setFromNormalized(m);
    }
}
