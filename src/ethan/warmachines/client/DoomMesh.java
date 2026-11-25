package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * Ethan, 16 Oct 2026 ("the doom skin looks so shit, it should look like the real thing, just like Avengers: Doomsday"):
 * Doctor Doom in 3D over the painted armour (titanium mask, green tunic over mail, plate arms; the equipment layer
 * doom.png), drawn by {@link DoomLayer}. Built once.
 * <ul>
 * <li>HOOD: the forest-green hood round the head, open at the face, coming to a point over the brow, its dark lining
 *   inside and the cloth falling onto the shoulders.</li>
 * <li>MASK: the titanium face in relief: the heavy brow, the nose ridge, cheek plates, the frame of the grim mouth
 *   grille, the chin, rivets at the temples and the jaw; EYES: the slits glowing green (drawn full bright).</li>
 * <li>CLOAK: the long green cloak from the shoulders to the ankles, its dark lining and hem, and the cowl round the neck.</li>
 * <li>PAULDRON_R / _L: two-lame titanium pauldrons with a plate of glowing green runes on the outside and rivets.</li>
 * <li>CUFF_R / _L: the flared gauntlet cuffs below the elbow; BUCKLE: the round steel buckle with a green stone.</li>
 * </ul>
 * Spaces as in {@link JetpackLayer}: y down, the face toward -z, the person's right toward -x (head space from the neck,
 * body space from the shoulders, arm space from the shoulder joint).
 */
public final class DoomMesh {
    private DoomMesh() {}

    public static final JetMesh.Part HOOD = hood(), MASK = mask(), EYES = eyes(), CLOAK = cloak(),
            PAULDRON_R = pauldron(-1), PAULDRON_L = pauldron(1), CUFF_R = cuff(-1), CUFF_L = cuff(1), BUCKLE = buckle();

    public static int triangles() {
        int t = 0;
        for (JetMesh.Part p : new JetMesh.Part[]{HOOD, MASK, EYES, CLOAK, PAULDRON_R, PAULDRON_L, CUFF_R, CUFF_L, BUCKLE}) t += p.triangles();
        return t;
    }

    private static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    private static float sp(double t, float n) { return (float) (Math.signum(t) * Math.pow(Math.abs(t), 2.0 / n)); }

    private static void face(JetMesh.B b, float[] p0, float[] p1, float[] p2, float[] p3, float[] n, float[] uv) {
        b.quad(new float[][]{p0, p1, p2, p3}, new float[][]{n, n, n, n}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(uv));
    }

