package ethan.warmachines.client;

import java.util.ArrayList;
import java.util.List;

/**
 * The fighter jet's triangle mesh (war phase 3, SPEC-03): built ONCE in code into float arrays, then only transformed
 * and submitted each frame (JetRenderer). A stylised F-22 class jet, 15 blocks long, 10 wide, 4.5 high.
 *
 * Mesh space (blocks): +x right wing, +y up, -z nose; y = 0 is the ground under the wheels with the gear down.
 * Parts: fuselage lofted from 18 key cross-sections (each a smooth 16-sided rounded shape, eased between stations),
 * canopy bubble (its own translucent pass), swept wings with thickness (sharp leading edge, blunter trailing edge),
 * leading-edge strakes, wingtip rails, pylons, swept tailplanes, two fins canted 12 degrees, side intakes with dark
 * ducts, twin nozzles (ring, inner wall, exhaust cone), landing gear (three separate parts, they swing up into the
 * body), a seated pilot (helmet, visor, oxygen mask, flight suit, seat), afterburner cones (full bright).
 *
 * Texture (gen_assets.py makes jet.png 256x256; the two must agree): planar mapping by the facing of each quad:
 * top view u 0..96 / v 0..128, bottom view u 96..192 / v 0..128, right side v 128..192, left side v 192..256, and
 * 16x16 colour patches at u 192..256 for glass, ducts, metal, tyres, the pilot.
 */
public final class JetMesh {
    private JetMesh() {}

    /** A finished part: per vertex x y z u v nx ny nz (textured) or x y z r g b a (coloured, 0..1). Quads. */
    public static final class Part {
        public final float[] v;
        public final int vertices;
        public final boolean coloured;
        Part(float[] v, int n, boolean coloured) { this.v = v; this.vertices = n; this.coloured = coloured; }
        public int triangles() { return vertices / 2; }
    }

    // ------------------------------------------------------------------ texture layout (px of 256)
    static final float X_HALF = 5.2f, Z_HALF = 7.6f, Y_TOP = 4.8f;
    static final float[] GLASS = {192, 0, 208, 16}, DUCT = {208, 0, 224, 16}, METAL = {224, 0, 256, 32},
            SOOT = {192, 16, 208, 32}, GEAR = {208, 16, 224, 32}, TIRE = {192, 32, 208, 48}, HELMET = {208, 32, 224, 48},
            VISOR = {224, 32, 240, 48}, MASK = {240, 32, 256, 48}, SUIT = {192, 48, 208, 64}, FRAME = {208, 48, 224, 64},
            RAIL = {224, 48, 240, 64}, SEAT = {240, 48, 256, 64},
            MSL = {192, 64, 208, 80}, BAND = {208, 64, 224, 80}, SEEKER = {224, 64, 240, 80}, OLIVE = {240, 64, 256, 80},
            FIN = {192, 80, 208, 96}, MUZZLE = {208, 80, 224, 96};

    interface UV { void uv(float[] p, float[] n, float s, float t, float[] out); }

    /** Changes a vertex in place: its position p and its normal n. */
    interface Mapper { void map(float[] p, float[] n); }

    /** Planar projection chosen by the quad's facing (panel lines run along the body). */
    static final UV AUTO = (p, n, s, t, out) -> {
        if (Math.abs(n[1]) >= 0.55f) {
            float u = (p[0] + X_HALF) / (2 * X_HALF) * 96f, v = (p[2] + Z_HALF) / (2 * Z_HALF) * 128f;
            if (n[1] < 0) u += 96f;
            out[0] = clamp(u, n[1] < 0 ? 96.5f : 0.5f, n[1] < 0 ? 191.5f : 95.5f) / 256f;
            out[1] = clamp(v, 0.5f, 127.5f) / 256f;
        } else {
            boolean right = Math.abs(n[0]) > 0.1f ? n[0] > 0 : p[0] >= 0;
            float u = right ? (Z_HALF - p[2]) / (2 * Z_HALF) * 256f : (p[2] + Z_HALF) / (2 * Z_HALF) * 256f;
            float v = (Y_TOP - p[1]) / Y_TOP * 64f;
            out[0] = clamp(u, 0.5f, 255.5f) / 256f;
            out[1] = (clamp(v, 0.5f, 63.5f) + (right ? 128f : 192f)) / 256f;
        }
    };

    static UV patch(float[] r) {
        return (p, n, s, t, out) -> {
            out[0] = (r[0] + 1 + s * (r[2] - r[0] - 2)) / 256f;
            out[1] = (r[1] + 1 + t * (r[3] - r[1] - 2)) / 256f;
        };
    }

    static float clamp(float x, float a, float b) { return x < a ? a : Math.min(x, b); }

    // ------------------------------------------------------------------ builder
    static final class B {
        private float[] a = new float[4096];
        private int n;   // floats used
        final boolean coloured;
        private final float[] uv = new float[2];
        B(boolean coloured) { this.coloured = coloured; }

        private void put(float... f) {
            if (n + f.length > a.length) a = java.util.Arrays.copyOf(a, a.length * 2);
            System.arraycopy(f, 0, a, n, f.length);
            n += f.length;
        }

        Part done() { return new Part(java.util.Arrays.copyOf(a, n), n / 8 * (coloured ? 1 : 1), coloured); }

        /** Moves every vertex built so far (position and normal, textured parts only); the texture coordinates stay. */
        void mapAll(Mapper m) {
            float[] p = new float[3], q = new float[3];
            for (int i = 0; i + 8 <= n; i += 8) {
                p[0] = a[i]; p[1] = a[i + 1]; p[2] = a[i + 2];
                q[0] = a[i + 5]; q[1] = a[i + 6]; q[2] = a[i + 7];
                m.map(p, q);
                a[i] = p[0]; a[i + 1] = p[1]; a[i + 2] = p[2];
                a[i + 5] = q[0]; a[i + 6] = q[1]; a[i + 7] = q[2];
            }
        }

        /** One quad; corners in any winding: it is turned so its front faces where the normals point. */
        void quad(float[][] P, float[][] N, float[] S, float[] T, UV map) {
            float[] w = cross(sub(P[2], P[0]), sub(P[3], P[1]));
            float[] ns = add(add(N[0], N[1]), add(N[2], N[3]));
            int[] order = dot(w, ns) < 0 ? new int[]{0, 3, 2, 1} : new int[]{0, 1, 2, 3};
            float[] face = norm(ns);
            for (int k : order) {
                map.uv(P[k], face, S[k], T[k], uv);
                put(P[k][0], P[k][1], P[k][2], uv[0], uv[1], N[k][0], N[k][1], N[k][2]);
            }
        }

        /** A triangle (as a quad with the last corner twice). */
        void tri(float[] p0, float[] p1, float[] p2, float[] n, UV map, float s, float t) {
            quad(new float[][]{p0, p1, p2, p2}, new float[][]{n, n, n, n}, new float[]{s, s, s, s}, new float[]{t, t, t, t}, map);
        }

