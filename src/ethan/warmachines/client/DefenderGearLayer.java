package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * A city defender's armour and weapons in 3D (war spec 06). Swordsman: round riveted helmet with nasal bar and a mail
 * curtain, the tabard's skirt, belt and scabbard, an iron sword. Knight: plumed great helm, gorget, pauldrons, belt and
 * scabbard, a kite shield on the left forearm, a diamond sword.
 */
public class DefenderGearLayer extends RenderLayer<DefenderRenderState, HumanoidModel<DefenderRenderState>> {
    private static final RenderType KIT = RenderTypes.entityCutout(CityKit.TEXTURE);
    /** Self-test: defenders drawn with their gear. */
    public static int drawn;
    /** Self-test: the King drawn in his armour. */
    public static int kingsDrawn;

    public DefenderGearLayer(RenderLayerParent<DefenderRenderState, HumanoidModel<DefenderRenderState>> parent) { super(parent); }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int light, DefenderRenderState s, float yRot, float xRot) {
        if (s.isInvisible) return;
        int overlay = LivingEntityRenderer.getOverlayCoords(s, 0f);
        var m = getParentModel();
        if (s.archer) {
            // war spec 08: the green hood (on his own skin), the quiver on his back, the longbow relaxed or drawn
            var skin = RenderTypes.entityCutout(DefenderRenderer.SKINS[2][Math.floorMod(s.face, ethan.warmachines.entity.VillageDefender.FACES)]);
            onT(pose, out, m.head, skin, EngineMesh.HOOD, light, overlay);
            on(pose, out, m.body, EngineMesh.QUIVER, light, overlay);
            on(pose, out, m.rightArm, s.aiming ? EngineMesh.BOW_DRAWN : EngineMesh.BOW_REST, light, overlay);
            on(pose, out, m.body, DefenderMesh.BELT, light, overlay);
            drawn++;
            return;
        }
        if (s.king) {
            on(pose, out, m.head, KingMesh.HELM, light, overlay);
            on(pose, out, m.body, KingMesh.CAPE, light, overlay);
            on(pose, out, m.body, KingMesh.MANTLE, light, overlay);
            on(pose, out, m.body, KingMesh.SUN, light, overlay);
            on(pose, out, m.body, DefenderMesh.BELT, light, overlay);
            on(pose, out, m.rightArm, KingMesh.PAULDRON_R, light, overlay);
            on(pose, out, m.leftArm, KingMesh.PAULDRON_L, light, overlay);
            on(pose, out, m.rightArm, KingMesh.GREATSWORD, light, overlay);
            drawn++;
            kingsDrawn++;
            return;
        }
        if (s.knight) {
            on(pose, out, m.head, DefenderMesh.GREAT_HELM, light, overlay);
            on(pose, out, m.head, DefenderMesh.PLUME, light, overlay);
            on(pose, out, m.body, DefenderMesh.GORGET, light, overlay);
            on(pose, out, m.rightArm, DefenderMesh.PAULDRON_R, light, overlay);
            on(pose, out, m.leftArm, DefenderMesh.PAULDRON_L, light, overlay);
            on(pose, out, m.leftArm, DefenderMesh.KITE_SHIELD, light, overlay);
            on(pose, out, m.rightArm, DefenderMesh.DIAMOND_SWORD, light, overlay);
        } else {
            on(pose, out, m.head, DefenderMesh.ROUND_HELM, light, overlay);
            on(pose, out, m.head, DefenderMesh.AVENTAIL, light, overlay);
            on(pose, out, m.body, DefenderMesh.TABARD, light, overlay);
            on(pose, out, m.rightArm, DefenderMesh.IRON_SWORD, light, overlay);
        }
        on(pose, out, m.body, DefenderMesh.BELT, light, overlay);
        on(pose, out, m.body, DefenderMesh.SCABBARD, light, overlay);
        drawn++;
    }

    private static void onT(PoseStack pose, SubmitNodeCollector out, ModelPart part, RenderType t, JetMesh.Part mesh, int light, int overlay) {
        if (!part.visible) return;
        pose.pushPose();
        part.translateAndRotate(pose);
        out.submitCustomGeometry(pose, t, (p, vc) -> JetRenderer.draw(mesh, p, vc, light, overlay));
        pose.popPose();
    }

    private static void on(PoseStack pose, SubmitNodeCollector out, ModelPart part, ethan.warmachines.client.JetMesh.Part mesh, int light, int overlay) {
        if (!part.visible) return;
        pose.pushPose();
        part.translateAndRotate(pose);
        out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(mesh, p, vc, light, overlay));
        pose.popPose();
    }
}