    // ------------------------------------------------------------------ the hood
    static JetMesh.Part hood() {
        JetMesh.B b = new JetMesh.B(false);
        // rows from the crown down to the shoulders: height, size, how far the face opening reaches round each side (rad)
        float[] ys = {-0.70f, -0.665f, -0.62f, -0.56f, -0.48f, -0.36f, -0.22f, -0.08f, 0.04f, 0.12f};
        float[] ss = {0.10f, 0.62f, 0.88f, 0.99f, 1.02f, 1.02f, 1.02f, 1.05f, 1.15f, 1.30f};
        float[] a0 = {0.0f, 0.0f, 0.0f, 0.22f, 0.62f, 0.70f, 0.70f, 0.66f, 0.60f, 0.56f};
        float hx = 0.37f, hz = 0.37f, cz = 0.035f, n = 3f, thick = 0.022f;
        int rows = ys.length, m = 28;
        float[][][] out = new float[rows][m + 1][], in = new float[rows][m + 1][], nn = new float[rows][m + 1][];
        for (int i = 0; i < rows; i++)
            for (int j = 0; j <= m; j++) {
                double lon = a0[i] + (2 * Math.PI - 2 * a0[i]) * j / m;
                float sx = sp(Math.sin(lon), n), sz = -sp(Math.cos(lon), n);
                // the point over the brow: the front of the top rows pulled forward and down a little
                float peak = (float) Math.max(0, Math.cos(lon)) * (i >= 2 && i <= 3 ? 0.05f : 0f);
                float r = ss[i];
                out[i][j] = v(sx * hx * r, ys[i] + peak * 0.4f, cz + sz * hz * r - peak);
                in[i][j] = v(sx * (hx * r - thick), ys[i] + peak * 0.4f + (i == 0 ? thick : 0), cz + sz * (hz * r - thick) - peak);
                float up = i < 3 ? -0.8f + i * 0.25f : (i >= rows - 2 ? 0.35f : 0f);
                nn[i][j] = JetMesh.norm(v(sx, up, sz));
            }
        for (int i = 0; i < rows - 1; i++)
            for (int j = 0; j < m; j++) {
                float[][] N = {nn[i][j], nn[i][j + 1], nn[i + 1][j + 1], nn[i + 1][j]};
                float t0 = (float) i / (rows - 1), t1 = (float) (i + 1) / (rows - 1);
                b.quad(new float[][]{out[i][j], out[i][j + 1], out[i + 1][j + 1], out[i + 1][j]}, N,
                        new float[]{(j % 2), (j % 2) + 0.5f, (j % 2) + 0.5f, (j % 2)}, new float[]{t0, t0, t1, t1}, patch(CityKit.D_GREEN));
                float[][] Ni = {JetMesh.scale(N[0], -1), JetMesh.scale(N[1], -1), JetMesh.scale(N[2], -1), JetMesh.scale(N[3], -1)};
                b.quad(new float[][]{in[i][j], in[i][j + 1], in[i + 1][j + 1], in[i + 1][j]}, Ni,
                        new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(CityKit.D_GREEN_D));
            }
        // the folded edge round the face opening and along the bottom
        for (int i = 0; i < rows - 1; i++)
            for (int e = 0; e <= m; e += m) {
                float[] fn = JetMesh.norm(v(e == 0 ? 0.6f : -0.6f, 0, -1));
                face(b, out[i][e], out[i + 1][e], in[i + 1][e], in[i][e], fn, CityKit.D_GREEN_D);
            }
        for (int j = 0; j < m; j++)
            face(b, out[rows - 1][j], out[rows - 1][j + 1], in[rows - 1][j + 1], in[rows - 1][j], v(0, 1, 0), CityKit.D_GREEN_D);
        return b.done();
    }

    // ------------------------------------------------------------------ the titanium mask (over the painted face at z -0.3125)
    static JetMesh.Part mask() {
        JetMesh.B b = new JetMesh.B(false);
        float z0 = -0.312f;
        // the heavy brow, a little proud of the face, sloping back at the temples
        b.box(v(-0.30f, -0.445f, z0 - 0.045f), v(0.30f, -0.385f, z0), patch(CityKit.D_STEEL));
        b.box(v(-0.31f, -0.385f, z0 - 0.025f), v(-0.235f, -0.36f, z0), patch(CityKit.D_STEEL_D));
        b.box(v(0.235f, -0.385f, z0 - 0.025f), v(0.31f, -0.36f, z0), patch(CityKit.D_STEEL_D));
        // the nose ridge down from the brow
        b.box(v(-0.035f, -0.39f, z0 - 0.06f), v(0.035f, -0.215f, z0), patch(CityKit.D_STEEL));
        b.box(v(-0.055f, -0.235f, z0 - 0.045f), v(0.055f, -0.205f, z0), patch(CityKit.D_STEEL_D));
        // the cheek plates under the eyes
        for (int s = -1; s <= 1; s += 2) {
            b.box(v(s < 0 ? -0.30f : 0.05f, -0.30f, z0 - 0.035f), v(s < 0 ? -0.05f : 0.30f, -0.215f, z0), patch(CityKit.D_STEEL));
            b.box(v(s < 0 ? -0.315f : 0.27f, -0.36f, z0 - 0.02f), v(s < 0 ? -0.27f : 0.315f, -0.06f, z0), patch(CityKit.D_STEEL_D));
        }
        // the frame round the mouth grille, its bars over the dark slots
        b.box(v(-0.24f, -0.205f, z0 - 0.03f), v(0.24f, -0.185f, z0), patch(CityKit.D_STEEL_D));
        b.box(v(-0.24f, -0.125f, z0 - 0.03f), v(0.24f, -0.105f, z0), patch(CityKit.D_STEEL_D));
        for (int k = 0; k < 7; k++) {
            float x = -0.18f + k * 0.06f;
            b.box(v(x - 0.012f, -0.185f, z0 - 0.02f), v(x + 0.012f, -0.125f, z0), patch(CityKit.D_STEEL));
        }
        // the chin
        b.box(v(-0.22f, -0.105f, z0 - 0.04f), v(0.22f, 0.04f, z0), patch(CityKit.D_STEEL));
        b.box(v(-0.12f, -0.02f, z0 - 0.055f), v(0.12f, 0.05f, z0 - 0.02f), patch(CityKit.D_STEEL_D));
        // rivets: temples, cheeks, jaw
        float[][] rv = {{-0.27f, -0.415f}, {0.27f, -0.415f}, {-0.27f, -0.25f}, {0.27f, -0.25f}, {-0.27f, -0.09f}, {0.27f, -0.09f}, {-0.17f, 0.0f}, {0.17f, 0.0f}};
        for (float[] r : rv) b.box(v(r[0] - 0.016f, r[1] - 0.016f, z0 - 0.065f), v(r[0] + 0.016f, r[1] + 0.016f, z0 - 0.03f), patch(CityKit.D_RIVET));
        return b.done();
    }

