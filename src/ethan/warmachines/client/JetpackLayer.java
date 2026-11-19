package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ethan.warmachines.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * Ethan, 16 Oct 2026: the jetpack in 3D on the back of whoever wears it (the player with it in his chest slot, a soldier
 * given one in a war): two steel tanks with domed tops, the back plate between them, the shoulder straps and belt, and a
 * nozzle under each tank; while it flies, a short bright flame out of each nozzle (the particles trail below).
 */
public class JetpackLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    private static final RenderType KIT = RenderTypes.entityCutout(Kit.TEXTURE);
    static final JetMesh.Part PACK = pack(), FLAME = flame();
    /** Self-test: jetpacks drawn (on the player, on soldiers), flames drawn. */
    public static int drawnPlayer, drawnSoldier, flames;

    public JetpackLayer(RenderLayerParent<S, M> parent) { super(parent); }

    private static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    /** Body space (y down from the shoulders, +z out of his back). */
    static JetMesh.Part pack() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.17f, 0.04f, 0.13f), v(0.17f, 0.56f, 0.19f), JetMesh.patch(Kit.GUNMETAL));               // back plate
        for (int s = -1; s <= 1; s += 2) {
            float x = 0.115f * s;
            b.tube(v(x, 0.10f, 0.30f), v(x, 0.58f, 0.30f), 0.105f, 0.105f, 10, JetMesh.patch(Kit.STEEL), false, false);   // tank
            b.tube(v(x, 0.10f, 0.30f), v(x, 0.00f, 0.30f), 0.105f, 0.05f, 10, JetMesh.patch(Kit.STEEL), false, true);     // its dome
            b.tube(v(x, 0.00f, 0.30f), v(x, -0.04f, 0.30f), 0.025f, 0.025f, 6, JetMesh.patch(Kit.BRASS), false, true);   // the valve
            b.tube(v(x, 0.20f, 0.30f), v(x, 0.24f, 0.30f), 0.11f, 0.11f, 10, JetMesh.patch(Kit.TOOLRED), false, false);  // red band
            b.tube(v(x, 0.58f, 0.30f), v(x, 0.66f, 0.30f), 0.06f, 0.06f, 8, JetMesh.patch(Kit.GUNMETAL), true, false);   // neck
            b.tube(v(x, 0.66f, 0.30f), v(x, 0.78f, 0.30f), 0.06f, 0.085f, 8, JetMesh.patch(Kit.CHROME), false, false);  // nozzle
            SoldierMesh.strip(b, new float[][]{{0.10f * s, -0.01f, 0.18f}, {0.12f * s, -0.03f, -0.02f}, {0.13f * s, 0.10f, -0.14f}, {0.12f * s, 0.40f, -0.14f}},
                    0.055f, 0.02f, v(0, 0, -1), Kit.HARNESS);                                                          // shoulder strap
        }
        b.box(v(-0.03f, 0.30f, 0.20f), v(0.03f, 0.50f, 0.40f), JetMesh.patch(Kit.GUNMETAL));                // the bridge between the tanks
        b.box(v(-0.24f, 0.62f, -0.15f), v(0.24f, 0.70f, 0.19f), JetMesh.patch(Kit.HARNESS));                 // belt
        b.box(v(-0.05f, 0.60f, -0.17f), v(0.05f, 0.71f, -0.14f), JetMesh.patch(Kit.STEEL));                  // buckle
        return b.done();
    }

    /** The flame out of both nozzles (body space). */
    static JetMesh.Part flame() {
        JetMesh.B b = new JetMesh.B(false);
        for (int s = -1; s <= 1; s += 2) {
            float x = 0.115f * s;
            b.tube(v(x, 0.78f, 0.30f), v(x, 1.10f, 0.30f), 0.075f, 0.01f, 8, JetMesh.patch(Kit.FLASH), true, false);
        }
        return b.done();
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int light, S s, float yRot, float xRot) {
        if (s.isInvisible) return;
        boolean flying;
        if (s instanceof SoldierRenderState ss) {
            if (ss.jet <= 0) return;
            flying = ss.jet == 2;
            drawnSoldier++;
        } else {
            // (the game leaves chestEquipment empty for a chest item with no armour model, so look at the player himself)
            var mc = Minecraft.getInstance();
            if (!(s instanceof AvatarRenderState av) || mc.level == null
                    || !(mc.level.getEntity(av.id) instanceof net.minecraft.world.entity.LivingEntity le)
                    || !le.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ModItems.JETPACK)) return;
            // his own flames: the local player's flight (a single-player world has only him)
            flying = s instanceof AvatarRenderState a && mc.player != null && a.id == mc.player.getId() && JetpackClient.flying;
            drawnPlayer++;
        }
        var body = getParentModel().body;
        if (!body.visible) return;
        int overlay = LivingEntityRenderer.getOverlayCoords(s, 0f);
        pose.pushPose();
        body.translateAndRotate(pose);
        out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(PACK, p, vc, light, overlay));
        if (flying) { out.submitCustomGeometry(pose, KIT, (p, vc) -> JetRenderer.draw(FLAME, p, vc, 0xF000F0, overlay)); flames++; }
        pose.popPose();
    }
}
