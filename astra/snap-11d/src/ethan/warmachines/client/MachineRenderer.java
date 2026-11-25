package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.entity.Machine;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public class MachineRenderer<T extends Machine> extends EntityRenderer<T, VehicleRenderState> {
    private final MachineModel model;
    private final Identifier texture;

    public MachineRenderer(EntityRendererProvider.Context ctx, MachineModel model, Identifier texture, float shadow) {
        super(ctx);
        this.model = model;
        this.texture = texture;
        this.shadowRadius = shadow;
    }

    @Override
    public VehicleRenderState createRenderState() {
        return new VehicleRenderState();
    }

    @Override
    public void extractRenderState(T e, VehicleRenderState s, float partial) {
        super.extractRenderState(e, s, partial);
        s.bodyYaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.turretYaw = s.bodyYaw;
        s.turretPitch = 0f;
        LivingEntity rider = e.getControllingPassenger();
        if (rider != null) {
            s.turretYaw = Mth.rotLerp(partial, rider.yRotO, rider.getYRot());
            s.turretPitch = Mth.lerp(partial, rider.xRotO, rider.getXRot());
        }
        s.wheelRot = -e.walkAnimation.position(partial) * 1.6f;
        s.pitch = Mth.lerp(partial, e.tiltO, e.tilt);
        s.length = e.getBbWidth();
        s.hidden = RiderView.hiddenForTest(e);
    }

    @Override
    public void submit(VehicleRenderState s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (s.hidden) return;
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.bodyYaw);
        if (s.pitch > 0.01f) {
            // nose up while climbing, turning about the back bottom edge (the back is +Z here)
            float back = s.length * 0.5f;
            pose.translate(0f, 0f, back);
            pose.rotateDegrees(Axis.XP, s.pitch);
            pose.translate(0f, 0f, -back);
        }
        pose.scale(-1f, -1f, 1f);
        pose.translate(0f, -1.501f, 0f);
        collector.submitModel(model, s, pose, texture, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
        pose.popPose();
        super.submit(s, pose, collector, camera);
    }
}
