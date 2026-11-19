package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** The soldier's gun in 3D where {@link SoldierPose} put it: the barrels turning, the muzzle flash on each shot. */
public class SoldierGunLayer extends RenderLayer<SoldierRenderState, SoldierModel> {
    static final RenderType SOLID = RenderTypes.entityCutout(Kit.TEXTURE);
    static final RenderType BLUR = RenderTypes.entityTranslucent(Kit.TEXTURE);
    static final RenderType FIRE = RenderTypes.lightning();
    /** Self-test: guns drawn, flashes drawn. */
    public static int drawn, flashes;

    public SoldierGunLayer(RenderLayerParent<SoldierRenderState, SoldierModel> parent) { super(parent); }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int light, SoldierRenderState s, float yRot, float xRot) {
        if (s.posed && !s.isInvisible && s.tankHeld != 0) TankCrewPose.drawHeld(pose, out, s, light);
        if (!s.posed || s.isInvisible || s.noGun) return;
        pose.pushPose();
        pose.translate(s.gunO[0] / 16f, s.gunO[1] / 16f, s.gunO[2] / 16f);
        pose.rotate(s.gunQ);
        pose.scale(s.gunScale, s.gunScale, s.gunScaleZ);
        int kind = switch (s.kind) { case GUNNER -> MG; case PISTOLEER, PILOT, MEDIC, ENGINEER -> PISTOL; case SNIPER -> SNIPER; default -> AK; };
        if (kind == MG && !s.doorGunner) sling(pose, out, s, light);
        boolean flash = s.firing && s.recoil > 0.45f && (s.flicker & 1) == 0;
        drawGun(pose, out, kind, s.spin, s.spinSpeed / Soldier.SPIN_FULL, flash ? 0.75f + 0.25f * ((s.flicker >> 1) % 3) / 2f : 0f, light);
        pose.popPose();
        drawn++;
    }

    public static final int AK = 0, MG = 1, PISTOL = 2, SNIPER = 3;

    /** A unit strap (1 long along +y, 1 wide along x, centred), stretched between two points. */
    static final JetMesh.Part STRAP = strap();

    private static JetMesh.Part strap() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(new float[]{-0.5f, 0f, -0.5f}, new float[]{0.5f, 1f, 0.5f}, JetMesh.patch(Kit.WEB));
        return b.done();
    }

    /**
     * The machine gun's sling: from the front handle's post down on the gun, up over the left shoulder and down the back to
     * the right hip. Called with the pose already at the gun (gun space), so the gun's points are plain; the body's points
     * (model px, y down) are brought into gun space first.
     */
    private static void sling(PoseStack pose, SubmitNodeCollector out, SoldierRenderState s, int light) {
        org.joml.Matrix4f toGun = new org.joml.Matrix4f().translation(s.gunO[0] / 16f, s.gunO[1] / 16f, s.gunO[2] / 16f)
                .rotate(s.gunQ).scale(s.gunScale, s.gunScale, s.gunScaleZ).invert();
        org.joml.Vector3f a = new org.joml.Vector3f(0.075f, GunMesh.MG_AXIS_Y, GunMesh.MG_FRONT_HANDLE_Z);
        org.joml.Vector3f b = toGun.transformPosition(new org.joml.Vector3f(3.3f / 16f, -0.25f / 16f, -2.4f / 16f));
        org.joml.Vector3f c = toGun.transformPosition(new org.joml.Vector3f(3.3f / 16f, -0.25f / 16f, 2.4f / 16f));
        org.joml.Vector3f d = toGun.transformPosition(new org.joml.Vector3f(-3.0f / 16f, 11.5f / 16f, 2.4f / 16f));
        float w = 1.3f / 16f / s.gunScale, t = 0.35f / 16f / s.gunScale;
        segment(pose, out, a, b, w, t, light);
        segment(pose, out, b, c, w, t, light);
        segment(pose, out, c, d, w, t, light);
    }

    private static void segment(PoseStack pose, SubmitNodeCollector out, org.joml.Vector3f a, org.joml.Vector3f b, float w, float t, int light) {
        org.joml.Vector3f dir = new org.joml.Vector3f(b).sub(a);
        float len = dir.length();
        if (len < 1e-4f) return;
        pose.pushPose();
        pose.translate(a.x, a.y, a.z);
        pose.rotate(new org.joml.Quaternionf().rotationTo(0, 1, 0, dir.x / len, dir.y / len, dir.z / len));
        pose.scale(w, len, t);
        out.submitCustomGeometry(pose, SOLID, (p, vc) -> JetRenderer.draw(STRAP, p, vc, light, OverlayTexture.NO_OVERLAY));
        pose.popPose();
    }

    /**
     * One gun in gun space (the pose already moved to its origin and turned and scaled): the body, the machine gun's
     * barrel cluster turned by spin (radians) with a faint blur disc at speed (speed 0..1), and a muzzle flash of the given
     * size (0 = none; the machine gun's comes from the barrel passing the top). Used by the soldiers and the held items.
     */
    static void drawGun(PoseStack pose, SubmitNodeCollector out, int kind, float spin, float speed, float flash, int light) {
        final int ov = OverlayTexture.NO_OVERLAY;
        switch (kind) {
            case MG -> {
                out.submitCustomGeometry(pose, SOLID, (p, vc) -> JetRenderer.draw(GunMesh.MG_BODY, p, vc, light, ov));
                pose.pushPose();
                pose.translate(0, GunMesh.MG_AXIS_Y, 0);
                pose.rotate(Axis.ZP, spin);
                out.submitCustomGeometry(pose, SOLID, (p, vc) -> JetRenderer.draw(GunMesh.MG_BARRELS, p, vc, light, ov));
                if (speed > 0.35f) {
                    int a = (int) (Math.min(1f, (speed - 0.35f) / 0.65f) * 70);
                    out.submitCustomGeometry(pose, BLUR, (p, vc) -> drawTinted(BLUR_DISC, p, vc, light, ov, a << 24 | 0x2A2C2E));
                }
                pose.popPose();
                if (flash > 0) flashAt(pose, out, 0, GunMesh.MG_AXIS_Y + GunMesh.MG_BARREL_R, GunMesh.MG_MUZZLE_Z, 0.42f * flash);
            }
            case SNIPER -> {
                out.submitCustomGeometry(pose, SOLID, (p, vc) -> JetRenderer.draw(GunMesh.SNIPER, p, vc, light, ov));
                if (flash > 0) flashAt(pose, out, 0, GunMesh.SNIPER_BORE_Y, GunMesh.SNIPER_MUZZLE_Z, 0.4f * flash);
            }
            case PISTOL -> {
                out.submitCustomGeometry(pose, SOLID, (p, vc) -> JetRenderer.draw(GunMesh.PISTOL, p, vc, light, ov));
                if (flash > 0) flashAt(pose, out, 0, 0.035f, GunMesh.PISTOL_MUZZLE_Z, 0.2f * flash);
            }
            default -> {
                out.submitCustomGeometry(pose, SOLID, (p, vc) -> JetRenderer.draw(GunMesh.AK, p, vc, light, ov));
                if (flash > 0) flashAt(pose, out, 0, GunMesh.AK_BORE_Y, GunMesh.AK_MUZZLE_Z, 0.34f * flash);
            }
        }
    }

    private static void flashAt(PoseStack pose, SubmitNodeCollector out, float x, float y, float z, float size) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.rotate(Axis.ZP, (System.nanoTime() / 16_000_000L) % 8 * 0.7f);
        pose.scale(size, size, size);
        out.submitCustomGeometry(pose, FIRE, (p, vc) -> JetRenderer.drawColoured(GunMesh.FLASH, p, vc, 1f));
        pose.popPose();
        flashes++;
    }

    /** A see-through cylinder round the spinning barrels (the blur of the turning cluster). */
    static final JetMesh.Part BLUR_DISC = blurDisc();

    private static JetMesh.Part blurDisc() {
        JetMesh.B b = new JetMesh.B(false);
        b.tube(new float[]{0, 0, -0.20f}, new float[]{0, 0, GunMesh.MG_MUZZLE_Z + 0.01f}, GunMesh.MG_BARREL_R + 0.02f,
                GunMesh.MG_BARREL_R + 0.02f, 18, JetMesh.patch(Kit.STEEL), false, false);
        return b.done();
    }

    /** Textured part with a colour (ARGB) laid over it, for see-through parts. */
    static void drawTinted(JetMesh.Part part, PoseStack.Pose p, VertexConsumer vc, int light, int overlay, int argb) {
        float[] v = part.v;
        for (int i = 0; i < v.length; i += 8)
            vc.addVertex(p, v[i], v[i + 1], v[i + 2]).setColor(argb).setUv(v[i + 3], v[i + 4])
                    .setOverlay(overlay).setLight(light).setNormal(p, v[i + 5], v[i + 6], v[i + 7]);
    }
}
