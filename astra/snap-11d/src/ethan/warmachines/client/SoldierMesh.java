package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * The soldiers' gear in 3D (war spec 05 LOOK), drawn over the armour layers by {@link CombatGearLayer}. Built once.
 * <p>Spaces (blocks, y down, the face toward -z, the person's right toward -x), as after ModelPart.translateAndRotate:
 * head: the neck at 0, the head cube x/z -0.25..0.25, y -0.5..0; body: the neck at 0, the waist at 0.75, the chest
 * armour's front at z -0.19; legs: the hip at 0, the sole at 0.75, the leggings' front at z -0.16.
 */
public final class SoldierMesh {
    private SoldierMesh() {}

    /** The helmet shell's centre in head space (declared before the parts: they are built from it). */
    static final float[] HC = {0f, -0.27f, 0.015f};

    public static final JetMesh.Part HELMET = helmet(), HELMET_NET = helmetNet(), BERET = beret(), BANDANA = bandana(),
            VEST = vest(), MAG_POUCHES = magPouches(), HEAVY = heavy(), PACK = pack(), SLING = sling(), MG_STRAP = mgStrap(),
            PISTOL_RIG = pistolRig(), HOLSTER = holster(), KNEE_R = knee(-1), KNEE_L = knee(1), BOOT = boot(),
            // war phase 7: the door gunner's headset, the paratrooper's harness, parachute pack and leg loops, the Captain's pilot's gold trim
            HEADSET = headset(), HARNESS = harness(), CHUTE_PACK = chutePack(), LEG_LOOP = legLoop(), GOLD_TRIM = goldTrim();

    public static int triangles() {
        int t = 0;
        for (JetMesh.Part p : new JetMesh.Part[]{HELMET, HELMET_NET, BERET, BANDANA, VEST, MAG_POUCHES, HEAVY, PACK, SLING, MG_STRAP, PISTOL_RIG, HOLSTER, KNEE_R, KNEE_L, BOOT})
            t += p.triangles();
        return t;
    }

    private static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    /** A box with a slightly darker flap on top (pouches). */
    private static void pouch(JetMesh.B b, float x0, float y0, float z0, float x1, float y1, float z1, float[] cloth) {
        b.box(v(x0, y0, z0), v(x1, y1, z1), patch(cloth));
        b.box(v(x0 - 0.004f, y0 - 0.008f, z0 - 0.006f), v(x1 + 0.004f, y0 + (y1 - y0) * 0.3f, z1), patch(Kit.WEB));
    }

    /** A flat strap through these points: width w, thickness t, lying on the surface whose outward normal is out. */
    static void strip(JetMesh.B b, float[][] pts, float w, float t, float[] out, float[] uv) {
        float[][][] rings = new float[pts.length][][];
        for (int i = 0; i < pts.length; i++) {
            float[] d = JetMesh.norm(JetMesh.sub(pts[Math.min(i + 1, pts.length - 1)], pts[Math.max(i - 1, 0)]));
            float[] side = JetMesh.norm(JetMesh.cross(d, out));
            float[] n = JetMesh.norm(JetMesh.cross(side, d));
            if (JetMesh.dot(n, out) < 0) n = JetMesh.scale(n, -1);
            float[] p = pts[i];
            float[] a = JetMesh.add(p, JetMesh.scale(side, w / 2)), c = JetMesh.sub(p, JetMesh.scale(side, w / 2));
            rings[i] = new float[][]{JetMesh.add(a, JetMesh.scale(n, t)), JetMesh.add(c, JetMesh.scale(n, t)), c, a};
        }
        b.loft(rings, true, patch(uv), false, false);
    }

    // ------------------------------------------------------------------ head
    /** Superellipsoid exponent of the helmet: a rounded box (a plain sphere small enough to look like a helmet lets the
     *  square head's top corners poke through it; a sphere big enough to cover them looks like a bowl). */
    static final float HN = 5f;

    private static float sp(double t, float n) { return (float) (Math.signum(t) * Math.pow(Math.abs(t), 2.0 / n)); }

    /** A rounded-box shell (superellipsoid, exponent HN) whose lower edge is higher at the front (over the brow) than at
     *  the sides and the back; it holds the whole top of the 8-pixel head inside it. */
    private static void shell(JetMesh.B b, float[] c, float rx, float ry, float rz, float front, float side, float back, float[] uv) {
        int nl = 9, nm = 32;
        float n = HN;
        float[][][] g = new float[nl + 1][nm + 1][];
        float[][][] nn = new float[nl + 1][nm + 1][];
        for (int j = 0; j <= nm; j++) {
            double lon = -Math.PI + 2 * Math.PI * j / nm;
            double cf = Math.cos(lon);   // 1 at the front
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
                float s0 = (float) j / nm * 3, s1 = (float) (j + 1) / nm * 3, t0 = (float) i / nl, t1 = (float) (i + 1) / nl;
                b.quad(P, N, new float[]{s0 % 1f, s1 % 1f == 0 ? 1f : s1 % 1f, s1 % 1f == 0 ? 1f : s1 % 1f, s0 % 1f}, new float[]{t0, t0, t1, t1}, patch(uv));
            }
        // the rim: a narrow band just inside the lower edge, so the shell has thickness when seen from below
        for (int j = 0; j < nm; j++) {
            float[] a = g[nl][j], bb = g[nl][j + 1];
            float[] ai = JetMesh.add(c, JetMesh.scale(JetMesh.sub(a, c), 0.92f)), bi = JetMesh.add(c, JetMesh.scale(JetMesh.sub(bb, c), 0.92f));
            ai[1] = a[1]; bi[1] = bb[1];
            b.quad(new float[][]{a, bb, bi, ai}, new float[][]{v(0, 1, 0), v(0, 1, 0), v(0, 1, 0), v(0, 1, 0)}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(Kit.WEB));
        }
    }

    static JetMesh.Part helmet() {
        JetMesh.B b = new JetMesh.B(false);
        shell(b, HC, 0.32f, 0.30f, 0.33f, -0.365f, -0.215f, -0.17f, Kit.CAMO);
        // the elastic band round the shell, side rails, the NVG shroud on the front, the chin strap down to the chin
        shellBand(b);
        for (int s = -1; s <= 1; s += 2) {
            b.box(v(s > 0 ? 0.312f : -0.345f, -0.36f, -0.12f), v(s > 0 ? 0.345f : -0.312f, -0.32f, 0.12f), patch(Kit.NVG));   // side rails
            JetMesh.hose(b, new float[][]{{0.315f * s, -0.23f, 0.03f}, {0.28f * s, -0.12f, -0.06f}, {0.19f * s, -0.02f, -0.16f}, {0.07f * s, 0.01f, -0.235f}, {0f, 0.012f, -0.245f}}, 0.012f, patch(Kit.WEB));
        }
        b.box(v(-0.05f, -0.50f, -0.345f), v(0.05f, -0.40f, -0.30f), patch(Kit.NVG));             // NVG shroud (the front clip)
        b.box(v(-0.022f, -0.43f, -0.37f), v(0.022f, -0.39f, -0.34f), patch(Kit.NVG));
        b.box(v(0.12f, -0.55f, 0.26f), v(0.19f, -0.49f, 0.33f), patch(Kit.NVG));                // strobe on the back
        return b.done();
    }

    private static void shellBand(JetMesh.B b) {
        int n = 32;
        float[][][] rings = new float[2][n][];
        for (int j = 0; j < n; j++) {
            double lon = 2 * Math.PI * j / n;
            float x = sp(Math.sin(lon), HN), z = -sp(Math.cos(lon), HN);   // the same rounded-box outline as the shell
            rings[0][j] = v(HC[0] + x * 0.328f, -0.33f, HC[2] + z * 0.338f);
            rings[1][j] = v(HC[0] + x * 0.324f, -0.30f, HC[2] + z * 0.334f);
        }
        b.loft(rings, true, patch(Kit.WEB), true, false);
    }

    /** The camouflage net over the camo helmet (see-through holes in the picture). */
    static JetMesh.Part helmetNet() {
        JetMesh.B b = new JetMesh.B(false);
        shell(b, HC, 0.332f, 0.312f, 0.342f, -0.37f, -0.22f, -0.175f, Kit.NET);
        return b.done();
    }

    /** The officer's beret: a band round the head and the soft crown pulled down to one side, a gold pin at the front. */
    static JetMesh.Part beret() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.265f, -0.46f, -0.265f), v(0.265f, -0.40f, 0.265f), patch(Kit.LEATHER));
        b.ellipsoid(v(-0.04f, -0.49f, 0.01f), 0.40f, 0.095f, 0.37f, -90, 90, -180, 180, 6, 18, patch(Kit.BERET));
        b.ellipsoid(v(-0.17f, -0.44f, 0.02f), 0.2f, 0.07f, 0.24f, -90, 60, -180, 180, 4, 12, patch(Kit.BERET));   // pulled down over the right ear
        b.box(v(0.09f, -0.47f, -0.285f), v(0.15f, -0.405f, -0.262f), patch(Kit.GOLD));
        return b.done();
    }

    /** The gunner's bandana: tied round the head over the hair, a knot and two tails at the back. */
    static JetMesh.Part bandana() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.268f, -0.518f, -0.268f), v(0.268f, -0.36f, 0.268f), patch(Kit.BANDANA));
        b.box(v(-0.275f, -0.42f, -0.275f), v(0.275f, -0.355f, 0.275f), patch(Kit.BANDANA));
        b.box(v(-0.05f, -0.43f, 0.27f), v(0.05f, -0.35f, 0.31f), patch(Kit.BANDANA));            // knot
        b.box(v(-0.06f, -0.37f, 0.28f), v(-0.01f, -0.18f, 0.30f), patch(Kit.BANDANA));           // tails
        b.box(v(0.015f, -0.37f, 0.285f), v(0.065f, -0.22f, 0.305f), patch(Kit.BANDANA));
        return b.done();
    }

    /** Aircrew headset over the helmet: ear cups, the band over the top, the boom microphone round to the mouth (head space). */
    static JetMesh.Part headset() {
        JetMesh.B b = new JetMesh.B(false);
        for (int s = -1; s <= 1; s += 2) {
            b.tube(v(0.255f * s, -0.15f, 0.0f), v(0.335f * s, -0.15f, 0.0f), 0.085f, 0.075f, 12, patch(Kit.HEADSET), true, true);   // ear cup
            b.tube(v(0.335f * s, -0.15f, 0.0f), v(0.345f * s, -0.15f, 0.0f), 0.05f, 0.04f, 10, patch(Kit.MIC), false, true);       // cup boss
        }
        // the band over the helmet shell
        java.util.List<float[]> band = new java.util.ArrayList<>();
        for (int i = 0; i <= 10; i++) {
            double a = Math.PI * i / 10;
            band.add(v((float) (-Math.cos(a) * 0.345), (float) (-0.20 - Math.sin(a) * 0.40), 0.01f));
        }
        for (int i = 0; i < band.size() - 1; i++) b.tube(band.get(i), band.get(i + 1), 0.022f, 0.022f, 6, patch(Kit.HEADSET), false, false);
        // the boom mic from the left cup (the person's left is +x) round to the mouth
        JetMesh.hose(b, new float[][]{{0.33f, -0.12f, -0.04f}, {0.30f, -0.08f, -0.18f}, {0.20f, -0.07f, -0.29f}, {0.07f, -0.08f, -0.31f}}, 0.012f, patch(Kit.HEADSET));
        b.tube(v(0.08f, -0.08f, -0.31f), v(0.02f, -0.08f, -0.31f), 0.028f, 0.028f, 8, patch(Kit.MIC), true, true);
        return b.done();
    }

    /** The Captain's pilot: a gold band round the flight helmet at the visor housing, and a gold stripe over the top (head space). */
    static JetMesh.Part goldTrim() {
        JetMesh.B b = new JetMesh.B(false);
        float[] c = JetMesh.HELMET_C;
        // the band just outside the rounded shell, above the visor housing (the shell is 0.336/0.345 across at y -0.50, 0.346/0.356 at -0.45)
        DefenderMesh.band(b, c, 0.343f, 0.352f, JetMesh.HELMET_N, -0.452f, -0.502f, 0.012f, Kit.GOLD);
        // the stripe over the crown, front to back, following the shell's curve
        int m = 16;
        double t0 = -1.05, t1 = 1.30;
        for (int i = 0; i < m; i++) {
            double a = t0 + (t1 - t0) * i / m, bq = t0 + (t1 - t0) * (i + 1) / m;
            float[] p = crown(c, a), q = crown(c, bq);
            float[] np = {0, (float) -Math.cos(a), (float) Math.sin(a)}, nq = {0, (float) -Math.cos(bq), (float) Math.sin(bq)};
            b.quad(new float[][]{v(0.035f, p[1], p[2]), v(-0.035f, p[1], p[2]), v(-0.035f, q[1], q[2]), v(0.035f, q[1], q[2])},   // the shell's winding
                    new float[][]{np, np, nq, nq}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, patch(Kit.GOLD));
        }
        return b.done();
    }

    /** A point just outside the helmet shell's middle line (x 0) at angle a from the top (negative = toward the front). */
    private static float[] crown(float[] c, double a) {
        float ry = JetMesh.HELMET_RY * 1.02f, rz = JetMesh.HELMET_RZ * 1.02f, n = JetMesh.HELMET_N;
        double cy = Math.cos(a), sz = Math.sin(a);
        float y = (float) (c[1] - ry * Math.signum(cy) * Math.pow(Math.abs(cy), 2.0 / n));
        float z = (float) (c[2] + rz * Math.signum(sz) * Math.pow(Math.abs(sz), 2.0 / n));
        return v(0, y, z);
    }

    // ------------------------------------------------------------------ body
    /** The plate carrier's parts every wearer has: shoulder straps, admin pouch with name tape and flag, the radio in its
     *  pouch on the back of the left shoulder with the antenna standing up past the head (the front of the left shoulder
     *  stays clear for the AK's stock), the handset clipped high on the right chest, hip pouches, the back panel, belt. */
    static JetMesh.Part vest() {
        JetMesh.B b = new JetMesh.B(false);
        for (int s = -1; s <= 1; s += 2) {
            float x0 = s > 0 ? 0.11f : -0.25f, x1 = s > 0 ? 0.25f : -0.11f;
            b.box(v(x0, -0.09f, -0.205f), v(x1, -0.06f, 0.205f), patch(Kit.WEB));                   // shoulder straps
            b.box(v(s > 0 ? 0.08f : -0.24f, 0.56f, 0.19f), v(s > 0 ? 0.24f : -0.08f, 0.70f, 0.27f), patch(Kit.POUCH));   // hip pouches (back)
        }
        pouch(b, -0.12f, 0.16f, -0.245f, 0.10f, 0.33f, -0.19f, Kit.POUCH);                              // admin pouch
        b.box(v(-0.21f, 0.075f, -0.205f), v(-0.03f, 0.13f, -0.19f), patch(Kit.TAPE));                // name tape (person's right)
        b.box(v(0.05f, 0.07f, -0.205f), v(0.17f, 0.145f, -0.19f), patch(Kit.FLAG));                  // flag patch (person's left)
        // radio on the back of the left shoulder, antenna up past the head
        b.box(v(0.09f, -0.02f, 0.19f), v(0.25f, 0.24f, 0.30f), patch(Kit.RADIO));
        b.box(v(0.19f, -0.06f, 0.22f), v(0.23f, -0.02f, 0.26f), patch(Kit.ANT));
        b.tube(v(0.21f, -0.06f, 0.24f), v(0.25f, -0.66f, 0.30f), 0.009f, 0.006f, 6, patch(Kit.ANT), false, true);
        // the handset on the right shoulder strap and its coiled cable over the shoulder to the back
        b.box(v(-0.20f, 0.0f, -0.255f), v(-0.13f, 0.11f, -0.205f), patch(Kit.ANT));
        JetMesh.hose(b, new float[][]{{-0.165f, 0.0f, -0.23f}, {-0.17f, -0.10f, -0.10f}, {-0.17f, -0.10f, 0.10f}, {-0.1f, 0.0f, 0.215f}, {0.09f, 0.05f, 0.24f}}, 0.012f, patch(Kit.ANT));
        b.box(v(-0.2f, 0.06f, 0.19f), v(0.2f, 0.56f, 0.245f), patch(Kit.VEST));                       // back panel
        b.box(v(-0.26f, 0.68f, -0.195f), v(0.26f, 0.75f, 0.195f), patch(Kit.WEB));                     // belt
        b.box(v(-0.04f, 0.675f, -0.205f), v(0.04f, 0.755f, -0.185f), patch(Kit.STEEL));             // buckle
        return b.done();
    }

    /** Three AK magazine pouches across the front (riflemen and the player). */
    static JetMesh.Part magPouches() {
        JetMesh.B b = new JetMesh.B(false);
        for (int i = -1; i <= 1; i++) pouch(b, i * 0.13f - 0.055f, 0.40f, -0.275f, i * 0.13f + 0.055f, 0.62f, -0.19f, Kit.POUCH);
        return b.done();
    }

    /** The gunner's heavy vest: big belt-box pouches low on the front and two ammo belts crossed over the chest. */
    static JetMesh.Part heavy() {
        JetMesh.B b = new JetMesh.B(false);
        pouch(b, -0.26f, 0.48f, -0.30f, -0.08f, 0.68f, -0.19f, Kit.POUCH);
        pouch(b, 0.08f, 0.48f, -0.30f, 0.26f, 0.68f, -0.19f, Kit.POUCH);
        b.box(v(-0.24f, 0.10f, -0.235f), v(0.24f, 0.46f, -0.19f), patch(Kit.VEST));                   // thick front plate
        float[] out = {0, 0, -1};
        strip(b, new float[][]{{0.22f, -0.10f, -0.06f}, {0.17f, 0.0f, -0.24f}, {0.0f, 0.24f, -0.245f}, {-0.18f, 0.47f, -0.31f}, {-0.29f, 0.64f, -0.22f}}, 0.075f, 0.03f, out, Kit.BELT);
        strip(b, new float[][]{{-0.22f, -0.10f, -0.06f}, {-0.17f, 0.0f, -0.255f}, {0.0f, 0.24f, -0.26f}, {0.18f, 0.47f, -0.325f}, {0.29f, 0.64f, -0.22f}}, 0.075f, 0.03f, out, Kit.BELT);
        float[] back = {0, 0, 1};
        strip(b, new float[][]{{0.22f, -0.10f, 0.06f}, {0.15f, 0.05f, 0.25f}, {-0.29f, 0.64f, 0.25f}}, 0.075f, 0.03f, back, Kit.BELT);
        strip(b, new float[][]{{-0.22f, -0.10f, 0.06f}, {-0.15f, 0.05f, 0.26f}, {0.29f, 0.64f, 0.26f}}, 0.075f, 0.03f, back, Kit.BELT);
        return b.done();
    }

    /** The rifleman's backpack with its top pocket, side pockets and a rolled mat on top. */
    static JetMesh.Part pack() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.19f, 0.06f, 0.245f), v(0.19f, 0.60f, 0.47f), patch(Kit.PACK));
        b.box(v(-0.175f, 0.03f, 0.24f), v(0.175f, 0.16f, 0.49f), patch(Kit.WEB));                    // lid
        for (int s = -1; s <= 1; s += 2)
            b.box(v(s > 0 ? 0.19f : -0.25f, 0.30f, 0.29f), v(s > 0 ? 0.25f : -0.19f, 0.56f, 0.43f), patch(Kit.PACK));
        b.box(v(-0.13f, 0.32f, 0.47f), v(0.13f, 0.55f, 0.51f), patch(Kit.POUCH));                     // front pocket
        b.tube(v(-0.23f, -0.03f, 0.36f), v(0.23f, -0.03f, 0.36f), 0.075f, 0.075f, 12, patch(Kit.CAMO_D), true, true);   // rolled mat
        return b.done();
    }

    /** The rifle sling from the left shoulder across the chest to the right hip, and over the back. */
    static JetMesh.Part sling() {
        JetMesh.B b = new JetMesh.B(false);
        strip(b, new float[][]{{0.20f, -0.10f, -0.02f}, {0.15f, 0.02f, -0.25f}, {0.0f, 0.25f, -0.29f}, {-0.16f, 0.48f, -0.29f}, {-0.30f, 0.66f, -0.20f}}, 0.045f, 0.015f, new float[]{0, 0, -1}, Kit.WEB);
        strip(b, new float[][]{{0.20f, -0.10f, 0.02f}, {0.12f, 0.05f, 0.25f}, {-0.30f, 0.66f, 0.21f}}, 0.045f, 0.015f, new float[]{0, 0, 1}, Kit.WEB);
        return b.done();
    }

    /** The machine gun's carrying strap: over the left shoulder, across the chest and back to the right hip. */
    static JetMesh.Part mgStrap() {
        JetMesh.B b = new JetMesh.B(false);
        strip(b, new float[][]{{0.20f, -0.11f, -0.03f}, {0.16f, 0.0f, -0.32f}, {0.02f, 0.22f, -0.34f}, {-0.17f, 0.45f, -0.35f}, {-0.31f, 0.66f, -0.26f}}, 0.06f, 0.02f, new float[]{0, 0, -1}, Kit.LEATHER);
        strip(b, new float[][]{{0.20f, -0.11f, 0.03f}, {0.12f, 0.05f, 0.27f}, {-0.31f, 0.66f, 0.24f}}, 0.06f, 0.02f, new float[]{0, 0, 1}, Kit.LEATHER);
        b.box(v(-0.34f, 0.62f, -0.30f), v(-0.27f, 0.70f, -0.20f), patch(Kit.STEEL));                 // the clip at the hip
        return b.done();
    }

    /** The officer's light chest rig: two pistol magazine pouches and a map pocket. */
    static JetMesh.Part pistolRig() {
        JetMesh.B b = new JetMesh.B(false);
        pouch(b, 0.03f, 0.42f, -0.25f, 0.10f, 0.60f, -0.19f, Kit.POUCH);
        pouch(b, 0.12f, 0.42f, -0.25f, 0.19f, 0.60f, -0.19f, Kit.POUCH);
        pouch(b, -0.21f, 0.40f, -0.24f, -0.03f, 0.60f, -0.19f, Kit.POUCH);
        return b.done();
    }

    /** The paratrooper's harness: shoulder straps down the chest, the chest strap with its quick-release box, the belt (body space). */
    static JetMesh.Part harness() {
        JetMesh.B b = new JetMesh.B(false);
        float[] out = {0, 0, -1}, back = {0, 0, 1};
        for (int s = -1; s <= 1; s += 2) {
            strip(b, new float[][]{{0.14f * s, -0.02f, 0.14f}, {0.15f * s, -0.03f, -0.10f}, {0.14f * s, 0.10f, -0.15f}, {0.12f * s, 0.45f, -0.15f}, {0.10f * s, 0.72f, -0.15f}}, 0.06f, 0.02f, out, Kit.HARNESS);
            strip(b, new float[][]{{0.14f * s, -0.02f, 0.14f}, {0.13f * s, 0.30f, 0.15f}, {0.12f * s, 0.70f, 0.15f}}, 0.06f, 0.02f, back, Kit.HARNESS);
        }
        b.box(v(-0.16f, 0.24f, -0.185f), v(0.16f, 0.29f, -0.15f), patch(Kit.HARNESS));                 // chest strap
        b.box(v(-0.05f, 0.40f, -0.20f), v(0.05f, 0.50f, -0.15f), patch(Kit.STEEL));                    // quick-release box
        b.box(v(-0.26f, 0.66f, -0.175f), v(0.26f, 0.74f, 0.175f), patch(Kit.HARNESS));                 // belt
        return b.done();
    }

    /** The parachute pack on the back (and the reserve on the belly) (body space). */
    static JetMesh.Part chutePack() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.20f, 0.02f, 0.16f), v(0.20f, 0.62f, 0.38f), patch(Kit.CHUTE_PACK));
        b.box(v(-0.21f, 0.05f, 0.30f), v(0.21f, 0.20f, 0.40f), patch(Kit.HARNESS));                   // top flap
        b.box(v(-0.18f, 0.52f, -0.29f), v(0.18f, 0.70f, -0.15f), patch(Kit.CHUTE_PACK));             // reserve
        b.box(v(0.13f, 0.56f, -0.31f), v(0.19f, 0.62f, -0.28f), patch(Kit.STEEL));                   // its handle
        return b.done();
    }

    /** A harness leg loop round the top of the thigh (leg space). */
    static JetMesh.Part legLoop() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.145f, 0.06f, -0.145f), v(0.145f, 0.13f, 0.145f), patch(Kit.HARNESS));
        return b.done();
    }

    // ------------------------------------------------------------------ legs
    /** The officer's drop-leg holster on the right thigh (right leg space), with its two leg straps. */
    static JetMesh.Part holster() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.215f, 0.05f, -0.075f), v(-0.155f, 0.36f, 0.075f), patch(Kit.LEATHER));
        b.box(v(-0.22f, 0.02f, -0.04f), v(-0.15f, 0.09f, 0.06f), patch(Kit.GRIP));                     // the pistol's grip showing (spare)
        for (float y : new float[]{0.16f, 0.30f})
            b.box(v(-0.16f, y, -0.165f), v(0.16f, y + 0.035f, 0.165f), patch(Kit.WEB));
        return b.done();
    }

    /** Knee pad and the cargo pocket on the outer thigh (side -1 = right leg, +1 = left leg). */
    static JetMesh.Part knee(int side) {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.125f, 0.31f, -0.205f), v(0.125f, 0.47f, -0.15f), patch(Kit.KNEE));
        b.box(v(-0.165f, 0.37f, -0.165f), v(0.165f, 0.41f, 0.165f), patch(Kit.WEB));                  // strap
        float x0 = side < 0 ? -0.19f : 0.155f, x1 = side < 0 ? -0.155f : 0.19f;
        b.box(v(x0, 0.10f, -0.09f), v(x1, 0.29f, 0.09f), patch(Kit.CAMO_D));
        b.box(v(x0 - 0.004f, 0.095f, -0.095f), v(x1 + 0.004f, 0.14f, 0.095f), patch(Kit.CAMO_D));  // pocket flap
        return b.done();
    }

    /** Thick boot sole and toe cap. */
    static JetMesh.Part boot() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.197f, 0.745f, -0.24f), v(0.197f, 0.818f, 0.2f), patch(Kit.SOLE));
        b.box(v(-0.18f, 0.62f, -0.235f), v(0.18f, 0.75f, -0.18f), patch(Kit.BOOT));          // toe cap
        b.box(v(-0.19f, 0.47f, -0.2f), v(0.19f, 0.52f, 0.2f), patch(Kit.WEB));               // boot top strap
        return b.done();
    }
}
