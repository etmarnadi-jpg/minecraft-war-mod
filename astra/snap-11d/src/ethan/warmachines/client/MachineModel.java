package ethan.warmachines.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Blocky models for the tank and the car. Front is -Z, up is -Y, ground is y = 24. */
public class MachineModel extends EntityModel<VehicleRenderState> {
    private final ModelPart turret;
    private final ModelPart barrel;
    private final ModelPart[] wheels;

    private MachineModel(ModelPart root, boolean tank) {
        super(root);
        if (tank) {
            this.turret = root.getChild("turret");
            this.barrel = turret.getChild("barrel");
            this.wheels = new ModelPart[0];
        } else {
            this.turret = null;
            this.barrel = null;
            this.wheels = new ModelPart[]{root.getChild("wheel_fl"), root.getChild("wheel_fr"),
                    root.getChild("wheel_rl"), root.getChild("wheel_rr")};
        }
    }

    public static MachineModel tank() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartPose base = PartPose.offset(0, 24, 0);
        root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(0, 0).addBox(-14, -14, -26, 28, 8, 52), base);
        root.addOrReplaceChild("track_l", CubeListBuilder.create().texOffs(0, 64).addBox(-23, -12, -28, 9, 12, 56), base);
        root.addOrReplaceChild("track_r", CubeListBuilder.create().texOffs(0, 64).addBox(14, -12, -28, 9, 12, 56), base);
        root.addOrReplaceChild("glacis", CubeListBuilder.create().texOffs(0, 0).addBox(-13, -12, -30, 26, 5, 6), base);
        PartDefinition turret = root.addOrReplaceChild("turret",
                CubeListBuilder.create().texOffs(0, 136).addBox(-11, -9, -12, 22, 9, 26),
                PartPose.offset(0, 24 - 14, 2));
        turret.addOrReplaceChild("hatch", CubeListBuilder.create().texOffs(0, 214).addBox(-4, -3, 2, 8, 3, 8),
                PartPose.offset(0, -9, 0));
        turret.addOrReplaceChild("barrel", CubeListBuilder.create().texOffs(0, 176).addBox(-2, -2, -30, 4, 4, 30),
                PartPose.offset(0, -4, -12));
        return new MachineModel(LayerDefinition.create(mesh, 256, 256).bakeRoot(), true);
    }

    public static MachineModel car() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartPose base = PartPose.offset(0, 24, 0);
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-16, -12, -28, 32, 9, 56), base);
        root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(0, 68).addBox(-13, -22, -4, 26, 10, 26), base);
        root.addOrReplaceChild("spoiler", CubeListBuilder.create().texOffs(0, 132).addBox(-15, -19, 23, 30, 2, 6), base);
        root.addOrReplaceChild("spoiler_post_l", CubeListBuilder.create().texOffs(0, 132).addBox(-12, -17, 24, 2, 5, 3), base);
        root.addOrReplaceChild("spoiler_post_r", CubeListBuilder.create().texOffs(0, 132).addBox(10, -17, 24, 2, 5, 3), base);
        root.addOrReplaceChild("light_l", CubeListBuilder.create().texOffs(0, 144).addBox(-14, -10, -29, 6, 3, 1), base);
        root.addOrReplaceChild("light_r", CubeListBuilder.create().texOffs(0, 144).addBox(8, -10, -29, 6, 3, 1), base);
        root.addOrReplaceChild("tail_l", CubeListBuilder.create().texOffs(0, 152).addBox(-14, -10, 28, 6, 3, 1), base);
        root.addOrReplaceChild("tail_r", CubeListBuilder.create().texOffs(0, 152).addBox(8, -10, 28, 6, 3, 1), base);
        CubeListBuilder wheel = CubeListBuilder.create().texOffs(0, 108).addBox(-2.5f, -5, -5, 5, 10, 10);
        root.addOrReplaceChild("wheel_fl", wheel, PartPose.offset(-18.5f, 19, -18));
        root.addOrReplaceChild("wheel_fr", wheel, PartPose.offset(18.5f, 19, -18));
        root.addOrReplaceChild("wheel_rl", wheel, PartPose.offset(-18.5f, 19, 18));
        root.addOrReplaceChild("wheel_rr", wheel, PartPose.offset(18.5f, 19, 18));
        return new MachineModel(LayerDefinition.create(mesh, 256, 256).bakeRoot(), false);
    }

    @Override
    public void setupAnim(VehicleRenderState s) {
        super.setupAnim(s);
        if (turret != null) {
            turret.yRot = Mth.wrapDegrees(s.turretYaw - s.bodyYaw) * Mth.DEG_TO_RAD;
            barrel.xRot = Mth.clamp(s.turretPitch, -12f, 25f) * Mth.DEG_TO_RAD;
        }
        for (ModelPart w : wheels) w.xRot = s.wheelRot;
    }
}
