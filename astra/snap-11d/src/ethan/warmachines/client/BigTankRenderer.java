package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.PerfStats;
import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * Draws the big tank (SPEC-04B) from {@link BigTankMesh} (built once, nothing allocated per frame but the small
 * submit closures every renderer makes): the hull, hall and crew deck in one solid part, the lights and screens full
 * bright, the tracks and wheels at the phase each track has run to, the turret with the basket inside it turned to the
 * gunner's aim, the gun raised and recoiling, the gunner's hand wheels spinning while the turret turns, the driver's two
 * levers where the driver holds them, the ramp swung to where it is, the pintle guns nobody holds, and last the clear
 * glass: white at about 5% and no depth written, so it never tints the view and tracers and smoke behind it still show.
 */
public class BigTankRenderer extends EntityRenderer<BigTank, BigTankRenderer.State> {
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/big_tank.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private final RenderType solid = RenderTypes.entityCutout(TEXTURE);
    private final RenderType glass = RenderTypes.eyes(TEXTURE);
    private final RenderType fire = RenderTypes.lightning();
    public static int drawn;

    public static class State extends EntityRenderState {
        public float yaw, tilt, turret, elev, recoil, treadL, treadR, ramp, leverL, leverR, wheelSpin;
        public int overlay = OverlayTexture.NO_OVERLAY;
        public boolean hidden;
        /** Phase 11D: drawn for a rider or a player walking inside, in first person (no hall frame). */
        public boolean cut;
        public final boolean[] gun = new boolean[BigTank.SEAT_COUNT], firing = new boolean[BigTank.SEAT_COUNT];
        public final float[] gunYaw = new float[BigTank.SEAT_COUNT], gunPitch = new float[BigTank.SEAT_COUNT];
    }

