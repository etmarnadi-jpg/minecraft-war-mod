package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ethan.warmachines.ModItems;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/**
 * The player's three guns as real 3D models (war spec 05 ADDED 3/4), a special item renderer (type "warmachines:gun").
 * In the hand (third person) and on the ground: the same meshes the soldiers carry. In first person: the gun AND both of
 * the player's arms (drawn here in the player's own skin, since the game draws no arm while an item is held):
 * <ul>
 * <li>the machine gun low on the right, both hands on its two top handles, the barrel cluster spinning up while the use
 * key is held, the flash flickering at the top barrel;</li>
 * <li>the AK shouldered on the left with the same hand roles as the soldiers (left hand on the grip, right arm across on
 * the handguard);</li>
 * <li>the pistol held out in both hands.</li>
 * </ul>
 */
public final class GunItemRenderer implements NoDataSpecialModelRenderer {
    public static final Identifier TYPE_ID = Identifier.fromNamespaceAndPath("warmachines", "gun");
    final int kind;
    final boolean first;
    /** Self-test: draws in first person, third person. */
    public static int firstDrawn, thirdDrawn;
    /** Off: see the note where the first-person gun is drawn. */
    static final boolean DRAW_ARMS = false;

    GunItemRenderer(int kind, boolean first) { this.kind = kind; this.first = first; }

