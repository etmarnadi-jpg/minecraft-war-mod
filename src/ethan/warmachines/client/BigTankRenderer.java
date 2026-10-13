package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.PerfStats;
import ethan.warmachines.entity.BigTank;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Draws the big tank from {@link BigTankMesh} (built once): hull, cabin and its room in one solid part, the lights and
 * screens full bright, the two tracks and their wheels at the phase each track has run to, the turret turned to where
 * the driver looks, the gun raised to his aim with the barrel recoiling after a shot (and a muzzle flash), and the
 * window glass last (translucent).
 */
public class BigTankRenderer extends EntityRenderer<BigTank, BigTankRenderer.State> {
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/big_tank.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private final RenderType solid = RenderTypes.entityCutout(TEXTURE);
    private final RenderType glass = RenderTypes.entityTranslucent(TEXTURE);
    private final RenderType fire = RenderTypes.lightning();

    public static class State extends EntityRenderState {
        public float yaw, tilt, turret, elev, recoil, treadL, treadR;
        public int overlay = OverlayTexture.NO_OVERLAY;
    }

    public BigTankRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 3.6f;
        this.shadowStrength = 0.7f;
    }

    @Override
    public State createRenderState() { return new State(); }

    /** The barrel reaches 11 blocks from the middle whichever way the turret faces; the aerial 7.5 up. */
    @Override
    protected AABB getBoundingBoxForCulling(BigTank e, float partial) {
        return e.getBoundingBox().inflate(8.5, 3.2, 8.5);
    }

    @Override
    protected Component getNameTag(BigTank e) { return null; }

    @Override
    public void extractRenderState(BigTank e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.tilt = Mth.lerp(partial, e.tiltO, e.tilt);
        s.turret = Mth.lerp(partial, e.turretRelO, e.turretRel);
        s.elev = Mth.lerp(partial, e.gunElevO, e.gunElev);
        s.recoil = Mth.lerp(partial, e.recoilO, e.recoil);
        s.treadL = Mth.lerp(partial, e.treadLO, e.treadL);
        s.treadR = Mth.lerp(partial, e.treadRO, e.treadR);
        s.overlay = OverlayTexture.pack(0f, e.hurtTime > 0 || e.deathTime > 0);
    }

    static int phase(float dist, float period) {
        return Math.floorMod((int) Math.floor(dist / period * BigTankMesh.FRAMES), BigTankMesh.FRAMES);
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        long t0 = System.nanoTime();
        final int light = s.lightCoords, overlay = s.overlay;
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        if (s.tilt > 0.01f) {
            // nose up while climbing, about the back bottom edge (BigTank.seatMesh turns the riders the same way)
            pose.translate(0f, 0f, BigTank.PIVOT_Z);
            pose.rotateDegrees(Axis.XP, s.tilt);
            pose.translate(0f, 0f, -BigTank.PIVOT_Z);
        }
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.HULL, p, vc, light, overlay));
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.LIT, p, vc, FULL_BRIGHT, overlay));
        final JetMesh.Part tl = BigTankMesh.TREAD_L[phase(s.treadL, BigTankMesh.LINK_PITCH)];
        final JetMesh.Part tr = BigTankMesh.TREAD_R[phase(s.treadR, BigTankMesh.LINK_PITCH)];
        final JetMesh.Part wl = BigTankMesh.WHEELS_L[phase(s.treadL, BigTankMesh.WHEEL_PERIOD)];
        final JetMesh.Part wr = BigTankMesh.WHEELS_R[phase(s.treadR, BigTankMesh.WHEEL_PERIOD)];
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(tl, p, vc, light, overlay));
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(tr, p, vc, light, overlay));
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(wl, p, vc, light, overlay));
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(wr, p, vc, light, overlay));

        // turret: turns about the middle of the cabin roof to where the driver looks (+ = right, so minus about +y)
        pose.pushPose();
        pose.translate(0f, 0f, BigTank.TURRET_Z);
        pose.rotateDegrees(Axis.YP, -s.turret);
        pose.translate(0f, 0f, -BigTank.TURRET_Z);
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.TURRET, p, vc, light, overlay));
        // gun: raised about the trunnions; the barrel slides back in its cradle when it fires
        float[] tn = BigTankMesh.TRUNNION;
        pose.translate(tn[0], tn[1], tn[2]);
        pose.rotateDegrees(Axis.XP, s.elev);
        pose.translate(-tn[0], -tn[1], -tn[2]);
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.MANTLET, p, vc, light, overlay));
        pose.translate(0f, 0f, s.recoil);
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.BARREL_PART, p, vc, light, overlay));
        if (s.recoil > 0.5f) {
            float[] m = BigTankMesh.MUZZLE;
            pose.translate(m[0], m[1], m[2]);
            pose.rotateDegrees(Axis.ZP, (s.ageInTicks * 47f) % 90f);
            float k = 1.6f + 1.4f * (s.recoil - 0.5f) / 0.35f;
            pose.scale(k, k, k * 1.4f);
            final float a = Math.min(1f, (s.recoil - 0.5f) / 0.3f + 0.3f);
            out.submitCustomGeometry(pose, fire, (p, vc) -> JetRenderer.drawColoured(JetMesh.FLASH, p, vc, a));
        }
        pose.popPose();

        out.submitCustomGeometry(pose, glass, (p, vc) -> JetRenderer.draw(BigTankMesh.GLASS_PART, p, vc, light, overlay));
        pose.popPose();
        super.submit(s, pose, out, camera);
        PerfStats.CLIENT.add("bigtank-render", t0);
    }
}