        /** Coloured quad, both sides (for the glowing afterburner). */
        void cquad(float[][] P, float[][] C) {
            for (int[] o : new int[][]{{0, 1, 2, 3}, {0, 3, 2, 1}})
                for (int k : o) put(P[k][0], P[k][1], P[k][2], C[k][0], C[k][1], C[k][2], C[k][3], 0f);
        }

        /**
         * A loft: rings[i][j] = point j of cross-section i. Smooth normals (averaged over the faces around each point),
         * turned to face away from each ring's centre (or toward it when inward, for duct walls).
         */
        void loft(float[][][] rings, boolean closed, UV map, boolean smooth, boolean inward) {
            int ns = rings.length, nr = rings[0].length;
            int segs = closed ? nr : nr - 1;
            float[][] cent = new float[ns][];
            for (int i = 0; i < ns; i++) {
                float[] c = new float[3];
                for (float[] p : rings[i]) { c[0] += p[0]; c[1] += p[1]; c[2] += p[2]; }
                cent[i] = new float[]{c[0] / nr, c[1] / nr, c[2] / nr};
            }
            float[][][] vn = new float[ns][nr][3];
            float[][][] fn = new float[ns - 1][segs][];
            for (int i = 0; i < ns - 1; i++)
                for (int j = 0; j < segs; j++) {
                    int j2 = (j + 1) % nr;
                    float[] p0 = rings[i][j], p1 = rings[i][j2], p2 = rings[i + 1][j2], p3 = rings[i + 1][j];
                    float[] f = cross(sub(p2, p0), sub(p3, p1));
                    if (len(f) < 1e-9f) f = cross(sub(p1, p0), sub(p3, p0));
                    float[] mid = scale(add(add(p0, p1), add(p2, p3)), 0.25f);
                    float[] out = sub(mid, scale(add(cent[i], cent[i + 1]), 0.5f));
                    if ((dot(f, out) < 0) != inward) f = scale(f, -1);
                    f = norm(f);
                    fn[i][j] = f;
                    for (int[] ij : new int[][]{{i, j}, {i, j2}, {i + 1, j2}, {i + 1, j}}) {
                        float[] t = vn[ij[0]][ij[1]];
                        t[0] += f[0]; t[1] += f[1]; t[2] += f[2];
                    }
                }
            for (int i = 0; i < ns - 1; i++)
                for (int j = 0; j < segs; j++) {
                    int j2 = (j + 1) % nr;
                    float[][] P = {rings[i][j], rings[i][j2], rings[i + 1][j2], rings[i + 1][j]};
                    float[][] N;
                    if (smooth) {
                        N = new float[4][];
                        int[][] ids = {{i, j}, {i, j2}, {i + 1, j2}, {i + 1, j}};
                        for (int k = 0; k < 4; k++) {
                            float[] t = vn[ids[k][0]][ids[k][1]];
                            N[k] = len(t) < 1e-6f ? fn[i][j] : norm(t);
                        }
                    } else N = new float[][]{fn[i][j], fn[i][j], fn[i][j], fn[i][j]};
                    float s0 = (float) j / segs, s1 = (float) (j + 1) / segs, t0 = (float) i / (ns - 1), t1 = (float) (i + 1) / (ns - 1);
                    quad(P, N, new float[]{s0, s1, s1, s0}, new float[]{t0, t0, t1, t1}, map);
                }
        }

        /** Closes a ring with a flat fan facing along normal. */
        void cap(float[][] ring, float[] normal, UV map) {
            float[] c = new float[3];
            for (float[] p : ring) { c[0] += p[0]; c[1] += p[1]; c[2] += p[2]; }
            c = scale(c, 1f / ring.length);
            for (int j = 0; j < ring.length; j++) tri(c, ring[j], ring[(j + 1) % ring.length], normal, map, 0.5f, 0.5f);
        }

        /** A tube from a to b (radius r0 at a, r1 at b), segs sides, optional flat caps. */
        void tube(float[] a, float[] b, float r0, float r1, int segs, UV map, boolean capA, boolean capB) {
            float[] ax = norm(sub(b, a));
            float[] up = Math.abs(ax[1]) > 0.9f ? new float[]{1, 0, 0} : new float[]{0, 1, 0};
            float[] u = norm(cross(ax, up)), v = cross(u, ax);
            float[][][] rings = new float[2][segs][];
            for (int j = 0; j < segs; j++) {
                double th = Math.PI * 2 * j / segs;
                float cu = (float) Math.cos(th), sv = (float) Math.sin(th);
                rings[0][j] = add(a, add(scale(u, cu * r0), scale(v, sv * r0)));
                rings[1][j] = add(b, add(scale(u, cu * r1), scale(v, sv * r1)));
            }
            loft(rings, true, map, true, false);
            if (capA && r0 > 0) cap(rings[0], scale(ax, -1), map);
            if (capB && r1 > 0) cap(rings[1], ax, map);
        }

        /** An ellipsoid (or a piece of one): latitudes lat0..lat1, longitudes lon0..lon1 (degrees, lon 0 = -z front). */
        void ellipsoid(float[] c, float rx, float ry, float rz, float lat0, float lat1, float lon0, float lon1, int nl, int nm, UV map) {
            float[][][] rings = new float[nl + 1][nm + 1][];
            for (int i = 0; i <= nl; i++) {
                double la = Math.toRadians(lat0 + (lat1 - lat0) * i / nl);
                for (int j = 0; j <= nm; j++) {
                    double lo = Math.toRadians(lon0 + (lon1 - lon0) * j / nm);
                    rings[i][j] = new float[]{c[0] + rx * (float) (Math.cos(la) * Math.sin(lo)), c[1] + ry * (float) Math.sin(la),
                            c[2] - rz * (float) (Math.cos(la) * Math.cos(lo))};
                }
            }
            // the centre for facing out is the ellipsoid centre, not each ring's
            loftAbout(rings, c, map);
        }

        private void loftAbout(float[][][] rings, float[] c, UV map) {
            int ns = rings.length, nr = rings[0].length;
            for (int i = 0; i < ns - 1; i++)
                for (int j = 0; j < nr - 1; j++) {
                    float[][] P = {rings[i][j], rings[i][j + 1], rings[i + 1][j + 1], rings[i + 1][j]};
                    float[][] N = new float[4][];
                    for (int k = 0; k < 4; k++) N[k] = norm(sub(P[k], c));
                    float s0 = (float) j / (nr - 1), s1 = (float) (j + 1) / (nr - 1), t0 = (float) i / (ns - 1), t1 = (float) (i + 1) / (ns - 1);
                    quad(P, N, new float[]{s0, s1, s1, s0}, new float[]{t0, t0, t1, t1}, map);
                }
        }

