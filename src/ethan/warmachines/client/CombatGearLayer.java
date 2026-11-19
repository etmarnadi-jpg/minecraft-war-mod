package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ethan.warmachines.ModItems;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.item.ItemStack;

/**
 * The combat gear in 3D over the armour pictures, on anyone wearing it (soldiers, the player, a zombie in a vest): the
 * round helmet with its band, chin strap, rails and night-vision mount (and the camouflage net on the green one); the
 * vest's straps, pouches, radio and antenna; the knee pads and cargo pockets; the boots' thick soles. Soldiers also get
 * their kind's extras: the rifleman's magazine pouches, backpack and rifle sling; the gunner's heavy vest, crossed ammo
 * belts, bandana and gun strap; the officer's beret with its gold pin, light chest rig and leg holster.
 */
public class CombatGearLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    private static final RenderType CAMO = RenderTypes.entityCutout(Kit.TEXTURE), BLACK = RenderTypes.entityCutout(Kit.TEXTURE_BLACK);
    /** Self-test: how many people were drawn with gear. */
    public static int drawn;

    public CombatGearLayer(RenderLayerParent<S, M> parent) { super(parent); }

    private static boolean black(ItemStack st) { return ModItems.isBlackGear(st); }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int light, S s, float yRot, float xRot) {
        if (s.isInvisible) return;
        Soldier.Kind kind = s instanceof SoldierRenderState ss ? ss.kind : null;
        boolean soldierBlack = s instanceof SoldierRenderState ss && ss.variant == Soldier.BLACK;
        if (kind == Soldier.Kind.PILOT) return;
        int overlay = LivingEntityRenderer.getOverlayCoords(s, 0f);
        M m = getParentModel();
        boolean any = false;
        ItemStack head = s.headEquipment, chest = s.chestEquipment, legs = s.legsEquipment, feet = s.feetEquipment;
        // head
        if (head != null && ModItems.isCombatGear(head)) {
            RenderType t = black(head) ? BLACK : CAMO;
            on(pose, out, m.head, t, SoldierMesh.HELMET, light, overlay);
            if (!black(head)) on(pose, out, m.head, t, SoldierMesh.HELMET_NET, light, overlay);
            if (s instanceof SoldierRenderState ss && ss.aircrew) on(pose, out, m.head, t, SoldierMesh.HEADSET, light, overlay);
            any = true;
        } else if (kind == Soldier.Kind.PISTOLEER) {
            on(pose, out, m.head, soldierBlack ? BLACK : CAMO, SoldierMesh.BERET, light, overlay);
            any = true;
        } else if (kind == Soldier.Kind.GUNNER) {
            on(pose, out, m.head, soldierBlack ? BLACK : CAMO, SoldierMesh.BANDANA, light, overlay);
            any = true;
        }
        // body
        if (chest != null && ModItems.isCombatGear(chest)) {
            RenderType t = black(chest) ? BLACK : CAMO;
            on(pose, out, m.body, t, SoldierMesh.VEST, light, overlay);
            if (kind == null || kind == Soldier.Kind.RIFLEMAN) on(pose, out, m.body, t, SoldierMesh.MAG_POUCHES, light, overlay);
            if (kind == Soldier.Kind.RIFLEMAN) {
                if (!(s instanceof SoldierRenderState ss && ss.jet > 0)) on(pose, out, m.body, t, SoldierMesh.PACK, light, overlay);   // the jetpack takes its place
                on(pose, out, m.body, t, SoldierMesh.SLING, light, overlay);
            } else if (kind == Soldier.Kind.GUNNER) {
                on(pose, out, m.body, t, SoldierMesh.HEAVY, light, overlay);
                on(pose, out, m.body, t, SoldierMesh.MG_STRAP, light, overlay);
            } else if (kind == Soldier.Kind.PISTOLEER) {
                on(pose, out, m.body, t, SoldierMesh.PISTOL_RIG, light, overlay);
            }
            any = true;
        }
        // war spec 08: the medic's crosses, armband and aid bag; the sniper's boonie and ghillie; the engineer's hard hat, tools, gloves
        if (kind == Soldier.Kind.MEDIC || kind == Soldier.Kind.SNIPER || kind == Soldier.Kind.ENGINEER) {
            RenderType t = soldierBlack ? BLACK : CAMO;
            switch (kind) {
                case MEDIC -> {
                    if (head != null && ModItems.isCombatGear(head)) on(pose, out, m.head, t, SpecialistMesh.MEDIC_HELMET, light, overlay);
                    on(pose, out, m.body, t, SpecialistMesh.MEDBAG, light, overlay);
                    on(pose, out, m.leftArm, t, SpecialistMesh.ARMBAND, light, overlay);
                }
                case SNIPER -> {
                    on(pose, out, m.head, t, SpecialistMesh.BOONIE, light, overlay);
                    on(pose, out, m.body, t, SpecialistMesh.GHILLIE_BODY, light, overlay);
                    on(pose, out, m.rightArm, t, SpecialistMesh.GHILLIE_ARM_R, light, overlay);
                    on(pose, out, m.leftArm, t, SpecialistMesh.GHILLIE_ARM_L, light, overlay);
                }
                default -> {
                    on(pose, out, m.head, t, SpecialistMesh.HARDHAT, light, overlay);
                    on(pose, out, m.body, t, SpecialistMesh.TOOL_VEST, light, overlay);
                    on(pose, out, m.rightArm, t, SpecialistMesh.GLOVE_R, light, overlay);
                    on(pose, out, m.leftArm, t, SpecialistMesh.GLOVE_L, light, overlay);
                }
            }
            any = true;
        }
        if (kind == Soldier.Kind.PARATROOPER) {   // the jump harness, the parachute pack (gone once it has opened), the leg loops
            on(pose, out, m.body, CAMO, SoldierMesh.HARNESS, light, overlay);
            if (!(s instanceof SoldierRenderState ss && ss.chute)) on(pose, out, m.body, CAMO, SoldierMesh.CHUTE_PACK, light, overlay);
            on(pose, out, m.rightLeg, CAMO, SoldierMesh.LEG_LOOP, light, overlay);
            on(pose, out, m.leftLeg, CAMO, SoldierMesh.LEG_LOOP, light, overlay);
            any = true;
        }
        if (legs != null && ModItems.isCombatGear(legs)) {
            RenderType t = black(legs) ? BLACK : CAMO;
            on(pose, out, m.rightLeg, t, SoldierMesh.KNEE_R, light, overlay);
            on(pose, out, m.leftLeg, t, SoldierMesh.KNEE_L, light, overlay);
            if (kind == Soldier.Kind.PISTOLEER) on(pose, out, m.rightLeg, t, SoldierMesh.HOLSTER, light, overlay);
            any = true;
        }
        if (feet != null && ModItems.isCombatGear(feet)) {
            RenderType t = black(feet) ? BLACK : CAMO;
            on(pose, out, m.rightLeg, t, SoldierMesh.BOOT, light, overlay);
            on(pose, out, m.leftLeg, t, SoldierMesh.BOOT, light, overlay);
            any = true;
        }
        if (any) drawn++;
    }

    private static void on(PoseStack pose, SubmitNodeCollector out, ModelPart part, RenderType t, JetMesh.Part mesh, int light, int overlay) {
        if (!part.visible) return;
        pose.pushPose();
        part.translateAndRotate(pose);
        out.submitCustomGeometry(pose, t, (p, vc) -> JetRenderer.draw(mesh, p, vc, light, overlay));
        pose.popPose();
    }
}
