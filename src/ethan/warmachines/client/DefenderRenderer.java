package ethan.warmachines.client;

import ethan.warmachines.entity.VillageDefender;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Draws a city defender (war spec 06): the person-shaped body in its skin (the swordsman's mail and tabard, the knight's
 * plate; four faces each) and the armour and weapons in 3D by {@link DefenderGearLayer} (no flat item in the hand: the
 * sword is a real blade, the knight's kite shield is on his left forearm).
 */
public class DefenderRenderer extends HumanoidMobRenderer<VillageDefender, DefenderRenderState, HumanoidModel<DefenderRenderState>> {
    static final Identifier[][] SKINS = new Identifier[3][VillageDefender.FACES];
    static {
        for (int k = 0; k < 3; k++)
            for (int f = 0; f < VillageDefender.FACES; f++)
                SKINS[k][f] = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/defender/" + (k == 2 ? "archer" : k == 1 ? "knight" : "sword") + "_" + f + ".png");
    }

    static final Identifier KING_SKIN = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/defender/king.png");

    public DefenderRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot()), 0.5f);
        layers.removeIf(l -> l instanceof ItemInHandLayer);
        this.model.hat.visible = false;   // both ranks wear a helmet over the head: the skin's hat layer would poke through it
        addLayer(new DefenderGearLayer(this));
    }

    /** Builds the armour and sword meshes once at start-up (not mid-frame on the first defender seen). */
    /** Self-test: defenders made ready to draw. */
    public static int extracted;

    public static void warmUp() {
        long t0 = System.nanoTime();
        int tri = DefenderMesh.triangles() + KingMesh.triangles() + SiegeMesh.triangles() + EngineMesh.triangles();
        System.out.println("[warmachines] city meshes ready: " + tri + " triangles in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
    }

    @Override public DefenderRenderState createRenderState() { return new DefenderRenderState(); }

    @Override
    public Identifier getTextureLocation(DefenderRenderState s) {
        if (s.king) return KING_SKIN;
        return SKINS[s.archer ? 2 : s.knight ? 1 : 0][Math.floorMod(s.face, VillageDefender.FACES)];
    }

    /** The sword arm is held a little forward (the ITEM pose); the knight's shield arm a little forward too. */
    @Override
    protected HumanoidModel.ArmPose getArmPose(VillageDefender e, HumanoidArm arm) {
        if (e.archer()) return e.isAggressive() ? HumanoidModel.ArmPose.BOW_AND_ARROW : arm == HumanoidArm.RIGHT ? HumanoidModel.ArmPose.ITEM : HumanoidModel.ArmPose.EMPTY;
        return arm == HumanoidArm.RIGHT || e.knight() ? HumanoidModel.ArmPose.ITEM : HumanoidModel.ArmPose.EMPTY;
    }

    @Override
    public void extractRenderState(VillageDefender e, DefenderRenderState s, float partial) {
        long t0 = System.nanoTime();
        super.extractRenderState(e, s, partial);
        s.knight = e.knight();
        s.archer = e.archer();
        s.king = e.king();
        s.aiming = s.archer && e.isAggressive();
        s.face = e.face();
        extracted++;
        ethan.warmachines.PerfStats.CLIENT.add("defender-render", t0);
    }
}
