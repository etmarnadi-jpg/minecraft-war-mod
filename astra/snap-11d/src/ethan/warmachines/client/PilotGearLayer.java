package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ethan.warmachines.ModItems;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * The parts of the pilot helmet that stand out from the armour shell (tinted visor, oxygen mask with valve and straps,
 * bayonet fittings at the cheeks, the corrugated hose down to the chest connector), drawn in 3D on any person wearing it
 * (the player in third person, and later the AI pilots). Built once in {@link JetMesh}.
 */
public class PilotGearLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    private static final RenderType SOLID = RenderTypes.entityCutout(JetRenderer.TEXTURE), GOLD = RenderTypes.entityCutout(Kit.TEXTURE);
    /** Self-test: how many times the gear was drawn. */
    public static int drawn;

    public PilotGearLayer(RenderLayerParent<S, M> parent) { super(parent); }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int light, S s, float yRot, float xRot) {
        if (s.headEquipment == null || !s.headEquipment.is(ModItems.PILOT_HELMET)) return;
        if (s.isInvisible) return;
        final int overlay = OverlayTexture.NO_OVERLAY;
        M model = getParentModel();
        pose.pushPose();
        model.head.translateAndRotate(pose);
        out.submitCustomGeometry(pose, SOLID, (p, vc) -> JetRenderer.draw(JetMesh.GEAR_HEAD, p, vc, light, overlay));
        if (s instanceof SoldierRenderState ss && ss.variant == ethan.warmachines.entity.Soldier.GOLD)   // the Captain's pilot
            out.submitCustomGeometry(pose, GOLD, (p, vc) -> JetRenderer.draw(SoldierMesh.GOLD_TRIM, p, vc, light, overlay));
        pose.popPose();
        pose.pushPose();
        model.body.translateAndRotate(pose);
        out.submitCustomGeometry(pose, SOLID, (p, vc) -> JetRenderer.draw(JetMesh.GEAR_BODY, p, vc, light, overlay));
        pose.popPose();
        drawn++;
    }
}
