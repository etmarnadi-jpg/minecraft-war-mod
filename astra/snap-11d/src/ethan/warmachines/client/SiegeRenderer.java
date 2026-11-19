package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.entity.SiegeEngine;
import ethan.warmachines.entity.VillageCannon;
import ethan.warmachines.entity.VillageCatapult;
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
 * Draws the cannon (the carriage, and the barrel raised about its trunnion; the whole gun kicks back on each shot and
 * eases forward over 8 ticks) and the catapult (the frame, and the arm about its pivot: cocked back lying over the winch,
 * snapping forward to the stop bar, wound back again; the boulder in its bucket while it is loaded). Red when hurt.
 */
public class SiegeRenderer<E extends SiegeEngine> extends EntityRenderer<E, SiegeRenderer.State> {
    private static final RenderType KIT = RenderTypes.entityCutout(CityKit.TEXTURE);
    /** The arm's angle (degrees, tilted back toward +z) when cocked and when resting on the stop bar. */
    public static final float ARM_COCKED = 75f, ARM_REST = -21f;
    /** Self-test: cannons and catapults drawn. */
    public static int drawn;

    public static class State extends EntityRenderState {
        public boolean catapult, loaded, hurt;
        public float yaw, pitch, recoil, arm;
    }

    public SiegeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 1.1f;
    }

    @Override public State createRenderState() { return new State(); }
    @Override protected AABB getBoundingBoxForCulling(E e, float partial) { return e.getBoundingBox().inflate(3.5); }
    @Override protected Component getNameTag(E e) { return null; }

    @Override
    public void extractRenderState(E e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.pitch = e.aimPitch();
        s.hurt = e.hurtTime > 0 || e.deathTime > 0;
        s.catapult = e instanceof VillageCatapult;
        if (e instanceof VillageCannon c) s.recoil = Mth.lerp(partial, c.recoilO, c.recoil);
        if (e instanceof VillageCatapult c) {
            float t = c.armT(partial);
            // the snap forward is fast at first; the winding back is steady
            s.arm = ARM_COCKED + (ARM_REST - ARM_COCKED) * t;
            s.loaded = c.arm() == VillageCatapult.READY || (c.arm() == VillageCatapult.WINDING && t < 0.15f);
        }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        long t0 = System.nanoTime();
        final int light = s.lightCoords, overlay = OverlayTexture.pack(0, s.hurt);
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        if (!s.catapult) {
            float kick = s.recoil * 0.35f;
            pose.translate(0f, 0f, kick);
            out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(SiegeMesh.CARRIAGE, p, vc, light, overlay));
            pose.pushPose();
            pose.translate(SiegeMesh.TRUNNION[0], SiegeMesh.TRUNNION[1], SiegeMesh.TRUNNION[2] + s.recoil * 0.12f);
            pose.rotateDegrees(Axis.XP, s.pitch);   // muzzle (-z) up
            out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(SiegeMesh.BARREL, p, vc, light, overlay));
            pose.popPose();
        } else {
            out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(SiegeMesh.CATAPULT_FRAME, p, vc, light, overlay));
            pose.pushPose();
            pose.translate(SiegeMesh.PIVOT[0], SiegeMesh.PIVOT[1], SiegeMesh.PIVOT[2]);
            pose.rotateDegrees(Axis.XP, s.arm);     // +y toward +z: tilted back
            out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(SiegeMesh.CATAPULT_ARM, p, vc, light, overlay));
            if (s.loaded) {
                pose.translate(0f, SiegeMesh.ARM, -0.12f);
                out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(SiegeMesh.BOULDER, p, vc, light, overlay));
            }
            pose.popPose();
        }
        pose.popPose();
        drawn++;
        ethan.warmachines.PerfStats.CLIENT.add(s.catapult ? "catapult-render" : "cannon-render", t0);
        super.submit(s, pose, out, camera);
    }
}
