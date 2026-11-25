package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.entity.Humvee;
import ethan.warmachines.entity.Soldier;
import ethan.warmachines.entity.Transport;
import ethan.warmachines.entity.TroopTruck;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Draws the Humvees and the troop truck (war spec 08) from {@link MotorMesh}: the body in tan or olive, the four wheels
 * turning as it rolls (the left ones turned round so their rims face out), and on the gun Humvee the turret and its
 * six-barrel gun turned to the gunner's heading and tilted to his aim, the barrels spinning up while it fires, the muzzle
 * flash and the brass falling (the brass and tracers are particles and rounds from the server). Red when hurt.
 */
public class TransportRenderer extends EntityRenderer<Transport, TransportRenderer.State> {
    private static final RenderType TAN = RenderTypes.entityCutout(MotorKit.TAN), OLIVE = RenderTypes.entityCutout(MotorKit.OLIVE);
    /** Self-test: Humvees and trucks drawn, and the last gun Humvee's drawn barrel angle. */
    public static int drawn;
    public static volatile float lastSpin;

    public static class State extends EntityRenderState {
        public boolean truck, gun, olive, hurt, firing;
        public float yaw, wheel, gunYaw, gunPitch, spin, spinSpeed;
        public int flicker;
        public boolean hidden;
        /** Phase 11D: drawn for its own rider in first person (the cut-away parts). */
        public boolean cut, gunner;
    }

