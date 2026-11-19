package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/**
 * Ethan, 16 Oct 2026: Doctor Doom as in Avengers: Doomsday on whoever wears the Doom armour ({@link DoomMesh}): the hood
 * and the titanium mask with glowing eyes (the helmet), the long green cloak swinging as he moves, the rune pauldrons, the
 * gauntlet cuffs and the buckle (the chestplate).
 */
public class DoomLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    private static final RenderType KIT = RenderTypes.entityCutout(CityKit.TEXTURE);
    /** Self-test: times Doom was drawn (helmet parts, chestplate parts). */
    public static int drawnHead, drawnBody;

    public DoomLayer(RenderLayerParent<S, M> parent) { super(parent); }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int light, S s, float yRot, float xRot) {
        if (s.isInvisible || !(s instanceof AvatarRenderState av)) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(av.id) instanceof LivingEntity le)) return;
        boolean head = le.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.DOOM_HELMET);
        boolean body = le.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.DOOM_CHESTPLATE);
        if (!head && !body) return;
        int overlay = LivingEntityRenderer.getOverlayCoords(s, 0f);
        M m = getParentModel();
        if (head && m.head.visible) {
            on(pose, out, m.head, DoomMesh.HOOD, light, overlay);
            on(pose, out, m.head, DoomMesh.MASK, light, overlay);
            on(pose, out, m.head, DoomMesh.EYES, 0xF000F0, overlay);
            drawnHead++;
        }
        if (body && m.body.visible) {
            // the cloak swings with his movement as a cape does (the game's own cape angles)
            pose.pushPose();
            m.body.translateAndRotate(pose);
            pose.translate(0f, 0f, 0.12f);
            pose.rotateDegrees(Axis.XP, Math.min(70f, 4f + av.capeLean / 2f + av.capeFlap));
            pose.rotateDegrees(Axis.ZP, av.capeLean2 / 2f);
            pose.translate(0f, 0f, -0.12f);
            out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(DoomMesh.CLOAK, p, vc, light, overlay));
            pose.popPose();
            on(pose, out, m.body, DoomMesh.BUCKLE, light, overlay);
            on(pose, out, m.rightArm, DoomMesh.PAULDRON_R, light, overlay);
            on(pose, out, m.leftArm, DoomMesh.PAULDRON_L, light, overlay);
            on(pose, out, m.rightArm, DoomMesh.CUFF_R, light, overlay);
            on(pose, out, m.leftArm, DoomMesh.CUFF_L, light, overlay);
            drawnBody++;
        }
    }

    private static void on(PoseStack pose, SubmitNodeCollector out, ModelPart part, JetMesh.Part mesh, int light, int overlay) {
        if (!part.visible) return;
        pose.pushPose();
        part.translateAndRotate(pose);
        out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(mesh, p, vc, light, overlay));
        pose.popPose();
    }
}