    /** The eye slits, deep and glowing green (full bright). */
    static JetMesh.Part eyes() {
        JetMesh.B b = new JetMesh.B(false);
        float z0 = -0.313f;
        b.box(v(-0.23f, -0.375f, z0 - 0.012f), v(-0.065f, -0.31f, z0 + 0.002f), patch(CityKit.D_EYE));
        b.box(v(0.065f, -0.375f, z0 - 0.012f), v(0.23f, -0.31f, z0 + 0.002f), patch(CityKit.D_EYE));
        return b.done();
    }

    // ------------------------------------------------------------------ the cloak and the cowl
    static JetMesh.Part cloak() {
        JetMesh.B b = new JetMesh.B(false);
        int cols = 12, rows = 14;
        float[][][] out = new float[rows + 1][cols + 1][], in = new float[rows + 1][cols + 1][];
        for (int i = 0; i <= rows; i++) {
            float t = (float) i / rows;
            float y = -0.02f + t * 1.42f;
            float hw = 0.33f + 0.22f * t;
            float zb = 0.16f + 0.24f * t * t;
            for (int j = 0; j <= cols; j++) {
                float u = (float) j / cols * 2 - 1;
                float fold = 0.04f * t * (float) Math.sin(u * Math.PI * 3.0) + 0.015f * (float) Math.sin(u * Math.PI * 7.0) * t;
                float wrap = (1 - t) * (1 - t) * 0.20f * u * u;   // over the shoulders the cloth wraps forward
                float z = zb + fold - wrap;
                out[i][j] = v(u * hw, y, z + 0.014f);
                in[i][j] = v(u * hw * 0.99f, y, z);
            }
        }
        for (int i = 0; i < rows; i++)
            for (int j = 0; j < cols; j++) {
                boolean hem = i == rows - 1;
                float[] no = JetMesh.norm(v(0, -0.15f, 1)), ni = JetMesh.norm(v(0, 0.15f, -1));
                b.quad(new float[][]{out[i][j], out[i][j + 1], out[i + 1][j + 1], out[i + 1][j]}, new float[][]{no, no, no, no},
                        new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(hem ? CityKit.D_GREEN_D : CityKit.D_GREEN));
                b.quad(new float[][]{in[i][j], in[i][j + 1], in[i + 1][j + 1], in[i + 1][j]}, new float[][]{ni, ni, ni, ni},
                        new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(CityKit.D_GREEN_D));
            }
        for (int s = 0; s <= cols; s += cols)
            for (int i = 0; i < rows; i++)
                face(b, out[i][s], out[i + 1][s], in[i + 1][s], in[i][s], v(s == 0 ? -1 : 1, 0, 0), CityKit.D_GREEN_D);
        for (int j = 0; j < cols; j++)
            face(b, out[rows][j], out[rows][j + 1], in[rows][j + 1], in[rows][j], v(0, 1, 0), CityKit.D_GREEN_D);
        // the cowl: the hood's cloth gathered round the neck and over the tops of the shoulders
        DefenderMesh.band(b, v(0, 0, 0.01f), 0.29f, 0.17f, 3f, -0.03f, 0.09f, 0.03f, CityKit.D_GREEN);
        DefenderMesh.band(b, v(0, 0, 0.01f), 0.33f, 0.20f, 3f, 0.07f, 0.13f, 0.0f, CityKit.D_GREEN_D);
        return b.done();
    }