    public TransportRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 2.4f;
    }

    /** Builds the meshes now, not on the first frame one is seen. */
    public static void warmUp() {
        long t0 = System.nanoTime();
        int tri = MotorMesh.triangles() + EngineMesh.triangles();
        System.out.println("[warmachines] motor pool and engine meshes ready: " + tri + " triangles in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
    }

    @Override public State createRenderState() { return new State(); }
    @Override protected AABB getBoundingBoxForCulling(Transport e, float partial) { return e.getBoundingBox().inflate(4.8); }
    @Override protected Component getNameTag(Transport e) { return null; }

    @Override
    public void extractRenderState(Transport e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.wheel = -e.walkAnimation.position(partial) * 1.6f;
        s.hurt = e.hurtTime > 0 || e.deathTime > 0;
        s.truck = e instanceof TroopTruck;
        s.gun = false;
        s.olive = s.truck;
        s.hidden = RiderView.hiddenForTest(e);
        s.cut = RiderView.cutFor(e);
        s.gunner = s.cut && RiderView.isGunner(e);
        if (e instanceof Humvee h) {
            s.olive = h.paint() == Humvee.OLIVE;
            s.gun = h.gun;
            if (h.gun) {
                s.gunYaw = h.gunYawRel();
                s.gunPitch = h.gunPitch();
                s.spin = Mth.lerp(partial, h.spinO, h.spin);
                s.spinSpeed = h.spinSpeed;
                s.firing = (h.firingShown() & (1 << Humvee.GUNNER)) != 0 || h.firingShown() != 0;
                s.flicker = (int) (System.nanoTime() / 16_000_000L) + e.getId() * 7;
            }
        }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        if (s.hidden) return;
        long t0 = System.nanoTime();
        final int light = s.lightCoords, overlay = OverlayTexture.pack(0, s.hurt);
        final RenderType kit = s.olive ? OLIVE : TAN;
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        final float k = (float) ethan.warmachines.entity.Transport.SCALE;   // spec 07B: drawn 1.2 bigger, roomier inside
        pose.scale(k, k, k);
        if (s.truck) {
            out.submitCustomGeometry(pose, kit, (p, vc) -> JetRenderer.draw(s.cut ? RiderView.truck(MotorMesh.TRUCK) : MotorMesh.TRUCK, p, vc, light, overlay));
            wheels(pose, out, kit, MotorMesh.TRUCK_WHEEL, MotorMesh.T_WHEEL_X, MotorMesh.T_WHEEL_R, MotorMesh.T_FRONT, MotorMesh.T_REAR, s.wheel, light, overlay);
        } else {
            out.submitCustomGeometry(pose, kit, (p, vc) -> JetRenderer.draw(s.cut ? RiderView.humvee(MotorMesh.HUMVEE_BODY) : MotorMesh.HUMVEE_BODY, p, vc, light, overlay));
            JetMesh.Part top0 = s.gun ? MotorMesh.HUMVEE_HARDTOP : MotorMesh.HUMVEE_TROOP;
            JetMesh.Part top = s.cut ? RiderView.humvee(top0) : top0;
            out.submitCustomGeometry(pose, kit, (p, vc) -> JetRenderer.draw(top, p, vc, light, overlay));
            wheels(pose, out, kit, MotorMesh.HUMVEE_WHEEL, MotorMesh.H_WHEEL_X, MotorMesh.H_WHEEL_R, MotorMesh.H_FRONT, MotorMesh.H_REAR, s.wheel, light, overlay);
            if (s.gun && (!s.cut || s.gunner)) turret(s, pose, out, kit, light, overlay);   // phase 11D: the other riders look out under no turret
        }
        pose.popPose();
        drawn++;
        ethan.warmachines.PerfStats.CLIENT.add(s.truck ? "truck-render" : "humvee-render", t0);
        super.submit(s, pose, out, camera);
    }

    private static void wheels(PoseStack pose, SubmitNodeCollector out, RenderType kit, JetMesh.Part w, float x, float r, float front, float rear,
                               float turn, int light, int overlay) {
        for (float z : new float[]{front, rear})
            for (int side = -1; side <= 1; side += 2) {
                pose.pushPose();
                pose.translate(side * x, r, z);
                if (side < 0) pose.rotateDegrees(Axis.YP, 180f);
                pose.rotate(Axis.XP, side < 0 ? -turn : turn);
                out.submitCustomGeometry(pose, kit, (p, vc) -> JetRenderer.draw(w, p, vc, light, overlay));
                pose.popPose();
            }
    }

    /** The turret on the roof ring, turned to the gun's heading; the gun on its pivot, tilted; spade grips behind it. */
    private static void turret(State s, PoseStack pose, SubmitNodeCollector out, RenderType kit, int light, int overlay) {
        pose.pushPose();
        pose.translate(0f, MotorMesh.RING_Y, MotorMesh.RING_Z);
        final float u = 1f / (float) ethan.warmachines.entity.Transport.SCALE;   // the turret and gun keep their phase 8 size on the bigger body
        pose.scale(u, u, u);
        pose.rotateDegrees(Axis.YP, -s.gunYaw);   // + gunYaw turns the gun toward +x (the right)
        out.submitCustomGeometry(pose, kit, (p, vc) -> JetRenderer.draw(s.cut ? RiderView.turret(MotorMesh.HUMVEE_TURRET) : MotorMesh.HUMVEE_TURRET, p, vc, light, overlay));
        pose.translate(0f, MotorMesh.PIVOT_UP, -MotorMesh.PIVOT_FWD);
        pose.rotateDegrees(Axis.XP, -s.gunPitch);  // xRot negative = up; XP + raises the muzzle (-z)
        pose.translate(0f, -GunMesh.MG_AXIS_Y * MotorMesh.MG_SCALE, 0f);
        pose.scale(MotorMesh.MG_SCALE, MotorMesh.MG_SCALE, MotorMesh.MG_SCALE);
        if (s.firing) pose.translate(((s.flicker % 3) - 1) * 0.004f, ((s.flicker * 7 % 3) - 1) * 0.004f, 0.01f);
        boolean flash = s.firing && (s.flicker & 1) == 0;
        SoldierGunLayer.drawGun(pose, out, SoldierGunLayer.MG, s.spin, s.spinSpeed / Soldier.SPIN_FULL, flash ? 0.9f + 0.1f * (s.flicker % 3) : 0f, light);
        out.submitCustomGeometry(pose, SoldierGunLayer.SOLID, (p, vc) -> JetRenderer.draw(GunMesh.MG_SPADES, p, vc, light, OverlayTexture.NO_OVERLAY));
        pose.popPose();
        lastSpin = s.spin;
    }
}
