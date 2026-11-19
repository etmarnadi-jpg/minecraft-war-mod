package ethan.warmachines.client;

import ethan.warmachines.entity.VillageBallista;
import ethan.warmachines.entity.VillageTrebuchet;

import static ethan.warmachines.client.JetMesh.patch;
import static ethan.warmachines.client.MotorMesh.v;

/**
 * The city's new engines and people in 3D (war spec 08), on {@link CityKit} (the robe and hood on the wearer's own skin):
 * <ul>
 * <li>the ballista: a four-legged trestle with a turntable; the head (pitches): the stock with its groove and the
 * trigger claw, the front frame holding two twisted rope skeins, the two arms (drawn back and the string at the claw
 * when loaded, forward and the string straight after a shot), the winch at the back; its bolt (1.4 long, iron head,
 * three vanes);</li>
 * <li>the trebuchet: two A-frames on long base rails with braces, the axle, the winch with its wheels, the sling
 * trough; the arm (turns about the axle: long end 5.2, short end 1.6, iron bands, the release hook); the counterweight
 * box (hangs straight down from the short end, filled with stones);</li>
 * <li>the archer's hood and quiver, his longbow (relaxed in the hand, or drawn with an arrow on the string); the
 * cleric's staff and the skirt of his robe.</li>
 * </ul>
 */
public final class EngineMesh {
    private EngineMesh() {}

    public static final float B_PIVOT_Y = (float) VillageBallista.PIVOT_Y;
    /** The ballista's arm tips (head space, the right one; mirror x for the left) drawn and at rest, and the claw. */
    static final float[] TIP_DRAWN = {0.98f, 0.10f, -0.42f}, TIP_REST = {1.22f, 0.10f, -0.86f}, CLAW = {0f, 0.15f, 0.62f};
    public static final float T_AXLE_Y = (float) VillageTrebuchet.AXLE_Y, T_LONG = 5.2f, T_SHORT = 1.6f;
    /** The arm's angle (degrees about x, + tilts the long end back) cocked and at the end of the throw. */
    public static final float T_COCKED = 146f, T_THROWN = -18f;

    public static final JetMesh.Part BALLISTA_BASE = ballistaBase(), BALLISTA_HEAD = ballistaHead(), BALLISTA_ARMS_DRAWN = ballistaArms(true),
            BALLISTA_ARMS_REST = ballistaArms(false), BOLT = bolt(), TREB_FRAME = trebFrame(), TREB_ARM = trebArm(), TREB_WEIGHT = trebWeight(),
            ROPE = rope(), QUIVER = quiver(), BOW_REST = bow(false), BOW_DRAWN = bow(true), STAFF = staff();
    /** Drawn on the wearer's skin texture (64 x 64): the archer's hood, the cleric's robe skirt. */
    public static final JetMesh.Part HOOD = hood(), ROBE = robe();

    public static int triangles() {
        int t = 0;
        for (JetMesh.Part p : new JetMesh.Part[]{BALLISTA_BASE, BALLISTA_HEAD, BALLISTA_ARMS_DRAWN, BALLISTA_ARMS_REST, BOLT, TREB_FRAME, TREB_ARM,
                TREB_WEIGHT, ROPE, QUIVER, BOW_REST, BOW_DRAWN, STAFF, HOOD, ROBE}) t += p.triangles();
        return t;
    }

    static void box(JetMesh.B b, float x0, float y0, float z0, float x1, float y1, float z1, float[] uv) {
        MotorMesh.box(b, x0, y0, z0, x1, y1, z1, uv);
    }

    /** A timber from a to c, half size h, end grain on the ends. */
    static void timber(JetMesh.B b, float[] a, float[] c, float h) { MotorMesh.beam(b, a, c, h, CityKit.WOOD, CityKit.WOOD_END); }

    /** An iron band round a timber at p (axis d), half size h. */
    static void band(JetMesh.B b, float[] p, float[] d, float h) {
        float[] dn = JetMesh.norm(d);
        MotorMesh.beam(b, JetMesh.sub(p, JetMesh.scale(dn, 0.035f)), JetMesh.add(p, JetMesh.scale(dn, 0.035f)), h + 0.012f, CityKit.IRON, CityKit.IRON);
    }

