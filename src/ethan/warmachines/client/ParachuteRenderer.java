package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.PerfStats;
import ethan.warmachines.entity.Parachute;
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
 * Draws a parachute from {@link ParachuteMesh}: it blossoms open over its first 12 ticks (narrow and tall to round),
 * sways a little while it comes down, and after touchdown collapses over 40 ticks (sinks, flattens and slumps to one side).
 */
public class ParachuteRenderer extends EntityRenderer<Parachute, ParachuteRenderer.State> {
    private static final RenderType CLOTH = RenderTypes.entityCutout(Kit.TEXTURE);
    public static int drawn;

    public static class State extends EntityRenderState {
        public float yaw, open = 1f, collapse;
        public long id;
    }

    public ParachuteRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0f;
    }

    @Override public State createRenderState() { return new State(); }
    @Override protected Component getNameTag(Parachute e) { return null; }
    @Override protected AABB getBoundingBoxForCulling(Parachute e, float partial) { return e.getBoundingBox().inflate(3.0, 7.0, 3.0).move(0, 3, 0); }

    @Override
    public void extractRenderState(Parachute e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        int born = e.clientBorn < 0 ? e.tickCount : e.clientBorn;
        float age = e.tickCount - born + partial;
        s.open = Mth.clamp(age / Parachute.OPEN_TICKS, 0f, 1f);
        int lf = e.landedFor();
        s.collapse = lf < 0 ? 0f : Mth.clamp((lf + partial) / Parachute.COLLAPSE_TICKS, 0f, 1f);
        s.id = e.getId();
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        long t0 = System.nanoTime();
        final int light = s.lightCoords, ov = OverlayTexture.NO_OVERLAY;
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        float o = s.open * s.open * (3 - 2 * s.open);
        float sway = (1 - s.collapse) * 3f * Mth.sin(s.ageInTicks * 0.09f + s.id);
        pose.rotateDegrees(Axis.ZP, sway);
        if (s.collapse > 0) {
            // collapsing: the canopy settles over to one side and flattens onto the ground
            float c = s.collapse;
            pose.translate(1.4f * c, 0f, 0f);
            pose.rotateDegrees(Axis.ZP, -18f * c);
            pose.scale(1f + 0.15f * c, Math.max(0.08f, 1f - 0.9f * c), 1f + 0.15f * c);
        } else {
            // opening: from a long streamer to the full round canopy
            float w = 0.15f + 0.85f * o;
            pose.translate(0f, (1 - o) * 1.2f, 0f);
            pose.scale(w, 0.6f + 0.4f * o + (1 - o) * 0.4f, w);
        }
        out.submitCustomGeometry(pose, CLOTH, (p, vc) -> JetRenderer.draw(ParachuteMesh.CANOPY, p, vc, light, ov));
        if (s.collapse < 0.25f) out.submitCustomGeometry(pose, CLOTH, (p, vc) -> JetRenderer.draw(ParachuteMesh.LINES, p, vc, light, ov));
        pose.popPose();
        super.submit(s, pose, out, camera);
        drawn++;
        PerfStats.CLIENT.add("chute-render", t0);
    }
}
