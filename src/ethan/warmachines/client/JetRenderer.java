package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import ethan.warmachines.PerfStats;
import ethan.warmachines.entity.FighterJet;
import net.minecraft.client.Minecraft;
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
 * Draws the fighter jet from {@link JetMesh} (built once): the body solid, the canopy translucent, the pilot (helmet,
 * visor, oxygen mask; not in the pilot's own first-person view), the three gear legs swung about their hinges, and the
 * afterburner cones (full bright, additive) whose length follows the throttle above 70%.
 */
public class JetRenderer extends EntityRenderer<FighterJet, JetRenderer.State> {
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/jet.png");
    private final RenderType solid = RenderTypes.entityCutout(TEXTURE);
    private final RenderType glass = RenderTypes.entityTranslucent(TEXTURE);
    private final RenderType fire = RenderTypes.lightning();

    public static class State extends EntityRenderState {
        public float yaw, pitchUp, roll, gear, throttle, heat;
        public boolean pilot, pilotHidden;
        /** War spec 03B: the local pilot looks out in first person (or the chase camera was pulled in close): nothing of the jet is drawn. */
        public boolean hidden;
        public int missiles, firing;
        public boolean bomb;
        public int overlay = OverlayTexture.NO_OVERLAY;
    }

    /** Frames in which the jet was not drawn because its pilot looked out of it (self-test). */
    public static volatile int hiddenFrames;

    public JetRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 2.2f;
        this.shadowStrength = 0.6f;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    protected AABB getBoundingBoxForCulling(FighterJet e, float partial) {
        return e.getBoundingBox().inflate(8.0, 3.5, 8.0);
    }

    @Override
    protected Component getNameTag(FighterJet e) { return null; }

    @Override
    public void extractRenderState(FighterJet e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.pitchUp = -Mth.lerp(partial, e.xRotO, e.getXRot());
        s.roll = Mth.lerp(partial, e.rollO, e.roll);
        s.gear = Mth.lerp(partial, e.gearO, e.gear);
        s.throttle = e.throttleShown();
        s.heat = e.heatShown();
        s.pilot = !e.getPassengers().isEmpty();
        Minecraft mc = Minecraft.getInstance();
        s.pilotHidden = s.pilot && mc.player != null && e.hasPassenger(mc.player) && mc.options.getCameraType().isFirstPerson();
        s.overlay = OverlayTexture.pack(0f, e.hurtTime > 0 || e.deathTime > 0);
        s.missiles = e.missilesShown();
        s.bomb = e.bombReloadShown() == 0;
        s.firing = e.firingShown();
        s.hidden = JetView.hideMesh(e);
        if (s.hidden) { s.shadowRadius = 0f; s.shadowPieces.clear(); }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        long t0 = System.nanoTime();
        if (s.hidden) { hiddenFrames++; PerfStats.CLIENT.add("jet-render", t0); return; }
        final int light = s.lightCoords, overlay = s.overlay;
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        float pv = (float) FighterJet.PIVOT_Y;
        pose.translate(0f, pv, 0f);
        pose.rotateDegrees(Axis.XP, s.pitchUp);
        pose.rotateDegrees(Axis.ZP, -s.roll);
        pose.translate(0f, -pv, 0f);

        out.submitCustomGeometry(pose, solid, (p, vc) -> draw(JetMesh.BODY, p, vc, light, overlay));
        if (s.pilot && !s.pilotHidden) out.submitCustomGeometry(pose, solid, (p, vc) -> draw(JetMesh.PILOT, p, vc, light, overlay));
        if (s.gear > 0.02f) {
            float up = 1f - s.gear;
            // nose leg swings forward into the nose, the main legs inward into the belly
            gearPart(out, pose, solid, JetMesh.NOSE_GEAR, JetMesh.NOSE_HINGE, Axis.XP, up * 98f, light, overlay);
            gearPart(out, pose, solid, JetMesh.MAIN_GEAR_R, JetMesh.MAIN_HINGE_R, Axis.ZP, -up * 92f, light, overlay);
            gearPart(out, pose, solid, JetMesh.MAIN_GEAR_L, JetMesh.MAIN_HINGE_L, Axis.ZP, up * 92f, light, overlay);
        }
        // the missiles still on their rails (fired in order 0..3) and the bomb if it is on the rack
        for (int i = 4 - Math.max(0, Math.min(4, s.missiles)); i < 4; i++) {
            final JetMesh.Part m = JetMesh.MISSILES_ON[i];
            out.submitCustomGeometry(pose, solid, (p, vc) -> draw(m, p, vc, light, overlay));
        }
        if (s.bomb) out.submitCustomGeometry(pose, solid, (p, vc) -> draw(JetMesh.BOMB_ON, p, vc, light, overlay));
        out.submitCustomGeometry(pose, glass, (p, vc) -> draw(JetMesh.CANOPY_GLASS, p, vc, light, overlay));
        // cannon muzzle flash on the wing that just fired
        if (s.firing > 0) {
            double[] g = s.firing == 1 ? ethan.warmachines.entity.JetGeometry.GUN_L : ethan.warmachines.entity.JetGeometry.GUN_R;
            pose.pushPose();
            pose.translate((float) g[0], (float) g[1], (float) g[2] - 0.05f);
            float fs = 0.55f + 0.25f * ((int) s.ageInTicks % 3) / 2f;
            pose.rotateDegrees(Axis.ZP, (s.ageInTicks * 47f) % 90f);
            pose.scale(fs, fs, fs);
            out.submitCustomGeometry(pose, fire, (p, vc) -> drawColoured(JetMesh.FLASH, p, vc, 1f));
            pose.popPose();
        }

        // engines: a hot glow in each nozzle always; afterburner cones above 70% throttle
        float idle = 0.25f + 0.75f * Mth.clamp(s.throttle, 0f, 1f);
        float flick = 0.92f + 0.08f * Mth.sin(s.ageInTicks * 2.7f);
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(JetMesh.NOZZLE_X * side, JetMesh.NOZZLE_Y, 7.04f);
            pose.scale(0.285f, 0.285f, 1f);
            final float a = idle;
            out.submitCustomGeometry(pose, fire, (p, vc) -> drawColoured(JetMesh.GLOW, p, vc, a));
            pose.popPose();
            if (s.throttle > 0.7f) {
                float k = (s.throttle - 0.7f) / 0.3f;
                float len = (1.4f + 3.8f * k) * flick;
                pose.pushPose();
                pose.translate(JetMesh.NOZZLE_X * side, JetMesh.NOZZLE_Y, 7.12f);
                pose.scale(0.30f, 0.30f, len);
                final float b = 0.55f + 0.45f * k;
                out.submitCustomGeometry(pose, fire, (p, vc) -> drawColoured(JetMesh.BURNER, p, vc, b));
                pose.popPose();
            }
        }
        pose.popPose();
        super.submit(s, pose, out, camera);
        PerfStats.CLIENT.add("jet-render", t0);
    }

    private static void gearPart(SubmitNodeCollector out, PoseStack pose, RenderType type, JetMesh.Part part, float[] hinge, Axis axis, float deg, int light, int overlay) {
        pose.pushPose();
        pose.translate(hinge[0], hinge[1], hinge[2]);
        pose.rotateDegrees(axis, deg);
        pose.translate(-hinge[0], -hinge[1], -hinge[2]);
        out.submitCustomGeometry(pose, type, (p, vc) -> draw(part, p, vc, light, overlay));
        pose.popPose();
    }

    /** Textured part: x y z u v nx ny nz per vertex, quads. Phase 12: the same position and normal maths as the game's
     *  {@code addVertex(pose, ...)} / {@code setNormal(pose, ...)} (into two vectors reused for the whole part, not two new
     *  ones a vertex), handed over in one call: the game's vertex buffer writes such a vertex straight to memory. The flight
     *  recorder had this loop at a third of the render thread's own work in the war (every vehicle, soldier gun and gear). */
    static void draw(JetMesh.Part part, PoseStack.Pose p, VertexConsumer vc, int light, int overlay) {
        float[] v = part.v;
        org.joml.Matrix4f m = p.pose();
        org.joml.Vector3f q = new org.joml.Vector3f(), n = new org.joml.Vector3f();
        for (int i = 0; i < v.length; i += 8) {
            m.transformPosition(v[i], v[i + 1], v[i + 2], q);
            p.transformNormal(v[i + 5], v[i + 6], v[i + 7], n);
            vc.addVertex(q.x, q.y, q.z, -1, v[i + 3], v[i + 4], overlay, light, n.x, n.y, n.z);
        }
    }

    /** Coloured, full-bright part: x y z r g b a (pad) per vertex; alpha scaled by a. */
    static void drawColoured(JetMesh.Part part, PoseStack.Pose p, VertexConsumer vc, float a) {
        float[] v = part.v;
        for (int i = 0; i < v.length; i += 8) {
            vc.addVertex(p, v[i], v[i + 1], v[i + 2]).setColor(v[i + 3] * a, v[i + 4] * a, v[i + 5] * a, v[i + 6] * a);
        }
    }
}
