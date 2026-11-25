package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.entity.Ordnance;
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

/** A jet missile (with its orange motor flame) or bomb in flight, nose along its path, from the jet's own mesh. */
public class OrdnanceRenderer extends EntityRenderer<Ordnance, OrdnanceRenderer.State> {
    private final RenderType solid = RenderTypes.entityCutout(JetRenderer.TEXTURE);
    private final RenderType fire = RenderTypes.lightning();
    /** Doom's magic, blended so its green stays green against a bright sky (the glow round it goes in {@link #fire}). */
    private final RenderType magic = RenderTypes.debugQuads();
    private final RenderType city = RenderTypes.entityCutout(CityKit.TEXTURE);

    private static final net.minecraft.client.renderer.rendertype.RenderType SHELL_KIT = net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(MotorKit.OLIVE);

    public static class State extends EntityRenderState {
        public int kind, life;
        public float yaw, pitchUp, size;
    }

    public OrdnanceRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0f;
    }

    @Override public State createRenderState() { return new State(); }
    @Override protected AABB getBoundingBoxForCulling(Ordnance e, float partial) { return e.getBoundingBox().inflate(e.kind() >= Ordnance.DOOM_ORB ? 6 + e.size() * 1.6 : 2.5); }
    @Override protected Component getNameTag(Ordnance e) { return null; }

    @Override
    public void extractRenderState(Ordnance e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.kind = e.kind();
        s.size = e.size();
        s.life = e.life();
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.pitchUp = -Mth.lerp(partial, e.xRotO, e.getXRot());
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        final int light = s.lightCoords, overlay = OverlayTexture.NO_OVERLAY;
        pose.pushPose();
        if (s.kind == Ordnance.DOOM_RING) {
            // the shockwave lies flat on the ground whichever way it was made
            out.submitCustomGeometry(pose, magic, (p, vc) -> DoomFx.draw(s.kind, s.size, s.life, s.ageInTicks, p, vc, 0));
            out.submitCustomGeometry(pose, fire, (p, vc) -> DoomFx.draw(s.kind, s.size, s.life, s.ageInTicks, p, vc, 1));
            pose.popPose();
            super.submit(s, pose, out, camera);
            return;
        }
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        pose.rotateDegrees(Axis.XP, s.pitchUp);
        if (s.kind >= Ordnance.DOOM_ORB) {
            out.submitCustomGeometry(pose, magic, (p, vc) -> DoomFx.draw(s.kind, s.size, s.life, s.ageInTicks, p, vc, 0));
            out.submitCustomGeometry(pose, fire, (p, vc) -> DoomFx.draw(s.kind, s.size, s.life, s.ageInTicks, p, vc, 1));
        } else if (s.kind == Ordnance.CANNONBALL || s.kind == Ordnance.BOULDER) {
            // a cannonball, or the catapult's burning stone tumbling as it flies
            pose.rotateDegrees(Axis.XP, s.ageInTicks * 23f);
            pose.rotateDegrees(Axis.ZP, s.ageInTicks * 11f);
            JetMesh.Part m = s.kind == Ordnance.CANNONBALL ? SiegeMesh.CANNONBALL : SiegeMesh.BURNING_BOULDER;
            int lit = s.kind == Ordnance.BOULDER ? 0xF000F0 : light;
            out.submitCustomGeometry(pose, city, (p, vc) -> JetRenderer.draw(m, p, vc, lit, overlay));
        } else if (s.kind == Ordnance.SHELL) {
            // war spec 08: the howitzer's shell, nose first, spinning on its axis
            pose.rotateDegrees(Axis.ZP, s.ageInTicks * 40f);
            out.submitCustomGeometry(pose, SHELL_KIT, (p, vc) -> JetRenderer.draw(MotorMesh.SHELL, p, vc, light, overlay));
        } else if (s.kind == Ordnance.BOLT) {
            out.submitCustomGeometry(pose, city, (p, vc) -> JetRenderer.draw(EngineMesh.BOLT, p, vc, light, overlay));
        } else if (s.kind == Ordnance.BOMB) {
            out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(JetMesh.BOMB, p, vc, light, overlay));
        } else {
            out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(JetMesh.MISSILE, p, vc, light, overlay));
            float flick = 0.85f + 0.15f * Mth.sin(s.ageInTicks * 3.1f);
            pose.translate(0f, 0f, 0.96f);
            pose.scale(0.075f, 0.075f, 1.1f * flick);
            out.submitCustomGeometry(pose, fire, (p, vc) -> JetRenderer.drawColoured(JetMesh.BURNER, p, vc, 1f));
        }
        pose.popPose();
        super.submit(s, pose, out, camera);
    }
}
