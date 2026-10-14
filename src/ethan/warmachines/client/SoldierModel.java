package ethan.warmachines.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.util.Mth;

/**
 * The soldier's body: the player's model (with the outer skin layer for sleeves, jacket and trouser volume). While he holds
 * his gun, each arm is drawn in two pieces, upper arm and forearm (the skin's arm cut at the elbow), bent at the elbow so
 * the fist lands on the grip or handle that {@link SoldierPose} names (two-bone reach: the elbow goes down and out).
 * Otherwise (walking with the left arm free) the ordinary straight arm swings.
 */
public class SoldierModel extends HumanoidModel<SoldierRenderState> {
    /** Shoulder pivot to elbow, and elbow to the fist's centre (px). */
    static final float UPPER = 4.5f, FORE = 4.8f;
    private final ModelPart rUpper, rFore, lUpper, lFore;

    public SoldierModel(ModelPart root) {
        super(root);
        rUpper = root.getChild("soldier_r_upper"); rFore = root.getChild("soldier_r_fore");
        lUpper = root.getChild("soldier_l_upper"); lFore = root.getChild("soldier_l_fore");
    }

    public static SoldierModel create() {
        MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, false);
        PartDefinition root = mesh.getRoot();
        CubeDeformation sleeve = new CubeDeformation(0.25f);
        // the skin's arm (right: 40,16, sleeve 40,32; left: 32,48, sleeve 48,48), the top 6 rows for the upper arm and the
        // bottom 7 (one row of overlap at the elbow) for the forearm and fist
        root.addOrReplaceChild("soldier_r_upper", CubeListBuilder.create().texOffs(40, 16).addBox(-3, -2, -2, 4, 6, 4)
                .texOffs(40, 32).addBox(-3, -2, -2, 4, 6, 4, sleeve), PartPose.offset(-5, 2, 0));
        root.addOrReplaceChild("soldier_r_fore", CubeListBuilder.create().texOffs(40, 21).addBox(-3, -1, -2, 4, 7, 4)
                .texOffs(40, 37).addBox(-3, -1, -2, 4, 7, 4, sleeve), PartPose.ZERO);
        root.addOrReplaceChild("soldier_l_upper", CubeListBuilder.create().texOffs(32, 48).addBox(-1, -2, -2, 4, 6, 4)
                .texOffs(48, 48).addBox(-1, -2, -2, 4, 6, 4, sleeve), PartPose.offset(5, 2, 0));
        root.addOrReplaceChild("soldier_l_fore", CubeListBuilder.create().texOffs(32, 53).addBox(-1, -1, -2, 4, 7, 4)
                .texOffs(48, 53).addBox(-1, -1, -2, 4, 7, 4, sleeve), PartPose.ZERO);
        return new SoldierModel(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    @Override
    public void setupAnim(SoldierRenderState s) {
        super.setupAnim(s);
        boolean posed = s.posed;
        rightArm.visible = !posed;
        rUpper.visible = rFore.visible = posed;
        boolean twoL = posed && !s.leftFree;
        leftArm.visible = !twoL;
        lUpper.visible = lFore.visible = twoL;
        if (!posed) return;
        if (s.tankRole == TankCrewPose.DRIVER) {
            // feet forward and down on the two pedals
            rightLeg.xRot = leftLeg.xRot = -1.05f;
            rightLeg.yRot = leftLeg.yRot = 0f;
            rightLeg.zRot = leftLeg.zRot = 0f;
        }
        reach(rUpper, rFore, -5, 2, 0, s.handR, s.poleR, -1);
        if (s.leftFree) {
            float swing = Mth.cos(s.walkAnimationPos * 0.6662f) * 2.0f * s.walkAnimationSpeed * 0.5f;
            leftArm.xRot = swing;
            leftArm.yRot = 0;
            leftArm.zRot = -0.06f;
        } else reach(lUpper, lFore, 5, 2, 0, s.handL, s.poleL, 1);
        // the head still looks where the soldier looks while the body is turned
        head.yRot -= s.stance * Mth.DEG_TO_RAD;
        head.xRot += s.headPitch * Mth.DEG_TO_RAD;
        head.zRot += s.headRoll * Mth.DEG_TO_RAD;   // (the hat layer is the head's child and follows)
    }

    /** Self-test and tuning: the elbow angles of the last arm set up (degrees, 180 = straight). */
    public static float lastElbowR, lastElbowL;

    /**
     * Two-bone reach from the shoulder pivot (sx, sy, sz) to the fist target t (model px, y down): the elbow is where the
     * upper arm (UPPER) and forearm (FORE) meet, bent toward the pole (side -1 = the right arm, +1 = the left).
     * Out of reach: the arm points straight at the target and the forearm stretches at most 20 percent.
     */
    static void reach(ModelPart upper, ModelPart fore, float sx, float sy, float sz, float[] t, float[] pole, int side) {
        float dx = t[0] - sx, dy = t[1] - sy, dz = t[2] - sz;
        float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 1e-3f) return;
        float ux = dx / d, uy = dy / d, uz = dz / d;
        // the bend direction: down and out, made square to the shoulder-to-fist line
        float px = pole[0], py = pole[1], pz = pole[2];
        float k = px * ux + py * uy + pz * uz;
        px -= k * ux; py -= k * uy; pz -= k * uz;
        float pl = Mth.sqrt(px * px + py * py + pz * pz);
        if (pl < 1e-4f) { px = 0; py = 0; pz = 1; } else { px /= pl; py /= pl; pz /= pl; }
        float a = UPPER, b = FORE, ex, ey, ez, stretch = 1f, angle = 180f;
        if (d >= a + b - 0.01f) {
            ex = sx + ux * a; ey = sy + uy * a; ez = sz + uz * a;
            stretch = Mth.clamp((d - a) / b, 1f, 1.2f);
        } else {
            float dd = Math.max(d, Math.abs(a - b) + 0.5f);
            float cosA = Mth.clamp((a * a + dd * dd - b * b) / (2 * a * dd), -1f, 1f);
            float sinA = Mth.sqrt(1 - cosA * cosA);
            ex = sx + a * (cosA * ux + sinA * px); ey = sy + a * (cosA * uy + sinA * py); ez = sz + a * (cosA * uz + sinA * pz);
            angle = (float) Math.toDegrees(Math.acos(Mth.clamp((a * a + b * b - dd * dd) / (2 * a * b), -1f, 1f)));
        }
        upper.x = sx; upper.y = sy; upper.z = sz;
        point(upper, ex - sx, ey - sy, ez - sz);
        fore.x = ex; fore.y = ey; fore.z = ez;
        point(fore, t[0] - ex, t[1] - ey, t[2] - ez);
        fore.yScale = stretch;
        if (side < 0) lastElbowR = angle; else lastElbowL = angle;
    }

    /** Turns a part that hangs along +y to point along (dx, dy, dz): ZYX order. */
    static void point(ModelPart p, float dx, float dy, float dz) {
        float l = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-4f) return;
        dx /= l; dy /= l; dz /= l;
        p.xRot = -(float) Math.acos(Mth.clamp(dy, -1f, 1f));
        p.yRot = (float) Mth.atan2(-dx, -dz);
        p.zRot = 0;
    }
}