    public record Unbaked(String kind, String view) implements SpecialModelRenderer.Unbaked<Void> {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("kind").forGetter(Unbaked::kind),
                Codec.STRING.optionalFieldOf("view", "third").forGetter(Unbaked::view)).apply(i, Unbaked::new));

        @Override
        public SpecialModelRenderer<Void> bake(SpecialModelRenderer.BakingContext ctx) {
            int k = switch (kind) { case "mg" -> SoldierGunLayer.MG; case "pistol" -> SoldierGunLayer.PISTOL; case "sniper" -> SoldierGunLayer.SNIPER; default -> SoldierGunLayer.AK; };
            return new GunItemRenderer(k, "first".equals(view));
        }

        @Override
        public MapCodec<Unbaked> type() { return MAP_CODEC; }
    }

    /** Adds the type to the game's list of special item renderers (the list is private; there is no Fabric hook for it). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register() {
        try {
            var f = net.minecraft.client.renderer.special.SpecialModelRenderers.class.getDeclaredField("ID_MAPPER");
            f.setAccessible(true);
            ((net.minecraft.util.ExtraCodecs.LateBoundIdMapper) f.get(null)).put(TYPE_ID, Unbaked.MAP_CODEC);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("could not register the gun item renderer", e);
        }
    }

    // ------------------------------------------------------------------ the player's machine gun barrels (client)
    public static float spin, spinO, spinSpeed;
    public static boolean firing;
    public static int recoilTicks;

    /** Every client tick: the barrels spin up while the use key is held with the machine gun in the main hand. */
    public static void tick(Minecraft mc) {
        spinO = spin;
        var p = mc.player;
        boolean hold = p != null && mc.gui.screen() == null && p.getMainHandItem().is(ModItems.MACHINE_GUN) && DoomClient.raw(mc.options.keyUse)
                && !WarMachinesClient.ammo.reloading() && (WarMachinesClient.ammo.inMag() > 0 || WarMachinesClient.ammo.item().isEmpty());
        boolean anyGun = p != null && mc.gui.screen() == null && p.getMainHandItem().getItem() instanceof ethan.warmachines.item.GunItem
                && DoomClient.raw(mc.options.keyUse) && !WarMachinesClient.ammo.reloading();
        firing = anyGun;
        if (anyGun) recoilTicks = (recoilTicks + 1) % 4;
        if (hold) spinSpeed = Math.min(Soldier.SPIN_FULL, spinSpeed + Soldier.SPIN_FULL / 6f);
        else spinSpeed = Math.max(0f, spinSpeed - Soldier.SPIN_FULL / 15f);
        spin += spinSpeed;
        if (spin > Math.PI * 200) { spin -= (float) (Math.PI * 200); spinO -= (float) (Math.PI * 200); }
    }

    private static float partial() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
        float pt = partial();
        float sp = spinO + (spin - spinO) * pt;
        pose.pushPose();
        pose.translate(0.5f, 0.5f, 0.5f);   // undo the item cube's centring
        if (!first) {
            float sc = switch (kind) { case SoldierGunLayer.MG -> GunMesh.MG_SCALE; case SoldierGunLayer.PISTOL -> GunMesh.PISTOL_SCALE; case SoldierGunLayer.SNIPER -> GunMesh.SNIPER_SCALE; default -> GunMesh.AK_SCALE; };
            pose.scale(sc, sc, sc);
            SoldierGunLayer.drawGun(pose, out, kind, kind == SoldierGunLayer.MG ? sp : 0f, kind == SoldierGunLayer.MG ? spinSpeed / Soldier.SPIN_FULL : 0f, 0f, light);
            thirdDrawn++;
            pose.popPose();
            return;
        }
        // first person: from the item's place to the eye (x right, y up, -z ahead)
        pose.translate(-0.56f, 0.52f, 0.72f);
        boolean flash = firing && recoilTicks % 2 == 0 && ((System.nanoTime() / 25_000_000L) & 1) == 0;
        float kick = firing ? (recoilTicks % 2 == 0 ? 1f : 0.4f) : 0f;
        float[] o, hr, hl, sr, sl;
        float yaw, pitch, sc;
        switch (kind) {
            case SoldierGunLayer.MG -> {
                o = new float[]{0.24f, -0.27f - 0.004f * kick, -0.62f + 0.012f * kick};
                yaw = 3.5f; pitch = 1.5f; sc = GunMesh.MG_SCALE;
                sr = new float[]{0.42f, -0.62f, 0.12f};
                sl = new float[]{-0.34f, -0.66f, 0.05f};
            }
            case SoldierGunLayer.PISTOL -> {
                o = new float[]{0.20f, -0.22f, -0.62f + 0.02f * kick};
                yaw = 3f; pitch = 3f * kick; sc = 1.05f;
                sr = new float[]{0.32f, -0.62f, 0.10f};
                sl = new float[]{-0.32f, -0.62f, 0.10f};
            }
            default -> {
                o = new float[]{0.22f, -0.27f, -0.50f + 0.02f * kick};
                yaw = 3.5f; pitch = 0.5f; sc = kind == SoldierGunLayer.SNIPER ? GunMesh.SNIPER_SCALE : GunMesh.AK_SCALE;
                sr = new float[]{0.38f, -0.62f, 0.12f};
                sl = new float[]{-0.36f, -0.58f, 0.12f};
            }
        }
        pose.pushPose();
        pose.translate(o[0], o[1], o[2]);
        pose.rotateDegrees(Axis.YP, yaw);
        pose.rotateDegrees(Axis.XP, pitch);
        pose.scale(sc, sc, sc);
        // the hand targets in eye space, from points on the gun
        org.joml.Matrix4f m = new org.joml.Matrix4f().translation(o[0], o[1], o[2]).rotateY(yaw * net.minecraft.util.Mth.DEG_TO_RAD)
                .rotateX(pitch * net.minecraft.util.Mth.DEG_TO_RAD).scale(sc);
        Vector3f gripR, gripL;
        switch (kind) {
            case SoldierGunLayer.MG -> {
                gripR = m.transformPosition(new Vector3f(0, 0.01f, 0));
                gripL = m.transformPosition(new Vector3f(0, 0.01f, GunMesh.MG_FRONT_HANDLE_Z));
            }
            case SoldierGunLayer.PISTOL -> {
                gripR = m.transformPosition(new Vector3f(0.004f, -0.06f, 0.03f));
                gripL = m.transformPosition(new Vector3f(-0.012f, -0.065f, 0.035f));
            }
            default -> {
                gripL = m.transformPosition(new Vector3f(0, -0.07f, 0.075f));
                gripR = m.transformPosition(new Vector3f(0, 0.0f, -0.30f));
            }
        }
        SoldierGunLayer.drawGun(pose, out, kind, kind == SoldierGunLayer.MG ? sp : 0f, kind == SoldierGunLayer.MG ? spinSpeed / Soldier.SPIN_FULL : 0f,
                flash ? 1f : 0f, light);
        pose.popPose();
        // the nearest honest alternative to animated first-person hands (26.3 draws no arm with a held item, and arms drawn
        // here from the shoulders pass right by the eye and fill the picture): the 3D gun alone, held low on the right,
        // its barrels spinning and the muzzle flashing while firing
        if (DRAW_ARMS) arms(pose, out, light, sr, gripR, sl, gripL);
        firstDrawn++;
        pose.popPose();
    }

    // ------------------------------------------------------------------ the player's arms in first person
    private static void arms(PoseStack pose, SubmitNodeCollector out, int light, float[] sr, Vector3f hr, float[] sl, Vector3f hl) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var skin = mc.player.getSkin();
        Identifier tex = skin.body().texturePath();
        boolean slim = skin.model() == PlayerModelType.SLIM;
        var rt = RenderTypes.entityTranslucent(tex);
        int ov = OverlayTexture.NO_OVERLAY;
        out.submitCustomGeometry(pose, rt, (p, vc) -> {
            arm(p, vc, light, ov, new Vector3f(sr[0], sr[1], sr[2]), hr, true, slim, false);
            arm(p, vc, light, ov, new Vector3f(sl[0], sl[1], sl[2]), hl, false, slim, false);
            arm(p, vc, light, ov, new Vector3f(sr[0], sr[1], sr[2]), hr, true, slim, true);
            arm(p, vc, light, ov, new Vector3f(sl[0], sl[1], sl[2]), hl, false, slim, true);
        });
    }

    /**
     * One arm as the skin's cuboid, from the shoulder to the fist's centre (the fist end reaching 2 px past it), the
     * arm's front side turned up. sleeve = the skin's outer layer, a quarter pixel larger.
     */
    static void arm(PoseStack.Pose p, VertexConsumer vc, int light, int ov, Vector3f s, Vector3f h, boolean right, boolean slim, boolean sleeve) {
        float w = (slim ? 3 : 4) / 16f, d = 4 / 16f, grow = sleeve ? 0.25f / 16f : 0f;
        Vector3f axis = new Vector3f(s).sub(h);   // hand -> shoulder
        float len = axis.length();
        axis.normalize();
        Vector3f front = new Vector3f(0, 1, 0).sub(new Vector3f(axis).mul(axis.y)).normalize();   // the arm's front side faces up
        Vector3f side = new Vector3f(axis).cross(front).normalize();   // toward the person's right... checked below
        if (side.x < 0) side.negate();   // +side = the eye's right
        Vector3f end = new Vector3f(h).sub(new Vector3f(axis).mul(2 / 16f));   // the fist's end
        float hw = w / 2 + grow, hd = d / 2 + grow;
        // corners: a = along the arm (0 = fist end, 1 = shoulder), the cross-section by side (x) and front (z)
        int u0, v0;
        if (right) { u0 = 40; v0 = sleeve ? 32 : 16; }
        else { u0 = sleeve ? 48 : 32; v0 = 48; }
        int W = slim ? 3 : 4, D = 4, H = 12;
        // the skin's net: at u0 the person's right side (eye +x), u running toward the arm's front; then the front (u toward
        // the person's left), the left side (u toward the back), the back (u toward the right); v runs from shoulder to hand
        Vector3f top = new Vector3f(end).add(new Vector3f(axis).mul(len + 2 / 16f));   // the shoulder end
        Vector3f bot = end;
        Vector3f negSide = new Vector3f(side).negate(), negFront = new Vector3f(front).negate();
        face(p, vc, light, ov, side, hw, front, hd, bot, top, u0, v0 + D, D, H);
        face(p, vc, light, ov, front, hd, negSide, hw, bot, top, u0 + D, v0 + D, W, H);
        face(p, vc, light, ov, negSide, hw, negFront, hd, bot, top, u0 + D + W, v0 + D, D, H);
        face(p, vc, light, ov, negFront, hd, side, hw, bot, top, u0 + D + W + D, v0 + D, W, H);
        // the fist's end
        Vector3f c = new Vector3f(bot);
        Vector3f[] q = {
                corner(c, side, -hw, front, hd), corner(c, side, hw, front, hd), corner(c, side, hw, front, -hd), corner(c, side, -hw, front, -hd)};
        Vector3f n = new Vector3f(axis).negate();
        float uu = u0 + D + W, vv = v0;
        quad(p, vc, light, ov, q, n, new float[]{uu, uu + W, uu + W, uu}, new float[]{vv, vv, vv + D, vv + D});
    }

    private static Vector3f corner(Vector3f c, Vector3f a, float sa, Vector3f b, float sb) {
        return new Vector3f(c).add(new Vector3f(a).mul(sa)).add(new Vector3f(b).mul(sb));
    }

    /** A long face of the arm: its normal n at distance off from the axis; across = the direction u increases. */
    private static void face(PoseStack.Pose p, VertexConsumer vc, int light, int ov, Vector3f n, float off, Vector3f across, float half,
                             Vector3f bot, Vector3f top, int u, int v, int uw, int vh) {
        Vector3f cb = new Vector3f(bot).add(new Vector3f(n).mul(off)), ct = new Vector3f(top).add(new Vector3f(n).mul(off));
        Vector3f[] q = {
                new Vector3f(ct).sub(new Vector3f(across).mul(half)), new Vector3f(ct).add(new Vector3f(across).mul(half)),
                new Vector3f(cb).add(new Vector3f(across).mul(half)), new Vector3f(cb).sub(new Vector3f(across).mul(half))};
        quad(p, vc, light, ov, q, n, new float[]{u, u + uw, u + uw, u}, new float[]{v, v, v + vh, v + vh});
    }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, int light, int ov, Vector3f[] q, Vector3f n, float[] us, float[] vs) {
        // wind the quad so its front faces along n
        Vector3f e1 = new Vector3f(q[1]).sub(q[0]), e2 = new Vector3f(q[2]).sub(q[0]);
        boolean flip = new Vector3f(e1).cross(e2).dot(n) < 0;
        int[] order = flip ? new int[]{0, 3, 2, 1} : new int[]{0, 1, 2, 3};
        for (int k : order)
            vc.addVertex(p, q[k].x, q[k].y, q[k].z).setColor(-1).setUv(us[k] / 64f, vs[k] / 64f).setOverlay(ov).setLight(light).setNormal(p, n.x, n.y, n.z);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> out) {
        out.accept(new Vector3f(-0.4f, -0.4f, -1.0f));
        out.accept(new Vector3f(0.4f, 0.4f, 0.5f));
    }
}
