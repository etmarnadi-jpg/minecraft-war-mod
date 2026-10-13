package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * The city defenders' armour and weapons in 3D (war spec 06), drawn over the skin by {@link DefenderGearLayer}. Built once.
 * <p>Spaces as after ModelPart.translateAndRotate (blocks, y down, the face toward -z, the person's right toward -x):
 * head: the neck at 0, the head cube x/z -0.25..0.25, y -0.5..0; body: the neck at 0, the waist at 0.75, the chest's
 * front at z -0.125; right arm: the shoulder pivot at 0, the arm x -0.1875..0.0625, the fist at y about 0.6 (left arm
 * mirrored, x -0.0625..0.1875).
 */
public final class DefenderMesh {
    private DefenderMesh() {}

    public static final JetMesh.Part ROUND_HELM = roundHelm(), AVENTAIL = aventail(), GREAT_HELM = greatHelm(), PLUME = plume(),
            TABARD = tabard(), BELT = belt(), SCABBARD = scabbard(), PAULDRON_R = pauldron(-1), PAULDRON_L = pauldron(1),
            KITE_SHIELD = kiteShield(), IRON_SWORD = sword(false), DIAMOND_SWORD = sword(true), GORGET = gorget();

    public static int triangles() {
        int t = 0;
        for (JetMesh.Part p : new JetMesh.Part[]{ROUND_HELM, AVENTAIL, GREAT_HELM, PLUME, TABARD, BELT, SCABBARD, PAULDRON_R, PAULDRON_L, KITE_SHIELD, IRON_SWORD, DIAMOND_SWORD, GORGET})
            t += p.triangles();
        return t;
    }

    private static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    private static float sp(double t, float n) { return (float) (Math.signum(t) * Math.pow(Math.abs(t), 2.0 / n)); }

    /**
     * A rounded-box helmet shell (superellipsoid, exponent n) around the head, centre c, radii rx ry rz, whose lower edge
     * is at y = front over the brow, side at the ears, back at the nape (y down). The rim is a narrow band inside the edge.
     */
    static void shell(JetMesh.B b, float[] c, float rx, float ry, float rz, float n, float front, float side, float back, float[] uv, float[] rimUv) {
        int nl = 10, nm = 36;
        float[][][] g = new float[nl + 1][nm + 1][];
        float[][][] nn = new float[nl + 1][nm + 1][];
        for (int j = 0; j <= nm; j++) {
            double lon = -Math.PI + 2 * Math.PI * j / nm;
            double cf = Math.cos(lon);
            float edge = (float) (cf >= 0 ? side + (front - side) * cf * cf : side + (back - side) * cf * cf);
            double q = Math.max(-1, Math.min(1, (edge - c[1]) / ry));
            double e = Math.asin(Math.signum(q) * Math.pow(Math.abs(q), n / 2.0));
            for (int i = 0; i <= nl; i++) {
                double la = -Math.PI / 2 + (e + Math.PI / 2) * i / nl;
                float px = rx * sp(Math.cos(la) * Math.sin(lon), n), py = ry * sp(Math.sin(la), n), pz = -rz * sp(Math.cos(la) * Math.cos(lon), n);
                g[i][j] = v(c[0] + px, c[1] + py, c[2] + pz);
                nn[i][j] = JetMesh.norm(v((float) (Math.signum(px) * Math.pow(Math.abs(px / rx), n - 1) / rx),
                        (float) (Math.signum(py) * Math.pow(Math.abs(py / ry), n - 1) / ry),
                        (float) (Math.signum(pz) * Math.pow(Math.abs(pz / rz), n - 1) / rz)));
                if (i == 0) nn[i][j] = v(0, -1, 0);
            }
        }
        for (int i = 0; i < nl; i++)
            for (int j = 0; j < nm; j++) {
                float[][] P = {g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j]};
                float[][] N = {nn[i][j], nn[i][j + 1], nn[i + 1][j + 1], nn[i + 1][j]};
                float s0 = (float) j / nm * 4, s1 = (float) (j + 1) / nm * 4, t0 = (float) i / nl, t1 = (float) (i + 1) / nl;
                float a0 = s0 % 1f, a1 = s1 % 1f == 0 ? 1f : s1 % 1f;
                b.quad(P, N, new float[]{a0, a1, a1, a0}, new float[]{t0, t0, t1, t1}, patch(uv));
            }
        for (int j = 0; j < nm; j++) {
            float[] a = g[nl][j], bb = g[nl][j + 1];
            float[] ai = JetMesh.add(c, JetMesh.scale(JetMesh.sub(a, c), 0.9f)), bi = JetMesh.add(c, JetMesh.scale(JetMesh.sub(bb, c), 0.9f));
            ai[1] = a[1]; bi[1] = bb[1];
            b.quad(new float[][]{a, bb, bi, ai}, new float[][]{v(0, 1, 0), v(0, 1, 0), v(0, 1, 0), v(0, 1, 0)}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(rimUv));
        }
    }

    /** A band round a rounded-box outline (exponent n) at heights y0..y1, half sizes hx hz. */
    private static void band(JetMesh.B b, float[] c, float hx, float hz, float n, float y0, float y1, float grow, float[] uv) {
        int m = 36;
        float[][][] rings = new float[2][m][];
        for (int j = 0; j < m; j++) {
            double lon = 2 * Math.PI * j / m;
            float x = sp(Math.sin(lon), n), z = -sp(Math.cos(lon), n);
            rings[0][j] = v(c[0] + x * (hx + grow), y0, c[2] + z * (hz + grow));
            rings[1][j] = v(c[0] + x * hx, y1, c[2] + z * hz);
        }
        b.loft(rings, true, patch(uv), true, false);
    }

    /** A band of height h lying just above a shell's rim (the rim's height runs front -> side -> back as in shell). */
    private static void rimBand(JetMesh.B b, float[] c, float hx, float hz, float n, float front, float side, float back, float h, float[] uv) {
        int m = 36;
        float[][][] rings = new float[2][m][];
        for (int j = 0; j < m; j++) {
            double lon = -Math.PI + 2 * Math.PI * j / m;
            double cf = Math.cos(lon);
            float edge = (float) (cf >= 0 ? side + (front - side) * cf * cf : side + (back - side) * cf * cf);
            float x = sp(Math.sin(lon), n), z = -sp(Math.cos(lon), n);
            rings[0][j] = v(c[0] + x * hx, edge - h, c[2] + z * hz);       // the top edge first, as in band (faces out)
            rings[1][j] = v(c[0] + x * hx, edge + 0.004f, c[2] + z * hz);
        }
        b.loft(rings, true, patch(uv), true, false);
    }

    // ------------------------------------------------------------------ the swordsman
    /** A round steel helmet (a spangenhelm: four plates riveted to a brass band, a nasal bar, a little knob on top). */
    static JetMesh.Part roundHelm() {
        JetMesh.B b = new JetMesh.B(false);
        float[] c = {0f, -0.27f, 0.01f};
        shell(b, c, 0.315f, 0.31f, 0.325f, 5f, -0.345f, -0.235f, -0.19f, CityKit.STEEL, CityKit.STEEL_D);
        rimBand(b, c, 0.318f, 0.328f, 5f, -0.345f, -0.235f, -0.19f, 0.05f, CityKit.BRASS);   // the brass band round the rim
        // four riveted ribs over the crown
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 4 + k * Math.PI / 2;
            float[][] pts = new float[14][];
            for (int i = 0; i < 14; i++) {
                double la = -Math.PI / 2 + i * (Math.PI / 2.6) / 13;
                float x = 0.322f * sp(Math.cos(la) * Math.sin(a), 5f), y = c[1] + 0.316f * sp(Math.sin(la), 5f), z = c[2] - 0.332f * sp(Math.cos(la) * Math.cos(a), 5f);
                pts[i] = v(x, y, z);
            }
            JetMesh.hose(b, pts, 0.014f, patch(CityKit.BRASS));
        }
        b.ellipsoid(v(0f, -0.575f, 0.01f), 0.045f, 0.05f, 0.045f, -90, 20, 0, 360, 4, 10, patch(CityKit.BRASS));   // the knob
        b.box(v(-0.028f, -0.33f, -0.36f), v(0.028f, -0.12f, -0.325f), patch(CityKit.STEEL));                     // the nasal bar
        b.box(v(-0.036f, -0.155f, -0.37f), v(0.036f, -0.115f, -0.33f), patch(CityKit.STEEL_D));
        return b.done();
    }

    /** The mail curtain that hangs from the helmet over the ears, the nape and the shoulders. */
    static JetMesh.Part aventail() {
        JetMesh.B b = new JetMesh.B(false);
        int m = 24;
        float[][][] rings = new float[3][m + 1][];
        for (int j = 0; j <= m; j++) {
            double lon = Math.toRadians(62 + (360 - 124) * j / (double) m);   // round the back, open at the face
            float x = (float) Math.sin(lon), z = (float) -Math.cos(lon);
            rings[0][j] = v(x * 0.305f, -0.23f, 0.01f + z * 0.315f);
            rings[1][j] = v(x * 0.30f, -0.04f, 0.01f + z * 0.30f);
            rings[2][j] = v(x * 0.36f, 0.06f, 0.01f + z * 0.33f);
        }
        b.loft(rings, false, patch(CityKit.MAIL), true, false);
        return b.done();
    }

    /** The tabard's skirt: four panels (quartered blue and white) hanging from the belt over the thighs, front and back. */
    static JetMesh.Part tabard() {
        JetMesh.B b = new JetMesh.B(false);
        for (int fz = -1; fz <= 1; fz += 2)
            for (int sx = -1; sx <= 1; sx += 2) {
                float[] cloth = (sx < 0) == (fz < 0) ? CityKit.WHITE : CityKit.BLUE;
                float x0 = sx < 0 ? -0.245f : 0.006f, x1 = sx < 0 ? -0.006f : 0.245f;
                float z = fz * 0.14f;
                float[][][] rows = new float[2][][];
                rows[0] = new float[][]{v(x0, 0.70f, z), v(x1, 0.70f, z)};
                rows[1] = new float[][]{v(x0 + sx * 0.02f, 1.10f, z + fz * 0.05f), v(x1 + sx * 0.02f, 1.10f, z + fz * 0.05f)};
                float t = 0.012f;
                float[][] P = {rows[0][0], rows[0][1], rows[1][1], rows[1][0]};
                float[] n = v(0, 0, fz);
                b.quad(P, new float[][]{n, n, n, n}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(cloth));
                float[][] Q = new float[4][];
                for (int k = 0; k < 4; k++) Q[k] = v(P[k][0], P[k][1], P[k][2] - fz * t);
                float[] ni = v(0, 0, -fz);
                b.quad(Q, new float[][]{ni, ni, ni, ni}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(cloth));
                // the hem: a gold edge
                b.box(v(Math.min(rows[1][0][0], rows[1][1][0]), 1.085f, Math.min(z + fz * 0.05f, z + fz * 0.05f - fz * t) - 0.002f),
                        v(Math.max(rows[1][0][0], rows[1][1][0]), 1.10f, Math.max(z + fz * 0.05f, z + fz * 0.05f - fz * t) + 0.002f), patch(CityKit.GOLD));
            }
        return b.done();
    }

    // ------------------------------------------------------------------ both
    /** The sword belt with its gold buckle. */
    static JetMesh.Part belt() {
        JetMesh.B b = new JetMesh.B(false);
        band(b, v(0, 0, 0), 0.262f, 0.14f, 6f, 0.64f, 0.72f, 0f, CityKit.LEATHER);
        b.box(v(-0.05f, 0.625f, -0.165f), v(0.05f, 0.735f, -0.14f), patch(CityKit.GOLD));
        b.box(v(-0.03f, 0.65f, -0.172f), v(0.03f, 0.71f, -0.163f), patch(CityKit.LEATHER_D));
        return b.done();
    }

    /** The empty scabbard on the left hip (the sword is in the hand). */
    static JetMesh.Part scabbard() {
        JetMesh.B b = new JetMesh.B(false);
        float[] top = v(0.28f, 0.68f, -0.06f), tip = v(0.33f, 1.30f, 0.30f);
        b.tube(top, tip, 0.045f, 0.03f, 8, patch(CityKit.LEATHER_D), true, false);
        float[] d = JetMesh.norm(JetMesh.sub(tip, top));
        b.tube(JetMesh.sub(tip, JetMesh.scale(d, 0.08f)), JetMesh.add(tip, JetMesh.scale(d, 0.02f)), 0.034f, 0.012f, 8, patch(CityKit.BRASS), false, true);
        b.tube(JetMesh.sub(top, JetMesh.scale(d, 0.01f)), JetMesh.add(top, JetMesh.scale(d, 0.05f)), 0.05f, 0.05f, 8, patch(CityKit.BRASS), true, false);
        return b.done();
    }

    /**
     * A sword held in the fist of the right arm, pointing forward and a little up when the arm hangs: the pommel, the
     * leather-wrapped grip, the crossguard, a blade with a ridge and a point. Iron (0.9 long) or diamond (1.0 long).
     */
    static JetMesh.Part sword(boolean diamond) {
        JetMesh.B b = new JetMesh.B(false);
        float[] hand = v(-0.0625f, 0.60f, -0.02f);
        float[] d = JetMesh.norm(v(0, -0.30f, -1f));       // along the blade (y down: -y is up)
        float[] w = v(1, 0, 0);                              // across the blade (the flat faces up and down)
        float[] t = JetMesh.norm(JetMesh.cross(d, w));       // the blade's thickness direction
        float len = diamond ? 1.0f : 0.9f, half = diamond ? 0.068f : 0.06f;
        float[] blade = diamond ? CityKit.DIAMOND : CityKit.BLADE;
        // pommel and grip
        b.ellipsoid(JetMesh.sub(hand, JetMesh.scale(d, 0.17f)), 0.042f, 0.042f, 0.042f, -90, 90, 0, 360, 6, 10, patch(diamond ? CityKit.GOLD : CityKit.STEEL));
        b.tube(JetMesh.sub(hand, JetMesh.scale(d, 0.14f)), JetMesh.add(hand, JetMesh.scale(d, 0.09f)), 0.028f, 0.03f, 8, patch(CityKit.GRIP), false, false);
        // the crossguard: a bar across the blade, its ends turned toward the point
        float[] g = JetMesh.add(hand, JetMesh.scale(d, 0.11f));
        float gw = diamond ? 0.2f : 0.17f;
        b.tube(JetMesh.add(g, JetMesh.scale(w, -gw)), JetMesh.add(g, JetMesh.scale(w, gw)), 0.026f, 0.026f, 8, patch(diamond ? CityKit.GOLD : CityKit.STEEL_D), true, true);
        for (int s = -1; s <= 1; s += 2)
            b.ellipsoid(JetMesh.add(JetMesh.add(g, JetMesh.scale(w, s * gw)), JetMesh.scale(d, 0.02f)), 0.034f, 0.034f, 0.034f, -90, 90, 0, 360, 5, 8, patch(diamond ? CityKit.GOLD : CityKit.STEEL_D));
        b.box(JetMesh.add(g, v(-0.05f, -0.03f, -0.03f)), JetMesh.add(g, v(0.05f, 0.03f, 0.03f)), patch(diamond ? CityKit.GOLD : CityKit.STEEL_D));
        // the blade: a flattened diamond section (edges along w, the ridge along t), narrowing to the point
        int n = 7;
        float[][][] rings = new float[n + 1][][];
        for (int i = 0; i <= n; i++) {
            float f = (float) i / n;
            float hw = i == n ? 0.002f : half * (f < 0.8f ? 1f - 0.18f * f : (1f - 0.18f * 0.8f) * (1f - (f - 0.8f) / 0.2f * 0.97f));
            float th = Math.max(0.002f, hw * 0.28f);
            float[] p = JetMesh.add(g, JetMesh.scale(d, 0.035f + f * len));
            rings[i] = new float[][]{JetMesh.add(p, JetMesh.scale(w, hw)), JetMesh.add(p, JetMesh.scale(t, th)), JetMesh.add(p, JetMesh.scale(w, -hw)), JetMesh.add(p, JetMesh.scale(t, -th))};
        }
        b.loft(rings, true, patch(blade), false, false);
        b.cap(rings[0], JetMesh.scale(d, -1), patch(blade));
        return b.done();
    }

    // ------------------------------------------------------------------ the knight
    /** A great helm: a flat-topped barrel helm closed down to the chin, an eye slit, a gold cross on the face, breaths. */
    static JetMesh.Part greatHelm() {
        JetMesh.B b = new JetMesh.B(false);
        float[] c = {0f, -0.26f, 0.0f};
        shell(b, c, 0.32f, 0.31f, 0.33f, 4.5f, 0.035f, 0.035f, 0.03f, CityKit.STEEL, CityKit.STEEL_D);
        band(b, c, 0.325f, 0.335f, 4.5f, -0.47f, -0.43f, 0.004f, CityKit.GOLD);              // the crown's rim
        // the eye slit (two openings) and the gold cross down the face
        b.box(v(-0.25f, -0.33f, -0.348f), v(-0.03f, -0.295f, -0.33f), patch(CityKit.SLIT));
        b.box(v(0.03f, -0.33f, -0.348f), v(0.25f, -0.295f, -0.33f), patch(CityKit.SLIT));
        b.box(v(-0.026f, -0.47f, -0.352f), v(0.026f, 0.02f, -0.328f), patch(CityKit.GOLD));
        b.box(v(-0.26f, -0.365f, -0.346f), v(0.26f, -0.335f, -0.326f), patch(CityKit.GOLD));
        // breaths: little holes on the right cheek
        for (int r = 0; r < 3; r++)
            for (int k = 0; k < 3; k++)
                b.box(v(-0.20f + k * 0.045f, -0.20f + r * 0.05f, -0.344f), v(-0.18f + k * 0.045f, -0.18f + r * 0.05f, -0.328f), patch(CityKit.SLIT));
        // the plume holder on the crown
        b.tube(v(0f, -0.565f, 0.06f), v(0f, -0.64f, 0.08f), 0.03f, 0.024f, 8, patch(CityKit.BRASS), true, true);
        return b.done();
    }

    /** The plume: red and white feathers sweeping up and back from the crown. */
    static JetMesh.Part plume() {
        JetMesh.B b = new JetMesh.B(false);
        for (int k = -2; k <= 2; k++) {
            float x = k * 0.032f, lift = 0.02f * (2 - Math.abs(k));
            float[][] pts = {v(x * 0.4f, -0.63f, 0.08f), v(x * 0.8f, -0.76f - lift, 0.14f), v(x, -0.82f - lift, 0.28f), v(x * 1.2f, -0.74f - lift, 0.44f),
                    v(x * 1.4f, -0.58f - lift * 0.5f, 0.54f), v(x * 1.5f, -0.42f, 0.58f)};
            JetMesh.hose(b, pts, 0.045f - Math.abs(k) * 0.005f, patch(k % 2 == 0 ? CityKit.PLUME_R : CityKit.PLUME_W));
        }
        return b.done();
    }

    /** A pauldron over the shoulder (side -1 right arm, +1 left): a domed plate and a second lame under it. */
    static JetMesh.Part pauldron(int side) {
        JetMesh.B b = new JetMesh.B(false);
        float cx = side * 0.0625f;
        b.ellipsoid(v(cx + side * 0.02f, 0.02f, 0f), 0.2f, 0.17f, 0.19f, -90, 22, 0, 360, 6, 18, patch(CityKit.STEEL));
        b.ellipsoid(v(cx + side * 0.03f, 0.12f, 0f), 0.19f, 0.12f, 0.18f, -40, 25, 0, 360, 4, 18, patch(CityKit.STEEL_D));
        // gold edge on the top plate
        int m = 18;
        float[][][] rings = new float[2][m][];
        for (int j = 0; j < m; j++) {
            double a = 2 * Math.PI * j / m;
            float x = (float) Math.sin(a), z = (float) -Math.cos(a);
            rings[0][j] = v(cx + side * 0.02f + x * 0.196f, 0.075f, z * 0.186f);
            rings[1][j] = v(cx + side * 0.02f + x * 0.188f, 0.095f, z * 0.178f);
        }
        b.loft(rings, true, patch(CityKit.GOLD), true, false);
        return b.done();
    }

    /** A gorget: the steel collar round the neck. */
    static JetMesh.Part gorget() {
        JetMesh.B b = new JetMesh.B(false);
        band(b, v(0, 0, 0), 0.20f, 0.15f, 3f, -0.03f, 0.10f, 0.05f, CityKit.STEEL);
        return b.done();
    }

    /**
     * The kite shield on the left forearm, face forward: rounded top, straight sides, a point at the bottom, curved
     * around the arm; the painted face (blue, white cross, gold rim and boss), a gold rim edge, planks and straps behind.
     */
    static JetMesh.Part kiteShield() {
        JetMesh.B b = new JetMesh.B(false);
        final float W = 0.31f, TOP = -0.04f, H = 1.0f, Z0 = -0.24f, CURVE = 0.07f, TH = 0.035f, CX = 0.08f;
        int rows = 14, cols = 8;
        float[][][] front = new float[rows + 1][cols + 1][], back = new float[rows + 1][cols + 1][];
        float[][] uvF = new float[(rows + 1) * (cols + 1)][];
        for (int i = 0; i <= rows; i++) {
            float vv = (float) i / rows;
            float hw;
            if (vv < 0.1f) hw = W * (float) Math.sqrt(Math.max(0.0, 1 - Math.pow((0.1f - vv) / 0.1f, 2) * 0.55));
            else if (vv < 0.45f) hw = W;
            else hw = W * (float) Math.pow(1 - (vv - 0.45f) / 0.55f, 0.85) + 0.004f;
            for (int j = 0; j <= cols; j++) {
                float u = (float) j / cols * 2 - 1;
                float x = u * hw;
                float z = Z0 - CURVE * (1 - (x / W) * (x / W));
                float y = TOP + vv * H;
                front[i][j] = v(CX + x, y, z);
                back[i][j] = v(CX + x, y, z + TH);
            }
        }
        JetMesh.UV face = (p, nrm, s, t, out) -> {
            out[0] = (CityKit.SHIELD_FACE[0] + 0.5f + JetMesh.clamp(((p[0] - CX) / (2 * W) + 0.5f), 0f, 1f) * 63f) / 256f;
            out[1] = (CityKit.SHIELD_FACE[1] + 0.5f + JetMesh.clamp((p[1] - TOP) / H, 0f, 1f) * 95f) / 256f;
        };
        JetMesh.UV backUv = (p, nrm, s, t, out) -> {
            out[0] = (CityKit.SHIELD_BACK[0] + 0.5f + JetMesh.clamp(((p[0] - CX) / (2 * W) + 0.5f), 0f, 1f) * 31f) / 256f;
            out[1] = (CityKit.SHIELD_BACK[1] + 0.5f + JetMesh.clamp((p[1] - TOP) / H, 0f, 1f) * 47f) / 256f;
        };
        for (int i = 0; i < rows; i++)
            for (int j = 0; j < cols; j++) {
                float[][] P = {front[i][j], front[i][j + 1], front[i + 1][j + 1], front[i + 1][j]};
                float[][] N = new float[4][];
                for (int k = 0; k < 4; k++) {
                    float x = P[k][0] - CX;
                    N[k] = JetMesh.norm(v(-2 * CURVE * x / (W * W) * -1 * 0.5f, 0, -1));
                }
                b.quad(P, N, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, face);
                float[][] Q = {back[i][j], back[i][j + 1], back[i + 1][j + 1], back[i + 1][j]};
                float[] nb = v(0, 0, 1);
                b.quad(Q, new float[][]{nb, nb, nb, nb}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, backUv);
            }
        // the rim: round the outline (left side down, the point, right side up, the top across)
        java.util.List<int[]> outline = new java.util.ArrayList<>();
        for (int i = 0; i <= rows; i++) outline.add(new int[]{i, 0});
        for (int i = rows; i >= 0; i--) outline.add(new int[]{i, cols});
        for (int j = cols; j >= 0; j--) outline.add(new int[]{0, j});
        for (int k = 0; k + 1 < outline.size(); k++) {
            int[] a = outline.get(k), c = outline.get(k + 1);
            float[] fa = front[a[0]][a[1]], fc = front[c[0]][c[1]];
            if (JetMesh.len(JetMesh.sub(fa, fc)) < 1e-4f) continue;
            float[] ba = back[a[0]][a[1]], bc = back[c[0]][c[1]];
            float[] mid = JetMesh.scale(JetMesh.add(fa, fc), 0.5f);
            float[] out = JetMesh.norm(v(mid[0] - CX, mid[1] - (TOP + H * 0.35f), 0));
            b.quad(new float[][]{fa, fc, bc, ba}, new float[][]{out, out, out, out}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(CityKit.GOLD));
        }
        // the arm straps behind (where the forearm goes)
        b.box(v(-0.06f, 0.30f, Z0 + TH - 0.005f), v(0.20f, 0.34f, 0.12f), patch(CityKit.LEATHER_D));
        b.box(v(-0.06f, 0.52f, Z0 + TH - 0.005f), v(0.20f, 0.56f, 0.12f), patch(CityKit.LEATHER_D));
        return b.done();
    }
}
