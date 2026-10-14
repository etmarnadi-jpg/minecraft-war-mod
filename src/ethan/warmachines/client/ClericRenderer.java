package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ethan.warmachines.entity.VillageCleric;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Draws the city's cleric (war spec 08): the person in his purple and white robe skin (four faces), the robe's skirt down
 * to the ankles and his tall staff with the gold ring and cross in 3D ({@link EngineMesh}). The staff is raised while he
 * heals.
 */
public class ClericRenderer extends HumanoidMobRenderer<VillageCleric, ClericRenderer.State, HumanoidModel<ClericRenderer.State>> {
    private static final Identifier[] SKINS = new Identifier[4];
    static {
        for (int f = 0; f < 4; f++) SKINS[f] = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/defender/cleric_" + f + ".png");
    }
    /** Self-test: clerics drawn. */
    public static int drawn;

    public static class State extends HumanoidRenderState {
        public int face;
        public boolean casting;
    }

    public ClericRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot()), 0.5f);
        layers.removeIf(l -> l instanceof ItemInHandLayer);
        addLayer(new Gear(this));
    }

    @Override public State createRenderState() { return new State(); }

    @Override public Identifier getTextureLocation(State s) { return SKINS[Math.floorMod(s.face, 4)]; }

    /** The staff hand forward (ITEM pose); raised high (THROW_TRIDENT) for a moment after each heal. */
    @Override
    protected HumanoidModel.ArmPose getArmPose(VillageCleric e, HumanoidArm arm) {
        if (arm != HumanoidArm.RIGHT) return HumanoidModel.ArmPose.EMPTY;
        return e.castsSynced() != seen(e) ? HumanoidModel.ArmPose.THROW_TRIDENT : HumanoidModel.ArmPose.ITEM;
    }

    private final java.util.Map<Integer, int[]> casts = new java.util.HashMap<>();

    /** The cast count this renderer saw 15 ticks after the last change (so the staff stays raised for 15 ticks). */
    private int seen(VillageCleric e) {
        int[] c = casts.computeIfAbsent(e.getId(), k -> new int[]{e.castsSynced(), -100});
        if (c[0] != e.castsSynced() && c[1] < 0) c[1] = e.tickCount;
        if (c[1] >= 0 && e.tickCount - c[1] > 15) { c[0] = e.castsSynced(); c[1] = -100; }
        if (casts.size() > 256) casts.clear();
        return c[0];
    }

    @Override
    public void extractRenderState(VillageCleric e, State s, float partial) {
        long t0 = System.nanoTime();
        super.extractRenderState(e, s, partial);
        s.face = e.face();
        ethan.warmachines.PerfStats.CLIENT.add("cleric-render", t0);
    }

    /** The robe's skirt (on his own skin) and the staff. */
    static class Gear extends RenderLayer<State, HumanoidModel<State>> {
        private static final net.minecraft.client.renderer.rendertype.RenderType KIT = RenderTypes.entityCutout(CityKit.TEXTURE);

        Gear(RenderLayerParent<State, HumanoidModel<State>> parent) { super(parent); }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector out, int light, State s, float yRot, float xRot) {
            if (s.isInvisible) return;
            int overlay = LivingEntityRenderer.getOverlayCoords(s, 0f);
            var m = getParentModel();
            var skin = RenderTypes.entityCutout(SKINS[Math.floorMod(s.face, 4)]);
            on(pose, out, m.body, skin, EngineMesh.ROBE, light, overlay);
            on(pose, out, m.rightArm, KIT, EngineMesh.STAFF, light, overlay);
            drawn++;
        }

        private static void on(PoseStack pose, SubmitNodeCollector out, ModelPart part, net.minecraft.client.renderer.rendertype.RenderType t, JetMesh.Part mesh, int light, int overlay) {
            if (!part.visible) return;
            pose.pushPose();
            part.translateAndRotate(pose);
            out.submitCustomGeometry(pose, t, (p, vc) -> JetRenderer.draw(mesh, p, vc, light, overlay));
            pose.popPose();
        }
    }
}
