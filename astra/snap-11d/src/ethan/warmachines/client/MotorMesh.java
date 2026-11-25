package ethan.warmachines.client;

import ethan.warmachines.entity.Humvee;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * The motor pool in 3D (war spec 08), built once: the HMMWV (Humvee) in its troop and gun versions, the troop truck,
 * the howitzer and its shell. Model space: blocks, +x right, +y up, -z the front, the ground at y 0, the entity's
 * centre at x = z = 0 (the renderer turns it by 180 - yaw). All on {@link MotorKit} (tan or olive paint).
 * <p>Humvee: the wide flat hood over the front wheels with the hood latches and the cowl vent, the slatted grille
 * between round headlights, amber corner lamps, the heavy bumper with two tow hooks; four doors with seams, handles
 * and the recognition star; the tall flat two-pane windshield with its wipers, mirrors on arms, the whip antenna; big
 * tyres with tread lugs on painted rims (a separate part that turns). Troop version: a two-door cab, then the cargo bed
 * under a canvas top on three bows with the side flaps rolled up and the back open, two inward-facing benches, the
 * tailgate down. Gun version: the four-door hard top with a sloped rear deck, the roof hatch and its ring mount, and the
 * turret (a separate part that turns with the gun): the ring, the pintle and yoke, the gun shield with two glass panes.
 */
public final class MotorMesh {
    private MotorMesh() {}

    // ------------------------------------------------------------------ shared numbers
    public static final float H_WHEEL_R = (float) Humvee.WHEEL_R, H_WHEEL_X = (float) Humvee.WHEEL_X;
    public static final float H_FRONT = (float) Humvee.WHEEL_FRONT_Z, H_REAR = (float) Humvee.WHEEL_REAR_Z;
    public static final float RING_Y = (float) Humvee.RING_Y, RING_Z = (float) Humvee.RING_Z, PIVOT_FWD = (float) Humvee.PIVOT_FWD;
    /** The gun's turning point above the ring's top (turret space) and the machine gun's scale on the mount. */
    public static final float PIVOT_UP = (float) (Humvee.PIVOT_Y - Humvee.RING_Y), MG_SCALE = 1.2f;
    /** The troop truck's wheels. */
    public static final float T_WHEEL_R = 0.62f, T_WHEEL_X = 1.02f, T_FRONT = -2.45f, T_REAR = 2.2f;
    /** The howitzer: its trunnion (the barrel's pivot), its wheels. */
    public static final float[] HOW_TRUNNION = {0f, (float) ethan.warmachines.entity.Howitzer.TRUNNION_Y, (float) ethan.warmachines.entity.Howitzer.TRUNNION_Z};
    public static final float HOW_WHEEL_R = 0.52f, HOW_WHEEL_X = 1.08f, HOW_WHEEL_Z = 0.62f;

    private static final float[] S4 = {0, 1, 1, 0}, T4 = {0, 0, 1, 1};

    public static final JetMesh.Part HUMVEE_BODY = humveeBody(), HUMVEE_TROOP = humveeTroop(), HUMVEE_HARDTOP = humveeHardtop(),
            HUMVEE_WHEEL = wheel(H_WHEEL_R, 0.36f, 22), HUMVEE_TURRET = turret(),
            TRUCK = truck(), TRUCK_WHEEL = wheel(T_WHEEL_R, 0.42f, 24),
            HOWITZER_CARRIAGE = howCarriage(), HOWITZER_CRADLE = howCradle(), HOWITZER_TUBE = howTube(), HOWITZER_WHEEL = wheel(HOW_WHEEL_R, 0.30f, 20),
            SHELL = shell();

    public static int triangles() {
        int t = 0;
        for (JetMesh.Part p : new JetMesh.Part[]{HUMVEE_BODY, HUMVEE_TROOP, HUMVEE_HARDTOP, HUMVEE_WHEEL, HUMVEE_TURRET, TRUCK, TRUCK_WHEEL,
                HOWITZER_CARRIAGE, HOWITZER_CRADLE, HOWITZER_TUBE, HOWITZER_WHEEL, SHELL}) t += p.triangles();
        return t;
    }

