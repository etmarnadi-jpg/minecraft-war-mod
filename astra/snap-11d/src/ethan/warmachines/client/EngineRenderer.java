package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.entity.Howitzer;
import ethan.warmachines.entity.SiegeEngine;
import ethan.warmachines.entity.VillageBallista;
import ethan.warmachines.entity.VillageTrebuchet;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws the howitzer (the carriage; the cradle and barrel raised about the trunnions, the barrel running back in its
 * cradle on each shot), the city's ballista (the trestle; the head turned with the engine and raised to its aim, the arms
 * drawn back with a bolt in the groove while loaded and forward after the shot) and the trebuchet (the frame; the arm
 * from cocked over the throw to its end and wound back, the counterweight hanging straight below the short end, the sling
 * from the arm's tip to its pouch with the stone in it until the release). Red when hurt.
 */
public class EngineRenderer<E extends SiegeEngine> extends EntityRenderer<E, EngineRenderer.State> {
    private static final RenderType CITY = RenderTypes.entityCutout(CityKit.TEXTURE), OLIVE = RenderTypes.entityCutout(MotorKit.OLIVE);
    public static final int HOWITZER = 0, BALLISTA = 1, TREBUCHET = 2;
    /** Self-test: engines drawn. */
    public static int drawn;

    public static class State extends EntityRenderState {
        public int type;
        public boolean hurt, loaded;
        public float yaw, pitch, recoil, arm, armT;
    }

    public EngineRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 1.4f;
    }

    @Override public State createRenderState() { return new State(); }
    @Override protected AABB getBoundingBoxForCulling(E e, float partial) { return e.getBoundingBox().inflate(e instanceof VillageTrebuchet ? 7.0 : 4.5); }
    @Override protected Component getNameTag(E e) { return null; }

    @Override
    public void extractRenderState(E e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.pitch = e.aimPitch();
        s.hurt = e.hurtTime > 0 || e.deathTime > 0;
        if (e instanceof Howitzer h) {
            s.type = HOWITZER;
            s.recoil = Mth.lerp(partial, h.recoilO, h.recoil);
        } else if (e instanceof VillageBallista b) {
            s.type = BALLISTA;
            s.loaded = b.loaded();
        } else if (e instanceof VillageTrebuchet t) {
            s.type = TREBUCHET;
            float a = t.armT(partial);
            s.armT = a;
            // fast at the start of the throw, steady while winding back
            float k = t.arm() == VillageTrebuchet.THROWN ? 1f - (1f - a) * (1f - a) : a;
            s.arm = EngineMesh.T_COCKED + (EngineMesh.T_THROWN - EngineMesh.T_COCKED) * k;
            s.loaded = t.arm() == VillageTrebuchet.READY || (t.arm() == VillageTrebuchet.THROWN && a < 0.6f);
        }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        long t0 = System.nanoTime();
        final int light = s.lightCoords, overlay = OverlayTexture.pack(0, s.hurt);
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        switch (s.type) {
            case HOWITZER -> howitzer(s, pose, out, light, overlay);
            case BALLISTA -> ballista(s, pose, out, light, overlay);
            default -> trebuchet(s, pose, out, light, overlay);
        }
        pose.popPose();
        drawn++;
        ethan.warmachines.PerfStats.CLIENT.add(s.type == HOWITZER ? "howitzer-render" : s.type == BALLISTA ? "ballista-render" : "trebuchet-render", t0);
        super.submit(s, pose, out, camera);
    }

    private static void draw(PoseStack pose, SubmitNodeCollector out, RenderType t, JetMesh.Part m, int light, int overlay) {
        out.submitCustomGeometry(pose, t, (p, vc) -> JetRenderer.draw(m, p, vc, light, overlay));
    }

    private static void howitzer(State s, PoseStack pose, SubmitNodeCollector out, int light, int overlay) {
        draw(pose, out, OLIVE, MotorMesh.HOWITZER_CARRIAGE, light, overlay);
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(side * MotorMesh.HOW_WHEEL_X, MotorMesh.HOW_WHEEL_R, MotorMesh.HOW_WHEEL_Z);
            if (side < 0) pose.rotateDegrees(Axis.YP, 180f);
            draw(pose, out, OLIVE, MotorMesh.HOWITZER_WHEEL, light, overlay);
            pose.popPose();
        }
        pose.pushPose();
        pose.translate(MotorMesh.HOW_TRUNNION[0], MotorMesh.HOW_TRUNNION[1], MotorMesh.HOW_TRUNNION[2]);
        pose.rotateDegrees(Axis.XP, s.pitch);   // the muzzle (-z) up
        draw(pose, out, OLIVE, MotorMesh.HOWITZER_CRADLE, light, overlay);
        pose.translate(0f, 0f, s.recoil * 0.9f);
        draw(pose, out, OLIVE, MotorMesh.HOWITZER_TUBE, light, overlay);
        pose.popPose();
    }

    private static void ballista(State s, PoseStack pose, SubmitNodeCollector out, int light, int overlay) {
        draw(pose, out, CITY, EngineMesh.BALLISTA_BASE, light, overlay);
        pose.pushPose();
        pose.translate(0f, EngineMesh.B_PIVOT_Y, 0f);
        pose.rotateDegrees(Axis.XP, s.pitch);
        draw(pose, out, CITY, EngineMesh.BALLISTA_HEAD, light, overlay);
        draw(pose, out, CITY, s.loaded ? EngineMesh.BALLISTA_ARMS_DRAWN : EngineMesh.BALLISTA_ARMS_REST, light, overlay);
        if (s.loaded) {
            pose.translate(0f, 0.15f, -0.1f);
            draw(pose, out, CITY, EngineMesh.BOLT, light, overlay);
        }
        pose.popPose();
    }

    private static void trebuchet(State s, PoseStack pose, SubmitNodeCollector out, int light, int overlay) {
        draw(pose, out, CITY, EngineMesh.TREB_FRAME, light, overlay);
        float ay = EngineMesh.T_AXLE_Y, a = s.arm * Mth.DEG_TO_RAD;
        float cy = Mth.cos(a), sz = Mth.sin(a);
        pose.pushPose();
        pose.translate(0f, ay, 0f);
        pose.rotateDegrees(Axis.XP, s.arm);
        draw(pose, out, CITY, EngineMesh.TREB_ARM, light, overlay);
        pose.popPose();
        // the counterweight hangs straight down from the short end's pin
        pose.pushPose();
        pose.translate(0f, ay - cy * EngineMesh.T_SHORT, -sz * EngineMesh.T_SHORT);
        draw(pose, out, CITY, EngineMesh.TREB_WEIGHT, light, overlay);
        pose.popPose();
        // the sling: from the long end's tip to the pouch; lying in the trough when cocked, whipped round past the tip by the release
        Vector3f tip = new Vector3f(0f, ay + cy * (EngineMesh.T_LONG + 0.2f), sz * (EngineMesh.T_LONG + 0.2f));
        float lie = (float) Mth.atan2(0.15f, -1.0f);                      // cocked: forward along the trough, a little up
        float out_ = (float) Mth.atan2(cy, sz);                           // thrown: straight out along the arm
        float k = s.armT * s.armT;
        float ang = lie + (wrap(out_ - lie)) * k;
        float L = 1.6f;
        Vector3f pouch = new Vector3f(0f, tip.y + Mth.sin(ang) * L, tip.z + Mth.cos(ang) * L);
        if (pouch.y < 0.45f) pouch.y = 0.45f;
        for (int side = -1; side <= 1; side += 2) {
            Vector3f p0 = new Vector3f(tip), p1 = new Vector3f(pouch).add(side * 0.12f, 0.1f, 0f);
            rope(pose, out, p0, p1, light, overlay);
        }
        if (s.loaded) {
            pose.pushPose();
            pose.translate(pouch.x, pouch.y, pouch.z);
            draw(pose, out, CITY, SiegeMesh.BOULDER, light, overlay);
            pose.popPose();
        }
    }

    private static float wrap(float r) {
        while (r > Math.PI) r -= (float) (Math.PI * 2);
        while (r < -Math.PI) r += (float) (Math.PI * 2);
        return r;
    }

    private static void rope(PoseStack pose, SubmitNodeCollector out, Vector3f a, Vector3f b, int light, int overlay) {
        Vector3f d = new Vector3f(b).sub(a);
        float len = d.length();
        if (len < 1e-3f) return;
        pose.pushPose();
        pose.translate(a.x, a.y, a.z);
        pose.rotate(new Quaternionf().rotationTo(0, 1, 0, d.x / len, d.y / len, d.z / len));
        pose.scale(1f, len, 1f);
        draw(pose, out, CITY, EngineMesh.ROPE, light, overlay);
        pose.popPose();
    }
}
