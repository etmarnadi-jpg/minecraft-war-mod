package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.add;
import static ethan.warmachines.client.JetMesh.cross;
import static ethan.warmachines.client.JetMesh.dot;
import static ethan.warmachines.client.JetMesh.len;
import static ethan.warmachines.client.JetMesh.norm;
import static ethan.warmachines.client.JetMesh.scale;
import static ethan.warmachines.client.JetMesh.sub;

import java.util.ArrayList;
import java.util.List;

/**
 * The helicopter's triangle mesh (war phase 7, SPEC-07): built ONCE into float arrays, then only transformed and
 * submitted each frame ({@link HeliRenderer}). A utility gunship about 16.5 blocks long with a 16.8-block rotor (spec 07B: grown from 13.8 and 14).
 * <p>Mesh space (blocks): +x right, +y up, -z nose; y = 0 under the skids (the same as {@link ethan.warmachines.entity.Helicopter}).
 * Parts: a teardrop fuselage lofted from 15 key cross-sections (rounded superellipses, eased between stations) with the
 * glass nose bubble cut from it (its own translucent pass) and, since war spec 07B, both sides OPEN from the cockpit
 * bulkhead back to the tail boom (only the belly under the floor, a slim roof strip and the rear bulkhead stay; you see
 * straight through the cabin), the tail boom, the fin with the tail rotor's gearbox, the stabiliser, the engine
 * hump with intakes and two exhausts, the mast and swashplate, skids on their cross tubes, the stub wings with a gun pod
 * under each tip, four open swing arms for the door guns, a troop bench down the middle, the cockpit (seats, panel,
 * sticks), the window frames; the Captain's
 * version adds the open rear ramp with the centre pintle and the tall antenna. The rotor (4 blades, hub, grips), the tail
 * rotor and the two blur discs are separate parts the renderer turns.
 * <p>Texture (tools/gen_heli.py makes heli.png and heli_captain.png, 256 x 256; the two must agree): planar by the facing of
 * each quad: top view u 0..96 / v 0..128, bottom view u 96..192 / v 0..128, right side v 128..192, left side v 192..256,
 * and 16 x 16 patches at u 192..256, v 0..128.
 */
public final class HeliMesh {
    private HeliMesh() {}

    // ------------------------------------------------------------------ texture layout
    static final float XH = 3.0f, Z0 = -5.9f, Z1 = 8.3f, YT = 5.0f;
    static final float[] GLASS = p(12, 0), DARK = p(13, 0), METAL = p(14, 0), SOOT = p(15, 0),
            BLADE = p(12, 1), SKID = p(13, 1), FLOOR = p(14, 1), SEAT = p(15, 1),
            PANEL = p(12, 2), RUBBER = p(13, 2), DISC = p(14, 2), TIP = p(15, 2),
            INTAKE = p(12, 3), POD = p(13, 3), ANTENNA = p(14, 3), PAINT = p(15, 3),
            FRAME = p(12, 4), TRIM = p(13, 4), STRIPE = p(14, 4), LAMP = p(15, 4), WINDOW = p(12, 5);

    private static float[] p(int col, int row) { return new float[]{col * 16, row * 16, col * 16 + 16, row * 16 + 16}; }

    static final JetMesh.UV AUTO = (p, n, s, t, out) -> {
        if (Math.abs(n[1]) >= 0.6f) {
            float u = (p[0] + XH) / (2 * XH) * 96f, v = (p[2] - Z0) / (Z1 - Z0) * 128f;
            if (n[1] < 0) u += 96f;
            out[0] = JetMesh.clamp(u, n[1] < 0 ? 96.5f : 0.5f, n[1] < 0 ? 191.5f : 95.5f) / 256f;
            out[1] = JetMesh.clamp(v, 0.5f, 127.5f) / 256f;
        } else {
            boolean right = Math.abs(n[0]) > 0.1f ? n[0] > 0 : p[0] >= 0;
            float u = right ? (Z1 - p[2]) / (Z1 - Z0) * 256f : (p[2] - Z0) / (Z1 - Z0) * 256f;
            float v = (YT - p[1]) / YT * 64f;
            out[0] = JetMesh.clamp(u, 0.5f, 255.5f) / 256f;
            out[1] = (JetMesh.clamp(v, 0.5f, 63.5f) + (right ? 128f : 192f)) / 256f;
        }
    };

    static JetMesh.UV patch(float[] r) { return JetMesh.patch(r); }

    // ------------------------------------------------------------------ the size (war spec 07B)
    /**
     * The airframe is drawn in "design" units (the phase 7 shape) and then grown into the final mesh space: 1.25 wider,
     * 1.2 taller, 1.12 longer overall and the straight cabin (design z -2.6..1.0) stretched by STRETCH more, so the cabin
     * is about 1.4 longer, 1.25 wider and 1.2 taller than in phase 7. Everything the entity uses is in final units.
     */
    public static final float SX = 1.25f, SY = 1.2f, SZ = 1.12f, STRETCH = 0.9f, CAB0 = -2.6f, CAB_LEN = 3.6f, ROTOR_SCALE = 1.2f;