    public BigTankRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 7.5f;
        this.shadowStrength = 0.7f;
    }

    @Override
    public State createRenderState() { return new State(); }

    /** The barrel reaches 19 blocks from the middle whichever way the turret faces, the ramp 18 back, the aerial 13 up. */
    @Override
    protected AABB getBoundingBoxForCulling(BigTank e, float partial) {
        return e.getBoundingBox().inflate(13.0, 5.5, 13.0);
    }

    @Override
    protected Component getNameTag(BigTank e) { return null; }

    @Override
    public void extractRenderState(BigTank e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.hidden = RiderView.hiddenForTest(e);
        s.cut = RiderView.cutFor(e);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.tilt = Mth.lerp(partial, e.tiltO, e.tilt);
        s.turret = Mth.lerp(partial, e.turretRelO, e.turretRel);
        s.elev = Mth.lerp(partial, e.gunElevO, e.gunElev);
        s.recoil = Mth.lerp(partial, e.recoilO, e.recoil);
        s.treadL = Mth.lerp(partial, e.treadLO, e.treadL);
        s.treadR = Mth.lerp(partial, e.treadRO, e.treadR);
        s.ramp = Mth.lerp(partial, e.rampTO, e.rampT);
        s.leverL = Mth.lerp(partial, e.leverLO, e.leverL);
        s.leverR = Mth.lerp(partial, e.leverRO, e.leverR);
        s.wheelSpin = Mth.lerp(partial, e.wheelSpinO, e.wheelSpin);
        s.overlay = OverlayTexture.pack(0f, e.hurtTime > 0 || e.deathTime > 0);
        int fire = e.firingShown();
        for (int seat = 0; seat < BigTank.SEAT_COUNT; seat++) {
            s.gun[seat] = false;
            if (seat < BigTank.MG_FIRST || seat > BigTank.MG_LAST) continue;
            Entity o = e.occupant(seat);
            if (o instanceof Soldier so && so.kind() == Soldier.Kind.GUNNER) continue;   // he holds it
            s.gun[seat] = true;
            s.gunYaw[seat] = Mth.wrapDegrees(e.drawGunYaw(seat, partial) - s.yaw);
            s.gunPitch[seat] = e.drawGunPitch(seat, partial);
            s.firing[seat] = (fire & (1 << seat)) != 0;
        }
    }

    static int phase(float dist, float period) {
        return Math.floorMod((int) Math.floor(dist / period * BigTankMesh.FRAMES), BigTankMesh.FRAMES);
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        if (s.hidden) return;
        long t0 = System.nanoTime();
        final int light = s.lightCoords, overlay = s.overlay;
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        if (s.tilt > 0.01f) {
            // nose up while climbing, about the back bottom edge (BigTank.toWorld turns everything inside the same way)
            pose.translate(0f, 0f, BigTank.PIVOT_Z);
            pose.rotateDegrees(Axis.XP, s.tilt);
            pose.translate(0f, 0f, -BigTank.PIVOT_Z);
        }
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(s.cut ? RiderView.bigTank(BigTankMesh.HULL) : BigTankMesh.HULL, p, vc, light, overlay));
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.LIT, p, vc, FULL_BRIGHT, overlay));
        final JetMesh.Part tl = BigTankMesh.TREAD_L[phase(s.treadL, BigTankMesh.LINK_PITCH)];
        final JetMesh.Part tr = BigTankMesh.TREAD_R[phase(s.treadR, BigTankMesh.LINK_PITCH)];
        final JetMesh.Part wl = BigTankMesh.WHEELS_L[phase(s.treadL, BigTankMesh.WHEEL_PERIOD)];
        final JetMesh.Part wr = BigTankMesh.WHEELS_R[phase(s.treadR, BigTankMesh.WHEEL_PERIOD)];
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(tl, p, vc, light, overlay));
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(tr, p, vc, light, overlay));
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(wl, p, vc, light, overlay));
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(wr, p, vc, light, overlay));

        // the driver's two levers (pushed forward = the top goes forward)
        for (int sd = -1; sd <= 1; sd += 2) {
            pose.pushPose();
            pose.translate(sd * (float) BigTank.LEVER_X, (float) BigTank.LEVER_Y, (float) BigTank.LEVER_Z);
            pose.rotateDegrees(Axis.XP, -(sd < 0 ? s.leverL : s.leverR) * 22f);
            out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.LEVER, p, vc, light, overlay));
            pose.popPose();
        }

        // the ramp: built standing closed, swung back and down about its hinge at the bay floor
        pose.pushPose();
        pose.translate(0f, BigTank.BAY_Y, BigTank.HINGE_Z);
        pose.rotateDegrees(Axis.XP, s.ramp * BigTankMesh.RAMP_SWING);
        pose.translate(0f, -BigTank.BAY_Y, -BigTank.HINGE_Z);
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.RAMP, p, vc, light, overlay));
        pose.popPose();

        // the turret and the basket under it: both turn about (0, TURRET_Z) to the gunner's aim (+ = right)
        pose.pushPose();
        pose.translate(0f, 0f, BigTank.TURRET_Z);
        pose.rotateDegrees(Axis.YP, -s.turret);
        pose.translate(0f, 0f, -BigTank.TURRET_Z);
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.BASKET, p, vc, light, overlay));
        for (int i = 0; i < 2; i++) {
            float[] w = BigTankMesh.HANDWHEELS[i];
            pose.pushPose();
            pose.translate(w[0], w[1], BigTank.TURRET_Z + w[2]);
            pose.rotateDegrees(Axis.ZP, (i == 0 ? 1 : -1) * s.wheelSpin);
            out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.HANDWHEEL, p, vc, light, overlay));
            pose.popPose();
        }
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.TURRET, p, vc, light, overlay));
        float[] tn = BigTankMesh.TRUNNION;
        pose.translate(tn[0], tn[1], tn[2]);
        pose.rotateDegrees(Axis.XP, s.elev);
        pose.translate(-tn[0], -tn[1], -tn[2]);
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.MANTLET, p, vc, light, overlay));
        pose.translate(0f, 0f, s.recoil);
        out.submitCustomGeometry(pose, solid, (p, vc) -> JetRenderer.draw(BigTankMesh.BARREL_PART, p, vc, light, overlay));
        if (s.recoil > 0.5f) {
            float[] m = BigTankMesh.MUZZLE;
            pose.translate(m[0], m[1], m[2]);
            pose.rotateDegrees(Axis.ZP, (s.ageInTicks * 47f) % 90f);
            float k = 2.4f + 2.0f * (s.recoil - 0.5f) / 0.35f;
            pose.scale(k, k, k * 1.4f);
            final float a = Math.min(1f, (s.recoil - 0.5f) / 0.3f + 0.3f);
            out.submitCustomGeometry(pose, fire, (p, vc) -> JetRenderer.drawColoured(JetMesh.FLASH, p, vc, a));
        }
        pose.popPose();

        // the pintle guns nobody holds (empty posts, and the player's: his aims where he looks)
        for (int seat = BigTank.MG_FIRST; seat <= BigTank.MG_LAST; seat++) {
            if (!s.gun[seat]) continue;
            double[] pv3 = BigTank.MG_PIVOT[seat - BigTank.MG_FIRST];
            pose.pushPose();
            pose.translate((float) pv3[0], (float) pv3[1], (float) pv3[2]);
            pose.rotateDegrees(Axis.YP, -s.gunYaw[seat]);
            pose.rotateDegrees(Axis.XP, -s.gunPitch[seat]);
            pose.translate(0f, HeliRenderer.GUN_UP, HeliRenderer.GUN_BACK);
            pose.scale(GunMesh.SOLDIER_MG_SCALE, GunMesh.SOLDIER_MG_SCALE, GunMesh.SOLDIER_MG_SCALE);
            boolean f = s.firing[seat];
            float spin = f ? s.ageInTicks * Soldier.SPIN_FULL : 0f;
            SoldierGunLayer.drawGun(pose, out, SoldierGunLayer.MG, spin, f ? 1f : 0f, f && ((int) (System.nanoTime() / 33_000_000L) & 1) == 0 ? 0.9f : 0f, light);
            pose.popPose();
        }

        out.submitCustomGeometry(pose, glass, (p, vc) -> JetRenderer.draw(BigTankMesh.GLASS_PART, p, vc, FULL_BRIGHT, OverlayTexture.NO_OVERLAY));
        pose.popPose();
        super.submit(s, pose, out, camera);
        drawn++;
        PerfStats.CLIENT.add("bigtank-render", t0);
    }

    /** Builds the mesh at start-up (not on the first frame a big tank is seen). */
    public static void warmUp() {
        System.out.println("[warmachines] big tank mesh: " + BigTankMesh.triangles() + " triangles");
    }
}
