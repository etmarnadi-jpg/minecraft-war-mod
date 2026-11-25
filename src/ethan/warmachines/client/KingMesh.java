package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * Ethan, 16 Oct 2026 ("a king for the villagers in the castle ... really cool looking armor"): the King's armour in 3D,
 * drawn over his skin (blackened plate with gold trim) by {@link DefenderGearLayer}. Built once.
 * <ul>
 * <li>HELM: a closed helm in blackened steel, gold brow and nose bars, the eye slit and breaths, and on it the CROWN: a
 *   gold band set with rubies and sapphires, four tall and four short points, a red velvet cap, a gold orb and cross.</li>
 * <li>MANTLE: the ermine collar over the shoulders with its gold clasps and chain; SUN: a gold sun with a ruby on the
 *   breastplate; CAPE: the red royal cape from the shoulders to the heels, its dark lining and a gold hem.</li>
 * <li>PAULDRON_R / _L: big three-lame pauldrons, blackened with gold edges, a gold crest and a ruby.</li>
 * <li>GREATSWORD: a long dark blade with glowing runes, a wide gold guard with a sapphire, a long grip, a ruby pommel.</li>
 * </ul>
 * Spaces as in {@link DefenderMesh} (y down, the face toward -z, the person's right toward -x).
 */
public final class KingMesh {
    private KingMesh() {}

    public static final JetMesh.Part HELM = helm(), MANTLE = mantle(), SUN = sun(), CAPE = cape(),
            PAULDRON_R = pauldron(-1), PAULDRON_L = pauldron(1), GREATSWORD = greatsword();

    public static int triangles() {
        int t = 0;
        for (JetMesh.Part p : new JetMesh.Part[]{HELM, MANTLE, SUN, CAPE, PAULDRON_R, PAULDRON_L, GREATSWORD}) t += p.triangles();
        return t;
    }

    private static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    private static float sp(double t, float n) { return (float) (Math.signum(t) * Math.pow(Math.abs(t), 2.0 / n)); }

    /** A point on a rounded-box outline (exponent n), half sizes hx hz, at angle a (0 = the front, -z). */
    private static float[] round(double a, float hx, float hz, float n, float y) {
        return v(sp(Math.sin(a), n) * hx, y, -sp(Math.cos(a), n) * hz);
    }

    // ------------------------------------------------------------------ the crowned helm
    static JetMesh.Part helm() {
        JetMesh.B b = new JetMesh.B(false);
        float[] c = {0f, -0.26f, 0.0f};
        DefenderMesh.shell(b, c, 0.32f, 0.31f, 0.33f, 4.5f, 0.035f, 0.035f, 0.03f, CityKit.DARK, CityKit.DARK_D);
        DefenderMesh.band(b, c, 0.325f, 0.335f, 4.5f, 0.03f, -0.02f, 0.006f, CityKit.GILT);              // the gold rim at the chin
        // the eye slit, the gold brow bar over it and the nose bar down the face
        b.box(v(-0.25f, -0.33f, -0.348f), v(-0.03f, -0.295f, -0.33f), patch(CityKit.SLIT));
        b.box(v(0.03f, -0.33f, -0.348f), v(0.25f, -0.295f, -0.33f), patch(CityKit.SLIT));
        b.box(v(-0.27f, -0.37f, -0.352f), v(0.27f, -0.335f, -0.328f), patch(CityKit.GILT));
        b.box(v(-0.03f, -0.47f, -0.356f), v(0.03f, 0.02f, -0.328f), patch(CityKit.GILT));
        // breaths on both cheeks
        for (int s = -1; s <= 1; s += 2)
            for (int r = 0; r < 3; r++)
                for (int k = 0; k < 3; k++) {
                    float x = s * (0.11f + k * 0.045f);
                    b.box(v(x - 0.01f, -0.20f + r * 0.05f, -0.344f), v(x + 0.01f, -0.18f + r * 0.05f, -0.328f), patch(CityKit.SLIT));
                }
        // the crown: a band round the top of the helm
        float n = 4.5f, hx = 0.305f, hz = 0.315f, y0 = -0.50f, y1 = -0.63f;
        DefenderMesh.band(b, v(0, 0, 0), hx, hz, n, y0, y1, 0.02f, CityKit.GILT);
        // the velvet cap inside it, the orb and the cross on top
        b.ellipsoid(v(0f, -0.60f, 0f), 0.27f, 0.12f, 0.28f, -90, 0, 0, 360, 6, 20, patch(CityKit.ROYAL));
        b.ellipsoid(v(0f, -0.76f, 0f), 0.045f, 0.045f, 0.045f, -90, 90, 0, 360, 6, 10, patch(CityKit.GILT));
        b.box(v(-0.014f, -0.90f, -0.014f), v(0.014f, -0.79f, 0.014f), patch(CityKit.GILT));
        b.box(v(-0.045f, -0.865f, -0.014f), v(0.045f, -0.84f, 0.014f), patch(CityKit.GILT));
        // eight points round the band (tall ones front, back and sides, a gold ball on each short one) and a gem under each
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            boolean tall = k % 2 == 0;
            float[] base = round(a, hx + 0.012f, hz + 0.012f, n, y1);
            float h = tall ? 0.17f : 0.09f;
            b.tube(base, v(base[0] * 0.97f, y1 - h, base[2] * 0.97f), tall ? 0.05f : 0.04f, 0.006f, 5, patch(CityKit.GILT), true, false);
            if (!tall) b.ellipsoid(v(base[0] * 0.97f, y1 - h - 0.02f, base[2] * 0.97f), 0.022f, 0.022f, 0.022f, -90, 90, 0, 360, 4, 8, patch(CityKit.GILT));
            float[] g = round(a, hx + 0.03f, hz + 0.03f, n, (y0 + y1) / 2 + 0.01f);
            b.ellipsoid(g, 0.034f, 0.034f, 0.034f, -90, 90, 0, 360, 5, 8, patch(k % 4 == 0 ? CityKit.GEM_R : CityKit.GEM_B));
        }
        return b.done();
    }

    // ------------------------------------------------------------------ the mantle, the sun and the cape
    static JetMesh.Part mantle() {
        JetMesh.B b = new JetMesh.B(false);
        // the ermine collar: wide over the shoulders, close round the neck
        DefenderMesh.band(b, v(0, 0, 0.01f), 0.25f, 0.16f, 3f, 0.15f, -0.05f, 0.11f, CityKit.ERMINE);
        DefenderMesh.band(b, v(0, 0, 0.01f), 0.36f, 0.27f, 3f, 0.17f, 0.15f, 0.0f, CityKit.ERMINE);   // its lower edge
        // the clasps and the chain between them
        for (int s = -1; s <= 1; s += 2)
            b.ellipsoid(v(s * 0.15f, 0.12f, -0.205f), 0.045f, 0.045f, 0.02f, -90, 90, -90, 90, 5, 8, patch(CityKit.GILT));
        float[][] chain = new float[9][];
        for (int i = 0; i < 9; i++) {
            float x = -0.15f + i * 0.0375f;
            chain[i] = v(x, 0.12f + 0.06f * (1 - (x / 0.15f) * (x / 0.15f)), -0.215f);
        }
        JetMesh.hose(b, chain, 0.012f, patch(CityKit.GILT));
        return b.done();
    }

    static JetMesh.Part sun() {
        JetMesh.B b = new JetMesh.B(false);
        float[] c = v(0f, 0.36f, -0.128f);
        b.ellipsoid(c, 0.075f, 0.075f, 0.025f, -90, 90, -90, 90, 6, 10, patch(CityKit.GILT));
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            float dx = (float) Math.sin(a), dy = (float) Math.cos(a);
            b.tube(v(c[0] + dx * 0.07f, c[1] + dy * 0.07f, c[2] - 0.006f), v(c[0] + dx * 0.13f, c[1] + dy * 0.13f, c[2] - 0.004f), 0.016f, 0.003f, 4, patch(CityKit.GILT), false, false);
        }
        b.ellipsoid(v(c[0], c[1], c[2] - 0.022f), 0.03f, 0.03f, 0.018f, -90, 90, -90, 90, 5, 8, patch(CityKit.GEM_R));
        return b.done();
    }

    /** The cape: from the shoulders to the heels, wider and further back toward the hem, in soft folds. */
    static JetMesh.Part cape() {
        JetMesh.B b = new JetMesh.B(false);
        int cols = 10, rows = 12;
        float[][][] out = new float[rows + 1][cols + 1][], in = new float[rows + 1][cols + 1][];
        for (int i = 0; i <= rows; i++) {
            float t = (float) i / rows;
            float y = 0.03f + t * 1.56f;
            float hw = 0.30f + 0.20f * t;
            float zb = 0.17f + 0.26f * t * t;
            for (int j = 0; j <= cols; j++) {
                float u = (float) j / cols * 2 - 1;
                float fold = 0.03f * t * (float) Math.sin(u * Math.PI * 2.5);
                // round the shoulders at the top: the sides wrap forward a little
                float wrap = (1 - t) * 0.10f * u * u;
                float z = zb + fold - wrap;
                out[i][j] = v(u * hw, y, z + 0.012f);
                in[i][j] = v(u * hw, y, z);
            }
        }
        for (int i = 0; i < rows; i++)
            for (int j = 0; j < cols; j++) {
                float[] cloth = i == rows - 1 ? CityKit.GILT : CityKit.ROYAL;
                float[][] P = {out[i][j], out[i][j + 1], out[i + 1][j + 1], out[i + 1][j]};
                float[] no = JetMesh.norm(v(0, -0.15f, 1));
                b.quad(P, new float[][]{no, no, no, no}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(cloth));
                float[][] Q = {in[i][j], in[i][j + 1], in[i + 1][j + 1], in[i + 1][j]};
                float[] ni = JetMesh.norm(v(0, 0.15f, -1));
                b.quad(Q, new float[][]{ni, ni, ni, ni}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(i == rows - 1 ? CityKit.GILT : CityKit.ROYAL_D));
            }
        // the side edges: a thin gold strip each side
        for (int s = 0; s <= cols; s += cols)
            for (int i = 0; i < rows; i++) {
                float[][] P = {out[i][s], out[i + 1][s], in[i + 1][s], in[i][s]};
                float[] ns = v(s == 0 ? -1 : 1, 0, 0);
                b.quad(P, new float[][]{ns, ns, ns, ns}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(CityKit.GILT));
            }
        return b.done();
    }

    // ------------------------------------------------------------------ the pauldrons
    static JetMesh.Part pauldron(int side) {
        JetMesh.B b = new JetMesh.B(false);
        float cx = side * 0.0625f + side * 0.03f;
        float[][] lames = {{0.00f, 0.25f, 0.20f, 0.23f, -90}, {0.13f, 0.235f, 0.13f, 0.215f, -35}, {0.23f, 0.215f, 0.10f, 0.195f, -30}};
        for (int k = 0; k < 3; k++) {
            float[] L = lames[k];
            float x = cx + side * 0.01f * k;
            b.ellipsoid(v(x, L[0], 0f), L[1], L[2], L[3], L[4], 25, 0, 360, k == 0 ? 7 : 4, 22, patch(k == 1 ? CityKit.DARK_D : CityKit.DARK));
            // its gold edge
            int m = 22;
            float yEdge = L[0] + L[2] * (float) Math.sin(Math.toRadians(25));
            float r = (float) Math.cos(Math.toRadians(25));
            float[][][] rings = new float[2][m][];
            for (int j = 0; j < m; j++) {
                double a = 2 * Math.PI * j / m;
                float sx = (float) Math.sin(a), sz = (float) -Math.cos(a);
                rings[0][j] = v(x + sx * L[1] * r * 1.01f, yEdge - 0.022f, sz * L[3] * r * 1.01f);
                rings[1][j] = v(x + sx * L[1] * r * 1.01f, yEdge + 0.004f, sz * L[3] * r * 1.01f);
            }
            b.loft(rings, true, patch(CityKit.GILT), true, false);
        }
        // a gold crest over the top, front to back, and a ruby at the front
        float[][] crest = new float[11][];
        for (int i = 0; i <= 10; i++) {
            float z = -0.21f + i * 0.042f;
            float q = Math.max(0f, 1 - (z / 0.23f) * (z / 0.23f));
            crest[i] = v(cx, -0.20f * (float) Math.sqrt(q) - 0.01f, z);
        }
        JetMesh.hose(b, crest, 0.022f, patch(CityKit.GILT));
        b.ellipsoid(v(cx, -0.06f, -0.225f), 0.035f, 0.035f, 0.02f, -90, 90, -90, 90, 5, 8, patch(CityKit.GEM_R));
        return b.done();
    }

    // ------------------------------------------------------------------ the greatsword
    static JetMesh.Part greatsword() {
        JetMesh.B b = new JetMesh.B(false);
        float[] hand = v(-0.0625f, 0.60f, -0.02f);
        float[] d = JetMesh.norm(v(0, -0.35f, -1f));
        float[] w = v(1, 0, 0);
        float[] t = JetMesh.norm(JetMesh.cross(d, w));
        float len = 1.45f, half = 0.085f;
        // the ruby pommel, the long grip
        b.ellipsoid(JetMesh.sub(hand, JetMesh.scale(d, 0.25f)), 0.05f, 0.05f, 0.05f, -90, 90, 0, 360, 6, 10, patch(CityKit.GILT));
        b.ellipsoid(JetMesh.sub(hand, JetMesh.scale(d, 0.29f)), 0.03f, 0.03f, 0.03f, -90, 90, 0, 360, 5, 8, patch(CityKit.GEM_R));
        b.tube(JetMesh.sub(hand, JetMesh.scale(d, 0.22f)), JetMesh.add(hand, JetMesh.scale(d, 0.10f)), 0.03f, 0.032f, 8, patch(CityKit.GRIP), false, false);
        // the wide gold guard, its ends curled toward the point, a sapphire in the middle on both faces
        float[] g = JetMesh.add(hand, JetMesh.scale(d, 0.12f));
        float gw = 0.27f;
        b.tube(JetMesh.add(g, JetMesh.scale(w, -gw)), JetMesh.add(g, JetMesh.scale(w, gw)), 0.03f, 0.03f, 8, patch(CityKit.GILT), true, true);
        for (int s = -1; s <= 1; s += 2) {
            float[] end = JetMesh.add(g, JetMesh.scale(w, s * gw));
            b.tube(end, JetMesh.add(end, JetMesh.scale(d, 0.07f)), 0.03f, 0.012f, 6, patch(CityKit.GILT), false, true);
        }
        b.box(JetMesh.add(g, v(-0.07f, -0.04f, -0.04f)), JetMesh.add(g, v(0.07f, 0.04f, 0.04f)), patch(CityKit.GILT));
        for (int s = -1; s <= 1; s += 2)
            b.ellipsoid(JetMesh.add(g, JetMesh.scale(t, s * 0.045f)), 0.032f, 0.032f, 0.032f, -90, 90, 0, 360, 5, 8, patch(CityKit.GEM_B));
        // the blade: dark, a flattened diamond section, narrowing to the point
        int n = 8;
        float[][][] rings = new float[n + 1][][];
        for (int i = 0; i <= n; i++) {
            float f = (float) i / n;
            float hw = i == n ? 0.002f : half * (f < 0.82f ? 1f - 0.15f * f : (1f - 0.15f * 0.82f) * (1f - (f - 0.82f) / 0.18f * 0.97f));
            float th = Math.max(0.004f, hw * 0.4f);
            float[] p = JetMesh.add(g, JetMesh.scale(d, 0.045f + f * len));
            rings[i] = new float[][]{JetMesh.add(p, JetMesh.scale(w, hw)), JetMesh.add(p, JetMesh.scale(t, th)), JetMesh.add(p, JetMesh.scale(w, -hw)), JetMesh.add(p, JetMesh.scale(t, -th))};
        }
        b.loft(rings, true, patch(CityKit.RUNE), false, false);
        b.cap(rings[0], JetMesh.scale(d, -1), patch(CityKit.RUNE));
        return b.done();
    }
}