    // ------------------------------------------------------------------ the pauldrons and the gauntlet cuffs
    static JetMesh.Part pauldron(int side) {
        JetMesh.B b = new JetMesh.B(false);
        float cx = side * 0.0625f + side * 0.02f;
        b.ellipsoid(v(cx, 0.0f, 0f), 0.205f, 0.16f, 0.205f, -90, 25, 0, 360, 7, 22, patch(CityKit.D_STEEL));
        b.ellipsoid(v(cx + side * 0.01f, 0.115f, 0f), 0.18f, 0.11f, 0.19f, -35, 30, 0, 360, 4, 22, patch(CityKit.D_STEEL_D));
        // the rune plate on the outside, glowing sigils cut in it, a rivet at each corner
        float xo = cx + side * 0.198f;
        b.box(v(Math.min(xo, xo + side * 0.03f), -0.075f, -0.095f), v(Math.max(xo, xo + side * 0.03f), 0.095f, 0.095f), patch(CityKit.D_RUNE));
        for (int a = -1; a <= 1; a += 2)
            for (int c = -1; c <= 1; c += 2) {
                float x = xo + side * 0.03f, y = 0.01f + a * 0.07f, z = c * 0.08f;
                b.box(v(Math.min(x, x + side * 0.015f), y - 0.013f, z - 0.013f), v(Math.max(x, x + side * 0.015f), y + 0.013f, z + 0.013f), patch(CityKit.D_RIVET));
            }
        // a ridge over the top, front to back
        float[][] ridge = new float[9][];
        for (int i = 0; i <= 8; i++) {
            float z = -0.18f + i * 0.045f;
            float q = Math.max(0f, 1 - (z / 0.2f) * (z / 0.2f));
            ridge[i] = v(cx, -0.16f * (float) Math.sqrt(q) - 0.008f, z);
        }
        JetMesh.hose(b, ridge, 0.018f, patch(CityKit.D_STEEL_D));
        return b.done();
    }

    static JetMesh.Part cuff(int side) {
        JetMesh.B b = new JetMesh.B(false);
        float cx = side * 0.0625f;
        b.tube(v(cx, 0.345f, 0f), v(cx, 0.47f, 0f), 0.205f, 0.168f, 14, patch(CityKit.D_STEEL), true, false);
        b.tube(v(cx, 0.335f, 0f), v(cx, 0.36f, 0f), 0.212f, 0.212f, 14, patch(CityKit.D_STEEL_D), false, false);
        // a green stone on the back of the cuff
        b.ellipsoid(v(cx + side * 0.185f, 0.40f, 0f), 0.022f, 0.03f, 0.03f, -90, 90, 0, 360, 4, 8, patch(CityKit.D_GLOW));
        return b.done();
    }

    static JetMesh.Part buckle() {
        JetMesh.B b = new JetMesh.B(false);
        b.tube(v(0, 0.53f, -0.128f), v(0, 0.53f, -0.158f), 0.062f, 0.062f, 14, patch(CityKit.D_STEEL), false, true);
        b.tube(v(0, 0.53f, -0.158f), v(0, 0.53f, -0.17f), 0.035f, 0.03f, 10, patch(CityKit.D_GLOW), false, true);
        return b.done();
    }
}