    // ------------------------------------------------------------------ the ballista
    static JetMesh.Part ballistaBase() {
        JetMesh.B b = new JetMesh.B(false);
        float top = 1.18f;
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                float[] foot = v(sx * 0.82f, 0f, sz * 0.82f);
                timber(b, foot, v(sx * 0.16f, top, sz * 0.16f), 0.06f);
                box(b, foot[0] - 0.1f, 0f, foot[2] - 0.1f, foot[0] + 0.1f, 0.06f, foot[2] + 0.1f, CityKit.IRON);
            }
        // cross braces between the legs, low down
        for (int k = 0; k < 2; k++) {
            float y = 0.42f, r = 0.82f - 0.66f * y / top;
            timber(b, v(-r, y, k == 0 ? -r : r), v(r, y, k == 0 ? -r : r), 0.04f);
            timber(b, v(k == 0 ? -r : r, y, -r), v(k == 0 ? -r : r, y, r), 0.04f);
        }
        // the post, its collar and the turntable under the head
        timber(b, v(0, 0.3f, 0), v(0, top + 0.12f, 0), 0.11f);
        box(b, -0.2f, top - 0.02f, -0.2f, 0.2f, top + 0.06f, 0.2f, CityKit.IRON);
        b.tube(v(0, top + 0.12f, 0), v(0, top + 0.18f, 0), 0.34f, 0.34f, 20, patch(CityKit.WOOD_D), true, true);
        // the fork holding the head's trunnions
        for (int sx = -1; sx <= 1; sx += 2) {
            timber(b, v(sx * 0.24f, top + 0.18f, 0), v(sx * 0.24f, B_PIVOT_Y + 0.08f, 0), 0.05f);
            b.tube(v(sx * 0.30f, B_PIVOT_Y, 0), v(sx * 0.16f, B_PIVOT_Y, 0), 0.045f, 0.045f, 8, patch(CityKit.IRON), true, true);
        }
        return b.done();
    }

    /** Head space: the trunnion at the origin, the bolt's way -z. */
    static JetMesh.Part ballistaHead() {
        JetMesh.B b = new JetMesh.B(false);
        // the stock: two rails with the groove between them, from the winch to the front frame
        for (int sx = -1; sx <= 1; sx += 2) timber(b, v(sx * 0.07f, 0.06f, 0.95f), v(sx * 0.07f, 0.06f, -1.12f), 0.045f);
        box(b, -0.03f, 0.0f, -1.12f, 0.03f, 0.08f, 0.95f, CityKit.WOOD_D);
        timber(b, v(0, -0.06f, 0.75f), v(0, -0.06f, -0.85f), 0.05f);
        // the trigger claw and its lever
        box(b, -0.06f, 0.10f, CLAW[2] - 0.04f, 0.06f, 0.2f, CLAW[2] + 0.1f, CityKit.IRON);
        b.tube(v(0, 0.06f, CLAW[2] + 0.06f), v(0, -0.25f, CLAW[2] + 0.18f), 0.018f, 0.018f, 6, patch(CityKit.IRON), false, true);
        // the front frame: top and bottom beams, outer posts, the two skeins of twisted rope with iron washers
        float fz = -0.86f;
        for (float y : new float[]{-0.30f, 0.38f}) timber(b, v(-0.72f, y, fz), v(0.72f, y, fz), 0.07f);
        for (int sx = -1; sx <= 1; sx += 2) {
            timber(b, v(sx * 0.68f, -0.30f, fz), v(sx * 0.68f, 0.38f, fz), 0.055f);
            timber(b, v(sx * 0.16f, -0.30f, fz), v(sx * 0.16f, 0.38f, fz), 0.05f);
            float x = sx * 0.42f;
            b.tube(v(x, -0.24f, fz), v(x, 0.32f, fz), 0.11f, 0.11f, 12, patch(CityKit.ROPE), false, false);
            for (float y : new float[]{-0.24f, 0.32f}) {
                b.tube(v(x, y - 0.03f, fz), v(x, y + 0.03f, fz), 0.14f, 0.14f, 14, patch(CityKit.IRON), true, true);
                b.tube(v(x - 0.12f, y + (y > 0 ? 0.04f : -0.04f), fz), v(x + 0.12f, y + (y > 0 ? 0.04f : -0.04f), fz), 0.018f, 0.018f, 6, patch(CityKit.IRON), true, true);
            }
            // a brace from the frame back along the stock
            timber(b, v(sx * 0.6f, 0.0f, fz + 0.06f), v(sx * 0.08f, 0.0f, fz + 0.75f), 0.035f);
        }
        // the winch: an axle across the back, two spoked handles
        float wz = 0.82f, wy = -0.02f;
        b.tube(v(-0.34f, wy, wz), v(0.34f, wy, wz), 0.07f, 0.07f, 12, patch(CityKit.WOOD_D), true, true);
        for (int sx = -1; sx <= 1; sx += 2) {
            timber(b, v(sx * 0.12f, -0.12f, wz), v(sx * 0.12f, 0.06f, wz), 0.04f);
            for (int k = 0; k < 4; k++) {
                double a = Math.PI / 2 * k + Math.PI / 4;
                float[] tip = v(sx * 0.36f, wy + (float) Math.cos(a) * 0.32f, wz + (float) Math.sin(a) * 0.32f);
                timber(b, v(sx * 0.36f, wy, wz), tip, 0.022f);
            }
            b.tube(v(sx * 0.34f, wy, wz), v(sx * 0.40f, wy, wz), 0.06f, 0.06f, 10, patch(CityKit.IRON), true, true);
        }
        // the rope from the winch to the claw
        b.tube(v(0, wy + 0.07f, wz), v(0, 0.16f, CLAW[2] + 0.1f), 0.014f, 0.014f, 5, patch(CityKit.ROPE), false, false);
        return b.done();
    }

    /** Both arms out of the skeins, their tips, and the string (to the claw when drawn, straight across at rest). */
    static JetMesh.Part ballistaArms(boolean drawn) {
        JetMesh.B b = new JetMesh.B(false);
        float[] tip = drawn ? TIP_DRAWN : TIP_REST;
        for (int sx = -1; sx <= 1; sx += 2) {
            float[] root = v(sx * 0.42f, 0.04f, -0.86f), t = v(sx * tip[0], tip[1], tip[2]);
            float[] d = JetMesh.norm(JetMesh.sub(t, root));
            float L = JetMesh.len(JetMesh.sub(t, root));
            // a tapered arm: wide at the skein, narrow at the tip
            float[][][] rings = new float[2][4][];
            float[] up = v(0, 1, 0), side = JetMesh.norm(JetMesh.cross(d, up));
            for (int i = 0; i < 2; i++) {
                float[] p = i == 0 ? JetMesh.sub(root, JetMesh.scale(d, 0.1f)) : t;
                float h = i == 0 ? 0.07f : 0.035f, w = i == 0 ? 0.06f : 0.03f;
                rings[i][0] = JetMesh.add(p, JetMesh.add(JetMesh.scale(side, w), JetMesh.scale(up, h)));
                rings[i][1] = JetMesh.add(p, JetMesh.add(JetMesh.scale(side, -w), JetMesh.scale(up, h)));
                rings[i][2] = JetMesh.add(p, JetMesh.add(JetMesh.scale(side, -w), JetMesh.scale(up, -h)));
                rings[i][3] = JetMesh.add(p, JetMesh.add(JetMesh.scale(side, w), JetMesh.scale(up, -h)));
            }
            b.loft(rings, true, patch(CityKit.WOOD), false, false);
            b.cap(rings[1], d, patch(CityKit.WOOD_END));
            band(b, JetMesh.add(root, JetMesh.scale(d, L * 0.45f)), d, 0.05f);
            b.ellipsoid(t, 0.04f, 0.04f, 0.04f, -90, 90, 0, 360, 4, 8, patch(CityKit.IRON));
            float[] end = drawn ? CLAW : v(0, tip[1], tip[2]);
            b.tube(t, end, 0.016f, 0.016f, 5, patch(CityKit.ROPE), false, false);
        }
        return b.done();
    }

    /** The bolt, nose toward -z, its middle at the origin: the ash shaft, an iron bodkin head, three leather vanes. */
    static JetMesh.Part bolt() {
        JetMesh.B b = new JetMesh.B(false);
        b.tube(v(0, 0, 0.7f), v(0, 0, -0.52f), 0.035f, 0.035f, 8, patch(CityKit.WOOD), true, false);
        b.tube(v(0, 0, -0.50f), v(0, 0, -0.56f), 0.045f, 0.045f, 8, patch(CityKit.IRON), true, true);
        b.loft(new float[][][]{
                {v(0.05f, 0, -0.56f), v(0, 0.05f, -0.56f), v(-0.05f, 0, -0.56f), v(0, -0.05f, -0.56f)},
                {v(0.002f, 0, -0.74f), v(0, 0.002f, -0.74f), v(-0.002f, 0, -0.74f), v(0, -0.002f, -0.74f)}}, true, patch(CityKit.IRON), false, false);
        for (int k = 0; k < 3; k++) {
            double a = Math.PI * 2 * k / 3;
            float cx = (float) Math.sin(a), cy = (float) Math.cos(a);
            float[] p0 = v(cx * 0.03f, cy * 0.03f, 0.66f), p1 = v(cx * 0.03f, cy * 0.03f, 0.30f),
                    p2 = v(cx * 0.13f, cy * 0.13f, 0.46f), p3 = v(cx * 0.13f, cy * 0.13f, 0.68f);
            float[] n = v(cy, -cx, 0);
            MotorMesh.q2(b, CityKit.LEATHER, CityKit.LEATHER_D, n, p0, p1, p2, p3);
        }
        return b.done();
    }

    // ------------------------------------------------------------------ the trebuchet
    static JetMesh.Part trebFrame() {
        JetMesh.B b = new JetMesh.B(false);
        float ax = 0.55f, ay = T_AXLE_Y;
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * ax;
            timber(b, v(x, 0.12f, -2.6f), v(x, 0.12f, 2.9f), 0.12f);          // the base rail
            timber(b, v(x, 0.24f, -1.75f), v(x, ay - 0.05f, -0.08f), 0.1f);    // the A-frame's legs
            timber(b, v(x, 0.24f, 1.75f), v(x, ay - 0.05f, 0.08f), 0.1f);
            timber(b, v(x, 0.24f, 0f), v(x, ay - 0.15f, 0f), 0.1f);            // the king post
            timber(b, v(x, 1.6f, -1.22f), v(x, 1.6f, 1.22f), 0.06f);           // the cross ties
            timber(b, v(x, 3.0f, -0.6f), v(x, 3.0f, 0.6f), 0.055f);
            // the outer raking braces
            timber(b, v(sx * 1.7f, 0.12f, 0f), v(x, 2.6f, 0f), 0.07f);
            timber(b, v(sx * 1.7f, 0.12f, -0.25f), v(sx * 1.7f, 0.12f, 0.25f), 0.1f);
            timber(b, v(sx * 1.7f, 0.12f, 0f), v(x, 0.12f, 0f), 0.07f);
            // the axle's bearing block with iron straps
            box(b, x - 0.12f, ay - 0.16f, -0.18f, x + 0.12f, ay + 0.16f, 0.18f, CityKit.WOOD_D);
            box(b, x - 0.13f, ay + 0.04f, -0.19f, x + 0.13f, ay + 0.09f, 0.19f, CityKit.IRON);
            box(b, x - 0.13f, ay - 0.1f, -0.19f, x + 0.13f, ay - 0.05f, 0.19f, CityKit.IRON);
        }
        // the sills across the rails
        for (float z : new float[]{-2.45f, -1.2f, 0f, 1.2f, 2.75f}) timber(b, v(-ax - 0.1f, 0.3f, z), v(ax + 0.1f, 0.3f, z), 0.08f);
        // the axle
        b.tube(v(-ax - 0.18f, ay, 0), v(ax + 0.18f, ay, 0), 0.09f, 0.09f, 12, patch(CityKit.IRON), true, true);
        // the winch at the back: a drum between the rails, two big spoked wheels outside, the rope up to the arm
        float wz = 2.45f, wy = 0.85f;
        b.tube(v(-ax, wy, wz), v(ax, wy, wz), 0.13f, 0.13f, 12, patch(CityKit.WOOD_D), false, false);
        for (int sx = -1; sx <= 1; sx += 2) {
            timber(b, v(sx * ax, 0.24f, wz), v(sx * ax, wy + 0.08f, wz), 0.07f);
            SiegeMesh.wheel(b, v(sx * (ax + 0.2f), wy, wz), 0.62f, 0.07f, 8);
        }
        // the sling trough between the rails, under where the arm comes down
        box(b, -0.32f, 0.36f, 0.7f, 0.32f, 0.4f, 2.3f, CityKit.PLANK);
        for (int sx = -1; sx <= 1; sx += 2) box(b, sx * 0.32f, 0.36f, 0.7f, sx * 0.36f, 0.52f, 2.3f, CityKit.WOOD_D);
        return b.done();
    }

    /** The arm along +y from the axle (the long end up), the short end at -y. */
    static JetMesh.Part trebArm() {
        JetMesh.B b = new JetMesh.B(false);
        float[][][] rings = new float[3][4][];
        float[][] sec = {{-T_SHORT - 0.08f, 0.15f, 0.13f}, {0f, 0.16f, 0.16f}, {T_LONG, 0.07f, 0.06f}};
        for (int i = 0; i < 3; i++) {
            float y = sec[i][0], hx = sec[i][1], hz = sec[i][2];
            rings[i] = new float[][]{v(hx, y, -hz), v(-hx, y, -hz), v(-hx, y, hz), v(hx, y, hz)};
        }
        b.loft(rings, true, patch(CityKit.WOOD), false, false);
        b.cap(rings[0], v(0, -1, 0), patch(CityKit.WOOD_END));
        b.cap(rings[2], v(0, 1, 0), patch(CityKit.WOOD_END));
        for (float y : new float[]{-1.1f, -0.35f, 0.35f, 1.2f, 2.4f, 3.6f, 4.7f}) {
            float f = y < 0 ? 0.15f + 0.01f * (1 + y / T_SHORT) : 0.16f - 0.09f * y / T_LONG, g = y < 0 ? 0.13f + 0.03f * (1 + y / T_SHORT) : 0.16f - 0.10f * y / T_LONG;
            box(b, -f - 0.012f, y - 0.04f, -g - 0.012f, f + 0.012f, y + 0.04f, g + 0.012f, CityKit.IRON);
        }
        // the hub round the axle, the pin at the short end, the release hook at the tip
        b.tube(v(-0.2f, 0, 0), v(0.2f, 0, 0), 0.2f, 0.2f, 14, patch(CityKit.IRON), true, true);
        b.tube(v(-0.42f, -T_SHORT, 0), v(0.42f, -T_SHORT, 0), 0.05f, 0.05f, 8, patch(CityKit.IRON), true, true);
        MotorMesh.polyTube(b, new float[][]{v(0, T_LONG, 0.06f), v(0, T_LONG + 0.18f, 0.06f), v(0, T_LONG + 0.26f, -0.04f), v(0, T_LONG + 0.18f, -0.12f)}, 0.022f, 6, CityKit.IRON);
        return b.done();
    }

    /** The counterweight box hanging from the short end's pin (at the origin): iron hangers, planked sides, stones. */
    static JetMesh.Part trebWeight() {
        JetMesh.B b = new JetMesh.B(false);
        float top = -0.35f, bot = -1.55f, hx = 0.62f, hz = 0.55f;
        for (int sx = -1; sx <= 1; sx += 2) {
            box(b, sx * 0.30f - 0.04f, top - 0.05f, -0.06f, sx * 0.30f + 0.04f, 0.08f, 0.06f, CityKit.IRON);
            b.tube(v(sx * 0.30f, 0f, 0), v(sx * 0.30f, top, -hz + 0.05f), 0.025f, 0.025f, 6, patch(CityKit.IRON), false, false);
            b.tube(v(sx * 0.30f, 0f, 0), v(sx * 0.30f, top, hz - 0.05f), 0.025f, 0.025f, 6, patch(CityKit.IRON), false, false);
        }
        box(b, -hx, bot, -hz, hx, top, hz, CityKit.PLANK);
        for (float y : new float[]{bot + 0.12f, top - 0.12f}) box(b, -hx - 0.02f, y - 0.05f, -hz - 0.02f, hx + 0.02f, y + 0.05f, hz + 0.02f, CityKit.IRON);
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
            box(b, sx * hx - 0.05f, bot - 0.03f, sz * hz - 0.05f, sx * hx + 0.05f, top + 0.03f, sz * hz + 0.05f, CityKit.WOOD_D);
        // stones heaped above the rim
        java.util.Random r = new java.util.Random(31);
        for (int k = 0; k < 9; k++) {
            float x = (r.nextFloat() - 0.5f) * 0.9f, z = (r.nextFloat() - 0.5f) * 0.75f, s = 0.12f + r.nextFloat() * 0.08f;
            b.ellipsoid(v(x, top + 0.02f, z), s, s * 0.7f, s * 0.9f, -20, 90, 0, 360, 3, 7, patch(CityKit.STONE));
        }
        return b.done();
    }

    /** A rope of length 1 along +y (stretched and turned into place by the renderer). */
    static JetMesh.Part rope() {
        JetMesh.B b = new JetMesh.B(false);
        b.tube(v(0, 0, 0), v(0, 1, 0), 0.025f, 0.025f, 6, patch(CityKit.ROPE), false, false);
        return b.done();
    }

    // ------------------------------------------------------------------ the archer (DefenderMesh's spaces: blocks, y down)
    /** The archer's hood (head space): a pointed cowl round the head, open at the face, the cape over the shoulders. */
    static JetMesh.Part hood() {
        JetMesh.B b = new JetMesh.B(false);
        float[] SK = {176, 80, 192, 104};   // the green of his sleeve on his own skin (64 x 64, so x 4)
        int m = 24;
        float[][] ys = {{-0.02f, 0.30f, 0.32f}, {-0.25f, 0.30f, 0.305f}, {-0.45f, 0.27f, 0.29f}, {-0.55f, 0.18f, 0.24f}, {-0.6f, 0.06f, 0.16f}};
        float[][][] rings = new float[ys.length + 1][m + 1][];
        for (int i = 0; i < ys.length; i++)
            for (int j = 0; j <= m; j++) {
                double lon = Math.toRadians(48 + (360 - 96) * j / (double) m);   // round the back, open at the face
                float x = (float) Math.sin(lon), z = (float) -Math.cos(lon);
                float tipBack = i == ys.length - 1 ? 0.12f : 0f;
                rings[i][j] = v(x * ys[i][1], ys[i][0], 0.02f + z * ys[i][2] + tipBack);
            }
        for (int j = 0; j <= m; j++) rings[ys.length][j] = v(0, -0.66f, 0.26f);   // the point, trailing back
        b.loft(rings, false, patch(SK), true, false);
        b.loft(rings, false, patch(SK), true, true);
        // the short cape over the shoulders
        float[][][] cape = new float[2][m + 1][];
        for (int j = 0; j <= m; j++) {
            double lon = Math.toRadians(40 + 280 * j / (double) m);
            float x = (float) Math.sin(lon), z = (float) -Math.cos(lon);
            cape[0][j] = v(x * 0.30f, -0.02f, 0.02f + z * 0.32f);
            cape[1][j] = v(x * 0.52f, 0.30f, 0.02f + z * 0.28f);
        }
        b.loft(cape, false, patch(SK), true, false);
        b.loft(cape, false, patch(SK), true, true);
        return b.done();
    }

    /** The quiver on his back (body space): a leather tube slung from the right shoulder, fletched arrows sticking out. */
    static JetMesh.Part quiver() {
        JetMesh.B b = new JetMesh.B(false);
        float[] top = v(-0.16f, 0.06f, 0.2f), bot = v(0.12f, 0.70f, 0.22f);
        b.tube(bot, top, 0.085f, 0.095f, 10, patch(CityKit.LEATHER), true, false);
        b.tube(JetMesh.add(top, v(0.006f, 0.014f, 0)), JetMesh.add(top, v(-0.004f, -0.02f, 0)), 0.1f, 0.1f, 10, patch(CityKit.LEATHER_D), false, false);
        float[] d = JetMesh.norm(JetMesh.sub(top, bot));
        for (int k = 0; k < 5; k++) {
            float ox = (k % 3 - 1) * 0.04f, oz = (k / 3 - 0.5f) * 0.05f;
            float[] a = JetMesh.add(top, v(ox, 0.02f, oz)), c = JetMesh.add(a, JetMesh.scale(d, 0.16f + 0.02f * (k % 2)));
            b.tube(a, c, 0.008f, 0.008f, 4, patch(CityKit.WOOD), false, true);
            float[] f0 = JetMesh.add(a, JetMesh.scale(d, 0.06f));
            MotorMesh.q2(b, CityKit.PLUME_W, CityKit.PLUME_W, v(0, 0, 1), JetMesh.add(f0, v(-0.025f, 0, 0)), JetMesh.add(f0, v(0.025f, 0, 0)),
                    JetMesh.add(c, v(0.02f, 0, 0)), JetMesh.add(c, v(-0.02f, 0, 0)));
        }
        // the strap across the chest
        MotorMesh.q2(b, CityKit.LEATHER_D, CityKit.LEATHER_D, v(0, 0, -1), v(-0.24f, 0.02f, -0.135f), v(-0.15f, 0.02f, -0.135f), v(0.24f, 0.62f, -0.135f), v(0.15f, 0.62f, -0.135f));
        return b.done();
    }

    /**
     * The longbow in the right fist (right-arm space: the arm along +y, the fist at y 0.6). Relaxed: the bow hangs along the
     * arm's forward side, the string straight. Drawn (the arm raised forward, so the arm's -z is up): the limbs bent along
     * -z/+z, the string pulled back to the face with an arrow on it.
     */
    static JetMesh.Part bow(boolean drawn) {
        JetMesh.B b = new JetMesh.B(false);
        float[] grip = v(-0.0625f, 0.62f, 0f);
        float half = 0.72f, bend = drawn ? 0.20f : 0.10f;
        int n = 10;
        float[][] pts = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float f = -1f + 2f * i / n;
            // along z (up when the arm is raised), bending back toward the archer (-y) at the tips
            pts[i] = JetMesh.add(grip, v(0, -bend * f * f, f * half));
        }
        for (int i = 0; i < n; i++) {
            float r0 = 0.026f - 0.012f * Math.abs(-1f + 2f * i / n), r1 = 0.026f - 0.012f * Math.abs(-1f + 2f * (i + 1) / n);
            b.tube(pts[i], pts[i + 1], r0, r1, 6, patch(CityKit.WOOD), i == 0, i == n - 1);
        }
        b.tube(JetMesh.add(grip, v(0, 0, -0.07f)), JetMesh.add(grip, v(0, 0, 0.07f)), 0.034f, 0.034f, 8, patch(CityKit.GRIP), true, true);
        float[] t0 = pts[0], t1 = pts[n];
        if (drawn) {
            float[] nock = JetMesh.add(grip, v(0, -0.58f, 0));
            b.tube(t0, nock, 0.006f, 0.006f, 4, patch(CityKit.WHITE), false, false);
            b.tube(nock, t1, 0.006f, 0.006f, 4, patch(CityKit.WHITE), false, false);
            // the arrow, nocked, its head past the bow
            float[] head = JetMesh.add(grip, v(0.02f, 0.18f, 0));
            b.tube(nock, head, 0.009f, 0.009f, 4, patch(CityKit.WOOD), true, false);
            b.loft(new float[][][]{{JetMesh.add(head, v(0.02f, 0, 0)), JetMesh.add(head, v(0, 0, 0.02f)), JetMesh.add(head, v(-0.02f, 0, 0)), JetMesh.add(head, v(0, 0, -0.02f))},
                    {JetMesh.add(head, v(0, 0.08f, 0.001f)), JetMesh.add(head, v(0, 0.08f, 0.001f)), JetMesh.add(head, v(0, 0.08f, -0.001f)), JetMesh.add(head, v(0, 0.08f, -0.001f))}},
                    true, patch(CityKit.STEEL), false, false);
            float[] f0 = JetMesh.add(nock, v(0, 0.03f, 0)), f1 = JetMesh.add(nock, v(0, 0.14f, 0));
            MotorMesh.q2(b, CityKit.PLUME_W, CityKit.PLUME_W, v(0, 0, 1), JetMesh.add(f0, v(-0.03f, 0, 0)), JetMesh.add(f0, v(0.03f, 0, 0)), JetMesh.add(f1, v(0.01f, 0, 0)), JetMesh.add(f1, v(-0.01f, 0, 0)));
        } else b.tube(t0, t1, 0.006f, 0.006f, 4, patch(CityKit.WHITE), false, false);
        return b.done();
    }

    // ------------------------------------------------------------------ the cleric
    /** The cleric's staff in the right fist (right-arm space): a tall shaft with an iron foot, a gold ring and cross on top. */
    static JetMesh.Part staff() {
        JetMesh.B b = new JetMesh.B(false);
        float x = -0.0625f, z = -0.02f;
        b.tube(v(x, 1.45f, z), v(x, -0.75f, z), 0.03f, 0.033f, 8, patch(CityKit.WOOD), true, false);
        b.tube(v(x, 1.45f, z), v(x, 1.30f, z), 0.034f, 0.036f, 8, patch(CityKit.IRON), true, false);
        b.tube(v(x, 0.50f, z), v(x, 0.72f, z), 0.037f, 0.037f, 8, patch(CityKit.LEATHER), true, true);   // the hand wrap
        b.tube(v(x, -0.73f, z), v(x, -0.80f, z), 0.045f, 0.04f, 10, patch(CityKit.GOLD), true, true);
        // the ring (in the arm's x-y plane) with a cross inside it
        MotorMesh.torus(b, v(x, -0.96f, z), v(0, 0, 1), 0.15f, 0.02f, 18, CityKit.GOLD);
        b.tube(v(x, -0.80f, z), v(x, -1.12f, z), 0.016f, 0.016f, 6, patch(CityKit.GOLD), false, false);
        b.tube(v(x - 0.12f, -0.98f, z), v(x + 0.12f, -0.98f, z), 0.016f, 0.016f, 6, patch(CityKit.GOLD), true, true);
        b.ellipsoid(v(x, -1.14f, z), 0.04f, 0.04f, 0.04f, -90, 90, 0, 360, 5, 8, patch(CityKit.GOLD));
        return b.done();
    }

    /** The robe's skirt from the waist to the ankles (body space), flaring a little, on the leg's robe colour of the skin. */
    static JetMesh.Part robe() {
        JetMesh.B b = new JetMesh.B(false);
        float[] SK = {16, 80, 32, 124};   // the leg's front (white robe, the purple hem at the bottom), x 4
        int m = 28;
        float[][][] rings = new float[2][m + 1][];
        for (int j = 0; j <= m; j++) {
            double lon = 2 * Math.PI * j / m;
            float x = (float) Math.sin(lon), z = (float) -Math.cos(lon);
            float sx = (float) (Math.signum(x) * Math.pow(Math.abs(x), 0.6)), sz = (float) (Math.signum(z) * Math.pow(Math.abs(z), 0.6));
            rings[0][j] = v(sx * 0.27f, 0.70f, sz * 0.15f);
            rings[1][j] = v(sx * 0.33f, 1.40f, sz * 0.24f);
        }
        b.loft(rings, false, patch(SK), true, false);
        b.loft(rings, false, patch(SK), true, true);
        return b.done();
    }
}