        /** A box from lo to hi (flat faces). */
        void box(float[] lo, float[] hi, UV map) {
            float[][][] rings = new float[2][4][];
            float[] xs = {lo[0], hi[0], hi[0], lo[0]}, ys = {hi[1], hi[1], lo[1], lo[1]};
            for (int i = 0; i < 2; i++) for (int j = 0; j < 4; j++) rings[i][j] = new float[]{xs[j], ys[j], i == 0 ? lo[2] : hi[2]};
            loft(rings, true, map, false, false);
            cap(rings[0], new float[]{0, 0, -1}, map);
            cap(rings[1], new float[]{0, 0, 1}, map);
        }
    }

    // ------------------------------------------------------------------ vector bits
    static float[] sub(float[] a, float[] b) { return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    static float[] add(float[] a, float[] b) { return new float[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]}; }
    static float[] scale(float[] a, float s) { return new float[]{a[0] * s, a[1] * s, a[2] * s}; }
    static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    static float[] cross(float[] a, float[] b) { return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    static float len(float[] a) { return (float) Math.sqrt(dot(a, a)); }
    static float[] norm(float[] a) { float l = len(a); return l < 1e-9f ? new float[]{0, 1, 0} : scale(a, 1f / l); }

    // ------------------------------------------------------------------ the fuselage
    /** Key cross-sections: z, centre height, half width, top half height, bottom half height, roundness exponent. */
    static final float[][] KEY = {
            {-7.50f, 1.74f, 0.00f, 0.00f, 0.00f, 2.0f},
            {-7.32f, 1.74f, 0.11f, 0.11f, 0.10f, 2.0f},
            {-6.95f, 1.74f, 0.25f, 0.25f, 0.22f, 2.0f},
            {-6.35f, 1.75f, 0.39f, 0.39f, 0.34f, 2.1f},
            {-5.60f, 1.77f, 0.51f, 0.50f, 0.44f, 2.2f},
            {-4.80f, 1.80f, 0.61f, 0.59f, 0.52f, 2.3f},
            {-4.00f, 1.83f, 0.68f, 0.63f, 0.58f, 2.4f},
            {-3.20f, 1.85f, 0.73f, 0.64f, 0.64f, 2.5f},
            {-2.40f, 1.86f, 0.81f, 0.63f, 0.70f, 2.6f},
            {-1.50f, 1.86f, 0.93f, 0.61f, 0.75f, 2.7f},
            {-0.50f, 1.86f, 1.02f, 0.59f, 0.78f, 2.7f},
            {0.80f, 1.86f, 1.08f, 0.56f, 0.79f, 2.7f},
            {2.20f, 1.86f, 1.10f, 0.53f, 0.77f, 2.7f},
            {3.60f, 1.85f, 1.08f, 0.50f, 0.73f, 2.6f},
            {4.90f, 1.84f, 1.04f, 0.47f, 0.67f, 2.5f},
            {6.00f, 1.83f, 1.00f, 0.44f, 0.60f, 2.4f},
            {6.60f, 1.82f, 0.98f, 0.42f, 0.55f, 2.4f},
            {6.95f, 1.82f, 0.96f, 0.40f, 0.52f, 2.4f}};
    static final int RING = 16;

    /** The eased (Catmull-Rom) cross-sections: 2 between each pair of key ones. */
    static float[][] stations() {
        List<float[]> out = new ArrayList<>();
        for (int i = 0; i < KEY.length - 1; i++) {
            float[] a = KEY[Math.max(0, i - 1)], b = KEY[i], c = KEY[i + 1], d = KEY[Math.min(KEY.length - 1, i + 2)];
            int steps = 2;
            for (int s = 0; s < steps; s++) {
                float t = (float) s / steps;
                float[] r = new float[6];
                for (int k = 0; k < 6; k++) {
                    float t2 = t * t, t3 = t2 * t;
                    r[k] = 0.5f * ((2 * b[k]) + (-a[k] + c[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t2 + (-a[k] + 3 * b[k] - 3 * c[k] + d[k]) * t3);
                }
                r[0] = b[0] + (c[0] - b[0]) * t;   // stations stay in order along the body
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

    static float pw(double x, double e) { return (float) (Math.signum(x) * Math.pow(Math.abs(x), e)); }

    static float[] sectionPoint(float[] s, double th) {
        double e = 2.0 / s[5];
        float x = s[2] * pw(Math.sin(th), e);
        double c = Math.cos(th);
        float y = s[1] + (c >= 0 ? s[3] : s[4]) * pw(c, e);
        return new float[]{x, y, s[0]};
    }

    /** Height of the top of the fuselage at z, x across. */
    static float topY(float z, float x) {
        float[] s = at(z);
        if (s[2] <= 0) return s[1];
        double f = Math.min(1.0, Math.abs(x) / s[2]);
        return s[1] + s[3] * (float) Math.pow(Math.max(0, 1 - Math.pow(f, s[5])), 1.0 / s[5]);
    }

    static void fuselage(B b) {
        float[][][] rings = new float[ST.length][RING][];
        for (int i = 0; i < ST.length; i++)
            for (int j = 0; j < RING; j++) rings[i][j] = sectionPoint(ST[i], Math.PI * 2 * j / RING);
        b.loft(rings, true, AUTO, true, false);
        b.cap(rings[ST.length - 1], new float[]{0, 0, 1}, patch(SOOT));   // the back end between the nozzles
    }

    // ------------------------------------------------------------------ canopy
    static final float[][] CANOPY = {   // z, half width, height above the spine
            {-4.78f, 0.10f, 0.03f}, {-4.50f, 0.33f, 0.24f}, {-4.10f, 0.46f, 0.45f}, {-3.60f, 0.52f, 0.57f},
            {-3.05f, 0.53f, 0.60f}, {-2.50f, 0.50f, 0.55f}, {-1.95f, 0.43f, 0.43f}, {-1.45f, 0.32f, 0.27f},
            {-1.05f, 0.18f, 0.12f}, {-0.80f, 0.05f, 0.02f}};
    /** War spec 07B: the bubble 12% wider and 12% taller than phase 2 (about 25% more room round the pilot's head). */
    static final float CANOPY_ROOM = 1.12f;
    static {
        for (float[] c : CANOPY) { c[1] *= CANOPY_ROOM; c[2] *= CANOPY_ROOM; }
    }
    static final int CRING = 12;

    static float[][] canopyRing(float z, float w, float h, float grow) {
        float[][] r = new float[CRING + 1][];
        float top = topY(z, 0) + h * grow;
        for (int j = 0; j <= CRING; j++) {
            double a = Math.toRadians(-90 + 180.0 * j / CRING);
            float x = w * grow * pw(Math.sin(a), 2 / 2.4);
            float yb = topY(z, Math.min(Math.abs(x), at(z)[2] * 0.98f)) - 0.03f;
            float yEdge = topY(z, w * grow) - 0.03f;
            float y = yEdge + (top - yEdge) * pw(Math.cos(a), 2 / 2.4);
            r[j] = new float[]{x, Math.max(y, yb), z};
        }
        return r;
    }

    static void canopy(B glass, B frame) {
        float[][][] rings = new float[CANOPY.length][][];
        for (int i = 0; i < CANOPY.length; i++) rings[i] = canopyRing(CANOPY[i][0], CANOPY[i][1], CANOPY[i][2], 1f);
        glass.loft(rings, false, patch(GLASS), true, false);
        // the frame bow behind the windscreen
        float z0 = -4.16f, z1 = -4.04f;
        float[] s0 = interpCanopy(z0), s1 = interpCanopy(z1);
        frame.loft(new float[][][]{canopyRing(z0, s0[1], s0[2], 1.05f), canopyRing(z1, s1[1], s1[2], 1.05f)}, false, patch(FRAME), true, false);
        // canopy sill rails along both sides
        for (int side = -1; side <= 1; side += 2) {
            float[][][] sill = new float[CANOPY.length][4][];
            for (int i = 0; i < CANOPY.length; i++) {
                float z = CANOPY[i][0], w = CANOPY[i][1] * 1.04f * side, y = topY(z, CANOPY[i][1]) - 0.03f;
                sill[i] = new float[][]{{w, y + 0.05f, z}, {w + 0.04f * side, y + 0.02f, z}, {w + 0.04f * side, y - 0.03f, z}, {w - 0.02f * side, y - 0.03f, z}};
            }
            frame.loft(sill, true, patch(FRAME), true, false);
        }
    }

    static float[] interpCanopy(float z) {
        for (int i = 0; i < CANOPY.length - 1; i++)
            if (z <= CANOPY[i + 1][0]) {
                float t = (z - CANOPY[i][0]) / (CANOPY[i + 1][0] - CANOPY[i][0]);
                return new float[]{z, CANOPY[i][1] + (CANOPY[i + 1][1] - CANOPY[i][1]) * t, CANOPY[i][2] + (CANOPY[i + 1][2] - CANOPY[i][2]) * t};
            }
        return CANOPY[CANOPY.length - 1];
    }

    // ------------------------------------------------------------------ flying surfaces
    static final float[] AF_F = {0f, 0.03f, 0.10f, 0.22f, 0.38f, 0.55f, 0.72f, 0.86f, 1.0f};
    static final float[] AF_H = {0f, 0.34f, 0.64f, 0.89f, 1.0f, 0.93f, 0.74f, 0.46f, 0.14f};   // sharp front, blunter back

    /**
     * A lifting surface between sections; each section = {x, y, z of the leading edge, chord, thickness, tx, ty, tz}
     * (t = thickness direction). Chord runs along +z. Capped at the last section.
     */
    static void surface(B b, float[][] sec, UV map) {
        int nr = AF_F.length * 2 - 1;   // leading edge shared, blunt trailing edge has a top and a bottom point
        float[][][] rings = new float[sec.length][nr][];
        for (int i = 0; i < sec.length; i++) {
            float[] s = sec[i];
            int j = 0;
            for (int k = 0; k < AF_F.length; k++) rings[i][j++] = afPoint(s, AF_F[k], AF_H[k] * 0.5f);
            for (int k = AF_F.length - 1; k >= 1; k--) rings[i][j++] = afPoint(s, AF_F[k], -AF_H[k] * 0.4f);
        }
        b.loft(rings, true, map, true, false);
        float[] last = sec[sec.length - 1], prev = sec[sec.length - 2];
        b.cap(rings[sec.length - 1], norm(new float[]{last[0] - prev[0], last[1] - prev[1], 0}), map);
    }

    static float[] afPoint(float[] s, float f, float h) {
        float t = h * s[4];
        return new float[]{s[0] + s[5] * t, s[1] + s[6] * t, s[2] + f * s[3] + s[7] * t};
    }

    static void wings(B b) {
        for (int side = -1; side <= 1; side += 2) {
            // main wing: 49 degree sweep, slight droop toward the tip
            surface(b, new float[][]{
                    {0.85f * side, 1.70f, -1.60f, 5.90f, 0.22f, 0, 1, 0},
                    {2.95f * side, 1.61f, 0.81f, 3.66f, 0.14f, 0, 1, 0},
                    {5.00f * side, 1.52f, 3.00f, 1.50f, 0.07f, 0, 1, 0}}, AUTO);
            // leading-edge strake from the nose chine into the wing root
            surface(b, new float[][]{
                    {0.50f * side, 1.86f, -5.10f, 4.30f, 0.06f, 0, 1, 0},
                    {1.22f * side, 1.80f, -1.95f, 1.10f, 0.05f, 0, 1, 0}}, AUTO);
            // tailplane
            surface(b, new float[][]{
                    {0.90f * side, 1.66f, 4.70f, 2.55f, 0.10f, 0, 1, 0},
                    {3.25f * side, 1.60f, 6.25f, 1.10f, 0.04f, 0, 1, 0}}, AUTO);
            // fin, canted 12 degrees outward
            float cs = (float) Math.cos(Math.toRadians(12)), sn = (float) Math.sin(Math.toRadians(12));
            float tx = cs, ty = -sn * side;
            surface(b, new float[][]{
                    {0.72f * side, 2.14f, 3.70f, 3.00f, 0.13f, tx, ty, 0},
                    {(0.72f + 1.15f * sn) * side, 2.14f + 1.15f * cs, 4.75f, 2.05f, 0.09f, tx, ty, 0},
                    {(0.72f + 2.30f * sn) * side, 2.14f + 2.30f * cs, 5.75f, 1.12f, 0.05f, tx, ty, 0}}, AUTO);
            // wingtip rail (empty: the 4 missiles ride on the underwing launchers)
            b.tube(new float[]{5.06f * side, 1.52f, 2.30f}, new float[]{5.06f * side, 1.52f, 2.75f}, 0.0f, 0.075f, 8, patch(RAIL), false, false);
            b.tube(new float[]{5.06f * side, 1.52f, 2.75f}, new float[]{5.06f * side, 1.52f, 4.95f}, 0.075f, 0.075f, 8, patch(RAIL), false, true);
            // pylon under the wing (empty)
            float px = 2.75f * side;
            float[][][] py = new float[3][4][];
            float[] zs = {0.95f, 1.35f, 2.75f}, bot = {1.50f, 1.33f, 1.33f};
            for (int i = 0; i < 3; i++)
                py[i] = new float[][]{{px - 0.05f, 1.66f, zs[i]}, {px + 0.05f, 1.66f, zs[i]}, {px + 0.05f, bot[i], zs[i]}, {px - 0.05f, bot[i], zs[i]}};
            b.loft(py, true, patch(RAIL), false, false);
            b.cap(py[2], new float[]{0, 0, 1}, patch(RAIL));
            // twin-rail missile launcher under the pylon (the missiles themselves are separate parts)
            b.box(new float[]{px - 0.30f, 1.24f, 0.70f}, new float[]{px + 0.30f, 1.34f, 2.30f}, patch(RAIL));
            for (int k = -1; k <= 1; k += 2) {
                float rx = px + 0.26f * k;
                b.box(new float[]{rx - 0.025f, 1.175f, 0.55f}, new float[]{rx + 0.025f, 1.245f, 2.05f}, patch(RAIL));
            }
        }
        // centreline bomb rack under the belly, and the two cannon muzzles at the wing roots
        b.box(new float[]{-0.07f, 0.99f, -1.75f}, new float[]{0.07f, 1.22f, -0.45f}, patch(RAIL));
        b.box(new float[]{-0.16f, 0.98f, -1.42f}, new float[]{0.16f, 1.02f, -1.30f}, patch(RAIL));   // sway braces
        b.box(new float[]{-0.16f, 0.98f, -0.90f}, new float[]{0.16f, 1.02f, -0.78f}, patch(RAIL));
        for (int side = -1; side <= 1; side += 2) {
            float gx = (float) ethan.warmachines.entity.JetGeometry.GUN_R[0] * side, gy = (float) ethan.warmachines.entity.JetGeometry.GUN_R[1];
            float gz = (float) ethan.warmachines.entity.JetGeometry.GUN_R[2];
            b.tube(new float[]{gx, gy, gz + 0.45f}, new float[]{gx, gy, gz}, 0.055f, 0.045f, 8, patch(MUZZLE), false, false);
            b.tube(new float[]{gx, gy, gz}, new float[]{gx, gy, gz - 0.02f}, 0.045f, 0.02f, 8, patch(SOOT), false, true);
        }
    }

    // ------------------------------------------------------------------ missiles and the bomb
    /** A thin plate (both faces) through four corners, normal n. */
    static void plate(B b, float[] p0, float[] p1, float[] p2, float[] p3, float[] n, UV map) {
        float th = 0.007f;
        float[] o = scale(n, th), m = scale(n, -th), nn = scale(n, -1);
        b.quad(new float[][]{add(p0, o), add(p1, o), add(p2, o), add(p3, o)}, new float[][]{n, n, n, n}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, map);
        b.quad(new float[][]{add(p0, m), add(p1, m), add(p2, m), add(p3, m)}, new float[][]{nn, nn, nn, nn}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, map);
    }

    /** Four fins in an X around the axis at (cx, cy): root from z0 to z1 at radius r0, tip from zt0 to z1 at radius r1. */
    static void finsX(B b, float cx, float cy, float r0, float r1, float z0, float z1, float zt0, UV map) {
        for (int k = 0; k < 4; k++) {
            double a = Math.toRadians(45 + 90 * k);
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            float[] n = {-dy, dx, 0};
            plate(b, new float[]{cx + dx * r0, cy + dy * r0, z0}, new float[]{cx + dx * r0, cy + dy * r0, z1},
                    new float[]{cx + dx * r1, cy + dy * r1, z1}, new float[]{cx + dx * r1, cy + dy * r1, zt0}, n, map);
        }
    }

    /** An air-to-air missile 1.9 long (nose toward -z) centred at c: seeker dome, yellow warhead band, canards, tail fins. */
    static void missile(B b, float[] c) {
        float x = c[0], y = c[1], z = c[2], r = 0.075f;
        b.ellipsoid(new float[]{x, y, z - 0.80f}, r, r, 0.16f, -90, 90, -90, 90, 5, 10, patch(SEEKER));
        b.tube(new float[]{x, y, z - 0.80f}, new float[]{x, y, z - 0.62f}, r, r, 10, patch(BAND), false, false);
        b.tube(new float[]{x, y, z - 0.62f}, new float[]{x, y, z + 0.95f}, r, r, 10, patch(MSL), false, true);
        finsX(b, x, y, r, r + 0.07f, z - 0.55f, z - 0.40f, z - 0.47f, patch(FIN));
        finsX(b, x, y, r, r + 0.115f, z + 0.60f, z + 0.93f, z + 0.80f, patch(FIN));
    }

    /** A 500 lb class bomb 2.3 long (nose toward -z) centred at c: ogive nose with a yellow band, tail cone, box fins. */
    static void bomb(B b, float[] c) {
        float x = c[0], y = c[1], z = c[2];
        float[] zs = {-1.15f, -1.06f, -0.94f, -0.78f, -0.62f, 0.55f, 0.80f, 1.02f};
        float[] rs = {0.012f, 0.085f, 0.145f, 0.185f, 0.20f, 0.20f, 0.17f, 0.115f};
        float[][][] rings = new float[zs.length][][];
        for (int i = 0; i < zs.length; i++) rings[i] = circle(x, y, z + zs[i], rs[i], 14);
        b.loft(new float[][][]{rings[0], rings[1], rings[2], rings[3]}, true, patch(OLIVE), true, false);
        b.loft(new float[][][]{rings[3], circle(x, y, z - 0.70f, 0.195f, 14)}, true, patch(BAND), true, false);
        b.loft(new float[][][]{circle(x, y, z - 0.70f, 0.195f, 14), rings[4], rings[5], rings[6], rings[7]}, true, patch(OLIVE), true, false);
        b.cap(rings[7], new float[]{0, 0, 1}, patch(OLIVE));
        b.cap(rings[0], new float[]{0, 0, -1}, patch(OLIVE));
        finsX(b, x, y, 0.12f, 0.30f, z + 0.70f, z + 1.15f, z + 0.95f, patch(OLIVE));
        // suspension lugs
        b.box(new float[]{x - 0.03f, y + 0.19f, z - 0.32f}, new float[]{x + 0.03f, y + 0.24f, z - 0.26f}, patch(RAIL));
        b.box(new float[]{x - 0.03f, y + 0.19f, z + 0.20f}, new float[]{x + 0.03f, y + 0.24f, z + 0.26f}, patch(RAIL));
    }

    /** The muzzle flash: a 4-point star and a hot disc, facing -z, size 1 (coloured, full bright). */
    static Part flash() {
        B b = new B(true);
        float[] hot = {1f, 0.95f, 0.70f, 1f}, edge = {1f, 0.55f, 0.12f, 0f};
        for (int k = 0; k < 4; k++) {
            double a = Math.toRadians(90 * k + 45);
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            float[] side = {-dy * 0.22f, dx * 0.22f, 0};
            b.cquad(new float[][]{side, scale(side, -1), new float[]{dx, dy, -0.35f}, new float[]{dx, dy, -0.35f}}, new float[][]{hot, hot, edge, edge});
        }
        for (int k = 0; k < 4; k++) {   // the forward cone
            double a0 = Math.toRadians(90 * k), a1 = Math.toRadians(90 * (k + 1));
            float[] p0 = {0.3f * (float) Math.cos(a0), 0.3f * (float) Math.sin(a0), 0}, p1 = {0.3f * (float) Math.cos(a1), 0.3f * (float) Math.sin(a1), 0};
            b.cquad(new float[][]{p0, p1, new float[]{0, 0, -1.6f}, new float[]{0, 0, -1.6f}}, new float[][]{hot, hot, edge, edge});
        }
        return b.done();
    }

    // ------------------------------------------------------------------ intakes and nozzles
    static float[][] intakeRing(float z, float x0, float x1, float y0, float y1, int side, boolean rake) {
        float c = 0.09f;
        float[][] p = {{x0 + c, y1}, {x1 - c, y1}, {x1, y1 - c}, {x1, y0 + c}, {x1 - c, y0}, {x0 + c, y0}, {x0, y0 + c}, {x0, y1 - c}};
        float[][] r = new float[8][];
        float ym = (y0 + y1) / 2;
        for (int j = 0; j < 8; j++) {
            float zz = rake ? z - (p[j][1] - ym) / (y1 - y0) * 0.40f - (p[j][0] - (x0 + x1) / 2) / (x1 - x0) * 0.15f : z;
            r[j] = new float[]{p[j][0] * side, p[j][1], zz};
        }
        return r;
    }

    static void intakes(B b) {
        for (int side = -1; side <= 1; side += 2) {
            float[][][] outer = {
                    intakeRing(-2.95f, 0.50f, 1.26f, 1.12f, 1.82f, side, true),
                    intakeRing(-2.20f, 0.50f, 1.28f, 1.10f, 1.84f, side, false),
                    intakeRing(-0.60f, 0.55f, 1.27f, 1.08f, 1.85f, side, false),
                    intakeRing(1.00f, 0.66f, 1.20f, 1.14f, 1.80f, side, false),
                    intakeRing(2.30f, 0.78f, 1.08f, 1.26f, 1.70f, side, false)};
            b.loft(outer, true, AUTO, true, false);
            // the lip (a frame facing forward) and the dark duct inside
            float[][] lipIn = intakeRing(-2.95f, 0.58f, 1.18f, 1.20f, 1.74f, side, true);
            float[][][] lip = {outer[0], lipIn};
            b.loft(lip, true, patch(FRAME), false, false);
            float[][] deep = intakeRing(-2.35f, 0.60f, 1.16f, 1.22f, 1.72f, side, false);
            b.loft(new float[][][]{lipIn, deep}, true, patch(DUCT), true, true);
            b.cap(deep, new float[]{0, 0, -1}, patch(DUCT));
        }
    }

    static float[][] circle(float cx, float cy, float z, float r, int n) {
        float[][] c = new float[n][];
        for (int j = 0; j < n; j++) {
            double th = Math.PI * 2 * j / n;
            c[j] = new float[]{cx + r * (float) Math.cos(th), cy + r * (float) Math.sin(th), z};
        }
        return c;
    }

    public static final float NOZZLE_X = 0.50f, NOZZLE_Y = 1.80f, NOZZLE_EXIT = 7.50f, NOZZLE_R = 0.31f;

    static void nozzles(B b) {
        for (int side = -1; side <= 1; side += 2) {
            float cx = NOZZLE_X * side, cy = NOZZLE_Y;
            b.loft(new float[][][]{circle(cx, cy, 6.15f, 0.47f, 16), circle(cx, cy, 6.80f, 0.46f, 16),
                    circle(cx, cy, 7.20f, 0.42f, 16), circle(cx, cy, NOZZLE_EXIT, 0.37f, 16)}, true, patch(METAL), true, false);
            b.loft(new float[][][]{circle(cx, cy, NOZZLE_EXIT, 0.37f, 16), circle(cx, cy, NOZZLE_EXIT, NOZZLE_R, 16)}, true, patch(METAL), false, false);
            float[][] innerEnd = circle(cx, cy, 7.02f, 0.29f, 16);
            b.loft(new float[][][]{circle(cx, cy, NOZZLE_EXIT, NOZZLE_R, 16), innerEnd}, true, patch(SOOT), true, true);
            // exhaust cone in the middle of the nozzle
            float[] tip = {cx, cy, 7.30f};
            for (int j = 0; j < 16; j++) b.tri(innerEnd[j], innerEnd[(j + 1) % 16], tip, new float[]{0, 0, 1}, patch(SOOT), 0.5f, 0.5f);
        }
    }

    // ------------------------------------------------------------------ gear (each part drawn turned about its hinge)
    public static final float[] NOSE_HINGE = {0f, 1.32f, -4.85f};
    public static final float[] MAIN_HINGE_R = {1.05f, 1.12f, 1.00f}, MAIN_HINGE_L = {-1.05f, 1.12f, 1.00f};

    static void wheel(B b, float[] c, float r, float w) {
        float[] a = {c[0] - w / 2, c[1], c[2]}, d = {c[0] + w / 2, c[1], c[2]};
        b.tube(a, d, r, r, 14, patch(TIRE), false, false);
        b.tube(new float[]{a[0] - 0.005f, c[1], c[2]}, new float[]{a[0], c[1], c[2]}, r * 0.62f, r * 0.62f, 10, patch(GEAR), true, false);
        b.tube(new float[]{d[0], c[1], c[2]}, new float[]{d[0] + 0.005f, c[1], c[2]}, r * 0.62f, r * 0.62f, 10, patch(GEAR), false, true);
        // tyre side walls
        b.loft(new float[][][]{ringX(a[0], c, r, 14), ringX(a[0], c, r * 0.62f, 14)}, true, patch(TIRE), false, false);
        b.loft(new float[][][]{ringX(d[0], c, r, 14), ringX(d[0], c, r * 0.62f, 14)}, true, patch(TIRE), false, false);
    }

    static float[][] ringX(float x, float[] c, float r, int n) {
        float[][] p = new float[n][];
        for (int j = 0; j < n; j++) {
            double th = Math.PI * 2 * j / n;
            p[j] = new float[]{x, c[1] + r * (float) Math.sin(th), c[2] + r * (float) Math.cos(th)};
        }
        return p;
    }

    static void noseGear(B b) {
        float[] h = NOSE_HINGE;
        b.tube(h, new float[]{0, 0.30f, -4.85f}, 0.065f, 0.055f, 8, patch(GEAR), false, true);
        b.tube(new float[]{0, 0.62f, -4.85f}, new float[]{0, 0.40f, -4.97f}, 0.03f, 0.03f, 6, patch(GEAR), true, true);   // torque link
        wheel(b, new float[]{0, 0.22f, -4.97f}, 0.22f, 0.16f);
        b.box(new float[]{-0.16f, 0.98f, -5.25f}, new float[]{-0.14f, 1.30f, -4.45f}, AUTO);   // gear doors (painted like the belly)
        b.box(new float[]{0.14f, 0.98f, -5.25f}, new float[]{0.16f, 1.30f, -4.45f}, AUTO);
    }

    static void mainGear(B b, int side) {
        float[] h = side > 0 ? MAIN_HINGE_R : MAIN_HINGE_L;
        b.tube(h, new float[]{1.18f * side, 0.36f, 1.0f}, 0.085f, 0.07f, 8, patch(GEAR), false, true);
        b.tube(new float[]{1.10f * side, 0.85f, 1.0f}, new float[]{0.70f * side, 1.15f, 1.25f}, 0.035f, 0.035f, 6, patch(GEAR), true, true);   // drag brace
        wheel(b, new float[]{1.24f * side, 0.28f, 1.0f}, 0.28f, 0.22f);
        float x0 = side > 0 ? 1.34f : -1.37f;
        b.box(new float[]{x0, 0.62f, 0.55f}, new float[]{x0 + 0.025f, 1.12f, 1.45f}, AUTO);   // gear door (painted like the belly)
    }

    // ------------------------------------------------------------------ pilot
    public static final float[] HEAD = {0f, 2.70f, -3.30f};

    static void pilot(B b) {
        float[] h = HEAD;
        b.ellipsoid(h, 0.25f, 0.26f, 0.27f, -60, 90, -180, 180, 8, 16, patch(HELMET));                       // helmet
        b.ellipsoid(h, 0.262f, 0.272f, 0.282f, -18, 38, -68, 68, 4, 8, patch(VISOR));                         // dark visor
        b.ellipsoid(h, 0.266f, 0.276f, 0.286f, 38, 47, -72, 72, 1, 8, patch(HELMET));                        // visor housing ridge
        // oxygen mask: a cup over nose and mouth, the valve at its tip, straps back to the bayonet fittings at both cheeks
        b.tube(new float[]{0, 2.60f, -3.47f}, new float[]{0, 2.51f, -3.63f}, 0.105f, 0.072f, 12, patch(MASK), false, false);
        b.tube(new float[]{0, 2.51f, -3.63f}, new float[]{0, 2.49f, -3.68f}, 0.042f, 0.034f, 10, patch(RAIL), false, true);   // exhalation valve
        for (int side = -1; side <= 1; side += 2) {
            float[] fit = {0.245f * side, 2.62f, -3.43f};
            b.tube(new float[]{0.215f * side, 2.62f, -3.42f}, new float[]{0.275f * side, 2.62f, -3.44f}, 0.032f, 0.028f, 8, patch(RAIL), true, true); // bayonet fitting
            b.tube(new float[]{0.085f * side, 2.58f, -3.53f}, fit, 0.014f, 0.014f, 5, patch(MASK), false, false);                  // strap
        }
        // the hose: corrugated, from the right of the mask down to the connector on the chest harness
        hose(b, new float[][]{{0.05f, 2.50f, -3.62f}, {0.13f, 2.42f, -3.58f}, {0.19f, 2.31f, -3.50f}, {0.18f, 2.20f, -3.45f}, {0.12f, 2.12f, -3.44f}}, 0.026f, patch(MASK));
        b.box(new float[]{0.07f, 2.06f, -3.47f}, new float[]{0.16f, 2.14f, -3.40f}, patch(RAIL));                     // chest connector
        b.ellipsoid(new float[]{0, 2.25f, -3.20f}, 0.36f, 0.20f, 0.22f, -90, 90, -180, 180, 6, 14, patch(SUIT));     // flight suit shoulders
        b.ellipsoid(new float[]{0, 2.06f, -3.22f}, 0.30f, 0.20f, 0.21f, -90, 0, -180, 180, 4, 14, patch(SUIT));      // chest
        for (int side = -1; side <= 1; side += 2) {                                                                  // harness straps over the shoulders
            b.tube(new float[]{0.15f * side, 2.45f, -3.10f}, new float[]{0.15f * side, 2.37f, -3.38f}, 0.028f, 0.028f, 6, patch(SEAT), true, true);
            b.tube(new float[]{0.15f * side, 2.37f, -3.38f}, new float[]{0.13f * side, 2.04f, -3.45f}, 0.028f, 0.028f, 6, patch(SEAT), true, true);
        }
        b.box(new float[]{-0.22f, 2.05f, -2.98f}, new float[]{0.22f, 2.88f, -2.84f}, patch(SEAT));              // seat back + headrest
        b.box(new float[]{-0.24f, 2.05f, -3.02f}, new float[]{-0.20f, 2.62f, -2.80f}, patch(RAIL));             // seat rails
        b.box(new float[]{0.20f, 2.05f, -3.02f}, new float[]{0.24f, 2.62f, -2.80f}, patch(RAIL));
    }

    // ------------------------------------------------------------------ the pilot helmet worn by a person (the armour shell is the
    // helmet; these are the parts that stand out from it). Head model space: the neck at 0, the face at z -0.25, the armour shell 1 px out.
    /** The flight helmet's shell (head space, y down): a rounded dome that covers the crown, the ears and the nape and
     *  leaves the face open below the visor housing. Big enough to hold the skin's hat layer (the vanilla armour cube is
     *  not drawn for this helmet: its texture leaves the head empty). Phase 7: the cube looked boxy from behind. */
    public static final float[] HELMET_C = {0f, -0.26f, 0.005f};
    public static final float HELMET_RX = 0.35f, HELMET_RY = 0.335f, HELMET_RZ = 0.36f, HELMET_N = 5f;

    static void gearHead(B b) {
        DefenderMesh.shell(b, HELMET_C, HELMET_RX, HELMET_RY, HELMET_RZ, HELMET_N, -0.43f, -0.12f, -0.06f, HELMET, MASK);
        b.box(new float[]{-0.285f, -0.43f, -0.37f}, new float[]{0.285f, -0.25f, -0.335f}, patch(VISOR));                  // tinted visor, down
        b.box(new float[]{-0.31f, -0.475f, -0.385f}, new float[]{0.31f, -0.425f, -0.34f}, patch(HELMET));                  // visor housing
        b.tube(new float[]{0, -0.13f, -0.30f}, new float[]{0, -0.11f, -0.42f}, 0.125f, 0.085f, 12, patch(MASK), true, false); // oxygen mask over nose and mouth
        b.tube(new float[]{0, -0.11f, -0.42f}, new float[]{0, -0.105f, -0.465f}, 0.05f, 0.04f, 10, patch(RAIL), false, true); // valve
        for (int side = -1; side <= 1; side += 2) {
            float[] fit = {0.345f * side, -0.17f, -0.215f};
            b.tube(new float[]{0.33f * side, -0.17f, -0.215f}, new float[]{0.38f * side, -0.17f, -0.215f}, 0.042f, 0.036f, 8, patch(RAIL), true, true); // bayonet fitting
            b.tube(new float[]{0.105f * side, -0.15f, -0.37f}, fit, 0.017f, 0.017f, 5, patch(MASK), false, false);          // mask strap
        }
        // the hose leaves the mask at the lower right (the person's right is -x) and runs down past the chin
        hose(b, new float[][]{{-0.05f, -0.06f, -0.44f}, {-0.12f, -0.01f, -0.42f}, {-0.17f, 0.04f, -0.37f}, {-0.18f, 0.07f, -0.33f}}, 0.032f, patch(MASK));
    }

    /** Body model space (y down from the neck, chest armour front at z -0.19): the hose on to the connector on the harness. */
    static void gearBody(B b) {
        hose(b, new float[][]{{-0.18f, 0.06f, -0.33f}, {-0.19f, 0.15f, -0.28f}, {-0.16f, 0.25f, -0.24f}, {-0.13f, 0.31f, -0.22f}}, 0.032f, patch(MASK));
        b.box(new float[]{-0.18f, 0.29f, -0.24f}, new float[]{-0.07f, 0.37f, -0.19f}, patch(RAIL));                         // connector
    }

    /** A corrugated hose through these points (smooth Catmull-Rom curve, ribs every few centimetres). */
    static void hose(B b, float[][] pts, float r, UV uv) {
        java.util.List<float[]> c = new java.util.ArrayList<>();
        for (int i = 0; i < pts.length - 1; i++) {
            float[] p0 = pts[Math.max(0, i - 1)], p1 = pts[i], p2 = pts[i + 1], p3 = pts[Math.min(pts.length - 1, i + 2)];
            for (int k = 0; k < 6; k++) {
                float t = k / 6f, t2 = t * t, t3 = t2 * t;
                float[] q = new float[3];
                for (int d = 0; d < 3; d++)
                    q[d] = 0.5f * (2 * p1[d] + (-p0[d] + p2[d]) * t + (2 * p0[d] - 5 * p1[d] + 4 * p2[d] - p3[d]) * t2 + (-p0[d] + 3 * p1[d] - 3 * p2[d] + p3[d]) * t3);
                c.add(q);
            }
        }
        c.add(pts[pts.length - 1]);
        for (int i = 0; i < c.size() - 1; i++) {
            float ra = i % 2 == 0 ? r : r * 0.80f, rb = i % 2 == 0 ? r * 0.80f : r;
            b.tube(c.get(i), c.get(i + 1), ra, rb, 7, uv, i == 0, i == c.size() - 2);
        }
    }

    // ------------------------------------------------------------------ afterburner (full bright, coloured)
    static Part burner() {
        B b = new B(true);
        int n = 14;
        cone(b, n, 1f, 1f, new float[]{1f, 0.66f, 0.26f, 0.85f}, new float[]{1f, 0.30f, 0.08f, 0f});      // outer flame
        cone(b, n, 0.55f, 0.55f, new float[]{0.78f, 0.86f, 1f, 1f}, new float[]{1f, 0.72f, 0.45f, 0f});   // blue-white core
        return b.done();
    }

    private static void cone(B b, int n, float r, float l, float[] cb, float[] ct) {
        for (int j = 0; j < n; j++) {
            double a0 = Math.PI * 2 * j / n, a1 = Math.PI * 2 * (j + 1) / n;
            float[] p0 = {r * (float) Math.cos(a0), r * (float) Math.sin(a0), 0}, p1 = {r * (float) Math.cos(a1), r * (float) Math.sin(a1), 0};
            float[] tip = {0, 0, l};
            b.cquad(new float[][]{p0, p1, tip, tip}, new float[][]{cb, cb, ct, ct});
        }
    }

    /** The hot glow inside each nozzle (idle red, brighter with throttle): a disc of radius 1. */
    static Part glow() {
        B b = new B(true);
        int n = 14;
        float[] c = {1f, 0.75f, 0.42f, 1f}, e = {0.95f, 0.30f, 0.08f, 0.6f};
        for (int j = 0; j < n; j++) {
            double a0 = Math.PI * 2 * j / n, a1 = Math.PI * 2 * (j + 1) / n;
            float[] p0 = {(float) Math.cos(a0), (float) Math.sin(a0), 0}, p1 = {(float) Math.cos(a1), (float) Math.sin(a1), 0};
            b.cquad(new float[][]{{0, 0, 0}, p0, p1, p1}, new float[][]{c, e, e, e});
        }
        return b.done();
    }

    // ------------------------------------------------------------------ the parts, built once
    public static final Part BODY, CANOPY_GLASS, PILOT, NOSE_GEAR, MAIN_GEAR_R, MAIN_GEAR_L, BURNER, GLOW, FLASH;
    /** The pilot helmet's 3D parts on a person (model space of the head and the body: blocks, y down, face towards -z). */
    public static final Part GEAR_HEAD, GEAR_BODY;
    /** The 4 missiles on their rails (index = firing order) and the bomb on its rack; MISSILE and BOMB alone at the origin, for flight. */
    public static final Part[] MISSILES_ON = new Part[4];
    public static final Part BOMB_ON, MISSILE, BOMB;

    static {
        B body = new B(false);
        fuselage(body);
        wings(body);
        intakes(body);
        nozzles(body);
        B glass = new B(false);
        canopy(glass, body);
        BODY = body.done();
        CANOPY_GLASS = glass.done();
        B p = new B(false);
        pilot(p);
        PILOT = p.done();
        B ng = new B(false);
        noseGear(ng);
        NOSE_GEAR = ng.done();
        B mr = new B(false);
        mainGear(mr, 1);
        MAIN_GEAR_R = mr.done();
        B ml = new B(false);
        mainGear(ml, -1);
        MAIN_GEAR_L = ml.done();
        BURNER = burner();
        GLOW = glow();
        FLASH = flash();
        B gh = new B(false);
        gearHead(gh);
        GEAR_HEAD = gh.done();
        B gb = new B(false);
        gearBody(gb);
        GEAR_BODY = gb.done();
        for (int i = 0; i < 4; i++) {
            B m = new B(false);
            double[] mp = ethan.warmachines.entity.JetGeometry.MISSILE_POS[i];
            missile(m, new float[]{(float) mp[0], (float) mp[1], (float) mp[2]});
            MISSILES_ON[i] = m.done();
        }
        B bo = new B(false);
        double[] bp = ethan.warmachines.entity.JetGeometry.BOMB_POS;
        bomb(bo, new float[]{(float) bp[0], (float) bp[1], (float) bp[2]});
        BOMB_ON = bo.done();
        B m0 = new B(false);
        missile(m0, new float[]{0, 0, 0});
        MISSILE = m0.done();
        B b0 = new B(false);
        bomb(b0, new float[]{0, 0, 0});
        BOMB = b0.done();
    }

    /** Triangles in the whole jet (for the report). */
    public static int triangles() {
        return BODY.triangles() + CANOPY_GLASS.triangles() + PILOT.triangles() + NOSE_GEAR.triangles() + MAIN_GEAR_R.triangles() + MAIN_GEAR_L.triangles()
                + 4 * MISSILES_ON[0].triangles() + BOMB_ON.triangles();
    }
}