    // ------------------------------------------------------------------ helpers
    static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }


    /** One flat quad facing toward out (any winding). */
    static void q(JetMesh.B b, float[] uv, float[] out, float[] p0, float[] p1, float[] p2, float[] p3) {
        float[] n = JetMesh.norm(JetMesh.cross(JetMesh.sub(p2, p0), JetMesh.sub(p3, p1)));
        if (JetMesh.dot(n, out) < 0) n = JetMesh.scale(n, -1);
        b.quad(new float[][]{p0, p1, p2, p3}, new float[][]{n, n, n, n}, S4, T4, patch(uv));
    }

    /** Both faces of a thin sheet: uvOut on the out side, uvIn on the other. */
    static void q2(JetMesh.B b, float[] uvOut, float[] uvIn, float[] out, float[] p0, float[] p1, float[] p2, float[] p3) {
        q(b, uvOut, out, p0, p1, p2, p3);
        q(b, uvIn, JetMesh.scale(out, -1), p0, p1, p2, p3);
    }

    static void box(JetMesh.B b, float x0, float y0, float z0, float x1, float y1, float z1, float[] uv) {
        b.box(v(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1)), v(Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1)), patch(uv));
    }

    /** A six-sided solid from 8 corners: c[0..3] one end ring, c[4..7] the other (same order). */
    static void cuboid(JetMesh.B b, float[][] c, float[] uv) {
        float[][][] r = {{c[0], c[1], c[2], c[3]}, {c[4], c[5], c[6], c[7]}};
        b.loft(r, true, patch(uv), false, false);
        float[] c0 = centre(r[0]), c1 = centre(r[1]);
        b.cap(r[0], JetMesh.norm(JetMesh.sub(c0, c1)), patch(uv));
        b.cap(r[1], JetMesh.norm(JetMesh.sub(c1, c0)), patch(uv));
    }

    static float[] centre(float[][] ring) {
        float[] c = new float[3];
        for (float[] p : ring) { c[0] += p[0]; c[1] += p[1]; c[2] += p[2]; }
        return JetMesh.scale(c, 1f / ring.length);
    }

    /** A square beam of half size h from a to c, the ends capped with endUv. */
    static void beam(JetMesh.B b, float[] a, float[] c, float h, float[] uv, float[] endUv) {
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
        b.cap(rings[0], JetMesh.scale(d, -1), patch(endUv));
        b.cap(rings[1], d, patch(endUv));
    }

    /** A flat round disc facing along n, with the patch laid flat across it. */
    static void disc(JetMesh.B b, float[] c, float[] n, float r, int seg, float[] uv) {
        float[] up = Math.abs(n[1]) > 0.9f ? v(1, 0, 0) : v(0, 1, 0);
        float[] a = JetMesh.norm(JetMesh.cross(n, up)), bb = JetMesh.cross(n, a);
        for (int j = 0; j < seg; j++) {
            double t0 = Math.PI * 2 * j / seg, t1 = Math.PI * 2 * (j + 1) / seg;
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0), c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            float[] p0 = JetMesh.add(c, JetMesh.add(JetMesh.scale(a, c0 * r), JetMesh.scale(bb, s0 * r)));
            float[] p1 = JetMesh.add(c, JetMesh.add(JetMesh.scale(a, c1 * r), JetMesh.scale(bb, s1 * r)));
            b.quad(new float[][]{c, p0, p1, c}, new float[][]{n, n, n, n},
                    new float[]{0.5f, 0.5f + 0.5f * c0, 0.5f + 0.5f * c1, 0.5f}, new float[]{0.5f, 0.5f + 0.5f * s0, 0.5f + 0.5f * s1, 0.5f}, patch(uv));
        }
    }

    /** A ring of tube (a torus): centre c, axis n, radius R, tube radius r. */
    static void torus(JetMesh.B b, float[] c, float[] n, float R, float r, int seg, float[] uv) {
        float[] up = Math.abs(n[1]) > 0.9f ? v(1, 0, 0) : v(0, 1, 0);
        float[] a = JetMesh.norm(JetMesh.cross(n, up)), bb = JetMesh.cross(n, a);
        float[][][] rings = new float[seg + 1][8][];
        for (int i = 0; i <= seg; i++) {
            double t = Math.PI * 2 * i / seg;
            float[] dir = JetMesh.add(JetMesh.scale(a, (float) Math.cos(t)), JetMesh.scale(bb, (float) Math.sin(t)));
            float[] p = JetMesh.add(c, JetMesh.scale(dir, R));
            for (int k = 0; k < 8; k++) {
                double w = Math.PI * 2 * k / 8;
                rings[i][k] = JetMesh.add(p, JetMesh.add(JetMesh.scale(dir, (float) Math.cos(w) * r), JetMesh.scale(n, (float) Math.sin(w) * r)));
            }
        }
        b.loft(rings, true, patch(uv), true, false);
    }

    /** A solid of revolution about the line through c along axis ax: prof = {radius, distance along the axis}. */
    static float[][][] lathe(float[] c, float[] ax, float[][] prof, int seg) {
        float[] up = Math.abs(ax[1]) > 0.9f ? v(1, 0, 0) : v(0, 1, 0);
        float[] a = JetMesh.norm(JetMesh.cross(ax, up)), bb = JetMesh.cross(ax, a);
        float[][][] rings = new float[prof.length][seg][];
        for (int i = 0; i < prof.length; i++)
            for (int j = 0; j < seg; j++) {
                double t = Math.PI * 2 * j / seg;
                float r = prof[i][0];
                rings[i][j] = JetMesh.add(JetMesh.add(c, JetMesh.scale(ax, prof[i][1])),
                        JetMesh.add(JetMesh.scale(a, (float) Math.cos(t) * r), JetMesh.scale(bb, (float) Math.sin(t) * r)));
            }
        return rings;
    }

    /** Tubes through a list of points (a bent bar or a hose). */
    static void polyTube(JetMesh.B b, float[][] pts, float r, int seg, float[] uv) {
        for (int i = 0; i + 1 < pts.length; i++) b.tube(pts[i], pts[i + 1], r, r, seg, patch(uv), i == 0, i + 2 == pts.length);
        for (int i = 1; i + 1 < pts.length; i++) b.ellipsoid(pts[i], r, r, r, -90, 90, 0, 360, 4, 8, patch(uv));
    }

    // ------------------------------------------------------------------ wheels
    /**
     * A big off-road wheel turning about the x axis, centred at the origin, its rim and hub facing +x (the renderer turns
     * the left-hand ones round): the tyre's rounded section, the tread lugs (a chevron of staggered blocks), the dished
     * painted rim with its bolt ring and wheel nuts, the hub with the tyre-inflation cap.
     */
    static JetMesh.Part wheel(float R, float W, int lugs) {
        JetMesh.B b = new JetMesh.B(false);
        float h = W / 2, rim = R * 0.6f;
        float[][] prof = {
                {rim, -h * 0.92f}, {R * 0.84f, -h * 1.02f}, {R * 0.95f, -h * 0.95f}, {R * 0.995f, -h * 0.72f},
                {R, -h * 0.3f}, {R, h * 0.3f}, {R * 0.995f, h * 0.72f}, {R * 0.95f, h * 0.95f}, {R * 0.84f, h * 1.02f}, {rim, h * 0.92f}};
        b.loft(lathe(v(0, 0, 0), v(1, 0, 0), prof, 30), true, patch(MotorKit.TYRE), true, false);
        // the lugs: two staggered rows across the tread, angled (a chevron), and a shoulder block at each side
        float lw = (float) (Math.PI * 2 * R / lugs) * 0.45f, dep = R * 0.045f;
        for (int k = 0; k < lugs; k++) {
            for (int side = -1; side <= 1; side += 2) {
                double th = Math.PI * 2 * (k + (side > 0 ? 0.5 : 0)) / lugs;
                float x0 = side < 0 ? -h * 0.86f : h * 0.06f, x1 = side < 0 ? -h * 0.06f : h * 0.86f;
                float skew = 0.35f * side;   // the chevron: the outer end of each block leads
                float[][] c = new float[8][];
                int i = 0;
                for (float[] xr : new float[][]{{x0, R - 0.004f}, {x0, R + dep}, {x1, R + dep}, {x1, R - 0.004f}}) {
                    float off = (xr[0] / h) * skew * lw;
                    c[i++] = rad(xr[0], xr[1], th - lw / 2 / R + off / R);
                }
                for (float[] xr : new float[][]{{x0, R - 0.004f}, {x0, R + dep}, {x1, R + dep}, {x1, R - 0.004f}}) {
                    float off = (xr[0] / h) * skew * lw;
                    c[i++] = rad(xr[0], xr[1], th + lw / 2 / R + off / R);
                }
                cuboid(b, c, MotorKit.TREAD);
            }
        }
        // the rim: a dished disc set into the tyre, a raised bolt ring, the nuts, the hub and the inflation cap
        float rx = h * 0.62f;
        b.loft(lathe(v(0, 0, 0), v(1, 0, 0), new float[][]{{rim, h * 0.92f}, {rim * 0.97f, rx}}, 30), true, patch(MotorKit.PAINT_D), true, true);
        disc(b, v(rx, 0, 0), v(1, 0, 0), rim * 0.97f, 30, MotorKit.RIM);
        b.tube(v(rx, 0, 0), v(rx + 0.05f, 0, 0), rim * 0.55f, rim * 0.5f, 20, patch(MotorKit.PAINT), false, true);
        for (int k = 0; k < 8; k++) {
            double t = Math.PI * 2 * k / 8;
            float y = (float) Math.cos(t) * rim * 0.38f, z = (float) Math.sin(t) * rim * 0.38f;
            b.tube(v(rx + 0.05f, y, z), v(rx + 0.085f, y, z), 0.022f, 0.022f, 6, patch(MotorKit.STEEL), false, true);
        }
        b.tube(v(rx + 0.05f, 0, 0), v(rx + 0.11f, 0, 0), rim * 0.2f, rim * 0.16f, 12, patch(MotorKit.PAINT_D), false, true);
        b.tube(v(rx + 0.11f, 0, 0), v(rx + 0.15f, 0, 0), 0.035f, 0.03f, 8, patch(MotorKit.BLACK), false, true);
        // the inner face (dark), so nothing shows through from behind
        disc(b, v(-h * 0.9f, 0, 0), v(-1, 0, 0), rim, 24, MotorKit.BLACK);
        return b.done();
    }

    /** A point on a wheel: x across, at radius r, angle th about the x axis. */
    private static float[] rad(float x, float r, double th) { return v(x, (float) Math.cos(th) * r, (float) Math.sin(th) * r); }

    // ------------------------------------------------------------------ Humvee: the shared lower body
    static final float HW = 1.33f, SIDE = 1.27f, CAB = 1.17f, BELT = 1.52f, ROOF = (float) Humvee.ROOF_Y, FLOOR = 0.68f;
    static final float ZF = -2.80f, ZW = -1.02f, ZB = 2.80f;

    /** Hood height at z (lower at the grille, up to the windshield). */
    static float hood(float z) { return 1.30f + (z - ZF) / (ZW - ZF) * 0.20f; }

    static JetMesh.Part humveeBody() {
        JetMesh.B b = new JetMesh.B(false);
        final float[] P = MotorKit.PAINT, PD = MotorKit.PAINT_D, BK = MotorKit.BLACK;
        // chassis, axles and the differentials
        box(b, -0.8f, 0.40f, -2.75f, 0.8f, 0.66f, 2.75f, BK);
        for (float z : new float[]{H_FRONT, H_REAR}) {
            b.tube(v(-H_WHEEL_X + 0.15f, H_WHEEL_R, z), v(H_WHEEL_X - 0.15f, H_WHEEL_R, z), 0.07f, 0.07f, 10, patch(BK), true, true);
            box(b, -0.28f, 0.36f, z - 0.25f, 0.28f, 0.72f, z + 0.25f, BK);
            // the A-arms of the independent suspension
            for (int sx = -1; sx <= 1; sx += 2) {
                b.tube(v(sx * 0.35f, 0.5f, z - 0.25f), v(sx * (H_WHEEL_X - 0.2f), H_WHEEL_R - 0.08f, z), 0.035f, 0.035f, 6, patch(BK), false, false);
                b.tube(v(sx * 0.35f, 0.5f, z + 0.25f), v(sx * (H_WHEEL_X - 0.2f), H_WHEEL_R - 0.08f, z), 0.035f, 0.035f, 6, patch(BK), false, false);
            }
        }
        // ---- the hood: one wide panel over both front fenders, crowned in the middle
        int nz = 2;
        float[][][] rings = new float[nz][][];
        for (int i = 0; i < nz; i++) {
            float z = i == 0 ? ZF : ZW, H = hood(z);
            rings[i] = new float[][]{v(-HW, 1.22f, z), v(-HW, H - 0.06f, z), v(-HW + 0.07f, H, z), v(-0.62f, H + 0.03f, z),
                    v(0.62f, H + 0.03f, z), v(HW - 0.07f, H, z), v(HW, H - 0.06f, z), v(HW, 1.22f, z)};
        }
        b.loft(rings, false, patch(P), false, false);
        // under the fenders (seen when looking at the wheels from low down)
        for (int sx = -1; sx <= 1; sx += 2)
            q(b, BK, v(0, -1, 0), v(sx * 0.80f, 1.22f, ZF), v(sx * HW, 1.22f, ZF), v(sx * HW, 1.22f, ZW), v(sx * 0.80f, 1.22f, ZW));
        // the fender fronts with the round headlights, the amber corner lamps; the fender sides drop lower at the corners
        float Hf = hood(ZF);
        for (int sx = -1; sx <= 1; sx += 2) {
            q(b, P, v(0, 0, -1), v(sx * 0.80f, 0.98f, ZF), v(sx * HW, 0.98f, ZF), v(sx * HW, Hf - 0.06f, ZF), v(sx * 0.80f, Hf, ZF));
            q(b, P, v(0, 0, -1), v(sx * HW, Hf - 0.06f, ZF), v(sx * (HW - 0.07f), Hf, ZF), v(sx * 0.80f, Hf, ZF), v(sx * 0.80f, Hf, ZF));
            q(b, P, v(sx, 0, 0), v(sx * HW, 0.98f, ZF), v(sx * HW, 0.98f, ZF + 0.30f), v(sx * HW, 1.22f, ZF + 0.36f), v(sx * HW, 1.22f, ZF));
            q(b, BK, v(0, -1, 0), v(sx * 0.80f, 0.98f, ZF), v(sx * HW, 0.98f, ZF), v(sx * HW, 0.98f, ZF + 0.30f), v(sx * 0.80f, 0.98f, ZF + 0.30f));
            q(b, P, v(sx, 0, 0), v(sx * HW, 1.0f, ZW - 0.24f), v(sx * HW, 1.0f, ZW), v(sx * HW, 1.22f, ZW), v(sx * HW, 1.22f, ZW - 0.30f));
            // headlight: chrome bezel, lamp face
            float lx = sx * 1.07f, ly = 1.12f;
            b.tube(v(lx, ly, ZF), v(lx, ly, ZF - 0.03f), 0.125f, 0.12f, 18, patch(MotorKit.BLACK), false, true);
            b.tube(v(lx, ly, ZF - 0.03f), v(lx, ly, ZF - 0.045f), 0.10f, 0.095f, 18, patch(MotorKit.CHROME), false, false);
            disc(b, v(lx, ly, ZF - 0.04f), v(0, 0, -1), 0.095f, 18, MotorKit.LAMP);
            box(b, sx * 1.21f, 1.20f, ZF - 0.03f, sx * 1.31f, 1.27f, ZF, MotorKit.AMBER);
            box(b, sx * 0.86f, 1.21f, ZF - 0.025f, sx * 0.94f, 1.26f, ZF, MotorKit.AMBER);
            box(b, sx * HW, 1.24f, ZF + 0.12f, sx * (HW + 0.02f), 1.29f, ZF + 0.24f, MotorKit.AMBER);   // side marker
            // the rubber hood latches on the hood's side
            for (float z : new float[]{-2.45f, -1.45f}) {
                box(b, sx * HW, hood(z) - 0.16f, z - 0.05f, sx * (HW + 0.035f), hood(z) - 0.02f, z + 0.05f, BK);
                box(b, sx * (HW - 0.02f), hood(z) - 0.03f, z - 0.035f, sx * (HW + 0.03f), hood(z) + 0.01f, z + 0.035f, BK);
            }
        }
        // the grille: vertical slots between the headlights, set in a frame
        float gz = ZF + 0.04f;
        q(b, PD, v(0, 0, -1), v(-0.80f, 0.70f, ZF), v(0.80f, 0.70f, ZF), v(0.80f, Hf, ZF), v(-0.80f, Hf, ZF));
        int slots = 12;
        for (int k = 0; k < slots; k++) {
            float x0 = -0.66f + 1.32f * k / slots, x1 = x0 + 1.32f / slots * 0.55f;
            box(b, x0, 0.78f, ZF - 0.03f, x1, Hf - 0.08f, gz - 0.06f, MotorKit.PAINT_L);
        }
        box(b, -0.70f, 0.74f, ZF - 0.04f, 0.70f, 0.78f, gz - 0.06f, P);
        box(b, -0.70f, Hf - 0.08f, ZF - 0.04f, 0.70f, Hf - 0.04f, gz - 0.06f, P);
        q(b, BK, v(0, 0, -1), v(-0.68f, 0.78f, gz - 0.06f), v(0.68f, 0.78f, gz - 0.06f), v(0.68f, Hf - 0.08f, gz - 0.06f), v(-0.68f, Hf - 0.08f, gz - 0.06f));
        // the engine bay's sides behind the grille (seen past the wheels)
        for (int sx = -1; sx <= 1; sx += 2)
            q(b, BK, v(sx, 0, 0), v(sx * 0.80f, 0.66f, ZF), v(sx * 0.80f, 0.66f, ZW), v(sx * 0.80f, 1.22f, ZW), v(sx * 0.80f, 1.22f, ZF));
        // the bumper and its tow hooks
        cuboid(b, new float[][]{v(-1.30f, 0.82f, -2.98f), v(1.30f, 0.82f, -2.98f), v(1.30f, 0.58f, -2.98f), v(-1.30f, 0.58f, -2.98f),
                v(-1.32f, 0.84f, ZF + 0.02f), v(1.32f, 0.84f, ZF + 0.02f), v(1.32f, 0.56f, ZF + 0.02f), v(-1.32f, 0.56f, ZF + 0.02f)}, PD);
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * 0.52f;
            polyTube(b, new float[][]{v(x, 0.66f, -2.98f), v(x, 0.66f, -3.10f), v(x, 0.74f, -3.14f), v(x, 0.82f, -3.10f)}, 0.028f, 8, MotorKit.STEEL);
            box(b, x - 0.06f, 0.60f, -3.0f, x + 0.06f, 0.72f, -2.97f, BK);
        }
        // the cowl and its vent in front of the windshield
        box(b, -1.25f, hood(ZW), ZW - 0.02f, 1.25f, BELT + 0.03f, ZW + 0.06f, PD);
        q(b, MotorKit.LOUVRE, v(0, 1, 0), v(-0.9f, hood(-1.40f) + 0.035f, -1.40f), v(0.9f, hood(-1.40f) + 0.035f, -1.40f),
                v(0.9f, hood(-1.12f) + 0.035f, -1.12f), v(-0.9f, hood(-1.12f) + 0.035f, -1.12f));
        // the recognition star on the hood
        float sz = -2.0f, sy = hood(sz) + 0.034f;
        q(b, MotorKit.STAR, v(0, 1, 0), v(-0.26f, sy, sz - 0.26f), v(0.26f, sy, sz - 0.26f), v(0.26f, sy, sz + 0.26f), v(-0.26f, sy, sz + 0.26f));

        // ---- the body sides below the windows: doors, rocker, the rear wheel arch
        float a0 = H_REAR - 0.66f, a1 = H_REAR + 0.66f, archTop = H_WHEEL_R * 2 + 0.06f;
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * SIDE;
            float[] o = v(sx, 0, 0);
            q(b, P, o, v(x, 0.66f, ZW), v(x, 0.66f, a0), v(x, BELT, a0), v(x, BELT, ZW));
            q(b, P, o, v(x, archTop, a0), v(x, archTop, a1), v(x, BELT, a1), v(x, BELT, a0));
            q(b, P, o, v(x, 0.66f, a1), v(x, 0.66f, ZB), v(x, BELT, ZB), v(x, BELT, a1));
            q(b, MotorKit.MUD, o, v(x + sx * 0.002f, 0.66f, ZW), v(x + sx * 0.002f, 0.66f, a0), v(x + sx * 0.002f, 0.84f, a0), v(x + sx * 0.002f, 0.84f, ZW));
            // the arch's lip and its inner wheel well
            q(b, BK, v(0, -1, 0), v(x, archTop, a0), v(x, archTop, a1), v(sx * 0.95f, archTop, a1), v(sx * 0.95f, archTop, a0));
            q(b, BK, v(0, 0, 1), v(x, 0.66f, a0), v(sx * 0.95f, 0.66f, a0), v(sx * 0.95f, archTop, a0), v(x, archTop, a0));
            q(b, BK, v(0, 0, -1), v(x, 0.66f, a1), v(sx * 0.95f, 0.66f, a1), v(sx * 0.95f, archTop, a1), v(x, archTop, a1));
            q(b, BK, v(sx, 0, 0), v(sx * 0.95f, 0.66f, a0), v(sx * 0.95f, 0.66f, a1), v(sx * 0.95f, archTop, a1), v(sx * 0.95f, archTop, a0));
            // the beltline ledge where the narrower cab sits
            q(b, P, v(0, 1, 0), v(sx * CAB, BELT, ZW), v(x, BELT, ZW), v(x, BELT, ZB), v(sx * CAB, BELT, ZB));
            // rocker panel
            box(b, sx * (SIDE - 0.06f), 0.55f, ZW + 0.05f, sx * (SIDE + 0.015f), 0.68f, a0 - 0.05f, BK);
            // door seams and handles; the star on the front door; side markers at the back
            float sxo = x + sx * 0.004f;
            for (float z : new float[]{ZW + 0.03f, -0.07f, 0.88f})
                q(b, BK, o, v(sxo, 0.70f, z - 0.012f), v(sxo, 0.70f, z + 0.012f), v(sxo, BELT, z + 0.012f), v(sxo, BELT, z - 0.012f));
            q(b, BK, o, v(sxo, 0.70f, ZW + 0.03f), v(sxo, 0.70f, 0.88f), v(sxo, 0.72f, 0.88f), v(sxo, 0.72f, ZW + 0.03f));
            for (float z : new float[]{-0.28f, 0.68f})
                box(b, x, 1.36f, z - 0.08f, x + sx * 0.035f, 1.40f, z + 0.08f, MotorKit.STEEL);
            q(b, MotorKit.STAR, o, v(sxo, 0.95f, -0.75f), v(sxo, 0.95f, -0.39f), v(sxo, 1.31f, -0.39f), v(sxo, 1.31f, -0.75f));
            box(b, x, 1.40f, ZB - 0.22f, x + sx * 0.012f, 1.46f, ZB - 0.12f, MotorKit.RED);
        }
        // the floor (diamond plate) and the transmission tunnel; the dashboard, steering wheel and the front seats
        q(b, MotorKit.PLATE, v(0, 1, 0), v(-SIDE + 0.04f, FLOOR, ZW), v(SIDE - 0.04f, FLOOR, ZW), v(SIDE - 0.04f, FLOOR, ZB), v(-SIDE + 0.04f, FLOOR, ZB));
        box(b, -0.18f, FLOOR, ZW, 0.18f, 1.05f, 0.45f, BK);
        cuboid(b, new float[][]{v(-1.15f, 1.18f, ZW + 0.05f), v(1.15f, 1.18f, ZW + 0.05f), v(1.15f, BELT, ZW + 0.05f), v(-1.15f, BELT, ZW + 0.05f),
                v(-1.15f, 1.18f, -0.80f), v(1.15f, 1.18f, -0.80f), v(1.15f, 1.36f, -0.84f), v(-1.15f, 1.36f, -0.84f)}, BK);
        float[] wc = v(-0.6f, 1.40f, -0.68f);
        float[] wn = JetMesh.norm(v(0, 0.55f, -1f));
        torus(b, wc, wn, 0.17f, 0.022f, 16, BK);
        b.tube(wc, v(-0.6f, 1.30f, -0.86f), 0.03f, 0.035f, 8, patch(BK), true, true);
        for (int k = 0; k < 3; k++) {
            double t = Math.PI * 2 * k / 3 + 0.5;
            float[] a = JetMesh.norm(JetMesh.cross(wn, v(0, 1, 0))), c = JetMesh.cross(wn, a);
            float[] tip = JetMesh.add(wc, JetMesh.add(JetMesh.scale(a, (float) Math.cos(t) * 0.16f), JetMesh.scale(c, (float) Math.sin(t) * 0.16f)));
            b.tube(wc, tip, 0.015f, 0.015f, 5, patch(BK), false, false);
        }
        for (int sx = -1; sx <= 1; sx += 2) seat(b, sx * 0.6f, -0.15f);
        // rear: corner posts, tail lights, the rear bumper and its pintle hook
        for (int sx = -1; sx <= 1; sx += 2) {
            box(b, sx * (SIDE - 0.16f), 0.66f, ZB - 0.04f, sx * SIDE, BELT, ZB + 0.02f, P);
            box(b, sx * (SIDE - 0.14f), 1.16f, ZB + 0.02f, sx * (SIDE - 0.02f), 1.28f, ZB + 0.05f, MotorKit.RED);
            box(b, sx * (SIDE - 0.14f), 1.30f, ZB + 0.02f, sx * (SIDE - 0.02f), 1.38f, ZB + 0.05f, MotorKit.AMBER);
            box(b, sx * (SIDE - 0.12f), 0.92f, ZB + 0.02f, sx * (SIDE - 0.04f), 1.0f, ZB + 0.04f, MotorKit.REFLECTOR);
        }
        cuboid(b, new float[][]{v(-1.28f, 0.78f, ZB - 0.02f), v(1.28f, 0.78f, ZB - 0.02f), v(1.28f, 0.56f, ZB - 0.02f), v(-1.28f, 0.56f, ZB - 0.02f),
                v(-1.26f, 0.76f, ZB + 0.16f), v(1.26f, 0.76f, ZB + 0.16f), v(1.26f, 0.58f, ZB + 0.16f), v(-1.26f, 0.58f, ZB + 0.16f)}, PD);
        polyTube(b, new float[][]{v(0, 0.66f, ZB + 0.16f), v(0, 0.66f, ZB + 0.28f), v(0, 0.76f, ZB + 0.31f), v(0, 0.84f, ZB + 0.27f)}, 0.03f, 8, MotorKit.STEEL);
        // ---- the windshield: two flat panes in a frame, wipers; mirrors on arms
        windshield(b);
        for (int sx = -1; sx <= 1; sx += 2) {
            polyTube(b, new float[][]{v(sx * CAB, 1.60f, -0.96f), v(sx * 1.40f, 1.66f, -0.98f), v(sx * 1.47f, 1.70f, -0.96f)}, 0.018f, 6, BK);
            box(b, sx * 1.41f, 1.62f, -1.0f, sx * 1.56f, 1.94f, -0.93f, BK);
            q(b, MotorKit.CHROME, v(0, 0, 1), v(sx * 1.425f, 1.64f, -0.928f), v(sx * 1.545f, 1.64f, -0.928f), v(sx * 1.545f, 1.92f, -0.928f), v(sx * 1.425f, 1.92f, -0.928f));
        }
        return b.done();
    }

    /** A cab seat at x, z (its front edge toward -z): cushion and backrest in fabric on a steel frame. */
    static void seat(JetMesh.B b, float x, float z) {
        box(b, x - 0.22f, 0.80f, z - 0.24f, x + 0.22f, 0.90f, z + 0.20f, MotorKit.SEAT);
        cuboid(b, new float[][]{v(x - 0.22f, 0.88f, z + 0.18f), v(x + 0.22f, 0.88f, z + 0.18f), v(x + 0.22f, 0.88f, z + 0.30f), v(x - 0.22f, 0.88f, z + 0.30f),
                v(x - 0.21f, 1.55f, z + 0.28f), v(x + 0.21f, 1.55f, z + 0.28f), v(x + 0.21f, 1.55f, z + 0.38f), v(x - 0.21f, 1.55f, z + 0.38f)}, MotorKit.SEAT);
        box(b, x - 0.18f, FLOOR, z - 0.2f, x + 0.18f, 0.80f, z + 0.16f, MotorKit.BLACK);
    }

    /** Windshield plane: z at height y. */
    static float wsZ(float y) { return ZW + 0.01f + (y - 1.56f) * (0.15f / 0.70f); }

    static void windshield(JetMesh.B b) {
        float y0 = 1.56f, y1 = 2.26f;
        for (int sx = -1; sx <= 1; sx += 2) {
            float xa = sx * 0.05f, xb = sx * 1.10f;
            float[][] g = {v(xa, y0, wsZ(y0)), v(xb, y0, wsZ(y0)), v(xb, y1, wsZ(y1)), v(xa, y1, wsZ(y1))};
            q2(b, MotorKit.GLASS, MotorKit.GLASS, v(0, 0.2f, -1), g[0], g[1], g[2], g[3]);
            // the wiper, parked at an angle at the bottom of each pane
            float wx0 = sx * 0.95f, wx1 = sx * 0.35f;
            beam(b, v(wx0, 1.60f, wsZ(1.60f) - 0.02f), v(wx1, 1.80f, wsZ(1.80f) - 0.02f), 0.011f, MotorKit.BLACK, MotorKit.BLACK);
            b.tube(v(wx0, 1.58f, wsZ(1.58f) - 0.01f), v(wx0, 1.60f, wsZ(1.60f) - 0.03f), 0.02f, 0.02f, 6, patch(MotorKit.BLACK), true, true);
        }
        float P = 0.035f;
        beam(b, v(-CAB, y0 - 0.03f, wsZ(y0) + 0.01f), v(CAB, y0 - 0.03f, wsZ(y0) + 0.01f), P, MotorKit.PAINT, MotorKit.PAINT);
        beam(b, v(-CAB, y1 + 0.03f, wsZ(y1)), v(CAB, y1 + 0.03f, wsZ(y1)), P, MotorKit.PAINT, MotorKit.PAINT);
        beam(b, v(0, y0, wsZ(y0) - 0.005f), v(0, y1, wsZ(y1) - 0.005f), 0.04f, MotorKit.PAINT, MotorKit.PAINT);
        for (int sx = -1; sx <= 1; sx += 2)
            beam(b, v(sx * (CAB - 0.03f), BELT, wsZ(y0)), v(sx * (CAB - 0.03f), ROOF, wsZ(ROOF)), 0.05f, MotorKit.PAINT, MotorKit.PAINT);
    }

    /** The cab's upper sides from the windshield back to z1: door windows between pillars at the given z's. */
    static void cabSides(JetMesh.B b, float[] pillars, float z1) {
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * CAB;
            float[] o = v(sx, 0, 0);
            // sill and header strips the whole way
            q2(b, MotorKit.PAINT, MotorKit.PAINT_D, o, v(x, BELT, wsZ(BELT)), v(x, BELT, z1), v(x, 1.60f, z1), v(x, 1.60f, wsZ(1.60f)));
            q2(b, MotorKit.PAINT, MotorKit.PAINT_D, o, v(x, 2.20f, wsZ(2.20f)), v(x, 2.20f, z1), v(x, ROOF, z1), v(x, ROOF, wsZ(ROOF)));
            float prev = wsZ(1.9f) + 0.04f;
            for (int i = 0; i <= pillars.length; i++) {
                float zp = i < pillars.length ? pillars[i] : z1;
                // the window up to this pillar, then the pillar
                if (zp - 0.07f > prev) q2(b, MotorKit.GLASS, MotorKit.GLASS, o, v(x - sx * 0.02f, 1.60f, prev), v(x - sx * 0.02f, 1.60f, zp - 0.07f),
                        v(x - sx * 0.02f, 2.20f, zp - 0.07f), v(x - sx * 0.02f, 2.20f, prev));
                if (i < pillars.length) box(b, x - sx * 0.05f, 1.60f, zp - 0.07f, x + sx * 0.01f, 2.20f, zp + 0.07f, MotorKit.PAINT);
                prev = zp + 0.07f;
            }
            // the front corner between the windshield's pillar and the first window
            q2(b, MotorKit.PAINT, MotorKit.PAINT_D, o, v(x, 1.60f, wsZ(1.60f)), v(x, 1.60f, wsZ(1.9f) + 0.04f), v(x, 2.20f, wsZ(1.9f) + 0.04f), v(x, 2.20f, wsZ(2.20f)));
        }
    }

    /** A flat roof slab over x -CAB..CAB, z0..z1 (top at ROOF), its edges rounded off by a bevel. */
    static void roof(JetMesh.B b, float z0, float z1) {
        float t = 0.06f, e = 0.04f;
        q(b, MotorKit.PAINT, v(0, 1, 0), v(-CAB + e, ROOF, z0 + e), v(CAB - e, ROOF, z0 + e), v(CAB - e, ROOF, z1 - e), v(-CAB + e, ROOF, z1 - e));
        q(b, MotorKit.BLACK, v(0, -1, 0), v(-CAB, ROOF - t, z0), v(CAB, ROOF - t, z0), v(CAB, ROOF - t, z1), v(-CAB, ROOF - t, z1));
        edges(b, -CAB, CAB, z0, z1, ROOF, t, e);
    }

    /** The bevelled edges of a slab whose top (y) is inset by e. */
    static void edges(JetMesh.B b, float x0, float x1, float z0, float z1, float y, float t, float e) {
        float yb = y - t;
        q(b, MotorKit.PAINT, v(-1, 0.5f, 0), v(x0, yb, z0), v(x0, yb, z1), v(x0 + e, y, z1 - e), v(x0 + e, y, z0 + e));
        q(b, MotorKit.PAINT, v(1, 0.5f, 0), v(x1, yb, z0), v(x1, yb, z1), v(x1 - e, y, z1 - e), v(x1 - e, y, z0 + e));
        q(b, MotorKit.PAINT, v(0, 0.5f, -1), v(x0, yb, z0), v(x1, yb, z0), v(x1 - e, y, z0 + e), v(x0 + e, y, z0 + e));
        q(b, MotorKit.PAINT, v(0, 0.5f, 1), v(x0, yb, z1), v(x1, yb, z1), v(x1 - e, y, z1 - e), v(x0 + e, y, z1 - e));
    }

    /** A bench along z at side sx (seat x centred at sx*xc): fabric cushion on a frame with legs. */
    static void bench(JetMesh.B b, float xc, float top, float floor, float z0, float z1) {
        box(b, xc - 0.21f, top - 0.07f, z0, xc + 0.21f, top, z1, MotorKit.SEAT);
        box(b, xc - 0.19f, top - 0.11f, z0 + 0.02f, xc + 0.19f, top - 0.07f, z1 - 0.02f, MotorKit.BLACK);
        int legs = Math.max(2, Math.round((z1 - z0) / 0.7f) + 1);
        for (int k = 0; k < legs; k++) {
            float z = z0 + 0.06f + (z1 - z0 - 0.12f) * k / (legs - 1);
            b.tube(v(xc, floor, z), v(xc, top - 0.1f, z), 0.025f, 0.025f, 6, patch(MotorKit.BLACK), false, false);
        }
    }

    // ------------------------------------------------------------------ Humvee: troop version
    static JetMesh.Part humveeTroop() {
        JetMesh.B b = new JetMesh.B(false);
        float zc = 0.55f;   // the cab's back wall
        cabSides(b, new float[]{0.30f}, zc);
        roof(b, wsZ(ROOF), zc + 0.04f);
        // the cab's back wall with its little window, painted on the bed's side
        float[] o = v(0, 0, 1);
        q2(b, MotorKit.PAINT_D, MotorKit.BLACK, o, v(-CAB, BELT, zc), v(CAB, BELT, zc), v(CAB, 1.72f, zc), v(-CAB, 1.72f, zc));
        q2(b, MotorKit.PAINT_D, MotorKit.BLACK, o, v(-CAB, 2.16f, zc), v(CAB, 2.16f, zc), v(CAB, ROOF, zc), v(-CAB, ROOF, zc));
        q2(b, MotorKit.PAINT_D, MotorKit.BLACK, o, v(-CAB, 1.72f, zc), v(-0.55f, 1.72f, zc), v(-0.55f, 2.16f, zc), v(-CAB, 2.16f, zc));
        q2(b, MotorKit.PAINT_D, MotorKit.BLACK, o, v(0.55f, 1.72f, zc), v(CAB, 1.72f, zc), v(CAB, 2.16f, zc), v(0.55f, 2.16f, zc));
        q2(b, MotorKit.GLASS, MotorKit.GLASS, o, v(-0.55f, 1.72f, zc), v(0.55f, 1.72f, zc), v(0.55f, 2.16f, zc), v(-0.55f, 2.16f, zc));
        q(b, MotorKit.PAINT_D, o, v(-SIDE, FLOOR, zc), v(SIDE, FLOOR, zc), v(SIDE, BELT, zc), v(-SIDE, BELT, zc));
        // the bed's inner walls, the wheel wells inside it
        float a0 = H_REAR - 0.66f, a1 = H_REAR + 0.66f, archTop = H_WHEEL_R * 2 + 0.06f;
        for (int sx = -1; sx <= 1; sx += 2) {
            q(b, MotorKit.PAINT_D, v(-sx, 0, 0), v(sx * (SIDE - 0.04f), FLOOR, zc), v(sx * (SIDE - 0.04f), FLOOR, ZB), v(sx * (SIDE - 0.04f), BELT, ZB), v(sx * (SIDE - 0.04f), BELT, zc));
            box(b, sx * 0.95f, FLOOR, a0, sx * (SIDE - 0.04f), archTop + 0.04f, a1, MotorKit.PAINT_D);
            // the benches face in: riders sit at x = 0.85, the cushion a little outboard of them
            bench(b, sx * 0.93f, 1.0f, FLOOR, zc + 0.08f, ZB - 0.18f);
        }
        // the tailgate, let down and hanging on its chains
        q2(b, MotorKit.PAINT, MotorKit.PAINT_D, v(0, 0, 1), v(-1.10f, FLOOR, ZB + 0.03f), v(1.10f, FLOOR, ZB + 0.03f), v(1.10f, 0.22f, ZB + 0.06f), v(-1.10f, 0.22f, ZB + 0.06f));
        for (int sx = -1; sx <= 1; sx += 2)
            b.tube(v(sx * 1.05f, 0.25f, ZB + 0.06f), v(sx * 1.10f, BELT - 0.05f, ZB), 0.01f, 0.01f, 4, patch(MotorKit.STEEL), false, false);
        // ---- the canvas top on three bows: roof and upper sides, the side flaps rolled up, the back open
        float c0 = zc - 0.02f, c1 = ZB - 0.02f;
        float[][] sec = {{-1.25f, 1.96f}, {-1.25f, 2.20f}, {-1.17f, 2.33f}, {-0.6f, 2.39f}, {0f, 2.40f}, {0.6f, 2.39f}, {1.17f, 2.33f}, {1.25f, 2.20f}, {1.25f, 1.96f}};
        float[] zs = {c0, 0.95f, 1.67f, 2.20f, 2.66f, c1};
        float[] sag = {0f, -0.025f, 0f, -0.025f, 0f, 0f};
        float[][][] rings = new float[zs.length][sec.length][];
        for (int i = 0; i < zs.length; i++)
            for (int j = 0; j < sec.length; j++) {
                float mid = Math.abs(sec[j][0]) < 1.2f ? sag[i] : sag[i] * 0.4f;
                rings[i][j] = v(sec[j][0], sec[j][1] + mid, zs[i]);
            }
        b.loft(rings, false, patch(MotorKit.CANVAS), true, false);
        b.loft(rings, false, patch(MotorKit.CANVAS_D), true, true);
        for (int sx = -1; sx <= 1; sx += 2) {
            // the rolled flaps, tied up with straps
            b.tube(v(sx * 1.27f, 1.93f, c0 + 0.04f), v(sx * 1.27f, 1.93f, c1 - 0.04f), 0.075f, 0.075f, 10, patch(MotorKit.CANVAS_D), true, true);
            for (float z : new float[]{0.9f, 1.7f, 2.5f})
                box(b, sx * 1.235f, 1.84f, z - 0.03f, sx * 1.355f, 2.02f, z + 0.03f, MotorKit.STRAP_C);
        }
        // the rear curtain rolled up under the top's back edge, its straps
        b.tube(v(-1.15f, 2.27f, c1 + 0.03f), v(1.15f, 2.27f, c1 + 0.03f), 0.07f, 0.07f, 10, patch(MotorKit.CANVAS_D), true, true);
        for (float x : new float[]{-0.6f, 0.6f}) box(b, x - 0.03f, 2.18f, c1 - 0.02f, x + 0.03f, 2.36f, c1 + 0.11f, MotorKit.STRAP_C);
        // the bows (steel hoops) inside the canvas
        for (float z : new float[]{0.62f, 1.67f, 2.70f}) {
            float[][] pts = new float[sec.length + 2][];
            pts[0] = v(-1.21f, BELT, z);
            for (int j = 0; j < sec.length; j++) pts[j + 1] = v(sec[j][0] * 0.965f, sec[j][1] - 0.03f, z);
            pts[sec.length + 1] = v(1.21f, BELT, z);
            polyTube(b, pts, 0.022f, 6, MotorKit.BLACK);
        }
        // the whip antenna on the left rear corner
        antenna(b, -1.12f, BELT, ZB - 0.18f);
        return b.done();
    }

    static void antenna(JetMesh.B b, float x, float y, float z) {
        box(b, x - 0.06f, y, z - 0.06f, x + 0.06f, y + 0.08f, z + 0.06f, MotorKit.BLACK);
        b.tube(v(x, y + 0.08f, z), v(x, y + 0.30f, z), 0.03f, 0.025f, 8, patch(MotorKit.BLACK), false, false);
        b.tube(v(x, y + 0.30f, z), v(x + 0.02f, y + 2.5f, z + 0.10f), 0.012f, 0.007f, 5, patch(MotorKit.BLACK), false, true);
    }

    // ------------------------------------------------------------------ Humvee: the gun version's hard top
    static final float HATCH_R = 0.62f, ZR = 1.55f;

    static JetMesh.Part humveeHardtop() {
        JetMesh.B b = new JetMesh.B(false);
        cabSides(b, new float[]{-0.07f, 0.88f}, ZR);
        // the roof, with the round hatch cut out of it
        float t = 0.06f, e = 0.04f, z0 = wsZ(ROOF);
        annulus(b, -CAB + e, CAB - e, z0 + e, ZR - e, 0f, RING_Z, HATCH_R, ROOF, v(0, 1, 0), MotorKit.PAINT);
        annulus(b, -CAB, CAB, z0, ZR, 0f, RING_Z, HATCH_R, ROOF - t, v(0, -1, 0), MotorKit.BLACK);
        edges(b, -CAB, CAB, z0, ZR, ROOF, t, e);
        // the hatch's rim: a short wall, the fixed ring and its base plate
        b.loft(lathe(v(0, ROOF - t, RING_Z), v(0, 1, 0), new float[][]{{HATCH_R, 0}, {HATCH_R, t + 0.005f}}, 28), true, patch(MotorKit.BLACK), false, true);
        float[][] plate = new float[28][];
        b.loft(lathe(v(0, ROOF + 0.005f, RING_Z), v(0, 1, 0), new float[][]{{HATCH_R, 0}, {HATCH_R + 0.14f, 0}}, 28), true, patch(MotorKit.PAINT_D), false, false);
        torus(b, v(0, ROOF + 0.045f, RING_Z), v(0, 1, 0), HATCH_R + 0.05f, 0.04f, 32, MotorKit.STEEL);
        // the rear: the sloped deck with its window and the back panel
        float yd = 1.62f;
        q(b, MotorKit.PAINT, v(0, 1, 0.8f), v(-CAB, ROOF, ZR), v(CAB, ROOF, ZR), v(CAB, yd, ZB), v(-CAB, yd, ZB));
        float[] gl0 = lerp3(v(-0.85f, ROOF, ZR), v(-0.85f, yd, ZB), 0.15f), gl1 = lerp3(v(0.85f, ROOF, ZR), v(0.85f, yd, ZB), 0.15f),
                gl2 = lerp3(v(0.85f, ROOF, ZR), v(0.85f, yd, ZB), 0.7f), gl3 = lerp3(v(-0.85f, ROOF, ZR), v(-0.85f, yd, ZB), 0.7f);
        float[] lift = v(0, 0.006f, 0.005f);
        q(b, MotorKit.GLASS, v(0, 1, 0.8f), JetMesh.add(gl0, lift), JetMesh.add(gl1, lift), JetMesh.add(gl2, lift), JetMesh.add(gl3, lift));
        q(b, MotorKit.BLACK, v(0, -1, -0.8f), v(-CAB, ROOF - 0.05f, ZR), v(CAB, ROOF - 0.05f, ZR), v(CAB, yd - 0.05f, ZB - 0.05f), v(-CAB, yd - 0.05f, ZB - 0.05f));
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * CAB;
            q2(b, MotorKit.PAINT, MotorKit.PAINT_D, v(sx, 0, 0), v(x, BELT, ZR), v(x, BELT, ZB), v(x, yd, ZB), v(x, ROOF, ZR));
            box(b, x - sx * 0.05f, BELT, ZR - 0.07f, x + sx * 0.01f, ROOF, ZR + 0.07f, MotorKit.PAINT);
            // the cargo shell's small rear side window
            q(b, MotorKit.GLASS, v(sx, 0, 0), v(x + sx * 0.003f, 1.62f, 1.02f), v(x + sx * 0.003f, 1.62f, 1.45f), v(x + sx * 0.003f, 2.12f, 1.45f), v(x + sx * 0.003f, 2.12f, 1.02f));
        }
        q2(b, MotorKit.PAINT, MotorKit.PAINT_D, v(0, 0, 1), v(-SIDE, 0.66f, ZB + 0.02f), v(SIDE, 0.66f, ZB + 0.02f), v(SIDE, BELT, ZB + 0.02f), v(-SIDE, BELT, ZB + 0.02f));
        q2(b, MotorKit.PAINT, MotorKit.PAINT_D, v(0, 0, 1), v(-CAB, BELT, ZB), v(CAB, BELT, ZB), v(CAB, yd, ZB), v(-CAB, yd, ZB));
        box(b, -0.45f, 1.30f, ZB + 0.02f, 0.45f, 1.36f, ZB + 0.05f, MotorKit.STEEL);   // the rear hatch's handle bar
        // the rear bench (right side, facing in) and the gunner's step
        bench(b, 0.93f, 1.0f, FLOOR, 1.35f, ZB - 0.2f);
        box(b, -0.35f, FLOOR, RING_Z + 0.25f, 0.35f, 1.22f, RING_Z + 0.85f, MotorKit.BLACK);
        for (int sx = -1; sx <= 1; sx += 2) seat(b, sx * 0.6f, 0.95f);
        antenna(b, -1.05f, yd, ZB - 0.15f);
        antenna(b, 1.05f, yd, ZB - 0.15f);
        return b.done();
    }

    static float[] lerp3(float[] a, float[] b, float t) { return JetMesh.add(a, JetMesh.scale(JetMesh.sub(b, a), t)); }

    /**
     * A flat plate over the rectangle x0..x1, z0..z1 at height y with a round hole (centre cx, cz, radius r): rays from the
     * hole's edge out to the rectangle (through its corners too), so the plate fits both shapes exactly.
     */
    static void annulus(JetMesh.B b, float x0, float x1, float z0, float z1, float cx, float cz, float r, float y, float[] n, float[] uv) {
        java.util.List<Double> ang = new java.util.ArrayList<>();
        int seg = 32;
        for (int k = 0; k < seg; k++) ang.add(Math.PI * 2 * k / seg);
        for (float[] c : new float[][]{{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}}) {
            double a = Math.atan2(c[1] - cz, c[0] - cx);
            if (a < 0) a += Math.PI * 2;
            ang.add(a);
        }
        java.util.Collections.sort(ang);
        int m = ang.size();
        for (int k = 0; k < m; k++) {
            double a0 = ang.get(k), a1 = k + 1 < m ? ang.get(k + 1) : ang.get(0) + Math.PI * 2;
            if (a1 - a0 < 1e-5) continue;
            float[] i0 = v(cx + r * (float) Math.cos(a0), y, cz + r * (float) Math.sin(a0)), i1 = v(cx + r * (float) Math.cos(a1), y, cz + r * (float) Math.sin(a1));
            float[] o0 = ray(cx, cz, a0, x0, x1, z0, z1, y), o1 = ray(cx, cz, a1, x0, x1, z0, z1, y);
            float[][] P = {i0, i1, o1, o0};
            float[] S = new float[4], T = new float[4];
            for (int j = 0; j < 4; j++) { S[j] = (P[j][0] - x0) / (x1 - x0); T[j] = (P[j][2] - z0) / (z1 - z0); }
            b.quad(P, new float[][]{n, n, n, n}, S, T, patch(uv));
        }
    }

    private static float[] ray(float cx, float cz, double a, float x0, float x1, float z0, float z1, float y) {
        double dx = Math.cos(a), dz = Math.sin(a), t = Double.MAX_VALUE;
        if (dx > 1e-9) t = Math.min(t, (x1 - cx) / dx);
        if (dx < -1e-9) t = Math.min(t, (x0 - cx) / dx);
        if (dz > 1e-9) t = Math.min(t, (z1 - cz) / dz);
        if (dz < -1e-9) t = Math.min(t, (z0 - cz) / dz);
        return v(cx + (float) (dx * t), y, cz + (float) (dz * t));
    }

    // ------------------------------------------------------------------ Humvee: the turret (turns with the gun)
    /**
     * Turret space: the origin at the ring's centre on the roof (y = ROOF), -z the gun's way. The turning ring, the
     * pintle post and yoke that carry the gun at (0, PIVOT_UP, -PIVOT_FWD), the gun shield (a low centre plate under the gun,
     * two tall wings with armoured glass, side plates), the ammunition can on its tray.
     */
    static JetMesh.Part turret() {
        JetMesh.B b = new JetMesh.B(false);
        float R = HATCH_R + 0.06f;
        b.loft(lathe(v(0, 0.07f, 0), v(0, 1, 0), new float[][]{{R - 0.12f, 0}, {R + 0.08f, 0}, {R + 0.08f, 0.05f}, {R - 0.12f, 0.05f}}, 32), true, patch(MotorKit.PAINT_D), false, false);
        // the pintle post and the yoke round the gun's trunnion
        float pz = -PIVOT_FWD, py = PIVOT_UP;
        b.tube(v(0, 0.10f, pz), v(0, py - 0.17f, pz), 0.06f, 0.05f, 12, patch(MotorKit.STEEL), true, false);
        box(b, -0.16f, py - 0.19f, pz - 0.06f, 0.16f, py - 0.15f, pz + 0.06f, MotorKit.STEEL);
        for (int sx = -1; sx <= 1; sx += 2) {
            box(b, sx * 0.13f, py - 0.17f, pz - 0.05f, sx * 0.16f, py + 0.03f, pz + 0.05f, MotorKit.STEEL);
            b.tube(v(sx * 0.16f, py, pz), v(sx * 0.10f, py, pz), 0.03f, 0.03f, 8, patch(MotorKit.BLACK), true, true);
        }
        // the post's braces down to the ring
        for (int sx = -1; sx <= 1; sx += 2) b.tube(v(sx * 0.45f, 0.11f, pz + 0.35f), v(0, py - 0.25f, pz), 0.025f, 0.025f, 6, patch(MotorKit.STEEL), false, false);
        // the shield: the centre plate (low, under the gun), the wings (tall, with glass), the side plates
        float zs = -0.98f, t = 0.035f;
        plateBox(b, v(-0.40f, 0.08f, zs), v(0.40f, 0.08f, zs), v(0.40f, 0.20f, zs - 0.03f), v(-0.40f, 0.20f, zs - 0.03f), v(0, 0, -1), t);
        for (int sx = -1; sx <= 1; sx += 2) {
            float[] a = v(sx * 0.40f, 0.08f, zs), c = v(sx * 0.86f, 0.08f, -0.64f);
            float top = 1.02f;
            float[] out = JetMesh.norm(v(sx * 0.6f, 0, -1));
            // the wing below its window, the window's frame, the top
            plateBox(b, a, c, v(c[0], 0.52f, c[2]), v(a[0], 0.52f, a[2]), out, t);
            plateBox(b, v(a[0], 0.86f, a[2]), v(c[0], 0.86f, c[2]), v(c[0], top, c[2]), v(a[0], top, a[2]), out, t);
            plateBox(b, v(a[0], 0.52f, a[2]), lerp3(a, c, 0.12f), JetMesh.add(lerp3(a, c, 0.12f), v(0, 0.34f, 0)), v(a[0], 0.86f, a[2]), out, t);
            float[] m1 = lerp3(a, c, 0.88f);
            plateBox(b, v(m1[0], 0.52f, m1[2]), v(c[0], 0.52f, c[2]), v(c[0], 0.86f, c[2]), v(m1[0], 0.86f, m1[2]), out, t);
            float[] g0 = lerp3(a, c, 0.12f), g1 = lerp3(a, c, 0.88f);
            q2(b, MotorKit.GLASS, MotorKit.GLASS, out, v(g0[0], 0.52f, g0[2]), v(g1[0], 0.52f, g1[2]), v(g1[0], 0.86f, g1[2]), v(g0[0], 0.86f, g0[2]));
            // the side plate back toward the gunner
            float[] d = v(sx * 0.82f, 0.08f, 0.22f);
            plateBox(b, c, d, v(d[0], 0.70f, d[2]), v(c[0], top, c[2]), v(sx, 0, 0), t);
            // the inner edge of the centre gap, a bolted stiffener
            b.tube(v(a[0], 0.2f, a[2] - 0.02f), v(a[0], top, a[2] - 0.02f), 0.025f, 0.025f, 6, patch(MotorKit.PAINT_D), true, true);
        }
        // the ammunition can on its tray at the gun's right, the feed chute to the gun
        box(b, 0.30f, 0.10f, pz + 0.06f, 0.58f, 0.13f, pz + 0.42f, MotorKit.STEEL);
        box(b, 0.33f, 0.13f, pz + 0.10f, 0.55f, 0.43f, pz + 0.38f, MotorKit.PAINT_D);
        box(b, 0.32f, 0.43f, pz + 0.09f, 0.56f, 0.46f, pz + 0.39f, MotorKit.BLACK);
        polyTube(b, new float[][]{v(0.40f, 0.46f, pz + 0.20f), v(0.36f, 0.52f, pz + 0.12f), v(0.20f, py - 0.05f, pz + 0.02f)}, 0.035f, 8, MotorKit.BLACK);
        return b.done();
    }

    /** A plate of thickness t from a flat quad (its face toward out). */
    static void plateBox(JetMesh.B b, float[] p0, float[] p1, float[] p2, float[] p3, float[] out, float t) {
        float[] n = JetMesh.norm(JetMesh.cross(JetMesh.sub(p1, p0), JetMesh.sub(p3, p0)));
        if (JetMesh.dot(n, out) < 0) n = JetMesh.scale(n, -1);
        float[] o = JetMesh.scale(n, t / 2);
        float[][] c = {JetMesh.add(p0, o), JetMesh.add(p1, o), JetMesh.add(p2, o), JetMesh.add(p3, o),
                JetMesh.sub(p0, o), JetMesh.sub(p1, o), JetMesh.sub(p2, o), JetMesh.sub(p3, o)};
        // sides
        for (int k = 0; k < 4; k++) {
            int k2 = (k + 1) % 4;
            float[] mid = centre(new float[][]{c[k], c[k2], c[k + 4], c[k2 + 4]});
            float[] side = JetMesh.sub(mid, centre(new float[][]{p0, p1, p2, p3}));
            q(b, MotorKit.PAINT_D, side, c[k], c[k2], c[k2 + 4], c[k + 4]);
        }
        q(b, MotorKit.PAINT, n, c[0], c[1], c[2], c[3]);
        q(b, MotorKit.PAINT_D, JetMesh.scale(n, -1), c[4], c[5], c[6], c[7]);
    }

    // ------------------------------------------------------------------ the troop truck
    /**
     * A medium tactical truck: the flat-fronted cab over the front axle with a short sloped nose, the slatted grille,
     * headlights in the bumper, a two-pane windshield, big mirrors, the exhaust stack behind the cab, the fuel tank and
     * the tool box on the frame; the cargo bed with its drop sides, two long benches facing in, the canvas top on bows with
     * the side curtains rolled half up and the back open; four big single tyres (a separate part).
     */
    static JetMesh.Part truck() {
        JetMesh.B b = new JetMesh.B(false);
        final float[] P = MotorKit.PAINT, PD = MotorKit.PAINT_D, BK = MotorKit.BLACK;
        float W = 1.25f, cf = -3.30f, cb = -1.70f, cy0 = 1.30f, cy1 = 3.10f, bed0 = -1.55f, bed1 = 3.55f, fl = 1.32f;
        // the frame rails, cross members, axles
        for (int sx = -1; sx <= 1; sx += 2) box(b, sx * 0.45f, 0.78f, -3.45f, sx * 0.62f, 1.02f, 3.5f, BK);
        for (float z : new float[]{-3.2f, -1.6f, 0.6f, 3.3f}) box(b, -0.62f, 0.82f, z - 0.06f, 0.62f, 0.98f, z + 0.06f, BK);
        for (float z : new float[]{T_FRONT, T_REAR}) {
            b.tube(v(-T_WHEEL_X + 0.18f, T_WHEEL_R, z), v(T_WHEEL_X - 0.18f, T_WHEEL_R, z), 0.08f, 0.08f, 10, patch(BK), true, true);
            b.ellipsoid(v(0, T_WHEEL_R, z), 0.24f, 0.22f, 0.26f, -90, 90, 0, 360, 6, 12, patch(BK));
            for (int sx = -1; sx <= 1; sx += 2) box(b, sx * 0.40f, T_WHEEL_R + 0.08f, z - 0.55f, sx * 0.66f, T_WHEEL_R + 0.16f, z + 0.55f, MotorKit.STEEL);   // leaf springs
        }
        // ---- the cab (flat front, slightly sloped windshield)
        float wy0 = 2.08f, wy1 = 2.88f;
        float[][] front = {v(-W, cy0, cf), v(W, cy0, cf), v(W, cy1, cf + 0.18f), v(-W, cy1, cf + 0.18f)};
        float[][] back = {v(-W, cy0, cb), v(W, cy0, cb), v(W, cy1, cb), v(-W, cy1, cb)};
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * W;
            float[] o = v(sx, 0, 0);
            q(b, P, o, v(x, cy0, cf), v(x, cy0, cb), v(x, 1.95f, cb), v(x, 1.95f, cf));
            q(b, P, o, v(x, 2.80f, cf + 0.16f), v(x, 2.80f, cb), v(x, cy1, cb), v(x, cy1, cf + 0.18f));
            q(b, P, o, v(x, 1.95f, cb - 0.25f), v(x, 1.95f, cb), v(x, 2.80f, cb), v(x, 2.80f, cb - 0.25f));
            q(b, P, o, v(x, 1.95f, cf), v(x, 1.95f, cf + 0.12f), v(x, 2.80f, cf + 0.28f), v(x, 2.80f, cf + 0.16f));
            q2(b, MotorKit.GLASS, MotorKit.GLASS, o, v(x - sx * 0.02f, 1.95f, cf + 0.12f), v(x - sx * 0.02f, 1.95f, cb - 0.25f),
                    v(x - sx * 0.02f, 2.80f, cb - 0.25f), v(x - sx * 0.02f, 2.80f, cf + 0.28f));
            // door seam, handle, step
            q(b, BK, o, v(x + sx * 0.004f, cy0 + 0.05f, cb - 0.20f), v(x + sx * 0.004f, cy0 + 0.05f, cb - 0.17f), v(x + sx * 0.004f, 2.80f, cb - 0.17f), v(x + sx * 0.004f, 2.80f, cb - 0.20f));
            box(b, x, 1.85f, cb - 0.42f, x + sx * 0.035f, 1.89f, cb - 0.28f, MotorKit.STEEL);
            box(b, sx * (W - 0.05f), 0.80f, cf + 0.35f, sx * (W + 0.05f), 0.84f, cf + 0.85f, MotorKit.PLATE);
            box(b, sx * (W - 0.05f), 1.08f, cf + 0.35f, sx * (W + 0.05f), 1.12f, cf + 0.85f, MotorKit.PLATE);
            q(b, MotorKit.STAR, o, v(x + sx * 0.004f, 1.42f, cf + 0.55f), v(x + sx * 0.004f, 1.42f, cf + 0.95f), v(x + sx * 0.004f, 1.82f, cf + 0.95f), v(x + sx * 0.004f, 1.82f, cf + 0.55f));
            // big mirrors on bars
            polyTube(b, new float[][]{v(x, 2.6f, cf + 0.25f), v(sx * (W + 0.30f), 2.62f, cf + 0.2f), v(sx * (W + 0.30f), 2.0f, cf + 0.2f), v(x, 2.0f, cf + 0.1f)}, 0.018f, 6, BK);
            box(b, sx * (W + 0.24f), 2.08f, cf + 0.15f, sx * (W + 0.40f), 2.52f, cf + 0.22f, BK);
            q(b, MotorKit.CHROME, v(0, 0, 1), v(sx * (W + 0.255f), 2.10f, cf + 0.222f), v(sx * (W + 0.385f), 2.10f, cf + 0.222f), v(sx * (W + 0.385f), 2.50f, cf + 0.222f), v(sx * (W + 0.255f), 2.50f, cf + 0.222f));
        }
        q(b, P, v(0, 0, -1), front[0], front[1], v(W, wy0, cf + 0.13f), v(-W, wy0, cf + 0.13f));
        q(b, P, v(0, 0.2f, -1), v(-W, wy1, cf + 0.16f), v(W, wy1, cf + 0.16f), front[2], front[3]);
        for (int sx = -1; sx <= 1; sx += 2) {
            float xa = sx * 0.05f, xb = sx * (W - 0.08f);
            q2(b, MotorKit.GLASS, MotorKit.GLASS, v(0, 0.2f, -1), v(xa, wy0, cf + 0.13f), v(xb, wy0, cf + 0.13f), v(xb, wy1, cf + 0.16f), v(xa, wy1, cf + 0.16f));
            q(b, P, v(0, 0.2f, -1), v(xb, wy0, cf + 0.13f), v(sx * W, wy0, cf + 0.13f), v(sx * W, wy1, cf + 0.16f), v(xb, wy1, cf + 0.16f));
            beam(b, v(sx * 0.95f, wy0 + 0.04f, cf + 0.11f), v(sx * 0.35f, wy0 + 0.28f, cf + 0.115f), 0.011f, BK, BK);
        }
        beam(b, v(0, wy0, cf + 0.12f), v(0, wy1, cf + 0.15f), 0.04f, P, P);
        q(b, P, v(0, 1, 0), back[3], back[2], front[2], front[3]);
        q(b, PD, v(0, 0, 1), back[0], back[1], back[2], back[3]);
        q(b, MotorKit.GLASS, v(0, 0, 1), v(-0.5f, 2.3f, cb + 0.004f), v(0.5f, 2.3f, cb + 0.004f), v(0.5f, 2.7f, cb + 0.004f), v(-0.5f, 2.7f, cb + 0.004f));
        q(b, BK, v(0, -1, 0), v(-W, cy0, cf), v(W, cy0, cf), v(W, cy0, cb), v(-W, cy0, cb));
        // the roof hatch ring and the visor over the windshield
        torus(b, v(0.55f, cy1 + 0.03f, cf + 0.9f), v(0, 1, 0), 0.32f, 0.04f, 20, PD);
        disc(b, v(0.55f, cy1 + 0.05f, cf + 0.9f), v(0, 1, 0), 0.30f, 20, P);
        cuboid(b, new float[][]{v(-W, cy1 - 0.02f, cf + 0.18f), v(W, cy1 - 0.02f, cf + 0.18f), v(W, cy1 + 0.02f, cf + 0.18f), v(-W, cy1 + 0.02f, cf + 0.18f),
                v(-W - 0.02f, cy1 - 0.08f, cf - 0.10f), v(W + 0.02f, cy1 - 0.08f, cf - 0.10f), v(W + 0.02f, cy1 - 0.04f, cf - 0.10f), v(-W - 0.02f, cy1 - 0.04f, cf - 0.10f)}, P);
        // inside the cab: the dashboard, steering wheel, two seats
        box(b, -W + 0.05f, 1.75f, cf + 0.15f, W - 0.05f, 2.05f, cf + 0.45f, BK);
        float[] wc = v(-0.6f, 2.05f, -2.95f);
        torus(b, wc, JetMesh.norm(v(0, 0.7f, -1f)), 0.2f, 0.025f, 16, BK);
        b.tube(wc, v(-0.6f, 1.8f, -3.12f), 0.035f, 0.04f, 8, patch(BK), true, true);
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * 0.6f, z = -2.45f, st = 1.68f;
            box(b, x - 0.23f, st - 0.1f, z - 0.25f, x + 0.23f, st, z + 0.2f, MotorKit.SEAT);
            box(b, x - 0.22f, st, z + 0.18f, x + 0.22f, st + 0.7f, z + 0.3f, MotorKit.SEAT);
            box(b, x - 0.15f, cy0, z - 0.2f, x + 0.15f, st - 0.1f, z + 0.15f, BK);
        }
        q(b, MotorKit.PLATE, v(0, 1, 0), v(-W + 0.03f, 1.38f, cf + 0.03f), v(W - 0.03f, 1.38f, cf + 0.03f), v(W - 0.03f, 1.38f, cb - 0.03f), v(-W + 0.03f, 1.38f, cb - 0.03f));
        // ---- the nose: a short sloped hood with louvres, the grille, bumper, headlights
        float nf = -3.62f;
        cuboid(b, new float[][]{v(-1.05f, 0.95f, nf), v(1.05f, 0.95f, nf), v(1.05f, 1.72f, nf + 0.08f), v(-1.05f, 1.72f, nf + 0.08f),
                v(-1.05f, 0.95f, cf), v(1.05f, 0.95f, cf), v(1.05f, 2.05f, cf), v(-1.05f, 2.05f, cf)}, P);
        q(b, MotorKit.LOUVRE, v(0, 1, -0.6f), lerp3(v(-0.8f, 1.72f, nf + 0.08f), v(-0.8f, 2.05f, cf), 0.2f), lerp3(v(0.8f, 1.72f, nf + 0.08f), v(0.8f, 2.05f, cf), 0.2f),
                JetMesh.add(lerp3(v(0.8f, 1.72f, nf + 0.08f), v(0.8f, 2.05f, cf), 0.75f), v(0, 0.004f, 0)), JetMesh.add(lerp3(v(-0.8f, 1.72f, nf + 0.08f), v(-0.8f, 2.05f, cf), 0.75f), v(0, 0.004f, 0)));
        for (int k = 0; k < 9; k++) {
            float y0 = 1.04f + k * 0.07f;
            box(b, -0.85f, y0, nf - 0.03f, 0.85f, y0 + 0.035f, nf + 0.01f, MotorKit.PAINT_L);
        }
        q(b, BK, v(0, 0, -1), v(-0.85f, 1.0f, nf + 0.012f), v(0.85f, 1.0f, nf + 0.012f), v(0.85f, 1.66f, nf + 0.06f), v(-0.85f, 1.66f, nf + 0.06f));
        cuboid(b, new float[][]{v(-W - 0.05f, 0.70f, -3.82f), v(W + 0.05f, 0.70f, -3.82f), v(W + 0.05f, 1.02f, -3.82f), v(-W - 0.05f, 1.02f, -3.82f),
                v(-W - 0.05f, 0.70f, nf + 0.05f), v(W + 0.05f, 0.70f, nf + 0.05f), v(W + 0.05f, 1.02f, nf + 0.05f), v(-W - 0.05f, 1.02f, nf + 0.05f)}, PD);
        for (int sx = -1; sx <= 1; sx += 2) {
            float lx = sx * 1.0f;
            b.tube(v(lx, 0.86f, -3.82f), v(lx, 0.86f, -3.85f), 0.12f, 0.115f, 18, patch(BK), false, true);
            disc(b, v(lx, 0.86f, -3.855f), v(0, 0, -1), 0.095f, 18, MotorKit.LAMP);
            box(b, sx * 0.62f, 0.80f, -3.85f, sx * 0.76f, 0.90f, -3.82f, MotorKit.AMBER);
            polyTube(b, new float[][]{v(sx * 0.35f, 0.76f, -3.82f), v(sx * 0.35f, 0.76f, -3.95f), v(sx * 0.35f, 0.86f, -3.98f), v(sx * 0.35f, 0.94f, -3.94f)}, 0.03f, 8, MotorKit.STEEL);
            // the front fenders over the wheels
            cuboid(b, new float[][]{v(sx * 0.8f, 1.30f, -3.25f), v(sx * 1.32f, 1.30f, -3.25f), v(sx * 1.32f, 1.36f, -3.25f), v(sx * 0.8f, 1.36f, -3.25f),
                    v(sx * 0.8f, 1.30f, -1.65f), v(sx * 1.32f, 1.30f, -1.65f), v(sx * 1.32f, 1.36f, -1.65f), v(sx * 0.8f, 1.36f, -1.65f)}, PD);
        }
        // ---- behind the cab: the exhaust stack, the fuel tank, the tool box
        b.tube(v(1.05f, 1.35f, cb - 0.05f), v(1.05f, 3.30f, cb - 0.05f), 0.07f, 0.07f, 10, patch(BK), false, true);
        b.tube(v(1.05f, 2.10f, cb - 0.05f), v(1.05f, 2.95f, cb - 0.05f), 0.11f, 0.11f, 10, patch(PD), true, true);
        b.tube(v(-1.0f, 1.0f, -1.45f), v(-1.0f, 1.0f, -0.35f), 0.26f, 0.26f, 16, patch(PD), true, true);
        for (float z : new float[]{-1.25f, -0.55f}) torus(b, v(-1.0f, 1.0f, z), v(0, 0, 1), 0.27f, 0.015f, 16, BK);
        box(b, 0.75f, 0.78f, -1.4f, 1.20f, 1.25f, -0.5f, PD);
        box(b, 0.74f, 1.10f, -1.38f, 1.21f, 1.14f, -0.52f, BK);
        // ---- the cargo bed: floor, drop sides with ribs, the headboard, wheel wells, benches, the tailgate down
        box(b, -W, fl - 0.08f, bed0, W, fl, bed1, MotorKit.PLATE);
        float sy = 1.96f;
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * W;
            plateBox(b, v(x, fl - 0.08f, bed0), v(x, fl - 0.08f, bed1), v(x, sy, bed1), v(x, sy, bed0), v(sx, 0, 0), 0.05f);
            for (int k = 0; k <= 6; k++) {
                float z = bed0 + 0.1f + (bed1 - bed0 - 0.2f) * k / 6;
                box(b, x, fl - 0.08f, z - 0.04f, x + sx * 0.05f, sy, z + 0.04f, PD);
            }
            box(b, x - sx * 0.02f, sy - 0.06f, bed0, x + sx * 0.06f, sy, bed1, PD);
            box(b, sx * 0.80f, fl, T_REAR - 0.70f, sx * (W - 0.03f), T_WHEEL_R * 2 + 0.12f, T_REAR + 0.70f, PD);
            bench(b, sx * 0.94f, 1.78f, fl, bed0 + 0.2f, bed1 - 0.25f);
            box(b, sx * (W - 0.04f), 0.95f, bed1 - 0.35f, sx * (W + 0.02f), 1.12f, bed1 - 0.25f, MotorKit.RED);
        }
        plateBox(b, v(-W, fl, bed0), v(W, fl, bed0), v(W, sy, bed0), v(-W, sy, bed0), v(0, 0, -1), 0.05f);
        q2(b, P, PD, v(0, 0, 1), v(-W + 0.05f, fl - 0.05f, bed1 + 0.03f), v(W - 0.05f, fl - 0.05f, bed1 + 0.03f), v(W - 0.05f, 0.75f, bed1 + 0.07f), v(-W + 0.05f, 0.75f, bed1 + 0.07f));
        for (int sx = -1; sx <= 1; sx += 2) {
            box(b, sx * 1.0f, 1.05f, bed1 + 0.02f, sx * 1.18f, 1.18f, bed1 + 0.06f, MotorKit.RED);
            box(b, sx * 1.0f, 0.95f, bed1 + 0.02f, sx * 1.18f, 1.04f, bed1 + 0.05f, MotorKit.AMBER);
        }
        // the rear step ladder hanging from the tailgate
        for (int sx = -1; sx <= 1; sx += 2) b.tube(v(sx * 0.25f, 0.75f, bed1 + 0.09f), v(sx * 0.25f, 0.25f, bed1 + 0.14f), 0.02f, 0.02f, 6, patch(MotorKit.STEEL), true, true);
        for (float y : new float[]{0.35f, 0.55f}) b.tube(v(-0.25f, y, bed1 + 0.12f), v(0.25f, y, bed1 + 0.12f), 0.018f, 0.018f, 6, patch(MotorKit.STEEL), false, false);
        // the canvas top: bows, roof and upper sides, the curtains rolled half up, the back open with its curtain rolled
        float[][] sec = {{-1.27f, 2.50f}, {-1.27f, 2.92f}, {-1.17f, 3.10f}, {-0.6f, 3.16f}, {0f, 3.17f}, {0.6f, 3.16f}, {1.17f, 3.10f}, {1.27f, 2.92f}, {1.27f, 2.50f}};
        int nb = 6;
        float[][][] rings = new float[nb * 2 - 1][sec.length][];
        for (int i = 0; i < rings.length; i++) {
            float z = bed0 + (bed1 - bed0) * i / (rings.length - 1);
            float sag = i % 2 == 1 ? -0.03f : 0f;
            for (int j = 0; j < sec.length; j++) rings[i][j] = v(sec[j][0], sec[j][1] + (Math.abs(sec[j][0]) < 1.2f ? sag : sag * 0.4f), z);
        }
        b.loft(rings, false, patch(MotorKit.CANVAS), true, false);
        b.loft(rings, false, patch(MotorKit.CANVAS_D), true, true);
        q2(b, MotorKit.CANVAS, MotorKit.CANVAS_D, v(0, 0, -1), v(-1.27f, sy, bed0 - 0.01f), v(1.27f, sy, bed0 - 0.01f), v(1.27f, 2.92f, bed0 - 0.01f), v(-1.27f, 2.92f, bed0 - 0.01f));
        for (int sx = -1; sx <= 1; sx += 2) {
            b.tube(v(sx * 1.29f, 2.46f, bed0 + 0.05f), v(sx * 1.29f, 2.46f, bed1 - 0.05f), 0.08f, 0.08f, 10, patch(MotorKit.CANVAS_D), true, true);
            for (int k = 1; k < nb * 2 - 2; k += 2) {
                float z = bed0 + (bed1 - bed0) * k / (nb * 2 - 2);
                box(b, sx * 1.25f, 2.36f, z - 0.03f, sx * 1.37f, 2.56f, z + 0.03f, MotorKit.STRAP_C);
            }
        }
        b.tube(v(-1.18f, 3.02f, bed1 + 0.02f), v(1.18f, 3.02f, bed1 + 0.02f), 0.075f, 0.075f, 10, patch(MotorKit.CANVAS_D), true, true);
        for (int i = 0; i < nb; i++) {
            float z = bed0 + 0.05f + (bed1 - bed0 - 0.1f) * i / (nb - 1);
            float[][] pts = new float[sec.length + 2][];
            pts[0] = v(-1.22f, sy, z);
            for (int j = 0; j < sec.length; j++) pts[j + 1] = v(sec[j][0] * 0.965f, sec[j][1] - 0.035f, z);
            pts[sec.length + 1] = v(1.22f, sy, z);
            polyTube(b, pts, 0.022f, 6, BK);
        }
        return b.done();
    }

    // ------------------------------------------------------------------ the howitzer
    /**
     * The towed 155 mm howitzer's carriage (it does not elevate): two road wheels on a sprung axle, the lower carriage
     * on its round firing base, the upper carriage's cheeks holding the trunnions, the split trails out to the back with
     * their spades dug in and lifting handles, a crate of shells and three rounds by the trail.
     */
    static JetMesh.Part howCarriage() {
        JetMesh.B b = new JetMesh.B(false);
        final float[] P = MotorKit.PAINT, PD = MotorKit.PAINT_D, BK = MotorKit.BLACK;
        float ty = HOW_TRUNNION[1], tz = HOW_TRUNNION[2];
        b.tube(v(-HOW_WHEEL_X + 0.12f, HOW_WHEEL_R, HOW_WHEEL_Z), v(HOW_WHEEL_X - 0.12f, HOW_WHEEL_R, HOW_WHEEL_Z), 0.07f, 0.07f, 10, patch(MotorKit.STEEL), true, true);
        for (int sx = -1; sx <= 1; sx += 2) {
            box(b, sx * 0.55f, HOW_WHEEL_R - 0.1f, HOW_WHEEL_Z - 0.35f, sx * 0.75f, HOW_WHEEL_R + 0.1f, HOW_WHEEL_Z + 0.25f, PD);
            beam(b, v(sx * 0.6f, HOW_WHEEL_R, HOW_WHEEL_Z - 0.3f), v(sx * 0.35f, 0.75f, tz - 0.2f), 0.06f, PD, PD);
        }
        // the firing base: a round pad on the ground and its jack
        b.tube(v(0, 0.0f, tz), v(0, 0.08f, tz), 0.62f, 0.58f, 24, patch(PD), false, true);
        b.tube(v(0, 0.08f, tz), v(0, 0.55f, tz), 0.12f, 0.12f, 12, patch(MotorKit.STEEL), false, false);
        // the lower carriage
        cuboid(b, new float[][]{v(-0.55f, 0.50f, tz - 0.65f), v(0.55f, 0.50f, tz - 0.65f), v(0.55f, 0.82f, tz - 0.55f), v(-0.55f, 0.82f, tz - 0.55f),
                v(-0.55f, 0.50f, tz + 0.75f), v(0.55f, 0.50f, tz + 0.75f), v(0.55f, 0.82f, tz + 0.65f), v(-0.55f, 0.82f, tz + 0.65f)}, P);
        b.tube(v(0, 0.82f, tz), v(0, 0.92f, tz), 0.52f, 0.5f, 24, patch(PD), false, true);
        // the cheeks up to the trunnions, with their caps
        for (int sx = -1; sx <= 1; sx += 2) {
            float x0 = sx * 0.30f, x1 = sx * 0.40f;
            cuboid(b, new float[][]{v(x0, 0.92f, tz - 0.55f), v(x1, 0.92f, tz - 0.55f), v(x1, 0.92f, tz + 0.55f), v(x0, 0.92f, tz + 0.55f),
                    v(x0, ty + 0.12f, tz - 0.16f), v(x1, ty + 0.12f, tz - 0.16f), v(x1, ty + 0.12f, tz + 0.18f), v(x0, ty + 0.12f, tz + 0.18f)}, P);
            b.tube(v(sx * 0.40f, ty, tz), v(sx * 0.48f, ty, tz), 0.11f, 0.10f, 14, patch(MotorKit.STEEL), false, true);
            // the elevating arc's rack on the left cheek, the handwheels
            if (sx < 0) {
                torus(b, v(-0.56f, ty - 0.30f, tz + 0.30f), v(1, 0, 0), 0.16f, 0.018f, 16, MotorKit.STEEL);
                b.tube(v(-0.40f, ty - 0.30f, tz + 0.30f), v(-0.56f, ty - 0.30f, tz + 0.30f), 0.02f, 0.02f, 6, patch(MotorKit.STEEL), false, true);
                box(b, -0.58f, ty - 0.16f, tz + 0.40f, -0.56f, ty - 0.10f, tz + 0.48f, BK);
            } else {
                torus(b, v(0.56f, ty - 0.40f, tz + 0.10f), v(1, 0, 0), 0.14f, 0.018f, 16, MotorKit.STEEL);
                b.tube(v(0.40f, ty - 0.40f, tz + 0.10f), v(0.56f, ty - 0.40f, tz + 0.10f), 0.02f, 0.02f, 6, patch(MotorKit.STEEL), false, true);
            }
        }
        // the split trails, spread wide, with spades and handles
        for (int sx = -1; sx <= 1; sx += 2) {
            float[] a = v(sx * 0.40f, 0.70f, tz + 0.55f), c = v(sx * 1.45f, 0.18f, tz + 3.9f);
            cuboid(b, new float[][]{JetMesh.add(a, v(-0.13f, 0.13f, 0)), JetMesh.add(a, v(0.13f, 0.13f, 0)), JetMesh.add(a, v(0.13f, -0.15f, 0)), JetMesh.add(a, v(-0.13f, -0.15f, 0)),
                    JetMesh.add(c, v(-0.09f, 0.09f, 0)), JetMesh.add(c, v(0.09f, 0.09f, 0)), JetMesh.add(c, v(0.09f, -0.09f, 0)), JetMesh.add(c, v(-0.09f, -0.09f, 0))}, P);
            // the spade: an angled plate dug into the ground
            cuboid(b, new float[][]{v(c[0] - 0.32f, 0.40f, c[2] + 0.05f), v(c[0] + 0.32f, 0.40f, c[2] + 0.05f), v(c[0] + 0.25f, -0.25f, c[2] + 0.30f), v(c[0] - 0.25f, -0.25f, c[2] + 0.30f),
                    v(c[0] - 0.32f, 0.40f, c[2] + 0.11f), v(c[0] + 0.32f, 0.40f, c[2] + 0.11f), v(c[0] + 0.25f, -0.25f, c[2] + 0.36f), v(c[0] - 0.25f, -0.25f, c[2] + 0.36f)}, PD);
            float[] h0 = lerp3(a, c, 0.62f), h1 = lerp3(a, c, 0.8f);
            polyTube(b, new float[][]{JetMesh.add(h0, v(sx * 0.1f, 0.05f, 0)), JetMesh.add(h0, v(sx * 0.22f, 0.12f, 0.05f)), JetMesh.add(h1, v(sx * 0.2f, 0.10f, 0)), JetMesh.add(h1, v(sx * 0.09f, 0.05f, 0))}, 0.022f, 6, MotorKit.STEEL);
            box(b, c[0] - 0.12f, c[1] + 0.09f, c[2] - 0.6f, c[0] + 0.12f, c[1] + 0.12f, c[2] - 0.35f, BK);   // the towing eye's plate
        }
        // a crate of shells and three rounds lying by the right trail
        box(b, 1.6f, 0f, 1.7f, 2.2f, 0.38f, 2.5f, MotorKit.WOOD);
        box(b, 1.58f, 0.30f, 1.68f, 2.22f, 0.34f, 2.52f, MotorKit.WOOD_D);
        for (int k = 0; k < 3; k++) {
            float z = 1.85f + k * 0.22f;
            b.loft(lathe(v(1.65f, 0.48f, z), v(1, 0, 0), new float[][]{{0.08f, 0f}, {0.085f, 0.45f}, {0.07f, 0.56f}, {0.03f, 0.64f}}, 12), true, patch(MotorKit.PAINT_D), true, false);
            disc(b, v(1.65f, 0.48f, z), v(-1, 0, 0), 0.08f, 12, MotorKit.BRASS);
            b.tube(v(1.65f + 0.38f, 0.48f, z), v(1.65f + 0.42f, 0.48f, z), 0.088f, 0.088f, 12, patch(MotorKit.BRASS), false, false);
        }
        return b.done();
    }

    /** The cradle (pitches with the barrel, does not recoil): the sleeve, two recoil cylinders, equilibrators, the sight. */
    static JetMesh.Part howCradle() {
        JetMesh.B b = new JetMesh.B(false);
        final float[] P = MotorKit.PAINT, PD = MotorKit.PAINT_D;
        cuboid(b, new float[][]{v(-0.24f, -0.20f, -1.55f), v(0.24f, -0.20f, -1.55f), v(0.24f, 0.18f, -1.55f), v(-0.24f, 0.18f, -1.55f),
                v(-0.26f, -0.24f, 1.0f), v(0.26f, -0.24f, 1.0f), v(0.26f, 0.20f, 1.0f), v(-0.26f, 0.20f, 1.0f)}, P);
        b.tube(v(0, 0.27f, -1.62f), v(0, 0.27f, 0.9f), 0.09f, 0.09f, 12, patch(P), true, true);
        for (int sx = -1; sx <= 1; sx += 2) {
            b.tube(v(sx * 0.16f, -0.28f, -1.5f), v(sx * 0.16f, -0.28f, 0.85f), 0.075f, 0.075f, 12, patch(PD), true, true);
            b.tube(v(sx * 0.34f, 0.0f, -0.9f), v(sx * 0.34f, -0.05f, 0.75f), 0.085f, 0.085f, 12, patch(P), true, true);
            torus(b, v(sx * 0.34f, 0.0f, -0.6f), v(0, 0, 1), 0.09f, 0.012f, 12, MotorKit.BLACK);
        }
        // the panoramic sight on its bracket, left side
        box(b, -0.44f, 0.05f, 0.20f, -0.26f, 0.12f, 0.50f, MotorKit.BLACK);
        b.tube(v(-0.38f, 0.12f, 0.38f), v(-0.38f, 0.34f, 0.38f), 0.04f, 0.04f, 8, patch(MotorKit.BLACK), false, true);
        box(b, -0.44f, 0.30f, 0.30f, -0.32f, 0.40f, 0.46f, MotorKit.BLACK);
        disc(b, v(-0.38f, 0.35f, 0.295f), v(0, 0, -1), 0.035f, 10, MotorKit.GLASS);
        return b.done();
    }

    /** The barrel (recoils along +z): breech ring, the long tube, the bore evacuator, the double-baffle muzzle brake. */
    static JetMesh.Part howTube() {
        JetMesh.B b = new JetMesh.B(false);
        final float[] P = MotorKit.PAINT, BK = MotorKit.BLACK;
        float L = (float) ethan.warmachines.entity.Howitzer.BARREL;
        float[][] prof = {{0.16f, 1.05f}, {0.155f, 0.2f}, {0.135f, -1.5f}, {0.12f, -2.3f}, {0.122f, -2.4f}, {0.15f, -2.5f}, {0.155f, -2.8f},
                {0.15f, -3.0f}, {0.112f, -3.12f}, {0.105f, -(L - 0.42f)}};
        float[][] neg = new float[prof.length][];
        for (int i = 0; i < prof.length; i++) neg[i] = new float[]{prof[i][0], -prof[i][1]};   // lathe along -z
        b.loft(lathe(v(0, 0, 0), v(0, 0, -1), neg, 20), true, patch(P), true, false);
        // the breech ring and its handle
        box(b, -0.21f, -0.21f, 1.0f, 0.21f, 0.21f, 1.5f, MotorKit.STEEL);
        polyTube(b, new float[][]{v(0.21f, 0.05f, 1.15f), v(0.36f, 0.05f, 1.2f), v(0.36f, -0.1f, 1.35f)}, 0.025f, 6, BK);
        // the muzzle brake: two baffles with the tube's gap between them, the bore
        box(b, -0.18f, -0.13f, -L + 0.30f, 0.18f, 0.13f, -L + 0.42f, P);
        box(b, -0.18f, -0.13f, -L, 0.18f, 0.13f, -L + 0.14f, P);
        b.tube(v(0, 0, -L + 0.14f), v(0, 0, -L + 0.30f), 0.10f, 0.10f, 14, patch(MotorKit.PAINT_D), false, false);
        disc(b, v(0, 0, -L - 0.003f), v(0, 0, -1), 0.078f, 16, MotorKit.BORE);
        return b.done();
    }

    /** The artillery shell in flight (nose toward -z): fuze, ogive, body, the copper driving band, the boat tail. */
    static JetMesh.Part shell() {
        JetMesh.B b = new JetMesh.B(false);
        float[][] prof = {{0.005f, -0.47f}, {0.03f, -0.44f}, {0.035f, -0.38f}, {0.06f, -0.30f}, {0.08f, -0.20f}, {0.093f, -0.08f}, {0.095f, 0.02f}, {0.095f, 0.30f}};
        float[][] neg = new float[prof.length][];
        for (int i = 0; i < prof.length; i++) neg[i] = new float[]{prof[i][0], -prof[i][1]};
        b.loft(lathe(v(0, 0, 0), v(0, 0, -1), neg, 16), true, patch(MotorKit.PAINT), true, false);
        b.loft(lathe(v(0, 0, 0), v(0, 0, -1), new float[][]{{0.039f, 0.375f}, {0.034f, 0.445f}, {0.008f, 0.474f}}, 16), true, patch(MotorKit.BRASS), true, false);
        b.tube(v(0, 0, 0.30f), v(0, 0, 0.36f), 0.1f, 0.1f, 16, patch(MotorKit.BRASS), true, true);
        b.tube(v(0, 0, 0.36f), v(0, 0, 0.46f), 0.094f, 0.078f, 16, patch(MotorKit.PAINT), false, true);
        return b.done();
    }
}