    /** Design z to final z. */
    public static float gz(float z) { return SZ * (z + STRETCH * JetMesh.clamp((z - CAB0) / CAB_LEN, 0f, 1f) - STRETCH / 2f); }
    /** d(final z)/d(design z) at design z. */
    static float gzd(float z) { return SZ * (1f + (z > CAB0 && z < CAB0 + CAB_LEN ? STRETCH / CAB_LEN : 0f)); }

    /** Grows everything built so far in b from design units to final units (normals by the inverse scale). */
    static void grow(JetMesh.B b) {
        b.mapAll((p, n) -> {
            float jz = gzd(p[2]);
            p[0] *= SX; p[1] *= SY; p[2] = gz(p[2]);
            float nx = n[0] / SX, ny = n[1] / SY, nz = n[2] / jz, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l > 1e-9f) { n[0] = nx / l; n[1] = ny / l; n[2] = nz / l; }
        });
    }

    static void scaleAll(JetMesh.B b, float k) { b.mapAll((p, n) -> { p[0] *= k; p[1] *= k; p[2] *= k; }); }

    // ------------------------------------------------------------------ key points (design units for the airframe)
    static final float ROTOR_Y_D = 4.42f, MAST_Z_D = -0.2f, ROTOR_R_D = 7.0f, TAIL_R_D = 1.15f;
    static final float[] TAIL_HUB_D = {-0.42f, 3.62f, 7.62f};

    // ------------------------------------------------------------------ key points (final units; must agree with Helicopter)
    public static final float ROTOR_Y = ROTOR_Y_D * SY, MAST_Z = gz(MAST_Z_D), ROTOR_R = ROTOR_R_D * ROTOR_SCALE;
    public static final float[] TAIL_HUB = {TAIL_HUB_D[0] * SX, TAIL_HUB_D[1] * SY, gz(TAIL_HUB_D[2])};
    public static final float TAIL_R = TAIL_R_D * ROTOR_SCALE;

    // ------------------------------------------------------------------ fuselage
    /** Key cross-sections: z, centre height, half width, top half height, bottom half height, roundness exponent. */
    static final float[][] KEY = {
            {-5.80f, 1.52f, 0.00f, 0.00f, 0.00f, 2.0f},
            {-5.66f, 1.53f, 0.26f, 0.30f, 0.34f, 2.1f},
            {-5.30f, 1.60f, 0.58f, 0.66f, 0.70f, 2.3f},
            {-4.80f, 1.72f, 0.92f, 0.98f, 0.94f, 2.6f},
            {-4.15f, 1.83f, 1.18f, 1.16f, 1.08f, 3.0f},
            {-3.40f, 1.89f, 1.34f, 1.16f, 1.15f, 3.5f},
            {-2.60f, 1.90f, 1.41f, 1.15f, 1.18f, 4.0f},
            {1.00f, 1.90f, 1.41f, 1.15f, 1.18f, 4.0f},
            {1.85f, 1.93f, 1.37f, 1.13f, 1.16f, 3.8f},
            {2.50f, 2.06f, 1.18f, 1.00f, 0.96f, 3.2f},
            {3.30f, 2.36f, 0.78f, 0.70f, 0.55f, 2.6f},
            {4.10f, 2.55f, 0.42f, 0.42f, 0.36f, 2.2f},
            {5.60f, 2.62f, 0.32f, 0.33f, 0.30f, 2.0f},
            {7.40f, 2.70f, 0.26f, 0.28f, 0.26f, 2.0f},
            {8.00f, 2.72f, 0.16f, 0.20f, 0.18f, 2.0f}};
    static final int RING = 28;

    static float[][] stations() {
        List<float[]> out = new ArrayList<>();
        for (int i = 0; i < KEY.length - 1; i++) {
            float[] a = KEY[Math.max(0, i - 1)], b = KEY[i], c = KEY[i + 1], d = KEY[Math.min(KEY.length - 1, i + 2)];
            int steps = c[0] - b[0] > 2f ? 6 : 3;
            for (int s = 0; s < steps; s++) {
                float t = (float) s / steps;
                float[] r = new float[6];
                for (int k = 0; k < 6; k++) {
                    float t2 = t * t, t3 = t2 * t;
                    r[k] = 0.5f * ((2 * b[k]) + (-a[k] + c[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t2 + (-a[k] + 3 * b[k] - 3 * c[k] + d[k]) * t3);
                }
                r[0] = b[0] + (c[0] - b[0]) * t;
                // the straight cabin stays straight (no overshoot)
                if (b[0] >= -2.61f && c[0] <= 1.01f) for (int k = 1; k < 6; k++) r[k] = b[k];
                for (int k = 2; k < 5; k++) r[k] = Math.max(0f, r[k]);
                out.add(r);
            }
        }
        out.add(KEY[KEY.length - 1].clone());
        return out.toArray(new float[0][]);
    }

    static final float[][] ST = stations();

    static float[] at(float z) {
        if (z <= ST[0][0]) return ST[0];
        for (int i = 0; i < ST.length - 1; i++)
            if (z <= ST[i + 1][0]) {
                float t = (z - ST[i][0]) / (ST[i + 1][0] - ST[i][0]);
                float[] r = new float[6];
                for (int k = 0; k < 6; k++) r[k] = ST[i][k] + (ST[i + 1][k] - ST[i][k]) * t;
                return r;
            }
        return ST[ST.length - 1];
    }

    static float[] sectionPoint(float[] s, double th, float grow) {
        double e = 2.0 / s[5];
        float x = s[2] * grow * JetMesh.pw(Math.sin(th), e);
        double c = Math.cos(th);
        float y = s[1] + (c >= 0 ? s[3] : s[4]) * grow * JetMesh.pw(c, e);
        return new float[]{x, y, s[0]};
    }

    /** The hull's half width at height y and station z (0 if outside). */
    static float halfWidth(float z, float y) {
        float[] s = at(z);
        float h = y >= s[1] ? s[3] : s[4];
        if (h <= 0 || s[2] <= 0) return 0;
        double f = Math.abs(y - s[1]) / h;
        if (f >= 1) return 0;
        return s[2] * (float) Math.pow(1 - Math.pow(f, s[5]), 1.0 / s[5]);
    }

    static float bottomY(float z) { float[] s = at(z); return s[1] - s[4]; }
    static float topY(float z) { float[] s = at(z); return s[1] + s[3]; }

    static final int SOLID = 0, GLASSY = 1, OPEN = 2;

    /** Design z where the open sides end (the normal one at the rear bulkhead, the Captain's at the end of his ramp). */
    static final float OPEN_FROM = -2.75f, OPEN_TO = 2.45f, OPEN_TO_CAPTAIN = 3.7f, OPEN_ABOVE = 1.0f, ROOF_HALF = 0.7f;

    /**
     * What a hull quad is, by its centre: glass (the nose bubble), open or solid. War spec 07B: both sides are open from the
     * cockpit bulkhead back to the tail boom above the floor; only the belly under the floor and a slim roof strip stay.
     */
    static int kind(float[] c, boolean captain) {
        float x = c[0], y = c[1], z = c[2];
        if (z > OPEN_FROM && z < (captain ? OPEN_TO_CAPTAIN : OPEN_TO) && y > OPEN_ABOVE && Math.abs(x) > ROOF_HALF) return OPEN;
        if (captain && z > 1.95f && z < 3.75f && y < 1.92f) return OPEN;
        if (z < -2.95f && y > 1.98f && !(z > -3.7f && y > 2.86f)) return GLASSY;
        return SOLID;
    }

    /** The hull (outer, or the inner shell at grow &lt; 1 facing in), with the quads sorted into solid, glass and open. */
    static void hull(JetMesh.B solid, JetMesh.B glass, float grow, boolean inward, boolean captain, float zFrom, float zTo, JetMesh.UV map) {
        List<float[]> sts = new ArrayList<>();
        for (float[] s : ST) if (s[0] >= zFrom - 1e-3f && s[0] <= zTo + 1e-3f) sts.add(s);
        int ns = sts.size();
        float[][][] r = new float[ns][RING][];
        for (int i = 0; i < ns; i++) for (int j = 0; j < RING; j++) r[i][j] = sectionPoint(sts.get(i), Math.PI * 2 * j / RING, grow);
        // smooth normals from the faces around each point
        float[][][] vn = new float[ns][RING][3];
        for (int i = 0; i < ns - 1; i++)
            for (int j = 0; j < RING; j++) {
                int j2 = (j + 1) % RING;
                float[] f = cross(sub(r[i + 1][j2], r[i][j]), sub(r[i + 1][j], r[i][j2]));
                if (len(f) < 1e-9f) continue;
                float[] mid = scale(add(add(r[i][j], r[i][j2]), add(r[i + 1][j2], r[i + 1][j])), 0.25f);
                float[] cen = {0, (sts.get(i)[1] + sts.get(i + 1)[1]) * 0.5f, mid[2]};
                if (dot(f, sub(mid, cen)) < 0) f = scale(f, -1);
                f = norm(f);
                for (int[] ij : new int[][]{{i, j}, {i, j2}, {i + 1, j2}, {i + 1, j}}) {
                    float[] t = vn[ij[0]][ij[1]];
                    t[0] += f[0]; t[1] += f[1]; t[2] += f[2];
                }
            }
        for (int i = 0; i < ns - 1; i++)
            for (int j = 0; j < RING; j++) {
                int j2 = (j + 1) % RING;
                float[][] P = {r[i][j], r[i][j2], r[i + 1][j2], r[i + 1][j]};
                float[] c = scale(add(add(P[0], P[1]), add(P[2], P[3])), 0.25f);
                int k = kind(c, captain);
                if (k == OPEN) continue;
                float[][] N = new float[4][];
                int[][] ids = {{i, j}, {i, j2}, {i + 1, j2}, {i + 1, j}};
                for (int q = 0; q < 4; q++) {
                    float[] t = norm(vn[ids[q][0]][ids[q][1]]);
                    N[q] = inward ? scale(t, -1) : t;
                }
                JetMesh.B b = k == GLASSY ? glass : solid;
                if (b == null) continue;
                b.quad(P, N, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, k == GLASSY ? patch(GLASS) : map);
            }
    }

    // ------------------------------------------------------------------ small helpers
    static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    /** A thin flat plate (an airfoil-ish slab) through four corners, thickness th, both faces and the edges. */
    static void slab(JetMesh.B b, float[] p0, float[] p1, float[] p2, float[] p3, float th, JetMesh.UV map) {
        float[] n = norm(cross(sub(p2, p0), sub(p3, p1)));
        float[] h = scale(n, th / 2);
        float[][] top = {add(p0, h), add(p1, h), add(p2, h), add(p3, h)}, bot = {sub(p0, h), sub(p1, h), sub(p2, h), sub(p3, h)};
        float[][] nn = {n, n, n, n}, mn = {scale(n, -1), scale(n, -1), scale(n, -1), scale(n, -1)};
        float[] s = {0, 1, 1, 0}, t = {0, 0, 1, 1};
        b.quad(top, nn, s, t, map);
        b.quad(bot, mn, s, t, map);
        for (int e = 0; e < 4; e++) {
            int e2 = (e + 1) % 4;
            float[] mid = scale(add(top[e], top[e2]), 0.5f);
            float[] cen = scale(add(add(p0, p1), add(p2, p3)), 0.25f);
            float[] out = norm(sub(mid, cen));
            b.quad(new float[][]{top[e], top[e2], bot[e2], bot[e]}, new float[][]{out, out, out, out}, s, t, map);
        }
    }

    /** A loft along z of rounded-rectangle sections (cx, cy, half width, half height, exponent), closed at both ends. */
    static void pod(JetMesh.B b, float[][] secs, int n, JetMesh.UV side, JetMesh.UV capA, JetMesh.UV capB) {
        float[][][] r = new float[secs.length][n][];
        for (int i = 0; i < secs.length; i++) {
            float[] s = secs[i];
            for (int j = 0; j < n; j++) {
                double th = Math.PI * 2 * j / n;
                double e = 2.0 / s[5];
                r[i][j] = v(s[0] + s[3] * JetMesh.pw(Math.sin(th), e), s[1] + s[4] * JetMesh.pw(Math.cos(th), e), s[2]);
            }
        }
        b.loft(r, true, side, true, false);
        if (capA != null) b.cap(r[0], v(0, 0, -1), capA);
        if (capB != null) b.cap(r[secs.length - 1], v(0, 0, 1), capB);
    }

    // ------------------------------------------------------------------ the parts
    static void cockpitAndCabin(JetMesh.B b, JetMesh.B in, boolean captain) {
        // the inner shell (dark), seen through the doors and the glass: nose to the back of the cabin
        float back = captain ? 3.75f : 2.55f;
        hull(in, null, 0.955f, true, captain, -5.3f, back, patch(DARK));
        // rear bulkhead (normal) / the end of the cabin past the ramp (Captain)
        float[] s = at(back);
        float[][] ring = new float[RING][];
        for (int j = 0; j < RING; j++) ring[j] = sectionPoint(s, Math.PI * 2 * j / RING, 0.955f);
        in.cap(ring, v(0, 0, -1), patch(DARK));
        // floor
        b.box(v(-1.30f, 0.76f, -4.35f), v(1.30f, 0.83f, captain ? 2.30f : 2.45f), patch(FLOOR));
        // cockpit: two seats, the panel with its glare shield, the centre console, the cyclic sticks and collectives
        for (int sd = -1; sd <= 1; sd += 2) {
            float x = 0.45f * sd;
            b.box(v(x - 0.27f, 0.83f, -3.55f), v(x + 0.27f, 1.32f, -3.10f), patch(SEAT));          // seat pan base
            b.box(v(x - 0.29f, 1.32f, -3.40f), v(x + 0.29f, 1.44f, -2.95f), patch(SEAT));          // cushion
            b.box(v(x - 0.29f, 1.40f, -2.98f), v(x + 0.29f, 2.70f, -2.84f), patch(SEAT));          // back
            b.box(v(x - 0.16f, 2.52f, -2.96f), v(x + 0.16f, 2.86f, -2.86f), patch(SEAT));          // headrest
            b.tube(v(x, 0.83f, -4.05f), v(x, 1.55f, -4.15f), 0.03f, 0.025f, 6, patch(METAL), false, true);   // cyclic
            b.tube(v(x, 1.55f, -4.15f), v(x, 1.66f, -4.17f), 0.05f, 0.05f, 6, patch(RUBBER), true, true);
            b.tube(v(x + 0.34f * sd, 1.10f, -3.25f), v(x + 0.36f * sd, 1.50f, -3.75f), 0.025f, 0.025f, 6, patch(METAL), true, true);   // collective
        }
        b.box(v(-1.00f, 1.80f, -4.75f), v(1.00f, 2.25f, -4.40f), patch(PANEL));                   // instrument panel
        b.box(v(-1.04f, 2.25f, -4.80f), v(1.04f, 2.33f, -4.30f), patch(DARK));                    // glare shield
        b.box(v(-0.14f, 0.83f, -4.45f), v(0.14f, 1.60f, -3.30f), patch(PANEL));                   // centre console
    }

    static void windowFrames(JetMesh.B b) {
        // frame rings across the bubble and the sill line along each side
        for (float z : new float[]{-4.15f, -2.98f}) {
            float[] s = at(z);
            List<float[]> pts = new ArrayList<>();
            for (int j = -12; j <= 12; j++) {
                double th = Math.PI * j / 24.0;
                float[] p = sectionPoint(s, th, 1.012f);
                if (p[1] >= 1.97f) pts.add(p);
            }
            for (int i = 0; i < pts.size() - 1; i++) b.tube(pts.get(i), pts.get(i + 1), 0.04f, 0.04f, 6, patch(FRAME), false, false);
        }
        // the centre post down the windscreen
        List<float[]> post = new ArrayList<>();
        for (float z = -5.45f; z <= -2.95f; z += 0.25f) post.add(v(0, topY(z) + 0.01f, z));
        for (int i = 0; i < post.size() - 1; i++) b.tube(post.get(i), post.get(i + 1), 0.04f, 0.04f, 6, patch(FRAME), false, false);
        for (int sd = -1; sd <= 1; sd += 2) {
            List<float[]> sill = new ArrayList<>();
            for (float z = -5.35f; z <= -2.90f; z += 0.25f) sill.add(v(sd * (halfWidth(z, 1.97f) + 0.012f), 1.97f, z));
            for (int i = 0; i < sill.size() - 1; i++) b.tube(sill.get(i), sill.get(i + 1), 0.045f, 0.045f, 6, patch(FRAME), false, false);
        }
        // wipers
        for (int sd = -1; sd <= 1; sd += 2)
            b.tube(v(0.45f * sd, 2.02f, -5.08f), v(0.62f * sd, 2.42f, -4.86f), 0.018f, 0.018f, 5, patch(DARK), true, true);
    }

    static void engine(JetMesh.B b) {
        // the engine hump on the cabin roof: a long rounded fairing
        pod(b, new float[][]{
                {0, 3.00f, -2.60f, 0.30f, 0.10f, 2.5f},
                {0, 3.12f, -2.20f, 0.70f, 0.26f, 3.0f},
                {0, 3.24f, -1.50f, 0.86f, 0.40f, 3.4f},
                {0, 3.26f, 0.60f, 0.88f, 0.42f, 3.4f},
                {0, 3.18f, 1.60f, 0.78f, 0.34f, 3.0f},
                {0, 3.00f, 2.50f, 0.50f, 0.20f, 2.6f},
                {0, 2.92f, 3.20f, 0.20f, 0.10f, 2.2f}}, 20, AUTO, AUTO, AUTO);
        for (int sd = -1; sd <= 1; sd += 2) {
            // intakes either side at the front of the hump (dark mesh screens)
            b.box(v(0.74f * sd - (sd > 0 ? 0 : 0.10f), 3.06f, -1.60f), v(0.74f * sd + (sd > 0 ? 0.10f : 0), 3.42f, -0.80f), patch(INTAKE));
            // exhausts angled back and out
            b.tube(v(0.70f * sd, 3.30f, 1.20f), v(1.02f * sd, 3.42f, 2.05f), 0.20f, 0.17f, 12, patch(METAL), true, false);
            b.tube(v(1.02f * sd, 3.42f, 2.05f), v(1.00f * sd, 3.42f, 1.95f), 0.15f, 0.15f, 12, patch(SOOT), false, true);
        }
        // mast, swashplate and pitch links (the rotor head itself turns: ROTOR)
        b.tube(v(0, 3.55f, MAST_Z_D), v(0, ROTOR_Y_D - 0.02f, MAST_Z_D), 0.13f, 0.11f, 12, patch(METAL), false, false);
        b.tube(v(0, 3.78f, MAST_Z_D), v(0, 3.86f, MAST_Z_D), 0.34f, 0.34f, 16, patch(METAL), true, true);
        b.tube(v(0, 3.50f, MAST_Z_D), v(0, 3.66f, MAST_Z_D), 0.40f, 0.30f, 16, AUTO, true, true);   // the mast fairing
        // anti-collision light on the hump, a blade antenna under the belly
        b.tube(v(0, 3.66f, 1.95f), v(0, 3.74f, 1.95f), 0.06f, 0.05f, 8, patch(LAMP), false, true);
        b.box(v(-0.02f, 0.40f, 0.30f), v(0.02f, 0.73f, 0.80f), patch(ANTENNA));
    }

    static void tail(JetMesh.B b) {
        // fin: swept, thick at the root, the tail rotor gearbox on its left side
        float[] r0 = v(0, 2.85f, 6.70f), r1 = v(0, 2.85f, 8.05f), t1 = v(0, 4.55f, 8.40f), t0 = v(0, 4.55f, 7.75f);
        slab(b, v(0, r0[1], r0[2]), v(0, r1[1], r1[2]), v(0, t1[1], t1[2]), v(0, t0[1], t0[2]), 0.16f, AUTO);
        float[] g = TAIL_HUB_D;
        b.tube(v(-0.08f, g[1], g[2]), v(g[0] + 0.05f, g[1], g[2]), 0.18f, 0.14f, 12, patch(METAL), true, false);   // gearbox
        b.tube(v(0, 3.4f, 7.2f), v(0, 4.4f, 7.9f), 0.06f, 0.06f, 8, patch(METAL), false, false);                // drive shaft cover
        // horizontal stabiliser
        for (int sd = -1; sd <= 1; sd += 2)
            slab(b, v(0.20f * sd, 2.70f, 6.05f), v(1.55f * sd, 2.74f, 6.30f), v(1.55f * sd, 2.74f, 6.80f), v(0.20f * sd, 2.70f, 6.95f), 0.10f, AUTO);
        // the tail skid
        b.tube(v(0, 2.45f, 7.6f), v(0, 2.05f, 7.95f), 0.04f, 0.035f, 6, patch(SKID), false, true);
    }

    static void skids(JetMesh.B b) {
        for (int sd = -1; sd <= 1; sd += 2) {
            float x = 1.28f * sd;
            List<float[]> pts = new ArrayList<>();
            pts.add(v(x, 0.62f, -4.05f));
            pts.add(v(x, 0.38f, -3.90f));
            pts.add(v(x, 0.16f, -3.60f));
            pts.add(v(x, 0.07f, -3.20f));
            pts.add(v(x, 0.07f, 2.40f));
            pts.add(v(x, 0.10f, 2.65f));
            for (int i = 0; i < pts.size() - 1; i++) b.tube(pts.get(i), pts.get(i + 1), 0.075f, 0.075f, 10, patch(SKID), i == 0, i == pts.size() - 2);
            // cross tubes up to the belly, with a bend
            for (float z : new float[]{-2.30f, 1.30f}) {
                b.tube(v(x, 0.07f, z), v(0.98f * sd, 0.55f, z), 0.07f, 0.07f, 10, patch(SKID), false, false);
                b.tube(v(0.98f * sd, 0.55f, z), v(0.70f * sd, 0.78f, z), 0.07f, 0.07f, 10, patch(SKID), false, true);
            }
            // step
            b.box(v(x - 0.06f, 0.30f, -0.80f), v(x + 0.06f, 0.36f, -0.10f), patch(METAL));
        }
    }

    static void stubWings(JetMesh.B b) {
        for (int sd = -1; sd <= 1; sd += 2) {
            // the wing: from the hull below the rear of the door out to the pod, a little anhedral
            slab(b, v(1.30f * sd, 1.05f, 1.15f), v(2.75f * sd, 0.98f, 1.30f), v(2.75f * sd, 0.98f, 1.95f), v(1.30f * sd, 1.05f, 2.15f), 0.16f, AUTO);
            b.tube(v(1.05f * sd, 0.92f, 1.65f), v(2.30f * sd, 0.95f, 1.62f), 0.05f, 0.05f, 6, patch(METAL), false, false);   // strut
            // pylon and the gun pod under the tip: a long rounded pod with a barrel out of its nose (gun mount)
            b.box(v(2.48f * sd - 0.05f, 0.70f, 1.30f), v(2.48f * sd + 0.05f, 0.94f, 1.90f), patch(METAL));
            float x = 2.48f * sd;
            pod(b, new float[][]{
                    {x, 0.55f, 0.35f, 0.06f, 0.06f, 2f},
                    {x, 0.55f, 0.55f, 0.15f, 0.15f, 2f},
                    {x, 0.55f, 1.00f, 0.19f, 0.19f, 2f},
                    {x, 0.55f, 2.20f, 0.19f, 0.19f, 2f},
                    {x, 0.55f, 2.55f, 0.12f, 0.12f, 2f}}, 12, patch(POD), patch(SOOT), patch(POD));
            b.tube(v(x, 0.55f, 0.36f), v(x, 0.55f, -0.40f), 0.035f, 0.035f, 8, patch(METAL), false, true);   // the pod gun's barrel
            b.tube(v(x, 0.55f, -0.40f), v(x, 0.55f, -0.46f), 0.05f, 0.05f, 8, patch(SOOT), true, true);
        }
    }

    /** A pintle post (final units) from the floor up to the mount at (x, top, z), with a socket on top: the Captain's ramp gun. */
    static void pintle(JetMesh.B b, float x, float z, float floor, float top) {
        b.tube(v(x, floor, z), v(x, top - 0.12f, z), 0.055f, 0.048f, 8, patch(METAL), true, false);
        b.tube(v(x, top - 0.14f, z), v(x, top, z), 0.085f, 0.085f, 10, patch(DARK), true, true);
        b.tube(v(x, floor, z), v(x - 0.30f, floor, z + 0.30f), 0.035f, 0.035f, 6, patch(METAL), false, true);   // brace foot
    }

    /**
     * War spec 07B: a door gun's open swing arm (final units): a thin post at the floor edge, an arm out over the open side to
     * the mount at (x, top, z) and the socket. Nothing else stands between the guns.
     */
    static void swingArm(JetMesh.B b, float x, float z, float floor, float top) {
        float sd = Math.signum(x), px = x - sd * 0.26f, ay = top - 0.20f;
        b.tube(v(px, floor, z), v(px, ay + 0.04f, z), 0.055f, 0.048f, 8, patch(METAL), true, true);       // post
        b.tube(v(px, ay, z), v(x, ay, z), 0.045f, 0.045f, 8, patch(METAL), true, true);                   // the arm out
        b.tube(v(x, ay - 0.02f, z), v(x, top, z), 0.085f, 0.085f, 10, patch(DARK), true, true);           // the socket
        b.tube(v(px, floor, z - 0.32f), v(px, floor + 0.55f, z), 0.03f, 0.03f, 6, patch(METAL), true, false);   // braces fore and aft
        b.tube(v(px, floor, z + 0.32f), v(px, floor + 0.55f, z), 0.03f, 0.03f, 6, patch(METAL), true, false);
    }

    /** War spec 07B: the troop bench down the middle of the cabin (final units): two rows back to back, facing out to the open sides. */
    static void bench(JetMesh.B b, float floor, float z0, float z1) {
        b.box(v(-0.62f, floor, z0), v(0.62f, floor + 0.10f, z1), patch(METAL));                // the base rail
        b.box(v(-0.60f, floor + 0.48f, z0), v(0.60f, floor + 0.60f, z1), patch(SEAT));         // the seat (a sitter's hips are 0.62 up)
        for (float z : new float[]{z0 + 0.12f, (z0 + z1) / 2f, z1 - 0.12f}) {
            for (int sd = -1; sd <= 1; sd += 2) b.box(v(0.40f * sd - 0.04f, floor + 0.10f, z - 0.04f), v(0.40f * sd + 0.04f, floor + 0.48f, z + 0.04f), patch(METAL));   // legs
            b.tube(v(0, floor + 0.60f, z), v(0, floor + 1.25f, z), 0.035f, 0.035f, 6, patch(METAL), true, true);   // the back's posts
        }
        // the shared back: two thin rails (a tube frame like a real troop seat), so you can see through the cabin over the bench
        for (float y : new float[]{floor + 0.85f, floor + 1.22f})
            b.tube(v(0, y, z0), v(0, y, z1), 0.04f, 0.04f, 6, patch(SEAT), true, true);
    }

    static void antenna(JetMesh.B b, boolean captain) {
        if (captain) {
            b.tube(v(0, 2.95f, 3.40f), v(0, 4.95f, 3.65f), 0.035f, 0.015f, 6, patch(ANTENNA), true, true);   // the Captain's tall antenna (design units)
            b.tube(v(0, 4.95f, 3.65f), v(0, 5.02f, 3.66f), 0.035f, 0.035f, 6, patch(TRIM), true, true);
        } else b.tube(v(0, 2.95f, 3.40f), v(0, 3.60f, 3.55f), 0.03f, 0.015f, 6, patch(ANTENNA), true, true);
    }

    /** The Captain's open rear ramp: lowered, with its hinge at the cabin floor's end. */
    static void ramp(JetMesh.B b) {
        slab(b, v(-1.05f, 0.80f, 2.20f), v(1.05f, 0.80f, 2.20f), v(1.00f, 0.38f, 3.55f), v(-1.00f, 0.38f, 3.55f), 0.08f, patch(FLOOR));
        for (int sd = -1; sd <= 1; sd += 2)
            b.tube(v(1.0f * sd, 0.84f, 2.25f), v(0.98f * sd, 0.42f, 3.50f), 0.035f, 0.035f, 6, patch(METAL), true, true);   // its side rails
    }

    // ------------------------------------------------------------------ rotor parts (built round their own hub)
    static JetMesh.Part rotor() {
        JetMesh.B b = new JetMesh.B(false);
        b.tube(v(0, -0.10f, 0), v(0, 0.12f, 0), 0.36f, 0.34f, 16, patch(METAL), true, true);   // hub
        b.tube(v(0, 0.12f, 0), v(0, 0.30f, 0), 0.12f, 0.08f, 10, patch(METAL), false, true);   // the hub cap
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 2 * k;
            float cx = (float) Math.sin(a), cz = -(float) Math.cos(a);   // blade direction
            float px = -cz, pz = cx;                                      // chord direction (leading edge)
            // grip
            b.tube(v(cx * 0.30f, 0, cz * 0.30f), v(cx * 0.75f, 0, cz * 0.75f), 0.09f, 0.07f, 10, patch(METAL), false, true);
            // the blade: an airfoil (thick at the leading edge) lofted along the span with a little twist and a yellow tip
            int n = 7;
            float[][][] rings = new float[n][][];
            for (int i = 0; i < n; i++) {
                float rr = 0.70f + (ROTOR_R_D - 0.70f) * i / (n - 1);
                float ch = 0.42f, th = i == 0 ? 0.07f : 0.055f;
                float tw = (float) Math.toRadians(8 - 6.0 * i / (n - 1));
                float[][] af = {{0.50f, 0}, {0.30f, 0.6f}, {-0.10f, 0.5f}, {-0.50f, 0.04f}, {-0.10f, -0.3f}, {0.30f, -0.4f}};
                rings[i] = new float[af.length][];
                for (int q = 0; q < af.length; q++) {
                    float c = af[q][0] * ch, h = af[q][1] * th;
                    float cc = c * (float) Math.cos(tw) - h * (float) Math.sin(tw), hh = c * (float) Math.sin(tw) + h * (float) Math.cos(tw);
                    rings[i][q] = v(cx * rr + px * cc, hh - 0.02f * rr / ROTOR_R_D, cz * rr + pz * cc);
                }
            }
            b.loft(rings, true, patch(BLADE), true, false);
            b.cap(rings[n - 1], v(cx, 0, cz), patch(TIP));
            // the yellow tip band
            float[][][] tip = new float[2][][];
            for (int i = 0; i < 2; i++) {
                tip[i] = new float[rings[n - 1].length][];
                for (int q = 0; q < rings[n - 1].length; q++) {
                    float[] p = rings[n - 1][q];
                    float back = i == 0 ? 0.55f : 0.0f;
                    tip[i][q] = v(p[0] - cx * back, p[1] + 0.004f, p[2] - cz * back);
                }
            }
            float[][][] tipGrow = new float[2][][];
            for (int i = 0; i < 2; i++) {
                tipGrow[i] = new float[tip[i].length][];
                float[] cen = v(cx * (ROTOR_R_D - (i == 0 ? 0.55f : 0f)), 0, cz * (ROTOR_R_D - (i == 0 ? 0.55f : 0f)));
                for (int q = 0; q < tip[i].length; q++) tipGrow[i][q] = add(cen, scale(sub(tip[i][q], cen), 1.06f));
            }
            b.loft(tipGrow, true, patch(TIP), true, false);
        }
        scaleAll(b, ROTOR_SCALE);
        return b.done();
    }

    /** A see-through disc (both faces), radius 1 at y 0, a thin rim darker: scaled to each rotor by the renderer. */
    static JetMesh.Part disc(int n) {
        JetMesh.B b = new JetMesh.B(false);
        float[] up = {0, 1, 0}, down = {0, -1, 0};
        for (int j = 0; j < n; j++) {
            double a0 = Math.PI * 2 * j / n, a1 = Math.PI * 2 * (j + 1) / n;
            float[] p0 = v((float) Math.sin(a0) * 0.12f, 0, -(float) Math.cos(a0) * 0.12f), p1 = v((float) Math.sin(a1) * 0.12f, 0, -(float) Math.cos(a1) * 0.12f);
            float[] q0 = v((float) Math.sin(a0), 0, -(float) Math.cos(a0)), q1 = v((float) Math.sin(a1), 0, -(float) Math.cos(a1));
            b.quad(new float[][]{p0, p1, q1, q0}, new float[][]{up, up, up, up}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(DISC));
            b.quad(new float[][]{p0, p1, q1, q0}, new float[][]{down, down, down, down}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(DISC));
        }
        return b.done();
    }

    static JetMesh.Part tailRotor() {
        JetMesh.B b = new JetMesh.B(false);
        b.tube(v(-0.06f, 0, 0), v(0.10f, 0, 0), 0.12f, 0.12f, 10, patch(METAL), true, true);
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 2 * k;
            float cy = (float) Math.cos(a), cz = (float) Math.sin(a);
            slab(b, v(0, cy * 0.10f - cz * 0.09f, cz * 0.10f + cy * 0.09f), v(0, cy * TAIL_R_D - cz * 0.08f, cz * TAIL_R_D + cy * 0.08f),
                    v(0, cy * TAIL_R_D + cz * 0.08f, cz * TAIL_R_D - cy * 0.08f), v(0, cy * 0.10f + cz * 0.09f, cz * 0.10f - cy * 0.09f), 0.035f, patch(BLADE));
        }
        scaleAll(b, ROTOR_SCALE);
        return b.done();
    }

    // ------------------------------------------------------------------ build once
    public static final JetMesh.Part BODY, BODY_CAPTAIN, GLASS_PART, INSIDE, INSIDE_CAPTAIN, ROTOR, DISC_PART, TAIL_ROTOR;

    static {
        long t0 = System.nanoTime();
        JetMesh.B glass = new JetMesh.B(false);
        JetMesh.B[] bodies = new JetMesh.B[2], insides = new JetMesh.B[2];
        for (int c = 0; c < 2; c++) {
            boolean captain = c == 1;
            JetMesh.B b = new JetMesh.B(false), in = new JetMesh.B(false);
            hull(b, captain ? null : glass, 1f, false, captain, -99f, 99f, AUTO);
            if (!captain) grow(glass);
            // the nose tip and the tail end
            float[][] tail = new float[RING][];
            for (int j = 0; j < RING; j++) tail[j] = sectionPoint(ST[ST.length - 1], Math.PI * 2 * j / RING, 1f);
            b.cap(tail, v(0, 0, 1), AUTO);
            cockpitAndCabin(b, in, captain);
            windowFrames(b);
            engine(b);
            tail(b);
            skids(b);
            stubWings(b);
            antenna(b, captain);
            if (captain) ramp(b);
            // everything above is the phase 7 shape in design units: grow it to the bigger, roomier final size (spec 07B)
            grow(b);
            grow(in);
            // the open cabin's fittings, in final units: the door guns' swing arms (no door frames, posts or panels any more)
            // and the troop bench down the middle
            float floor = (float) ethan.warmachines.entity.Helicopter.FEET_Y;
            for (double[] g : ethan.warmachines.entity.Helicopter.DOOR_GUN) swingArm(b, (float) g[0], (float) g[2], floor, (float) g[1]);
            bench(b, floor, (float) ethan.warmachines.entity.Helicopter.BENCH_Z0, (float) ethan.warmachines.entity.Helicopter.BENCH_Z1);
            if (captain) {
                double[] rg = ethan.warmachines.entity.Helicopter.RAMP_GUN;
                pintle(b, 0f, (float) rg[2], 0.72f * SY, (float) rg[1]);
            }
            bodies[c] = b;
            insides[c] = in;
        }
        BODY = bodies[0].done();
        BODY_CAPTAIN = bodies[1].done();
        GLASS_PART = glass.done();
        INSIDE = insides[0].done();
        INSIDE_CAPTAIN = insides[1].done();
        ROTOR = rotor();
        DISC_PART = disc(48);
        TAIL_ROTOR = tailRotor();
        System.out.println("[warmachines] helicopter mesh ready: " + triangles() + " triangles in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
    }

    public static int triangles() {
        return BODY.triangles() + GLASS_PART.triangles() + INSIDE.triangles() + ROTOR.triangles() + DISC_PART.triangles() + TAIL_ROTOR.triangles();
    }
}
