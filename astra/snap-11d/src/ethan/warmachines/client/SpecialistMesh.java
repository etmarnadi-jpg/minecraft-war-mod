package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;
import static ethan.warmachines.client.MotorMesh.v;

/**
 * The medic's, sniper's and engineer's own gear in 3D (war spec 08), drawn by {@link CombatGearLayer} on top of the usual
 * combat kit. The spaces of {@link SoldierMesh} (blocks, y down, the face toward -z, the person's right toward -x):
 * head (neck at 0), body (neck at 0, waist at 0.75), arms (shoulder pivot at 0, the fist at about y 0.6; the left arm
 * x -0.0625..0.1875, the right x -0.1875..0.0625).
 * <ul>
 * <li>Medic: red-cross patches on both sides and the back of the helmet, the white armband with the red cross on the left
 * arm, the big aid bag on the left hip on a strap over the right shoulder.</li>
 * <li>Sniper: the boonie hat with its wide soft brim and the ghillie tufts round it, the ghillie cape (strips of burlap
 * over the shoulders, the back and the arms), the scope's lens cap hanging at the chest.</li>
 * <li>Engineer: the hard hat with its brim and ridge and the goggles on its front, the tool vest's pouches with a hammer,
 * pliers and screwdrivers sticking out, the wrench on the right hip, work gloves.</li>
 * </ul>
 */
public final class SpecialistMesh {
    private SpecialistMesh() {}

    public static final JetMesh.Part MEDIC_HELMET = medicHelmet(), MEDBAG = medBag(), ARMBAND = armband(),
            BOONIE = boonie(), GHILLIE_BODY = ghillieBody(), GHILLIE_ARM_R = ghillieArm(-1), GHILLIE_ARM_L = ghillieArm(1),
            HARDHAT = hardhat(), TOOL_VEST = toolVest(), GLOVE_R = glove(-1), GLOVE_L = glove(1);

    public static int triangles() {
        int t = 0;
        for (JetMesh.Part p : new JetMesh.Part[]{MEDIC_HELMET, MEDBAG, ARMBAND, BOONIE, GHILLIE_BODY, GHILLIE_ARM_R, GHILLIE_ARM_L, HARDHAT, TOOL_VEST, GLOVE_R, GLOVE_L})
            t += p.triangles();
        return t;
    }

