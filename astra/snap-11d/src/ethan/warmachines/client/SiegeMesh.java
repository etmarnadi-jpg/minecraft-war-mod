package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * The cannon and the catapult in 3D (war spec 06), built once. Model space: blocks, +y up, -z the front (the muzzle,
 * the throw), the feet at y 0, the entity's centre at x = z = 0 (the renderer turns it by 180 - yaw).
 * <p>Cannon: the wooden carriage (two stepped cheeks, transoms, a trail to the ground, iron straps), two spoked wheels
 * with iron tyres on an iron axle, a quoin under the breech; the cast iron barrel 3 blocks long (cascabel, base ring,
 * reinforce, chase, muzzle swell, a real bore) on trunnions, drawn about its trunnion at {@link #TRUNNION}.
 * <p>Catapult: a frame on four spoked wheels, two posts with braces and a padded stop bar, the twisted rope skein with
 * its iron ratchet rings, a winch at the back; the arm (3 blocks, iron bands, the bucket) drawn about {@link #PIVOT};
 * the boulder that sits in the bucket.
 */
public final class SiegeMesh {
    private SiegeMesh() {}

    /** The barrel's pivot (trunnion) and the arm's pivot, model space. */
    public static final float[] TRUNNION = {0f, 0.95f, 0.15f}, PIVOT = {0f, 0.78f, 0.55f};
    /** The arm's length from the pivot to the bucket's centre (arm space: along +y). */
    public static final float ARM = 2.95f;

    public static final JetMesh.Part CARRIAGE = carriage(), BARREL = barrel(), CATAPULT_FRAME = catapultFrame(), CATAPULT_ARM = catapultArm(),
            BOULDER = boulder(0.30f, CityKit.STONE), BURNING_BOULDER = boulder(0.34f, CityKit.STONE_HOT), CANNONBALL = ball();

    public static int triangles() {
        int t = 0;
        for (JetMesh.Part p : new JetMesh.Part[]{CARRIAGE, BARREL, CATAPULT_FRAME, CATAPULT_ARM, BOULDER, BURNING_BOULDER, CANNONBALL}) t += p.triangles();
        return t;
    }

    private static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    private static void box(JetMesh.B b, float x0, float y0, float z0, float x1, float y1, float z1, float[] uv) {
        b.box(v(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1)), v(Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1)), patch(uv));
    }

    /** A beam with a square section of half size h from a to b. */
    private static void beam(JetMesh.B b, float[] a, float[] c, float h, float[] uv) {
        float[] d = JetMesh.norm(JetMesh.sub(c, a));
        float[] up = Math.abs(d[1]) > 0.9f ? v(1, 0, 0) : v(0, 1, 0);
        float[] s = JetMesh.norm(JetMesh.cross(d, up)), u = JetMesh.cross(s, d);
        float[][][] rings = new float[2][4][];
        for (int i = 0; i < 2; i++) {
            float[] p = i == 0 ? a : c;
            rings[i][0] = JetMesh.add(p, JetMesh.add(JetMesh.scale(s, h), JetMesh.scale(u, h)));
            rings[i][1] = JetMesh.add(p, JetMesh.add(JetMesh.scale(s, -h), JetMesh.scale(u, h)));
            rings[i][2] = JetMesh.add(p, JetMesh.add(JetMesh.scale(s, -h), JetMesh.scale(u, -h)));
            rings[i][3] = JetMesh.add(p, JetMesh.add(JetMesh.scale(s, h), JetMesh.scale(u, -h)));
        }
        b.loft(rings, true, patch(uv), false, false);
        b.cap(rings[0], JetMesh.scale(d, -1), patch(CityKit.WOOD_END));
        b.cap(rings[1], d, patch(CityKit.WOOD_END));
    }

    /**
     * A spoked wheel turning about the x axis: centre c, outer radius R (the iron tyre), the wooden felloe, n spokes, a hub
     * with an iron cap. width = the felloe's width along x.
     */
    static void wheel(JetMesh.B b, float[] c, float R, float width, int n) {
        int seg = 28;
        float hw = width / 2, rT = R, rF = R - 0.035f, rI = R - 0.11f;
        // the felloe: a ring with a rectangular section; the iron tyre round it
        ring(b, c, rI, rF, -hw, hw, seg, CityKit.WOOD);
        ring(b, c, rF, rT, -hw - 0.006f, hw + 0.006f, seg, CityKit.TYRE);
        // hub and cap
        b.tube(v(c[0] - hw * 1.6f, c[1], c[2]), v(c[0] + hw * 1.6f, c[1], c[2]), R * 0.2f, R * 0.2f, 12, patch(CityKit.WOOD_END), true, true);
        b.tube(v(c[0] - hw * 2.0f, c[1], c[2]), v(c[0] - hw * 1.6f, c[1], c[2]), R * 0.12f, R * 0.14f, 10, patch(CityKit.IRON_RIM), true, false);
        b.tube(v(c[0] + hw * 1.6f, c[1], c[2]), v(c[0] + hw * 2.0f, c[1], c[2]), R * 0.14f, R * 0.12f, 10, patch(CityKit.IRON_RIM), false, true);
        // spokes, a little dished
        for (int k = 0; k < n; k++) {
            double a = 2 * Math.PI * k / n + 0.1;
            float cy = (float) Math.cos(a), sz = (float) Math.sin(a);
            b.tube(v(c[0], c[1] + cy * R * 0.18f, c[2] + sz * R * 0.18f), v(c[0], c[1] + cy * (rI + 0.01f), c[2] + sz * (rI + 0.01f)),
                    0.032f * R / 0.5f, 0.024f * R / 0.5f, 6, patch(CityKit.WOOD), false, false);
        }
    }

    /** A flat ring round the x axis (radii r0..r1, x from x0 to x1 relative to c). */
    private static void ring(JetMesh.B b, float[] c, float r0, float r1, float x0, float x1, int seg, float[] uv) {
        float[][][] rings = new float[seg + 1][][];
        for (int i = 0; i <= seg; i++) {
            double a = 2 * Math.PI * i / seg;
            float cy = (float) Math.cos(a), sz = (float) Math.sin(a);
            rings[i] = new float[][]{v(c[0] + x0, c[1] + cy * r1, c[2] + sz * r1), v(c[0] + x1, c[1] + cy * r1, c[2] + sz * r1),
                    v(c[0] + x1, c[1] + cy * r0, c[2] + sz * r0), v(c[0] + x0, c[1] + cy * r0, c[2] + sz * r0)};
        }
        b.loft(rings, true, patch(uv), false, false);
    }

    /** A turned shape about the z axis: stations (z, r); rings of seg sides. */
    private static float[][][] lathe(float[][] prof, float cx, float cy, int seg) {
        float[][][] rings = new float[prof.length][seg][];
        for (int i = 0; i < prof.length; i++)
            for (int j = 0; j < seg; j++) {
                double a = 2 * Math.PI * j / seg;
                rings[i][j] = v(cx + (float) Math.cos(a) * prof[i][1], cy + (float) Math.sin(a) * prof[i][1], prof[i][0]);
            }
        return rings;
    }

    // ------------------------------------------------------------------ the cannon
    static JetMesh.Part carriage() {
        JetMesh.B b = new JetMesh.B(false);
        for (int s = -1; s <= 1; s += 2) {
            float x0 = s * 0.24f, x1 = s * 0.37f;
            // the cheek in three steps, highest at the trunnions
            box(b, x0, 0.36f, -0.50f, x1, 0.98f, 0.42f, CityKit.WOOD);
            box(b, x0, 0.36f, 0.42f, x1, 0.86f, 0.70f, CityKit.WOOD);
            box(b, x0, 0.34f, 0.70f, x1, 0.74f, 0.98f, CityKit.WOOD);
            // the cap square over the trunnion and iron straps
            box(b, x0 - s * 0.006f, 0.98f, 0.04f, x1 + s * 0.006f, 1.03f, 0.26f, CityKit.IRON_RIM);
            box(b, x1, 0.40f, -0.40f, x1 + s * 0.012f, 0.44f, 0.95f, CityKit.IRON_RIM);
            box(b, x1, 0.40f, -0.08f, x1 + s * 0.012f, 0.95f, -0.03f, CityKit.IRON_RIM);
            for (float z : new float[]{-0.38f, 0.30f, 0.84f}) {
                b.tube(v(x1, 0.5f, z), v(x1 + s * 0.03f, 0.5f, z), 0.025f, 0.02f, 6, patch(CityKit.IRON), false, true);   // bolt heads
            }
        }
        // transoms between the cheeks and the trail down to the ground behind
        box(b, -0.24f, 0.38f, -0.46f, 0.24f, 0.62f, -0.26f, CityKit.WOOD_D);
        box(b, -0.24f, 0.38f, 0.40f, 0.24f, 0.60f, 0.62f, CityKit.WOOD_D);
        beam(b, v(0f, 0.48f, 0.55f), v(0f, 0.10f, 1.95f), 0.12f, CityKit.WOOD);
        box(b, -0.13f, 0.0f, 1.80f, 0.13f, 0.08f, 2.05f, CityKit.IRON_RIM);                    // the trail's iron shoe
        b.tube(v(-0.10f, 0.28f, 1.55f), v(0.10f, 0.28f, 1.55f), 0.03f, 0.03f, 6, patch(CityKit.IRON), true, true);   // the handspike ring
        // the quoin (wedge) under the breech
        box(b, -0.16f, 0.62f, 0.62f, 0.16f, 0.72f, 1.02f, CityKit.WOOD_D);
        box(b, -0.05f, 0.64f, 1.02f, 0.05f, 0.70f, 1.10f, CityKit.WOOD_D);
        // axle and wheels
        b.tube(v(-0.80f, 0.50f, -0.08f), v(0.80f, 0.50f, -0.08f), 0.06f, 0.06f, 10, patch(CityKit.IRON), true, true);
        for (int s = -1; s <= 1; s += 2) wheel(b, v(s * 0.60f, 0.50f, -0.08f), 0.50f, 0.10f, 12);
        return b.done();
    }

    /** The barrel about its trunnion (origin), muzzle toward -z. */
    static JetMesh.Part barrel() {
        JetMesh.B b = new JetMesh.B(false);
        int seg = 22;
        float[][] prof = {
                {0.83f, 0.07f}, {0.80f, 0.20f}, {0.78f, 0.27f}, {0.70f, 0.27f}, {0.68f, 0.25f}, {-0.20f, 0.235f},
                {-0.22f, 0.258f}, {-0.30f, 0.258f}, {-0.32f, 0.222f}, {-1.70f, 0.172f}, {-1.73f, 0.19f}, {-1.78f, 0.19f},
                {-1.80f, 0.172f}, {-1.98f, 0.19f}, {-2.06f, 0.21f}, {-2.10f, 0.20f}};
        float[][][] rings = lathe(prof, 0f, 0f, seg);
        b.loft(rings, true, patch(CityKit.IRON), true, false);
        // the bands catch the light: overlay the rings in the rim picture (the same lathe, slightly bigger)
        for (float[] band : new float[][]{{0.80f, 0.68f, 0.275f}, {-0.20f, -0.32f, 0.262f}, {-1.70f, -1.80f, 0.195f}}) {
            float[][][] r2 = lathe(new float[][]{{band[0], band[2]}, {band[1], band[2]}}, 0f, 0f, seg);
            b.loft(r2, true, patch(CityKit.IRON_RIM), true, false);
        }
        // the cascabel knob at the back
        b.cap(rings[0], v(0, 0, 1), patch(CityKit.IRON));
        b.ellipsoid(v(0f, 0f, 0.93f), 0.085f, 0.085f, 0.09f, -90, 90, 0, 360, 6, 12, patch(CityKit.IRON));
        b.tube(v(0f, 0f, 0.83f), v(0f, 0f, 0.88f), 0.05f, 0.05f, 10, patch(CityKit.IRON), false, false);
        // the muzzle face (a ring) and the bore going in
        float rb = 0.10f;
        float[][] mouthOut = rings[rings.length - 1];
        float[][] mouthIn = new float[seg][];
        for (int j = 0; j < seg; j++) {
            double a = 2 * Math.PI * j / seg;
            mouthIn[j] = v((float) Math.cos(a) * rb, (float) Math.sin(a) * rb, -2.10f);
        }
        float[] nf = v(0, 0, -1);
        for (int j = 0; j < seg; j++) {
            int k = (j + 1) % seg;
            b.quad(new float[][]{mouthOut[j], mouthOut[k], mouthIn[k], mouthIn[j]}, new float[][]{nf, nf, nf, nf}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(CityKit.SOOT));
        }
        float[][][] bore = lathe(new float[][]{{-2.10f, rb}, {-1.40f, rb}}, 0f, 0f, seg);
        b.loft(bore, true, patch(CityKit.BORE), true, true);
        b.cap(bore[1], v(0, 0, -1), patch(CityKit.BORE));
        // trunnions, the vent with its fuse quill, the two lifting handles (dolphins)
        b.tube(v(-0.37f, 0f, 0f), v(0.37f, 0f, 0f), 0.07f, 0.07f, 10, patch(CityKit.IRON), true, true);
        b.box(v(-0.03f, 0.235f, 0.60f), v(0.03f, 0.27f, 0.66f), patch(CityKit.IRON_RIM));
        b.tube(v(0f, 0.26f, 0.63f), v(0f, 0.36f, 0.66f), 0.012f, 0.01f, 5, patch(CityKit.FUSE), false, true);
        for (int s = -1; s <= 1; s += 2)
            JetMesh.hose(b, new float[][]{{s * 0.09f, 0.20f, -0.02f}, {s * 0.10f, 0.30f, 0.02f}, {s * 0.10f, 0.32f, 0.12f}, {s * 0.10f, 0.29f, 0.20f}, {s * 0.09f, 0.21f, 0.24f}},
                    0.022f, patch(CityKit.IRON));
        return b.done();
    }

    // ------------------------------------------------------------------ the catapult
    static JetMesh.Part catapultFrame() {
        JetMesh.B b = new JetMesh.B(false);
        // the base: two long side beams and four cross beams
        for (int s = -1; s <= 1; s += 2) box(b, s * 0.52f, 0.36f, -1.55f, s * 0.70f, 0.58f, 1.55f, CityKit.WOOD);
        for (float z : new float[]{-1.42f, -0.35f, 0.55f, 1.42f}) box(b, -0.52f, 0.40f, z - 0.09f, 0.52f, 0.56f, z + 0.09f, CityKit.WOOD_D);
        // planks over the front half (where the arm lands)
        for (int k = 0; k < 5; k++) box(b, -0.52f, 0.56f, -1.30f + k * 0.2f, 0.52f, 0.60f, -1.12f + k * 0.2f, CityKit.PLANK);
        // wheels on their axles
        for (int sz = -1; sz <= 1; sz += 2) {
            b.tube(v(-0.92f, 0.42f, sz * 1.08f), v(0.92f, 0.42f, sz * 1.08f), 0.05f, 0.05f, 8, patch(CityKit.IRON), true, true);
            for (int s = -1; s <= 1; s += 2) wheel(b, v(s * 0.83f, 0.42f, sz * 1.08f), 0.42f, 0.10f, 10);
        }
        // the posts, leaning a little back, braced to the rear, and the padded stop bar across their tops
        for (int s = -1; s <= 1; s += 2) {
            beam(b, v(s * 0.58f, 0.55f, -0.40f), v(s * 0.55f, 2.42f, -0.30f), 0.085f, CityKit.WOOD);
            beam(b, v(s * 0.58f, 0.55f, 0.95f), v(s * 0.56f, 2.0f, -0.24f), 0.065f, CityKit.WOOD_D);
            beam(b, v(s * 0.58f, 0.55f, -1.45f), v(s * 0.56f, 1.7f, -0.38f), 0.06f, CityKit.WOOD_D);
            // the skein's side frames and the iron ratchet rings the rope is twisted with
            box(b, s * 0.50f, 0.50f, 0.36f, s * 0.70f, 1.05f, 0.74f, CityKit.WOOD);
            b.tube(v(s * 0.70f, PIVOT[1], PIVOT[2]), v(s * 0.78f, PIVOT[1], PIVOT[2]), 0.25f, 0.25f, 16, patch(CityKit.IRON_RIM), true, true);
            for (int k = 0; k < 8; k++) {
                double a = 2 * Math.PI * k / 8;
                b.box(v(s * 0.70f + (s > 0 ? 0 : -0.1f), PIVOT[1] + (float) Math.cos(a) * 0.25f - 0.02f, PIVOT[2] + (float) Math.sin(a) * 0.25f - 0.02f),
                        v(s * 0.70f + (s > 0 ? 0.1f : 0), PIVOT[1] + (float) Math.cos(a) * 0.29f + 0.02f, PIVOT[2] + (float) Math.sin(a) * 0.29f + 0.02f), patch(CityKit.IRON));
            }
            b.tube(v(s * 0.78f, PIVOT[1], PIVOT[2]), v(s * 0.86f, PIVOT[1], PIVOT[2]), 0.06f, 0.06f, 8, patch(CityKit.IRON), false, true);   // the ratchet's lever stub
        }
        beam(b, v(-0.66f, 2.36f, -0.30f), v(0.66f, 2.36f, -0.30f), 0.10f, CityKit.WOOD);
        box(b, -0.40f, 2.22f, -0.22f, 0.40f, 2.50f, -0.10f, CityKit.LEATHER);                    // the padding the arm strikes
        // the twisted rope skein between the side frames (the arm passes through its middle)
        for (int k = 0; k < 6; k++) {
            double a = 2 * Math.PI * k / 6;
            float dy = (float) Math.cos(a) * 0.11f, dz = (float) Math.sin(a) * 0.11f;
            b.tube(v(-0.50f, PIVOT[1] + dy, PIVOT[2] + dz), v(0.50f, PIVOT[1] - dy * 0.6f, PIVOT[2] + dz * 0.6f), 0.07f, 0.07f, 8, patch(CityKit.ROPE), false, false);
        }
        // the winch at the back: a drum with spoked handles
        b.tube(v(-0.52f, 0.86f, 1.32f), v(0.52f, 0.86f, 1.32f), 0.13f, 0.13f, 12, patch(CityKit.WOOD), true, true);
        for (int s = -1; s <= 1; s += 2)
            for (int k = 0; k < 4; k++) {
                double a = Math.PI / 4 + k * Math.PI / 2;
                beam(b, v(s * 0.62f, 0.86f, 1.32f), v(s * 0.62f, 0.86f + (float) Math.cos(a) * 0.42f, 1.32f + (float) Math.sin(a) * 0.42f), 0.03f, CityKit.WOOD_D);
            }
        for (int s = -1; s <= 1; s += 2) box(b, s * 0.52f, 0.56f, 1.20f, s * 0.70f, 1.0f, 1.44f, CityKit.WOOD);   // the winch's cheeks
        return b.done();
    }

    /** The throwing arm about its pivot (origin): along +y, the bucket at the top opening toward -z. */
    static JetMesh.Part catapultArm() {
        JetMesh.B b = new JetMesh.B(false);
        // the arm: a square beam tapering toward the bucket, iron bands, the butt in the skein
        float[][][] rings = new float[2][4][];
        float[] h0 = {0.12f, 0.11f}, h1 = {0.085f, 0.075f};
        for (int i = 0; i < 2; i++) {
            float y = i == 0 ? -0.22f : ARM - 0.12f, hx = i == 0 ? h0[0] : h1[0], hz = i == 0 ? h0[1] : h1[1];
            rings[i] = new float[][]{v(hx, y, hz), v(-hx, y, hz), v(-hx, y, -hz), v(hx, y, -hz)};
        }
        b.loft(rings, true, patch(CityKit.WOOD), false, false);
        b.cap(rings[0], v(0, -1, 0), patch(CityKit.WOOD_END));
        for (float y : new float[]{0.35f, 1.1f, 1.9f, 2.55f}) {
            float f = (y + 0.22f) / (ARM + 0.1f), hx = h0[0] + (h1[0] - h0[0]) * f + 0.012f, hz = h0[1] + (h1[1] - h0[1]) * f + 0.012f;
            b.box(v(-hx, y, -hz), v(hx, y + 0.07f, hz), patch(CityKit.IRON_RIM));
        }
        // the bucket: an iron-bound wooden bowl at the top
        float[] c = {0f, ARM, -0.06f};
        bowl(b, c, 0.34f, 0.26f, 0.30f, false, CityKit.WOOD_D);
        bowl(b, c, 0.31f, 0.23f, 0.27f, true, CityKit.WOOD);
        // its rim
        int m = 20;
        float[][][] rr = new float[2][m][];
        for (int j = 0; j < m; j++) {
            double a = 2 * Math.PI * j / m;
            float x = (float) Math.cos(a), y = (float) Math.sin(a);
            rr[0][j] = v(c[0] + x * 0.345f, c[1] + y * 0.265f, c[2] - 0.005f);
            rr[1][j] = v(c[0] + x * 0.30f, c[1] + y * 0.22f, c[2] - 0.03f);
        }
        b.loft(rr, true, patch(CityKit.IRON_RIM), true, false);
        // ropes from the bucket's sides down the arm (the sling lashing)
        for (int s = -1; s <= 1; s += 2)
            JetMesh.hose(b, new float[][]{{s * 0.30f, ARM - 0.05f, 0.02f}, {s * 0.16f, ARM - 0.45f, 0.06f}, {s * 0.09f, ARM - 0.85f, 0.04f}}, 0.018f, patch(CityKit.ROPE));
        return b.done();
    }

    /** Half an ellipsoid opening toward -z (the back half), facing out or (inward) facing into the hollow. */
    private static void bowl(JetMesh.B b, float[] c, float rx, float ry, float rz, boolean inward, float[] uv) {
        int nl = 6, nm = 14;
        float[][][] g = new float[nl + 1][nm + 1][];
        for (int i = 0; i <= nl; i++) {
            double la = Math.PI / 2 * i / nl;   // 0 at the rim (z = c), 90 at the bottom (z = c + rz)
            for (int j = 0; j <= nm; j++) {
                double a = 2 * Math.PI * j / nm;
                g[i][j] = v(c[0] + rx * (float) (Math.cos(la) * Math.cos(a)), c[1] + ry * (float) (Math.cos(la) * Math.sin(a)), c[2] + rz * (float) Math.sin(la));
            }
        }
        for (int i = 0; i < nl; i++)
            for (int j = 0; j < nm; j++) {
                float[][] P = {g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j]};
                float[][] N = new float[4][];
                for (int k = 0; k < 4; k++) {
                    float[] n = JetMesh.norm(v((P[k][0] - c[0]) / (rx * rx), (P[k][1] - c[1]) / (ry * ry), (P[k][2] - c[2]) / (rz * rz)));
                    N[k] = inward ? JetMesh.scale(n, -1) : n;
                }
                b.quad(P, N, new float[]{(float) j / nm, (float) (j + 1) / nm, (float) (j + 1) / nm, (float) j / nm}, new float[]{(float) i / nl, (float) i / nl, (float) (i + 1) / nl, (float) (i + 1) / nl}, patch(uv));
            }
    }

    /** A rough stone: a sphere with a fixed lumpy surface. */
    static JetMesh.Part boulder(float r, float[] uv) {
        JetMesh.B b = new JetMesh.B(false);
        int nl = 8, nm = 12;
        java.util.Random rnd = new java.util.Random(7);
        float[][] bump = new float[nl + 1][nm + 1];
        for (int i = 0; i <= nl; i++) for (int j = 0; j < nm; j++) bump[i][j] = 0.82f + rnd.nextFloat() * 0.3f;
        for (int i = 0; i <= nl; i++) bump[i][nm] = bump[i][0];
        for (int j = 0; j <= nm; j++) { bump[0][j] = bump[0][0]; bump[nl][j] = bump[nl][0]; }
        float[][][] g = new float[nl + 1][nm + 1][];
        for (int i = 0; i <= nl; i++) {
            double la = -Math.PI / 2 + Math.PI * i / nl;
            for (int j = 0; j <= nm; j++) {
                double lo = 2 * Math.PI * j / nm;
                float k = r * bump[i][j];
                g[i][j] = v(k * (float) (Math.cos(la) * Math.sin(lo)), k * (float) Math.sin(la) * 0.9f, -k * (float) (Math.cos(la) * Math.cos(lo)));
            }
        }
        for (int i = 0; i < nl; i++)
            for (int j = 0; j < nm; j++) {
                float[][] P = {g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j]};
                float[] n = JetMesh.norm(JetMesh.scale(JetMesh.add(JetMesh.add(P[0], P[1]), JetMesh.add(P[2], P[3])), 0.25f));
                b.quad(P, new float[][]{n, n, n, n}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(uv));
            }
        return b.done();
    }

    /** A cast iron cannonball. */
    static JetMesh.Part ball() {
        JetMesh.B b = new JetMesh.B(false);
        b.ellipsoid(v(0, 0, 0), 0.17f, 0.17f, 0.17f, -90, 90, 0, 360, 8, 14, patch(CityKit.IRON));
        return b.done();
    }
}
