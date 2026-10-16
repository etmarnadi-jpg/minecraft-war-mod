package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ethan.warmachines.PerfStats;
import ethan.warmachines.entity.Helicopter;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.Minecraft;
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
 * Draws the helicopter from {@link HeliMesh} (built once): the olive (or the Captain's black and gold) body, the dark
 * inside, the glass bubble, the 4-blade main rotor and the tail rotor turning (with a see-through blur disc at speed;
 * beyond 64 blocks only the discs), and the six-barrel machine guns on the pintles that no soldier holds (a soldier
 * gunner's gun is drawn in his hands by {@link SoldierGunLayer}, on the same pintle).
 */
public class HeliRenderer extends EntityRenderer<Helicopter, HeliRenderer.State> {
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/heli.png");
    public static final Identifier TEXTURE_CAPTAIN = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/heli_captain.png");
    private final RenderType solid = RenderTypes.entityCutout(TEXTURE), solidC = RenderTypes.entityCutout(TEXTURE_CAPTAIN);
    private final RenderType glass = RenderTypes.entityTranslucent(TEXTURE), blur = RenderTypes.entityTranslucent(TEXTURE),
            blurC = RenderTypes.entityTranslucent(TEXTURE_CAPTAIN);
    /** Disc only (no blades) beyond this distance. */
    public static final double DISC_ONLY = 64;
    /** Self-test: frames drawn, and the last frame's choice (true = discs only). */
    public static int drawn;
    public static boolean lastFar;

    public static class State extends EntityRenderState {
        public float yaw, pitchUp, roll, rotorAngle, tailAngle, rotor;
        public boolean captain, far;
        public int overlay = OverlayTexture.NO_OVERLAY;
        /** Per gun seat (index = seat): draw the gun here (no soldier holds it), its yaw from the nose (degrees, + right), pitch down, firing. */
        public final boolean[] gun = new boolean[10], firing = new boolean[10];
        public final float[] gunYaw = new float[10], gunPitch = new float[10];
        public final double[][] pivot = new double[10][];
        /** Phase 11C: the fast-ropes: how far out (0..1), and per side the top (from the drawn origin, world axes) and full length. */
        public float ropes;
        public boolean hidden;
        /** Phase 11D: drawn for its own rider in first person (no glass, roof or frames over him). */
        public boolean cut;
        public final float[][] ropeTop = new float[2][3];
        public final float[] ropeLen = new float[2];
    }
    private static final RenderType ROPE = RenderTypes.entityCutout(Kit.TEXTURE);

    public HeliRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 3.2f;
        this.shadowStrength = 0.6f;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    protected AABB getBoundingBoxForCulling(Helicopter e, float partial) {
        AABB b = e.getBoundingBox().inflate(9.0, 3.5, 9.0);
        return e.ropeShown > 0 ? b.expandTowards(0, -40, 0) : b;   // the ropes hang down to the ground
    }

    /** Phase 11F (Ethan: "clearly the captain helicopter"): the Captain's carries a gold name over its rotor, seen up to 160 blocks (not by its own riders). */
    public static final double CAPTAIN_TAG_RANGE = 160;
    public static final Component CAPTAIN_NAME = Component.literal("Captain's helicopter").withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD);

    @Override
    protected Component getNameTag(Helicopter e) { return e.isCaptain() ? CAPTAIN_NAME : null; }

    @Override
    protected boolean shouldShowName(Helicopter e, double distSq) {
        if (!e.isCaptain()) return false;
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null || mc.player.getVehicle() != e;
    }

    @Override
    protected void extractNameTags(Helicopter e, State s, float partial) {
        if (!e.isCaptain()) { s.nameTag = null; return; }
        extractNameTags(e, s, partial, CAPTAIN_TAG_RANGE, 10.0);
        if (s.nameTag != null) s.nameTagAttachment = new net.minecraft.world.phys.Vec3(0, HeliMesh.ROTOR_Y + 1.3, 0);
    }

    @Override
    public void extractRenderState(Helicopter e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.pitchUp = -Mth.lerp(partial, e.xRotO, e.getXRot());
        s.roll = Mth.lerp(partial, e.rollO, e.roll);
        s.rotorAngle = Mth.lerp(partial, e.rotorAngleO, e.rotorAngle);
        s.tailAngle = Mth.lerp(partial, e.tailAngleO, e.tailAngle);
        s.rotor = e.rotorShown();
        s.captain = e.isCaptain();
        s.hidden = RiderView.hiddenForTest(e);
        s.cut = RiderView.cutFor(e);
        s.overlay = OverlayTexture.pack(0f, e.hurtTime > 0 && e.deathTime == 0);
        s.far = s.distanceToCameraSq > DISC_ONLY * DISC_ONLY;
        s.ropes = Mth.lerp(partial, e.ropeShownO, e.ropeShown);
        if (s.ropes > 0) {
            double ox = Mth.lerp(partial, e.xo, e.getX()), oy = Mth.lerp(partial, e.yo, e.getY()), oz = Mth.lerp(partial, e.zo, e.getZ());
            for (int k = 0; k < 2; k++) {
                net.minecraft.world.phys.Vec3 a = e.ropeAnchor(k == 0 ? -1 : 1);
                int g = e.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(a.x), Mth.floor(a.z));
                s.ropeTop[k][0] = (float) (a.x - ox); s.ropeTop[k][1] = (float) (a.y - oy); s.ropeTop[k][2] = (float) (a.z - oz);
                s.ropeLen[k] = (float) Math.max(0, a.y - g);
            }
        }
        int fire = e.firingShown();
        java.util.Arrays.fill(s.gun, false);
        for (int seat = 1; seat < 10; seat++) {
            if (!e.isGunSeat(seat)) continue;
            Entity o = e.occupant(seat);
            if (o instanceof Soldier so && so.kind() == Soldier.Kind.GUNNER) continue;   // he holds it
            s.gun[seat] = true;
            s.pivot[seat] = e.gunPivot(seat);
            s.gunYaw[seat] = Mth.wrapDegrees(e.drawGunYaw(seat, partial) - s.yaw);
            s.gunPitch[seat] = e.drawGunPitch(seat, partial);
            if (o instanceof net.minecraft.world.entity.player.Player pl && (s.pitchUp != 0f || s.roll != 0f)) aimAlongView(e, s, seat, pl, partial);
            s.firing[seat] = (fire & (1 << seat)) != 0;
        }
    }

    private static final org.joml.Quaternionf AIM_Q = new org.joml.Quaternionf(), AIM_Q0 = new org.joml.Quaternionf();
    private static final org.joml.Vector3f AIM_V = new org.joml.Vector3f();

    /**
     * Phase 14 (withme run 18's pictures: at the Captain's ramp gun in flight the gun's body stood over his sights, a
     * quarter of his view): a player's gun is turned in the helicopter's own frame, and with the helicopter tipped forward
     * (or banked) that frame is tipped too, so the gun pointed 10 to 15 degrees off where he looks. His gun is drawn along
     * his real line of sight: his look is taken into the tipped frame and back out as the yaw and pitch of the level one.
     */
    static void aimAlongView(Helicopter e, State s, int seat, net.minecraft.world.entity.player.Player pl, float partial) {
        float vy = pl.getViewYRot(partial) * Mth.DEG_TO_RAD, vp = pl.getViewXRot(partial) * Mth.DEG_TO_RAD;
        AIM_V.set(-Mth.sin(vy) * Mth.cos(vp), -Mth.sin(vp), Mth.cos(vy) * Mth.cos(vp));
        AIM_Q.rotationY((180f - s.yaw) * Mth.DEG_TO_RAD).rotateX(s.pitchUp * Mth.DEG_TO_RAD).rotateZ(-s.roll * Mth.DEG_TO_RAD).conjugate();
        AIM_Q0.rotationY((180f - s.yaw) * Mth.DEG_TO_RAD);
        AIM_Q.transform(AIM_V);
        AIM_Q0.transform(AIM_V);
        float yaw = (float) Math.toDegrees(Math.atan2(-AIM_V.x, AIM_V.z));
        float pitch = (float) Math.toDegrees(-Math.asin(Mth.clamp(AIM_V.y, -1f, 1f)));
        s.gunYaw[seat] = Mth.wrapDegrees(e.clampGunYaw(seat, yaw) - s.yaw);
        s.gunPitch[seat] = e.clampGunPitch(seat, pitch);
        aimed++;
    }

    /** Self-test: guns drawn along a player's line of sight in a tipped helicopter. */
    public static int aimed;

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        if (s.hidden) return;
        long t0 = System.nanoTime();
        final int light = s.lightCoords, overlay = s.overlay;
        RenderType body = s.captain ? solidC : solid, disc = s.captain ? blurC : blur;
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - s.yaw);
        float pv = (float) Helicopter.PIVOT_Y;
        pose.translate(0f, pv, 0f);
        pose.rotateDegrees(Axis.XP, s.pitchUp);
        pose.rotateDegrees(Axis.ZP, -s.roll);
        pose.translate(0f, -pv, 0f);

        final JetMesh.Part hull0 = s.captain ? HeliMesh.BODY_CAPTAIN : HeliMesh.BODY, inside0 = s.captain ? HeliMesh.INSIDE_CAPTAIN : HeliMesh.INSIDE;
        final JetMesh.Part hull = !s.cut ? hull0 : s.captain ? RiderView.heliCaptain(hull0) : RiderView.heli(hull0),
                inside = !s.cut ? inside0 : s.captain ? RiderView.heliCaptain(inside0) : RiderView.heli(inside0);
        out.submitCustomGeometry(pose, body, (p, vc) -> JetRenderer.draw(hull, p, vc, light, overlay));
        out.submitCustomGeometry(pose, body, (p, vc) -> JetRenderer.draw(inside, p, vc, light, overlay));
        if (!s.cut) out.submitCustomGeometry(pose, glass, (p, vc) -> SoldierGunLayer.drawTinted(HeliMesh.GLASS_PART, p, vc, light, overlay, 0x8CFFFFFF));
        if (s.ropes > 0) out.submitCustomGeometry(pose, ROPE, (p, vc) -> JetRenderer.draw(RopeMesh.ARMS, p, vc, light, overlay));

        // the main rotor: the blades turning (not beyond 64 blocks at speed), and the blur disc as it speeds up
        boolean spinning = s.rotor > 0.3f;
        int discA = (int) (Mth.clamp((s.rotor - 0.35f) / 0.65f, 0f, 1f) * (s.far ? 120 : s.cut ? 8 : 70));   // phase 11D: its own rider sees only a faint shimmer overhead, never a grey lid
        pose.pushPose();
        pose.translate(0f, HeliMesh.ROTOR_Y, HeliMesh.MAST_Z);
        if (!((s.far || s.cut) && spinning)) {   // phase 11D: its own rider sees the blur, not the blades, once they spin
            pose.pushPose();
            pose.rotate(Axis.YP, -s.rotorAngle);
            out.submitCustomGeometry(pose, body, (p, vc) -> JetRenderer.draw(HeliMesh.ROTOR, p, vc, light, overlay));
            pose.popPose();
        }
        if (discA > 0) {
            pose.pushPose();
            pose.translate(0f, -0.02f, 0f);
            pose.scale(HeliMesh.ROTOR_R + 0.05f, 1f, HeliMesh.ROTOR_R + 0.05f);
            final int a = discA;
            final int tint = s.captain ? CAPTAIN_DISC : 0x404440;   // phase 11F: the Captain's rotor shows gold
            out.submitCustomGeometry(pose, disc, (p, vc) -> SoldierGunLayer.drawTinted(HeliMesh.DISC_PART, p, vc, light, overlay, a << 24 | tint));
            pose.popPose();
        }
        pose.popPose();
        // the tail rotor (turns about x, on the left of the fin); not in the Captain's helicopter's own riders' view (the
        // whole tail is cut there, RiderView.HELI_CAPTAIN)
        if (!(s.captain && s.cut)) {
            pose.pushPose();
            pose.translate(HeliMesh.TAIL_HUB[0], HeliMesh.TAIL_HUB[1], HeliMesh.TAIL_HUB[2]);
            if (!(s.far && spinning)) {
                pose.pushPose();
                pose.rotate(Axis.XP, s.tailAngle);
                out.submitCustomGeometry(pose, body, (p, vc) -> JetRenderer.draw(HeliMesh.TAIL_ROTOR, p, vc, light, overlay));
                pose.popPose();
            }
            if (discA > 0) {
                pose.pushPose();
                pose.rotate(Axis.ZP, (float) (Math.PI / 2));
                pose.scale(HeliMesh.TAIL_R + 0.03f, 1f, HeliMesh.TAIL_R + 0.03f);
                final int a = discA;
                out.submitCustomGeometry(pose, disc, (p, vc) -> SoldierGunLayer.drawTinted(HeliMesh.DISC_PART, p, vc, light, overlay, a << 24 | 0x404440));
                pose.popPose();
            }
            pose.popPose();
        }

        // the pintle guns nobody holds (empty seats and the player's: his aims where he looks)
        if (!s.far) {
            for (int seat = 1; seat < 10; seat++) {
                if (!s.gun[seat] || s.pivot[seat] == null) continue;
                double[] pv3 = s.pivot[seat];
                pose.pushPose();
                pose.translate((float) pv3[0], (float) pv3[1], (float) pv3[2]);
                pose.rotateDegrees(Axis.YP, -s.gunYaw[seat]);
                pose.rotateDegrees(Axis.XP, -s.gunPitch[seat]);
                pose.translate(0f, GUN_UP, GUN_BACK);
                pose.scale(GunMesh.SOLDIER_MG_SCALE, GunMesh.SOLDIER_MG_SCALE, GunMesh.SOLDIER_MG_SCALE);
                boolean f = s.firing[seat];
                float spin = f ? s.ageInTicks * Soldier.SPIN_FULL : 0f;
                SoldierGunLayer.drawGun(pose, out, SoldierGunLayer.MG, spin, f ? 1f : 0f, f && ((int) (System.nanoTime() / 33_000_000L) & 1) == 0 ? 0.9f : 0f, light);
                pose.popPose();
            }
        }
        pose.popPose();
        // phase 11C: the fast-ropes hang straight down from the arms to the ground, run out and pulled in over half a second
        if (s.ropes > 0) {
            for (int k = 0; k < 2; k++) {
                float len = s.ropeLen[k] * s.ropes;
                if (len < 0.05f) continue;
                pose.pushPose();
                pose.translate(s.ropeTop[k][0], s.ropeTop[k][1], s.ropeTop[k][2]);
                pose.scale(1f, len, 1f);
                out.submitCustomGeometry(pose, ROPE, (p, vc) -> JetRenderer.draw(RopeMesh.ROPE, p, vc, light, OverlayTexture.NO_OVERLAY));
                pose.popPose();
            }
        }
        super.submit(s, pose, out, camera);
        drawn++;
        lastFar = s.far;
        PerfStats.CLIENT.add("heli-render", t0);
    }

    /** Phase 11F: the Captain's main rotor blur colour (gold). */
    public static final int CAPTAIN_DISC = 0xC89A30;

    /** From the pintle top to the gun's origin (its rear handle), in the gun's turned frame (blocks): up and back. */
    public static final float GUN_UP = (0.19f + 0.08f) * GunMesh.SOLDIER_MG_SCALE, GUN_BACK = 0.10f * GunMesh.SOLDIER_MG_SCALE;

    /** Builds the mesh at start-up (not on the first frame a helicopter is seen). */
    public static void warmUp() {
        int t = HeliMesh.triangles() + ParachuteMesh.triangles() + RopeMesh.triangles();
        System.out.println("[warmachines] helicopter and parachute meshes: " + t + " triangles");
    }
}
