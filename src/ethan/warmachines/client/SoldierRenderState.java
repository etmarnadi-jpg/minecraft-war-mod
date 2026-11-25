package ethan.warmachines.client;

import ethan.warmachines.entity.Soldier;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.joml.Quaternionf;

/** What a soldier's renderer needs for one frame, including the pose worked out by {@link SoldierPose}. */
public class SoldierRenderState extends HumanoidRenderState {
    public Soldier.Kind kind = Soldier.Kind.RIFLEMAN;
    public int variant, face, flags;
    public float spin, spinSpeed, recoil, aim, reload;
    public boolean firing;
    /** Changes each frame while firing (muzzle flash flicker). */
    public int flicker;

    // ---- the pose (model space, px, y down; see SoldierPose)
    public boolean posed;
    /** Body turned (degrees, model Ry) and leaned back (degrees). */
    public float stance, lean;
    /** Hand targets (px), and whether the left arm is left to swing. */
    public final float[] handR = new float[3], handL = new float[3];
    public boolean leftFree;
    public float headPitch, headRoll;
    /** The gun: origin (px), rotation (gun space to model space), scale. */
    public final float[] gunO = new float[3];
    public final Quaternionf gunQ = new Quaternionf();
    public float gunScale = 1f;
    /** The gun's scale along its length (the AK is drawn thicker than it is longer, see GunMesh.SOLDIER_AK_*). */
    public float gunScaleZ = 1f;
    /** Which way each elbow bends (model space; made square to the shoulder-to-fist line). */
    public final float[] poleR = {-0.6f, 1f, 0.2f}, poleL = {0.6f, 1f, 0.2f};
    /** War phase 7: at a helicopter's door gun, flying one, aircrew (the headset), under a parachute; no gun to draw. */
    public boolean doorGunner, heliPilot, aircrew, chute, noGun;
    /** Phase 11C: sliding down a fast-rope (both hands on the rope in front of him). */
    public boolean rope;
    /** Ethan, 16 Oct 2026: 0 no jetpack, 1 a jetpack on his back, 2 flying on it. */
    public int jet;
    /** War spec 08: standing in a gun Humvee's hatch at the roof gun (the Humvee draws the gun), sitting on a bench facing in. */
    public boolean humveeGunner, benchSit;
    /** SPEC-04B: the big tank's crew (TankCrewPose: 0 none, 1 driver, 2 gunner, 3 loader, 4 commander, 5 medic, 6 co-driver),
     *  what is in his hands (binoculars, a shell, a bandage), his hand targets (model px), lean and head tilt. */
    public int tankRole, tankHeld;
    public final float[] crewR = new float[3], crewL = new float[3];
    public float crewLean, crewHead;
}
