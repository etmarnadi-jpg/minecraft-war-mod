package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Draws a soldier: the player-shaped body in the soldier's skin (camouflage or all black, six faces), the combat armour
 * (vest, trousers, boots; the helmet shell, the vest pouches, radio, straps and the rest in 3D by {@link CombatGearLayer}),
 * the gun in 3D by {@link SoldierGunLayer}, held in the pose of {@link SoldierPose} (no flat item in the hand).
 */
public class SoldierRenderer extends HumanoidMobRenderer<Soldier, SoldierRenderState, SoldierModel> {
    /** Skins: camouflage, all black, and the paratrooper's olive jump suit; six faces each. */
    private static final Identifier[][] SKINS = new Identifier[4][Soldier.FACES];
    static {
        for (int v = 0; v < 4; v++)
            for (int f = 0; f < Soldier.FACES; f++)
                SKINS[v][f] = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/soldier/" + (v == 3 ? "ghillie" : v == 2 ? "para" : v == 1 ? "black" : "camo") + "_" + f + ".png");
    }
    /** Self-test: frames drawn, and the slowest pose-and-state work (ns). */
    public static int extracted;

    public SoldierRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, SoldierModel.create(), 0.5f);
        layers.removeIf(l -> l instanceof ItemInHandLayer);
        addLayer(new HumanoidArmorLayer<>(this, ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, ctx.getModelSet(), HumanoidModel::new),
                ctx.getEquipmentRenderer()));
        addLayer(new SoldierGunLayer(this));
    }

    /** Builds the gear and gun meshes and runs every pose once at start-up, so the first soldier on screen costs no more
     *  than the rest (the first draw would otherwise build about 6,500 triangles and load the pose code mid-frame). */
    public static void warmUp() {
        long t0 = System.nanoTime();
        int tri = SoldierMesh.triangles() + SpecialistMesh.triangles() + GunMesh.SNIPER.triangles() + GunMesh.MG_SPADES.triangles() + GunMesh.AK.triangles() + GunMesh.MG_BODY.triangles() + GunMesh.MG_BARRELS.triangles() + GunMesh.PISTOL.triangles() + GunMesh.FLASH.triangles();
        SoldierRenderState s = new SoldierRenderState();
        for (Soldier.Kind k : Soldier.Kind.values())
            for (float a = 0f; a <= 1f; a += 0.25f) {
                for (int m = 0; m < 14; m++) {
                    s.doorGunner = m == 1; s.heliPilot = m == 2; s.chute = m == 3; s.humveeGunner = m == 4; s.benchSit = m == 5;
                    s.rope = m == 13;
                    s.tankRole = m >= 6 && m < 13 ? m - 6 : 0;
                    s.kind = k; s.aim = a; s.reload = 0f; s.recoil = a; SoldierPose.compute(s);
                    s.reload = a; SoldierPose.compute(s);
                }
            }
        s.doorGunner = s.heliPilot = s.chute = s.humveeGunner = s.benchSit = s.rope = false;
        s.tankRole = 0;
        System.out.println("[warmachines] soldier meshes and poses ready: " + tri + " triangles in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
    }

    @Override
    public SoldierRenderState createRenderState() { return new SoldierRenderState(); }

    @Override
    public Identifier getTextureLocation(SoldierRenderState s) {
        return SKINS[s.kind == Soldier.Kind.SNIPER ? 3 : s.kind == Soldier.Kind.PARATROOPER ? 2 : s.variant == Soldier.BLACK ? 1 : 0][Math.floorMod(s.face, Soldier.FACES)];
    }

    @Override
    protected HumanoidModel.ArmPose getArmPose(Soldier e, HumanoidArm arm) { return HumanoidModel.ArmPose.EMPTY; }

    @Override
    public void extractRenderState(Soldier e, SoldierRenderState s, float partial) {
        long t0 = System.nanoTime();
        super.extractRenderState(e, s, partial);
        s.kind = e.kind();
        s.variant = e.variant();
        s.face = e.face();
        s.flags = e.flags();
        s.firing = e.firing();
        s.spin = Mth.lerp(partial, e.spinO, e.spin);
        s.spinSpeed = e.spinSpeed;
        s.recoil = Mth.lerp(partial, e.recoilO, e.recoil);
        s.aim = Mth.lerp(partial, e.aimTO, e.aimT);
        s.reload = Mth.lerp(partial, e.reloadTO, e.reloadT);
        s.flicker = (int) (System.nanoTime() / 16_000_000L) + e.getId() * 7;
        s.isCrouching = false;
        // war phase 7: in a helicopter (at a door gun, flying it, in the cabin) or under a parachute
        s.doorGunner = s.heliPilot = s.aircrew = s.chute = s.humveeGunner = s.benchSit = false;
        s.rope = (s.flags & Soldier.ROPING) != 0;
        s.jet = e.jetState();
        s.tankRole = 0;
        s.tankHeld = 0;
        net.minecraft.world.entity.Entity v = e.getVehicle();
        if (v instanceof ethan.warmachines.entity.Humvee hv && hv.isGunSeat(e)) {
            // war spec 08: standing in the hatch behind the roof gun, turned with it, both hands on its spade grips
            s.humveeGunner = true;
            s.isPassenger = false;
            s.bodyRot = Mth.rotLerp(partial, e.yRotO, e.getYRot());
            s.yRot = 0f;
            s.xRot = ethan.warmachines.entity.Humvee.clampPitch(e.getXRot());
        } else if (v instanceof ethan.warmachines.entity.Transport tr) {
            int seat = tr.seatOf(e);
            s.benchSit = seat >= 0 && Math.abs(tr.seatYaw(seat)) > 45f;
        } else if (v instanceof ethan.warmachines.entity.Helicopter h) {
            int seat = h.seatOf(e);
            s.doorGunner = h.isGunSeat(seat) && s.kind == Soldier.Kind.GUNNER;
            s.heliPilot = seat == 0;
            s.aircrew = s.doorGunner;
            if (s.doorGunner) {
                // vanilla turns a passenger's body with the vehicle; a door gunner turns with his gun on the pintle
                s.bodyRot = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
                s.yRot = Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - s.bodyRot);
            }
        } else if (v instanceof ethan.warmachines.entity.BigTank bt) {
            // SPEC-04B: the machine gunners at their pintle guns like door gunners; the rest of the crew at their work
            int seat = bt.seatOf(e);
            if (seat >= ethan.warmachines.entity.BigTank.MG_FIRST && seat <= ethan.warmachines.entity.BigTank.MG_LAST) {
                if (s.kind == Soldier.Kind.GUNNER) {
                    s.doorGunner = true;
                    s.bodyRot = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
                    s.yRot = Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - s.bodyRot);
                }
            } else if (seat >= 0) {
                // vanilla turns a passenger's body with the vehicle: the crew face the way their station faces
                s.bodyRot = bt.seatYaw(seat);
                s.yRot = Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - s.bodyRot);
                TankCrewPose.extract(bt, seat, e, s, partial);
            }
        } else if (v instanceof ethan.warmachines.entity.Parachute) {
            s.chute = true;
            s.isPassenger = false;   // hanging in the harness, legs down
            s.bodyRot = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
            s.yRot = 0f;
        }
        if (s.deathTime > 0) { s.aim = 0; s.reload = 0; }
        SoldierPose.compute(s);
        extracted++;
        ethan.warmachines.PerfStats.CLIENT.add("soldier-render", t0);
    }

    @Override
    protected void setupRotations(SoldierRenderState s, PoseStack pose, float bodyRot, float scale) {
        super.setupRotations(s, pose, bodyRot, scale);
        if (!s.posed || s.deathTime > 0) return;
        // the body turned side-on (model Ry(stance) is a turn of -stance here, before the model is flipped upright) and
        // leaned back, about the feet, so the armour layers follow it
        pose.rotateDegrees(Axis.YP, -s.stance);
        pose.rotateDegrees(Axis.XP, s.lean);
    }
}