    // ------------------------------------------------------------------ medic
    /** The red-cross patches on the helmet's sides and back (head space). */
    static JetMesh.Part medicHelmet() {
        JetMesh.B b = new JetMesh.B(false);
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * 0.338f;
            MotorMesh.q(b, Kit.RED_CROSS, v(sx, 0, 0), v(x, -0.47f, -0.07f), v(x, -0.47f, 0.07f), v(x, -0.37f, 0.07f), v(x, -0.37f, -0.07f));
        }
        MotorMesh.q(b, Kit.RED_CROSS, v(0, 0, 1), v(-0.07f, -0.47f, 0.35f), v(0.07f, -0.47f, 0.35f), v(0.07f, -0.37f, 0.35f), v(-0.07f, -0.37f, 0.35f));
        MotorMesh.q(b, Kit.RED_CROSS, v(0, -1, 0), v(-0.08f, -0.583f, -0.06f), v(0.08f, -0.583f, -0.06f), v(0.08f, -0.583f, 0.1f), v(-0.08f, -0.583f, 0.1f));
        return b.done();
    }

    /** The aid bag (body space): a big pouch on the left hip with the cross on its side and top flap, its strap over the right shoulder. */
    static JetMesh.Part medBag() {
        JetMesh.B b = new JetMesh.B(false);
        float x0 = 0.24f, x1 = 0.40f, y0 = 0.50f, y1 = 0.86f, z0 = -0.14f, z1 = 0.14f;
        b.box(v(x0, y0, z0), v(x1, y1, z1), patch(Kit.MEDBAG));
        b.box(v(x0 - 0.005f, y0 - 0.01f, z0 - 0.005f), v(x1 + 0.005f, y0 + 0.09f, z1 + 0.005f), patch(Kit.MEDBAG));   // the flap
        MotorMesh.q(b, Kit.RED_CROSS, v(1, 0, 0), v(x1 + 0.003f, 0.6f, -0.08f), v(x1 + 0.003f, 0.6f, 0.08f), v(x1 + 0.003f, 0.78f, 0.08f), v(x1 + 0.003f, 0.78f, -0.08f));
        MotorMesh.q(b, Kit.RED_CROSS, v(0, 0, -1), v(x0 + 0.02f, 0.6f, z0 - 0.003f), v(x1 - 0.02f, 0.6f, z0 - 0.003f), v(x1 - 0.02f, 0.76f, z0 - 0.003f), v(x0 + 0.02f, 0.76f, z0 - 0.003f));
        // the strap: from the bag's top, across the chest and back, over the right shoulder
        SoldierMesh.strip(b, new float[][]{v(0.30f, 0.50f, -0.12f), v(0.10f, 0.30f, -0.205f), v(-0.14f, 0.06f, -0.2f), v(-0.24f, -0.01f, 0f)}, 0.05f, 0.012f, v(0, 0, -1), Kit.WEB);
        SoldierMesh.strip(b, new float[][]{v(-0.24f, -0.01f, 0f), v(-0.14f, 0.06f, 0.2f), v(0.10f, 0.30f, 0.2f), v(0.30f, 0.50f, 0.12f)}, 0.05f, 0.012f, v(0, 0, 1), Kit.WEB);
        return b.done();
    }

    /** The white armband with a red cross on the left upper arm (left-arm space). */
    static JetMesh.Part armband() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.075f, 0.12f, -0.14f), v(0.2f, 0.25f, 0.14f), patch(Kit.ARMBAND));
        MotorMesh.q(b, Kit.RED_CROSS, v(1, 0, 0), v(0.202f, 0.13f, -0.06f), v(0.202f, 0.13f, 0.06f), v(0.202f, 0.24f, 0.06f), v(0.202f, 0.24f, -0.06f));
        return b.done();
    }

    // ------------------------------------------------------------------ sniper
    /** Burlap tufts: a few thin strips hanging from p (both faces), length len, spread round. */
    static void tufts(JetMesh.B b, float[] p, float len, int n, long seed) {
        java.util.Random r = new java.util.Random(seed);
        for (int k = 0; k < n; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float dx = (float) Math.cos(a) * 0.05f, dz = (float) Math.sin(a) * 0.05f, w = 0.035f + r.nextFloat() * 0.03f;
            float l = len * (0.6f + 0.6f * r.nextFloat());
            float[] t = JetMesh.add(p, v(dx * 2.2f, l, dz * 2.2f));
            float[] s = JetMesh.norm(JetMesh.cross(v(dx, 0.1f, dz), v(0, 1, 0)));
            float[] p0 = JetMesh.add(p, JetMesh.scale(s, -w)), p1 = JetMesh.add(p, JetMesh.scale(s, w)),
                    p2 = JetMesh.add(t, JetMesh.scale(s, w * 0.4f)), p3 = JetMesh.add(t, JetMesh.scale(s, -w * 0.4f));
            float[] uv = r.nextBoolean() ? Kit.GHILLIE : Kit.GHILLIE_D;
            MotorMesh.q2(b, uv, uv, JetMesh.cross(s, v(0, 1, 0)), p0, p1, p2, p3);
        }
    }

    /** The boonie hat (head space): the crown, the soft brim drooping a little, the band with tufts stuck in it. */
    static JetMesh.Part boonie() {
        JetMesh.B b = new JetMesh.B(false);
        int m = 24;
        float[][][] crown = new float[3][m][];
        float[][][] brim = new float[2][m][];
        for (int j = 0; j < m; j++) {
            double a = Math.PI * 2 * j / m;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            crown[0][j] = v(s * 0.29f, -0.36f, 0.01f + c * 0.29f);
            crown[1][j] = v(s * 0.28f, -0.53f, 0.01f + c * 0.28f);
            crown[2][j] = v(s * 0.2f, -0.58f, 0.01f + c * 0.2f);
            float droop = 0.035f + 0.02f * (1 - c * c);
            brim[0][j] = v(s * 0.29f, -0.37f, 0.01f + c * 0.29f);
            brim[1][j] = v(s * 0.47f, -0.37f + droop, 0.01f + c * 0.47f);
        }
        b.loft(crown, true, patch(Kit.BOONIE), true, false);
        b.cap(crown[2], v(0, -1, 0), patch(Kit.BOONIE));
        b.loft(brim, true, patch(Kit.BOONIE), true, false);
        b.loft(brim, true, patch(Kit.BOONIE), true, true);
        float[][][] band = new float[2][m][];
        for (int j = 0; j < m; j++) {
            double a = Math.PI * 2 * j / m;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            band[0][j] = v(s * 0.293f, -0.38f, 0.01f + c * 0.293f);
            band[1][j] = v(s * 0.29f, -0.44f, 0.01f + c * 0.29f);
        }
        b.loft(band, true, patch(Kit.WEB), true, false);
        for (int k = 0; k < 10; k++) {
            double a = Math.PI * 2 * k / 10 + 0.2;
            tufts(b, v((float) Math.sin(a) * 0.3f, -0.43f, 0.01f + (float) Math.cos(a) * 0.3f), -0.12f, 2, 50 + k);
        }
        return b.done();
    }

    /** The ghillie cape (body space): rows of hanging strips over the shoulders, down the back and the chest's sides. */
    static JetMesh.Part ghillieBody() {
        JetMesh.B b = new JetMesh.B(false);
        long seed = 7;
        // over the shoulders
        for (int sx = -1; sx <= 1; sx += 2)
            for (int k = 0; k < 5; k++) tufts(b, v(sx * (0.08f + k * 0.05f), -0.01f, -0.1f + (k % 3) * 0.1f), 0.18f, 3, seed++);
        // down the back, three rows
        for (int row = 0; row < 3; row++)
            for (int k = 0; k < 6; k++) tufts(b, v(-0.22f + k * 0.088f, 0.05f + row * 0.22f, 0.15f + row * 0.01f), 0.24f, 2, seed++);
        // the chest's sides (the middle is left clear for the hands and the rifle)
        for (int sx = -1; sx <= 1; sx += 2)
            for (int row = 0; row < 2; row++)
                for (int k = 0; k < 2; k++) tufts(b, v(sx * (0.17f + k * 0.06f), 0.12f + row * 0.25f, -0.15f), 0.2f, 2, seed++);
        // the lens cap hanging on its cord at the chest
        b.tube(v(-0.05f, 0.30f, -0.155f), v(-0.05f, 0.30f, -0.18f), 0.03f, 0.03f, 10, patch(Kit.SCOPE), true, true);
        return b.done();
    }

    /** Ghillie strips down the outside of an arm (side -1 the right arm, 1 the left). */
    static JetMesh.Part ghillieArm(int side) {
        JetMesh.B b = new JetMesh.B(false);
        float xo = side < 0 ? -0.19f : 0.19f;
        for (int k = 0; k < 4; k++) tufts(b, v(xo, 0.02f + k * 0.12f, -0.05f + (k % 2) * 0.1f), 0.16f, 2, 200 + side * 10 + k);
        return b.done();
    }

    // ------------------------------------------------------------------ engineer
    /** The hard hat (head space): a high rounded shell with a centre ridge, the peak at the front, the goggles on its front. */
    static JetMesh.Part hardhat() {
        JetMesh.B b = new JetMesh.B(false);
        // head space: y down, so the dome is latitudes -90..0 (0..90 was a bowl hanging over the face; phase 8's first pictures)
        b.ellipsoid(v(0, -0.38f, 0.01f), 0.31f, 0.27f, 0.33f, -90, 0, 0, 360, 6, 24, patch(Kit.HARDHAT));
        // the brim all round, wider at the front (the peak)
        int m = 24;
        float[][][] brim = new float[2][m][];
        for (int j = 0; j < m; j++) {
            double a = Math.PI * 2 * j / m;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            float grow = c < 0 ? 0.05f + 0.07f * c * c : 0.04f;   // c < 0: the front (-z)
            brim[0][j] = v(s * 0.31f, -0.38f, 0.01f + c * 0.33f);
            brim[1][j] = v(s * (0.31f + 0.035f), -0.36f, 0.01f + c * (0.33f + grow));
        }
        b.loft(brim, true, patch(Kit.HARDHAT), true, false);
        b.loft(brim, true, patch(Kit.HARDHAT), true, true);
        // the ridge over the top, front to back
        float[][] ridge = new float[9][];
        for (int i = 0; i < 9; i++) {
            double a = Math.PI * (i / 8.0);
            ridge[i] = v(0, -0.38f - (float) Math.sin(a) * 0.285f, 0.01f - (float) Math.cos(a) * 0.345f);
        }
        JetMesh.hose(b, ridge, 0.025f, patch(Kit.HARDHAT));
        // the goggles pushed up on the hat's front: two round lenses in a frame, the strap round the hat
        for (int sx = -1; sx <= 1; sx += 2) {
            float[] c = v(sx * 0.09f, -0.47f, -0.305f);
            float[] n = JetMesh.norm(v(0, -0.45f, -1));
            b.tube(c, JetMesh.add(c, JetMesh.scale(n, 0.04f)), 0.07f, 0.065f, 14, patch(Kit.GOGGLE), false, true);
            MotorMesh.disc(b, JetMesh.add(c, JetMesh.scale(n, 0.042f)), n, 0.052f, 14, Kit.LENS);
        }
        float[][][] strap = new float[2][m][];
        for (int j = 0; j < m; j++) {
            double a = Math.PI * 2 * j / m;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            strap[0][j] = v(s * 0.322f, -0.43f, 0.01f + c * 0.342f);
            strap[1][j] = v(s * 0.316f, -0.49f, 0.01f + c * 0.336f);
        }
        b.loft(strap, true, patch(Kit.GOGGLE), true, false);
        return b.done();
    }

    /** The tool vest's pouches (body space) with the tools in them, and the wrench on the right hip. */
    static JetMesh.Part toolVest() {
        JetMesh.B b = new JetMesh.B(false);
        for (int sx = -1; sx <= 1; sx += 2) {
            b.box(v(sx * 0.06f, 0.30f, -0.245f), v(sx * 0.22f, 0.50f, -0.19f), patch(Kit.TOOLVEST));
            b.box(v(sx * 0.055f, 0.29f, -0.25f), v(sx * 0.225f, 0.34f, -0.19f), patch(Kit.WEB));
        }
        // screwdrivers (red handles) and pliers in the left pouch, a hammer in the right
        for (int k = 0; k < 2; k++) {
            float x = 0.10f + k * 0.07f;
            b.tube(v(x, 0.30f, -0.22f), v(x, 0.20f, -0.22f), 0.016f, 0.014f, 6, patch(Kit.TOOLRED), false, true);
            b.tube(v(x, 0.20f, -0.22f), v(x, 0.16f, -0.22f), 0.005f, 0.005f, 4, patch(Kit.CHROME), false, true);
        }
        b.tube(v(-0.1f, 0.30f, -0.22f), v(-0.1f, 0.12f, -0.22f), 0.012f, 0.012f, 6, patch(Kit.WOOD), false, false);
        b.box(v(-0.17f, 0.09f, -0.235f), v(-0.03f, 0.13f, -0.205f), patch(Kit.CHROME));
        // the wrench on the right hip
        b.box(v(-0.30f, 0.62f, -0.03f), v(-0.27f, 0.98f, 0.01f), patch(Kit.CHROME));
        b.tube(v(-0.285f, 0.98f, -0.05f), v(-0.285f, 0.98f, 0.03f), 0.04f, 0.04f, 8, patch(Kit.CHROME), true, true);
        b.box(v(-0.31f, 0.60f, -0.06f), v(-0.26f, 0.66f, 0.04f), patch(Kit.WEB));
        return b.done();
    }

    /** A work glove over the fist (arm space; side -1 the right arm). */
    static JetMesh.Part glove(int side) {
        JetMesh.B b = new JetMesh.B(false);
        float x0 = side < 0 ? -0.2f : -0.075f, x1 = side < 0 ? 0.075f : 0.2f;
        b.box(v(x0, 0.56f, -0.14f), v(x1, 0.765f, 0.14f), patch(Kit.GLOVE));
        b.box(v(x0 - 0.01f, 0.52f, -0.15f), v(x1 + 0.01f, 0.6f, 0.15f), patch(Kit.GLOVE));   // the cuff
        return b.done();
    }
}
