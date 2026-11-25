package ethan.warmachines.client;

import ethan.warmachines.entity.BigTank;

import java.util.ArrayList;
import java.util.List;

import static ethan.warmachines.client.JetMesh.add;
import static ethan.warmachines.client.JetMesh.cross;
import static ethan.warmachines.client.JetMesh.norm;
import static ethan.warmachines.client.JetMesh.scale;
import static ethan.warmachines.client.JetMesh.sub;

/**
 * The big tank's mesh (war phase 8C, SPEC-04B: the walk-in land ship), built ONCE into float arrays (JetMesh.Part) and
 * only transformed and submitted each frame by BigTankRenderer.
 *
 * <p>Mesh space (blocks): +x right, +y up, -z front, 0 = the ground under the middle (BigTank's constants). About 14
 * wide, 28.6 long, 8 to the glass roof and 10 to the turret top. Below the deck (y 3): the lower hull between two long
 * tracks (9 road wheels, idler, sprocket, 3 return rollers and a closed loop of links per side, baked in 8 phases so
 * the treads crawl), the side skirts and a 0.5-block armoured sill all round. Above the deck: the crew hall, whose walls
 * and roof are ONE clear glass band (thin frame ribs 0.1 wide, 3 or more apart), with the crew deck in front (driver,
 * co-driver, dashboard, levers and pedals, commander's platform, map table, radio desk, ammunition rack, medical corner,
 * four pintle machine-gun posts by glass ports) and the vehicle bay behind (a pit between two side galleries, stairs
 * down, railings, bunks), closed by a ramp. On the roof a faceted turret with a long gun and two rocket pods.
 *
 * <p>Moving parts drawn by the renderer: the turret (and inside it the turret basket with the gunner's seat, hand wheels,
 * the breech and the loader's ready rack) turns about (0, TURRET_Z); the gun pitches about the trunnions; the ramp
 * swings about its hinge; the two driving levers tilt; the tracks and wheels run.
 *
 * <p>Texture big_tank.png, 1024 x 1024 (tools/gen_bigtank.py paints it; the two must agree):
 *   outside, planar views at 16 px a block: top u 0..232 v 0..480 (x -7.25..7.25, z -14.5..15.5, front at the top);
 *   right side u 240..720 v 0..176 (u = 240 + (15.5 - z) * 16, v = (11 - y) * 16), left side v 180..356
 *   (u = 240 + (z + 14.5) * 16); front u 240..472 v 360..536 (u = 240 + (7.25 - x) * 16), back u 480..712 v 360..536;
 *   tiles (one per block or panel): grating u 736..800 v 0..64, wall panel 800..864, hazard stripes 864..928;
 *   wheel faces, track link, screens, the map, the red cross at u 736..992 v 64..512;
 *   16 x 16 colour patches in the bottom 64 rows (row 0 = v 960).
 */
public final class BigTankMesh {
    private BigTankMesh() {}

    // ------------------------------------------------------------------ dimensions (most come from BigTank)
    static final float DECK = BigTank.DECK_Y, SILL = BigTank.SILL_Y, CEIL = BigTank.CEIL_Y;
    /** The glass planes: sides, front and back. */
    static final float GX = 6.75f, GF = -13.75f, GR = 14.5f;
    /** Frame ribs across the hall (z), the front-wall bars (x), the back-wall bars (x, the ramp's edges). */
    static final float[] RIBS = {-10.7f, -6.9f, -1.1f, 2.4f, 5.425f, 8.45f, 11.475f};
    static final float[] FRONT_BARS = {-2.3f, 2.3f}, REAR_BARS = {-2.85f, 2.85f};
    static final float BAR = 0.05f;

    static final float TRACK_C = 5.8f, LINK_HALF_X = 1.1f, LINK_T = 0.12f;
    static final float[] IDLER = {-12.9f, 1.55f, 0.85f}, SPROCKET = {12.85f, 1.6f, 0.95f};
    static final float WHEEL_R = 0.75f, WHEEL_Y = 0.95f;
    static final float[] WHEEL_Z = {-10.4f, -7.8f, -5.2f, -2.6f, 0f, 2.6f, 5.2f, 7.8f, 10.4f};
    static final int FRAMES = 8;
    /** Track run for one road-wheel phase cycle (an 8-hole wheel turns 45 degrees): pi/4 * r. */
    public static final float WHEEL_PERIOD = (float) (Math.PI / 4 * WHEEL_R);
    public static final float[] TRUNNION = {0f, BigTank.TRUNNION_Y, BigTank.TRUNNION_Z};
    /** Where the muzzle flash goes (barrel frame). */
    public static final float[] MUZZLE = {0f, BigTank.TRUNNION_Y, BigTank.BARREL_END_Z - 0.2f};
    /** The gunner's two hand wheels (relative to the turret axis before it turns, like BigTank.GUNNER_REL). */
    public static final float[][] HANDWHEELS = {{-1.5f, DECK + 1.2f, -0.42f}, {-0.9f, DECK + 1.2f, -0.42f}};
    public static final float HANDWHEEL_R = 0.2f;
    /** Where the ramp turns (y, z) and its full swing from closed to down (degrees). */
    public static final float RAMP_SWING = 90f + BigTank.RAMP_ANGLE;

    // ------------------------------------------------------------------ texture (px of 1024)
    static final float T = 1024f, PX = 16f;

    static float cl(float x, float a, float b) { return x < a ? a : Math.min(x, b); }

    /** A texture rectangle stretched over (s, t). */
    static JetMesh.UV pt(float u0, float v0, float u1, float v1) {
        return (p, n, s, t, out) -> {
            out[0] = (u0 + 1 + s * (u1 - u0 - 2)) / T;
            out[1] = (v0 + 1 + t * (v1 - v0 - 2)) / T;
        };
    }
    /** A 16 x 16 colour patch (col 0..63, row 0..3 in the bottom 64 rows). */
    static JetMesh.UV pc(int col, int row) { return pt(col * 16, 960 + row * 16, col * 16 + 16, 960 + row * 16 + 16); }

    static final JetMesh.UV GLASS = pc(0, 0), FRAME = pc(1, 0), STEEL = pc(2, 0), RUBBER = pc(3, 0), SEAT = pc(4, 0),
            LIGHT = pc(5, 0), BRASS = pc(6, 0), TIP = pc(7, 0), RED = pc(8, 0), AMBER = pc(9, 0), JERRY = pc(10, 0),
            TARP = pc(11, 0), CABLE = pc(12, 0), BARREL = pc(13, 0), BORE = pc(14, 0), GRILLE = pc(15, 0),
            ROCKET = pc(16, 0), OLIVE = pc(17, 0), INTSTEEL = pc(18, 0), BELLY = pc(19, 0), HAZARD = pc(20, 0),
            CYAN = pc(21, 0), GREEN = pc(22, 0), WHITE = pc(23, 0), BLACK = pc(24, 0), DOLIVE = pc(25, 0),
            STRAP = pc(26, 0), LENSW = pc(27, 0), MUZZLEP = pc(28, 0), LENS = pc(29, 0), KNOB = pc(30, 0), EXTING = pc(31, 0),
            PANEL = pc(0, 1), CONSOLE_TOP = pc(1, 1), SEATBACK = pc(2, 1), RADIO = pc(3, 1), VENT = pc(4, 1),
            MATTRESS = pc(5, 1), BLANKET = pc(6, 1), MAT = pc(7, 1), AMMOBOX = pc(8, 1), BLUE = pc(9, 1);
    static final JetMesh.UV GRATE = pt(736, 0, 800, 64), WALLP = pt(800, 0, 864, 64), STRIPES = pt(864, 0, 928, 64),
            LINK = pt(864, 192, 992, 256), SCREEN_A = pt(864, 256, 992, 320), SCREEN_B = pt(736, 320, 864, 384),
            SCREEN_C = pt(864, 320, 992, 384), MAP = pt(736, 384, 864, 512), CROSS = pt(864, 384, 928, 448);

    /** Outside paint: planar views chosen by the facing (camo, numbers, flag, unit markings painted in place). */
    static final JetMesh.UV EXT = (p, n, s, t, out) -> {
        float ax = Math.abs(n[0]), ay = Math.abs(n[1]), az = Math.abs(n[2]);
        float u, v;
        if (ay >= ax && ay >= az) {
            if (n[1] < 0) {   // undersides: plain dark olive
                out[0] = (19 * 16 + 1 + s * 14) / T;
                out[1] = (960 + 1 + t * 14) / T;
                return;
            }
            u = cl((p[0] + 7.25f) * PX, 0.5f, 231.5f);
            v = cl((p[2] + 14.5f) * PX, 0.5f, 479.5f);
        } else if (ax >= az) {
            boolean right = n[0] > 0;
            u = 240 + cl((right ? 15.5f - p[2] : p[2] + 14.5f) * PX, 0.5f, 479.5f);
            v = cl((11f - p[1]) * PX, 0.5f, 175.5f) + (right ? 0 : 180);
        } else {
            boolean front = n[2] < 0;
            u = (front ? 240 : 480) + cl((front ? 7.25f - p[0] : p[0] + 7.25f) * PX, 0.5f, 231.5f);
            v = 360 + cl((11f - p[1]) * PX, 0.5f, 175.5f);
        }
        out[0] = u / T;
        out[1] = v / T;
    };

    /** A round face (wheel hub) centred on (cy, cz) in the y-z plane, radius r, onto a texture square. */
    static JetMesh.UV disc(float cy, float cz, float r, float u0, float v0, float u1, float v1) {
        return (p, n, s, t, out) -> {
            out[0] = (u0 + (0.5f + (p[2] - cz) / (2 * r) * 0.98f) * (u1 - u0)) / T;
            out[1] = (v0 + (0.5f - (p[1] - cy) / (2 * r) * 0.98f) * (v1 - v0)) / T;
        };
    }

    // ------------------------------------------------------------------ shapes
    static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    static void face(JetMesh.B b, float[] a, float[] c, float[] d, float[] e, float[] n, JetMesh.UV m) {
        b.quad(new float[][]{a, c, d, e}, new float[][]{n, n, n, n}, new float[]{0, 1, 1, 0}, new float[]{1, 1, 0, 0}, m);
    }

    /** Axis box with a map per face: -x, +x, -y, +y, -z, +z. */
    static void box6(JetMesh.B b, float x0, float y0, float z0, float x1, float y1, float z1, JetMesh.UV[] m) {
        if (x0 > x1) { float k = x0; x0 = x1; x1 = k; }
        if (y0 > y1) { float k = y0; y0 = y1; y1 = k; }
        if (z0 > z1) { float k = z0; z0 = z1; z1 = k; }
        face(b, v(x0, y0, z0), v(x0, y0, z1), v(x0, y1, z1), v(x0, y1, z0), v(-1, 0, 0), m[0]);
        face(b, v(x1, y0, z1), v(x1, y0, z0), v(x1, y1, z0), v(x1, y1, z1), v(1, 0, 0), m[1]);
        face(b, v(x0, y0, z1), v(x1, y0, z1), v(x1, y0, z0), v(x0, y0, z0), v(0, -1, 0), m[2]);
        face(b, v(x0, y1, z0), v(x1, y1, z0), v(x1, y1, z1), v(x0, y1, z1), v(0, 1, 0), m[3]);
        face(b, v(x1, y0, z0), v(x0, y0, z0), v(x0, y1, z0), v(x1, y1, z0), v(0, 0, -1), m[4]);
        face(b, v(x0, y0, z1), v(x1, y0, z1), v(x1, y1, z1), v(x0, y1, z1), v(0, 0, 1), m[5]);
    }

    static JetMesh.UV[] all(JetMesh.UV m) { return new JetMesh.UV[]{m, m, m, m, m, m}; }

    static void box(JetMesh.B b, float x0, float y0, float z0, float x1, float y1, float z1, JetMesh.UV m) {
        box6(b, x0, y0, z0, x1, y1, z1, all(m));
    }

    /** The same box on both sides (x and -x). */
    static void box2(JetMesh.B b, float x0, float y0, float z0, float x1, float y1, float z1, JetMesh.UV m) {
        box(b, x0, y0, z0, x1, y1, z1, m);
        box(b, -x0, y0, z0, -x1, y1, z1, m);
    }

    /** A box turned any way: centre c, unit axes a, e, f with half sizes; faces across f get main, the rest side. */
    static void obox(JetMesh.B b, float[] c, float[] a, float[] e, float[] f, float ha, float he, float hf, JetMesh.UV main, JetMesh.UV side) {
        float[][] ax = {a, e, f};
        float[] h = {ha, he, hf};
        for (int k = 0; k < 3; k++) {
            float[] p = ax[(k + 1) % 3], q = ax[(k + 2) % 3];
            float hp = h[(k + 1) % 3], hq = h[(k + 2) % 3];
            for (int sg = -1; sg <= 1; sg += 2) {
                float[] n = scale(ax[k], sg);
                float[] fc = add(c, scale(n, h[k]));
                float[] p0 = add(fc, add(scale(p, -hp), scale(q, -hq)));
                float[] p1 = add(fc, add(scale(p, hp), scale(q, -hq)));
                float[] p2 = add(fc, add(scale(p, hp), scale(q, hq)));
                float[] p3 = add(fc, add(scale(p, -hp), scale(q, hq)));
                face(b, p0, p1, p2, p3, n, k == 2 ? main : side);
            }
        }
    }

    /** A convex outline in the z-y plane (points as {z, y}) pushed out along x from x0 to x1. */
    static void prism(JetMesh.B b, float[][] zy, float x0, float x1, JetMesh.UV map) {
        if (x0 > x1) { float k = x0; x0 = x1; x1 = k; }
        int n = zy.length;
        float cz = 0, cy = 0;
        for (float[] p : zy) { cz += p[0]; cy += p[1]; }
        cz /= n; cy /= n;
        for (int j = 0; j < n; j++) {
            float[] a = zy[j], c = zy[(j + 1) % n];
            b.tri(v(x0, cy, cz), v(x0, a[1], a[0]), v(x0, c[1], c[0]), v(-1, 0, 0), map, 0.5f, 0.5f);
            b.tri(v(x1, cy, cz), v(x1, a[1], a[0]), v(x1, c[1], c[0]), v(1, 0, 0), map, 0.5f, 0.5f);
            float dz = c[0] - a[0], dy = c[1] - a[1];
            float[] nn = norm(v(0, -dz, dy));
            float mz = (a[0] + c[0]) / 2 - cz, my = (a[1] + c[1]) / 2 - cy;
            if (nn[1] * my + nn[2] * mz < 0) nn = scale(nn, -1);
            face(b, v(x0, a[1], a[0]), v(x1, a[1], a[0]), v(x1, c[1], c[0]), v(x0, c[1], c[0]), nn, map);
        }
    }

    /** A grid of tiles on a horizontal plane at y facing ny, each tile carrying a whole copy of the map. */
    static void tilesY(JetMesh.B b, float x0, float x1, int nx, float z0, float z1, int nz, float y, float ny, JetMesh.UV map) {
        for (int i = 0; i < nx; i++)
            for (int k = 0; k < nz; k++) {
                float xa = x0 + (x1 - x0) * i / nx, xb = x0 + (x1 - x0) * (i + 1) / nx;
                float za = z0 + (z1 - z0) * k / nz, zb = z0 + (z1 - z0) * (k + 1) / nz;
                face(b, v(xa, y, zb), v(xb, y, zb), v(xb, y, za), v(xa, y, za), v(0, ny, 0), map);
            }
    }

    /** Tiles on a vertical plane x = const facing nx (z0..z1 by y0..y1). */
    static void tilesX(JetMesh.B b, float x, float nx, float z0, float z1, int nz, float y0, float y1, int ny, JetMesh.UV map) {
        for (int i = 0; i < nz; i++)
            for (int k = 0; k < ny; k++) {
                float za = z0 + (z1 - z0) * i / nz, zb = z0 + (z1 - z0) * (i + 1) / nz;
                float ya = y0 + (y1 - y0) * k / ny, yb = y0 + (y1 - y0) * (k + 1) / ny;
                face(b, v(x, ya, za), v(x, ya, zb), v(x, yb, zb), v(x, yb, za), v(nx, 0, 0), map);
            }
    }

    /** Tiles on a vertical plane z = const facing nz. */
    static void tilesZ(JetMesh.B b, float z, float nz, float x0, float x1, int nx, float y0, float y1, int ny, JetMesh.UV map) {
        for (int i = 0; i < nx; i++)
            for (int k = 0; k < ny; k++) {
                float xa = x0 + (x1 - x0) * i / nx, xb = x0 + (x1 - x0) * (i + 1) / nx;
                float ya = y0 + (y1 - y0) * k / ny, yb = y0 + (y1 - y0) * (k + 1) / ny;
                face(b, v(xa, ya, z), v(xb, ya, z), v(xb, yb, z), v(xa, yb, z), v(0, 0, nz), map);
            }
    }

    /** A closed ring of tubes (a hoop) about the y axis at height y. */
    static void hoopY(JetMesh.B b, float cx, float y, float cz, float r, float tr, int n, JetMesh.UV map) {
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            b.tube(v(cx + r * (float) Math.cos(a0), y, cz + r * (float) Math.sin(a0)),
                    v(cx + r * (float) Math.cos(a1), y, cz + r * (float) Math.sin(a1)), tr, tr, 6, map, false, false);
        }
    }

    /** A ring of tubes in the y-z plane (a port ring on a side window) at x. */
    static void hoopX(JetMesh.B b, float x, float cy, float cz, float r, float tr, int n, JetMesh.UV map) {
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            b.tube(v(x, cy + r * (float) Math.cos(a0), cz + r * (float) Math.sin(a0)),
                    v(x, cy + r * (float) Math.cos(a1), cz + r * (float) Math.sin(a1)), tr, tr, 6, map, false, false);
        }
    }

    /** A flat ring (annulus) facing ny (+1 up or -1 down) at height y. */
    static void annulusY(JetMesh.B b, float cx, float y, float cz, float r0, float r1, int n, float ny, JetMesh.UV map) {
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            face(b, v(cx + r0 * c0, y, cz + r0 * s0), v(cx + r1 * c0, y, cz + r1 * s0), v(cx + r1 * c1, y, cz + r1 * s1),
                    v(cx + r0 * c1, y, cz + r0 * s1), v(0, ny, 0), map);
        }
    }

    static float[][] ringY(float cx, float y, float cz, float r, int n) {
        float[][] p = new float[n][];
        for (int j = 0; j < n; j++) {
            double th = Math.PI * 2 * j / n;
            p[j] = v(cx + r * (float) Math.cos(th), y, cz + r * (float) Math.sin(th));
        }
        return p;
    }

    /** A flat disc facing up (ny = 1) or down at height y. */
    static void discY(JetMesh.B b, float cx, float y, float cz, float r, int n, float ny, JetMesh.UV map) {
        b.cap(ringY(cx, y, cz, r, n), v(0, ny, 0), map);
    }

    /** A disc in the y-z plane at x facing nx. */
    static void discX(JetMesh.B b, float x, float cy, float cz, float r, int n, float nx, JetMesh.UV map) {
        b.cap(JetMesh.ringX(x, v(x, cy, cz), r, n), v(nx, 0, 0), map);
    }

    /** A horizontal cylinder along x (x0 .. x1), radius r, at (cy, cz), with both ends closed. */
    static void cylX(JetMesh.B b, float x0, float x1, float cy, float cz, float r, int segs, JetMesh.UV side, JetMesh.UV ends) {
        b.tube(v(x0, cy, cz), v(x1, cy, cz), r, r, segs, side, false, false);
        float sg = Math.signum(x1 - x0);
        discX(b, x0, cy, cz, r, segs, -sg, ends);
        discX(b, x1, cy, cz, r, segs, sg, ends);
    }

    static void discAt(JetMesh.B b, float[] c, float[] n, float r, JetMesh.UV map) {
        float[] up = Math.abs(n[1]) > 0.9f ? v(1, 0, 0) : v(0, 1, 0);
        float[] u = norm(cross(n, up)), w = cross(u, n);
        float[][] ring = new float[12][];
        for (int j = 0; j < 12; j++) {
            double th = Math.PI * 2 * j / 12;
            ring[j] = add(c, add(scale(u, r * (float) Math.cos(th)), scale(w, r * (float) Math.sin(th))));
        }
        b.cap(ring, n, map);
    }

    static void discAtZ(JetMesh.B b, float x, float y, float z, float r, JetMesh.UV map) { discAt(b, v(x, y, z), v(0, 0, -1), r, map); }

    /** A shell lying along dir from base (brass case, olive projectile with a yellow band, pointed tip). */
    static void shell(JetMesh.B b, float[] base, float[] dir, float r) {
        float[] a = base, m = add(base, scale(dir, r * 4.6f)), t0 = add(base, scale(dir, r * 5.4f)), tip = add(base, scale(dir, r * 7.2f));
        b.tube(a, m, r, r, 10, BRASS, true, false);
        b.tube(m, t0, r * 0.92f, r * 0.85f, 10, TIP, false, false);
        b.tube(t0, tip, r * 0.85f, 0.01f, 10, TIP, false, false);
    }

    // ------------------------------------------------------------------ post-processing of finished parts
    static JetMesh.Part merge(JetMesh.Part... parts) {
        int n = 0;
        for (JetMesh.Part p : parts) n += p.v.length;
        float[] out = new float[n];
        int at = 0;
        for (JetMesh.Part p : parts) { System.arraycopy(p.v, 0, out, at, p.v.length); at += p.v.length; }
        return new JetMesh.Part(out, n / 8, parts[0].coloured);
    }

    /** A copy turned about the x axis by ang (radians) and then moved by (dx, dy, dz). */
    static JetMesh.Part rotX(JetMesh.Part src, double ang, float dx, float dy, float dz) {
        float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
        float[] a = src.v.clone();
        for (int i = 0; i < a.length; i += 8) {
            float y = a[i + 1], z = a[i + 2], ny = a[i + 6], nz = a[i + 7];
            a[i] += dx;
            a[i + 1] = y * c - z * s + dy;
            a[i + 2] = y * s + z * c + dz;
            a[i + 6] = ny * c - nz * s;
            a[i + 7] = ny * s + nz * c;
        }
        return new JetMesh.Part(a, a.length / 8, src.coloured);
    }

    // ================================================================== the lower hull
    static void hull(JetMesh.B b) {
        // the front lower hull between the tracks: belly, glacis, nose; its top is the deck
        prism(b, new float[][]{{-12.4f, 0.75f}, {-0.5f, 0.75f}, {-0.5f, DECK}, {-13.45f, DECK}, {-14.0f, 2.4f}, {-13.9f, 1.6f}}, -4.65f, 4.65f, EXT);
        // the two side blocks beside the bay pit (under the galleries), back to the rear plate
        for (int sd = -1; sd <= 1; sd += 2)
            prism(b, new float[][]{{-0.5f, 0.75f}, {13.4f, 0.75f}, {14.42f, 1.6f}, {14.42f, DECK}, {-0.5f, DECK}}, sd * 2.8f, sd * 4.65f, EXT);
        // the belly under the bay pit, the pit floor (grating tiles) and the pit walls (panels)
        box(b, -2.8f, 0.6f, 2.5f, 2.8f, 0.9f, 14.42f, DOLIVE);
        tilesY(b, -2.8f, 2.8f, 6, 2.5f, 14.4f, 12, BigTank.BAY_Y + 0.003f, 1, GRATE);
        for (int sd = -1; sd <= 1; sd += 2) tilesX(b, sd * 2.797f, -sd, -0.5f, 14.4f, 15, BigTank.BAY_Y, DECK, 2, WALLP);
        // tie-down rails along the pit floor and a hazard line where the ramp starts
        for (int sd = -1; sd <= 1; sd += 2) box(b, sd * 0.95f, BigTank.BAY_Y, 3.0f, sd * 1.1f, BigTank.BAY_Y + 0.06f, 14.0f, STEEL);
        box(b, -2.8f, BigTank.BAY_Y, 14.1f, 2.8f, BigTank.BAY_Y + 0.01f, 14.4f, HAZARD);
        // stairs: 7 steps down from the deck to the pit floor
        for (int i = 0; i < 7; i++) {
            float za = BigTank.STAIR_Z0 + i * 3f / 7f, zb = za + 3f / 7f;
            float top = DECK - (i + 0.5f) * 0.3f;
            box6(b, -2.8f, 0.75f, za, 2.8f, top, zb, new JetMesh.UV[]{WALLP, WALLP, BELLY, GRATE, WALLP, WALLP});
            box(b, -2.8f, top - 0.01f, za - 0.005f, 2.8f, top + 0.012f, za + 0.08f, HAZARD);
        }
        // the sponsons over the tracks (the deck reaches out to the skirts)
        for (int sd = -1; sd <= 1; sd += 2) box(b, sd * 4.65f, 2.75f, -13.6f, sd * 6.97f, DECK, 14.42f, EXT);
        // mudguards over the idlers and sprockets
        for (int sd = -1; sd <= 1; sd += 2) {
            prism(b, new float[][]{{-14.05f, 2.45f}, {-13.6f, 2.75f}, {-13.6f, 2.85f}, {-14.05f, 2.55f}}, sd * 4.65f, sd * 6.97f, EXT);
            prism(b, new float[][]{{14.42f, 2.75f}, {14.9f, 2.55f}, {14.9f, 2.65f}, {14.42f, 2.85f}}, sd * 4.65f, sd * 6.97f, EXT);
        }
        // the rear plate between the ramp and the tracks, tail lights and exhausts
        for (int sd = -1; sd <= 1; sd += 2) {
            box(b, sd * 3.3f, 2.3f, 14.42f, sd * 3.9f, 2.6f, 14.55f, RED);
            box(b, sd * 3.2f, 1.2f, 14.42f, sd * 4.3f, 2.0f, 14.85f, DOLIVE);
            box(b, sd * 3.3f, 1.28f, 14.85f, sd * 4.2f, 1.92f, 14.87f, VENT);
            box(b, sd * 1.4f, 0.65f, 14.42f, sd * 1.9f, 0.95f, 14.8f, STEEL);   // tow hooks under the ramp
        }
        // headlights and guards on the nose; tow hooks
        for (int sd = -1; sd <= 1; sd += 2) {
            box(b, sd * 3.4f, 2.25f, -14.05f, sd * 4.4f, 2.7f, -13.7f, OLIVE);
            box(b, sd * 3.5f, 2.32f, -14.07f, sd * 3.85f, 2.63f, -14.05f, LENSW);
            box(b, sd * 3.95f, 2.32f, -14.07f, sd * 4.3f, 2.63f, -14.05f, LENSW);
            box(b, sd * 3.3f, 2.75f, -14.3f, sd * 4.5f, 2.8f, -14.2f, STEEL);
            box(b, sd * 3.3f, 2.3f, -14.3f, sd * 3.35f, 2.8f, -14.2f, STEEL);
            box(b, sd * 4.45f, 2.3f, -14.3f, sd * 4.5f, 2.8f, -14.2f, STEEL);
            box(b, sd * 1.5f, 1.1f, -13.75f, sd * 2.0f, 1.55f, -13.3f, STEEL);
            b.tube(v(sd * 1.75f, 1.3f, -13.75f), v(sd * 1.75f, 1.3f, -14.15f), 0.11f, 0.11f, 8, BLACK, false, true);
        }
        // spare track links on the glacis (3 rows of 3)
        float[] along = norm(v(0, 1.6f - 0.75f, -12.4f + 13.9f)), out = norm(v(0, 13.9f - 12.4f, 1.6f - 0.75f));
        out = scale(out, -1);
        for (int r = 0; r < 2; r++)
            for (int k = -1; k <= 1; k++) {
                float[] base = add(v(0, 0.75f, -12.4f), scale(along, 0.35f + r * 0.6f));
                float[] c = add(add(base, scale(out, 0.07f)), v(k * 1.25f, 0, 0));
                obox(b, c, v(1, 0, 0), along, out, 0.55f, 0.25f, 0.06f, LINK, STEEL);
            }
        // the side skirts over the upper run of the tracks: armour panels, a rail, bolts, rubber flaps
        for (int sd = -1; sd <= 1; sd += 2) {
            float xs0 = sd * 6.97f, xs1 = sd * 7.07f;
            float[][] pz = {{-12.6f, -9.6f}, {-9.55f, -6.55f}, {-6.5f, -3.5f}, {-3.45f, -0.45f}, {-0.4f, 2.6f}, {2.65f, 5.65f}, {5.7f, 8.7f}, {8.75f, 11.75f}, {11.8f, 13.6f}};
            for (float[] z : pz) box(b, xs0, 1.55f, z[0], xs1, 2.9f, z[1], EXT);
            box(b, sd * 7.0f, 1.35f, -12.6f, sd * 7.05f, 1.55f, 13.6f, RUBBER);
            for (float z = -12.2f; z < 13.4f; z += 0.75f) box(b, sd * 7.07f, 2.72f, z - 0.05f, sd * 7.1f, 2.8f, z + 0.05f, STEEL);
            // return rollers (behind the skirts)
            for (float z : new float[]{-6.5f, 0f, 6.5f}) cylX(b, sd * 4.75f, sd * 6.85f, 2.42f, z, 0.17f, 10, STEEL, DOLIVE);
            // final drive housings and the idler arm, suspension arms to each road wheel
            cylX(b, sd * 4.55f, sd * 4.72f, SPROCKET[1], SPROCKET[0], 0.55f, 12, DOLIVE, DOLIVE);
            cylX(b, sd * 4.55f, sd * 4.72f, IDLER[1], IDLER[0], 0.4f, 10, DOLIVE, DOLIVE);
            for (float z : WHEEL_Z) box(b, sd * 4.55f, WHEEL_Y - 0.1f, z + 0.05f, sd * 4.75f, WHEEL_Y + 0.55f, z + 0.6f, DOLIVE);
        }
    }

    // ================================================================== the crew hall: sill, ribs, roof frame
    static void hall(JetMesh.B b) {
        JetMesh.UV[] sillSide = {WALLP, EXT, FRAME, FRAME, FRAME, FRAME};
        // the armoured sill all round (deck to knee height): outside camo, inside panels
        box6(b, 6.6f, 2.9f, -13.6f, 7.07f, SILL, 14.62f, sillSide);
        box6(b, -7.07f, 2.9f, -13.6f, -6.6f, SILL, 14.62f, new JetMesh.UV[]{EXT, WALLP, FRAME, FRAME, FRAME, FRAME});
        box6(b, -7.07f, 2.9f, -14.08f, 7.07f, SILL, -13.6f, new JetMesh.UV[]{FRAME, FRAME, FRAME, FRAME, EXT, WALLP});
        for (int sd = -1; sd <= 1; sd += 2)
            box6(b, sd * 2.8f, 2.9f, 14.4f, sd * 6.6f, SILL, 14.62f, new JetMesh.UV[]{FRAME, FRAME, FRAME, FRAME, WALLP, EXT});
        // a grab rail along the inside of the sill
        for (int sd = -1; sd <= 1; sd += 2) b.tube(v(sd * 6.5f, SILL - 0.1f, -12.8f), v(sd * 6.5f, SILL - 0.1f, 14.2f), 0.03f, 0.03f, 6, STEEL, true, true);
        // the deck floor: grating tiles (not over the pit and the stairs)
        float y = DECK + 0.004f;
        tilesY(b, -6.6f, 6.6f, 12, -13.6f, -0.5f, 13, y, 1, GRATE);
        for (int sd = -1; sd <= 1; sd += 2) tilesY(b, sd * 2.8f, sd * 6.6f, 4, -0.5f, 14.4f, 15, y, 1, GRATE);
        // hazard stripes on the pit edges and railings along them (posts every 2 blocks, two rails)
        for (int sd = -1; sd <= 1; sd += 2) {
            box(b, sd * 2.8f, DECK - 0.02f, -0.5f, sd * 2.97f, DECK + 0.012f, 14.4f, HAZARD);
            float x = sd * 2.9f;
            for (float z = -0.45f; z < 14.5f; z += 2.12f) b.tube(v(x, DECK, z), v(x, DECK + 1.05f, z), 0.04f, 0.04f, 6, AMBER, false, true);
            b.tube(v(x, DECK + 1.05f, -0.45f), v(x, DECK + 1.05f, 14.39f), 0.035f, 0.035f, 6, AMBER, true, true);
            b.tube(v(x, DECK + 0.55f, -0.45f), v(x, DECK + 0.55f, 14.39f), 0.03f, 0.03f, 6, AMBER, true, true);
        }
        // the frame: corner posts, ribs (side bars up, a beam across the roof), front and back bars
        float top = CEIL;
        for (int sx = -1; sx <= 1; sx += 2) {
            box(b, sx * (GX - 0.07f), SILL, GF - 0.07f, sx * (GX + 0.07f), top, GF + 0.07f, FRAME);
            box(b, sx * (GX - 0.07f), SILL, GR - 0.07f, sx * (GX + 0.07f), top, GR + 0.07f, FRAME);
            for (float z : RIBS) box(b, sx * (GX - BAR), SILL, z - BAR, sx * (GX + BAR), top, z + BAR, FRAME);
        }
        for (float z : RIBS) box(b, -GX - BAR, top, z - BAR, GX + BAR, top + 0.14f, z + BAR, FRAME);
        for (float x : FRONT_BARS) box(b, x - BAR, SILL, GF - BAR, x + BAR, top, GF + BAR, FRAME);
        for (float x : REAR_BARS) box(b, x - BAR, BigTank.BAY_Y, GR - BAR, x + BAR, top, GR + BAR, FRAME);
        // the top edge all round, the spine along the roof (it carries the turret ring) and a beam over the ramp opening
        box(b, -GX - 0.08f, top, GF - 0.08f, GX + 0.08f, top + 0.16f, GF + 0.08f, FRAME);
        box(b, -GX - 0.08f, top, GR - 0.08f, GX + 0.08f, top + 0.16f, GR + 0.08f, FRAME);
        box2(b, GX - 0.08f, top, GF, GX + 0.08f, top + 0.16f, GR, FRAME);
        box(b, -0.15f, top, GF, 0.15f, top + 0.18f, GR, FRAME);
        box(b, -2.85f, BigTank.RAMP_TOP_Y, GR - 0.08f, 2.85f, BigTank.RAMP_TOP_Y + 0.1f, GR + 0.1f, FRAME);
        // the turret ring on the roof (outside, under the turret) and inside under the ceiling
        b.tube(v(0, top, BigTank.TURRET_Z), v(0, top + 0.2f, BigTank.TURRET_Z), 2.85f, 2.85f, 36, DOLIVE, false, false);
        discY(b, 0, top + 0.2f, BigTank.TURRET_Z, 2.85f, 36, 1, DOLIVE);
        discY(b, 0, top - 0.005f, BigTank.TURRET_Z, 2.85f, 36, -1, INTSTEEL);
        annulusY(b, 0f, top - 0.02f, BigTank.TURRET_Z, 2.35f, 2.6f, 36, -1, HAZARD);
        // the machine-gun ports: a ring in the glass at each gun and the pintle post on the deck
        for (double[] p : BigTank.MG_PIVOT) {
            float px = (float) p[0], py = (float) p[1], pz = (float) p[2], sd = Math.signum(px);
            hoopX(b, sd * GX, py + 0.15f, pz, 0.62f, 0.05f, 16, FRAME);
            b.tube(v(px, DECK, pz), v(px, py - 0.06f, pz), 0.07f, 0.06f, 10, STEEL, false, true);
            b.tube(v(px, DECK, pz), v(px, DECK + 0.05f, pz), 0.28f, 0.28f, 12, DOLIVE, false, true);
            box(b, px - 0.1f, py - 0.12f, pz - 0.1f, px + 0.1f, py - 0.04f, pz + 0.1f, DOLIVE);
            // an ammunition can beside the post
            box(b, px - sd * 0.75f - 0.17f, DECK, pz + 0.45f, px - sd * 0.75f + 0.17f, DECK + 0.32f, pz + 0.85f, AMMOBOX);
        }
    }

    /** The clear glass: each wall and the roof as panes between the ribs, a hair outside the frame's middle. */
    static void glass(JetMesh.B g) {
        float t = 0.006f;
        for (int sx = -1; sx <= 1; sx += 2) box(g, sx * (GX - t), SILL, GF, sx * (GX + t), CEIL, GR, GLASS);
        box(g, -GX, SILL, GF - t, GX, CEIL, GF + t, GLASS);
        for (int sx = -1; sx <= 1; sx += 2) box(g, sx * 2.85f, SILL, GR - t, sx * GX, CEIL, GR + t, GLASS);
        box(g, -2.85f, BigTank.RAMP_TOP_Y + 0.1f, GR - t, 2.85f, CEIL, GR + t, GLASS);
        box(g, -GX, CEIL + 0.02f, GF, GX, CEIL + 0.03f, GR, GLASS);
    }

    // ================================================================== the crew deck
    /** A crew seat facing -z: cushion top at hip height (feet + 0.72), a low back, a post. */
    static void seat(JetMesh.B b, float x, float y, float z) {
        float c = y + 0.72f;
        b.tube(v(x, y, z + 0.05f), v(x, c - 0.16f, z + 0.05f), 0.09f, 0.09f, 10, INTSTEEL, false, false);
        box(b, x - 0.3f, y, z - 0.25f, x + 0.3f, y + 0.04f, z + 0.35f, STEEL);
        box(b, x - 0.33f, c - 0.17f, z - 0.33f, x + 0.33f, c - 0.13f, z + 0.33f, STEEL);
        box6(b, x - 0.34f, c - 0.13f, z - 0.34f, x + 0.34f, c, z + 0.32f, new JetMesh.UV[]{SEAT, SEAT, SEAT, SEATBACK, SEAT, SEAT});
        box6(b, x - 0.32f, c, z + 0.2f, x + 0.32f, c + 0.68f, z + 0.33f, new JetMesh.UV[]{SEAT, SEAT, SEAT, SEAT, SEATBACK, SEAT});
        box(b, x - 0.34f, c - 0.1f, z + 0.33f, x + 0.34f, c + 0.7f, z + 0.38f, INTSTEEL);
        box(b, x - 0.22f, c + 0.05f, z + 0.19f, x - 0.16f, c + 0.62f, z + 0.2f, STRAP);
        box(b, x + 0.16f, c + 0.05f, z + 0.19f, x + 0.22f, c + 0.62f, z + 0.2f, STRAP);
    }

    static void deck(JetMesh.B b, JetMesh.B lit) {
        // ---- the driver's station: dashboard with three screens, pedals, lever housings; the co-driver beside him
        float dz0 = -13.3f, dz1 = -12.55f;   // the dashboard stands off the front glass (its band stays clear glass)
        prism(b, new float[][]{{dz0, DECK}, {dz1, DECK}, {dz1, DECK + 0.55f}, {dz1 - 0.35f, DECK + 0.92f}, {dz0, DECK + 0.95f}}, -3.25f, 3.25f, INTSTEEL);
        float[] up = norm(v(0, 0.37f, -0.35f)), nrm = norm(v(0, 0.35f, 0.37f));
        float[][] scr = {{-2.4f, -0.9f}, {-0.65f, 0.65f}, {0.9f, 2.4f}};
        JetMesh.UV[] screenTex = {SCREEN_A, SCREEN_B, SCREEN_C};
        for (int i = 0; i < 3; i++) {
            float cx = (scr[i][0] + scr[i][1]) / 2, hw = (scr[i][1] - scr[i][0]) / 2;
            float[] c = v(cx, DECK + 0.735f, dz1 - 0.175f);
            obox(b, add(c, scale(nrm, 0.01f)), v(1, 0, 0), up, nrm, hw + 0.05f, 0.22f, 0.02f, BLACK, INTSTEEL);
            float[] f = add(c, scale(nrm, 0.032f));
            float[] p0 = add(f, add(v(-hw, 0, 0), scale(up, -0.19f))), p1 = add(f, add(v(hw, 0, 0), scale(up, -0.19f)));
            float[] p2 = add(f, add(v(hw, 0, 0), scale(up, 0.19f))), p3 = add(f, add(v(-hw, 0, 0), scale(up, 0.19f)));
            face(lit, p0, p1, p2, p3, nrm, screenTex[i]);
        }
        for (int i = 0; i < 12; i++) {
            float x = -3.0f + i * 0.55f;
            box(lit, x - 0.05f, DECK + 0.95f, -13.2f, x + 0.05f, DECK + 0.98f, -13.1f, i % 3 == 0 ? RED : i % 3 == 1 ? AMBER : GREEN);
        }
        seat(b, 0, DECK, (float) BigTank.DRIVER_FEET[2]);
        seat(b, (float) BigTank.CODRIVER_FEET[0], DECK, (float) BigTank.CODRIVER_FEET[2]);
        for (int sd = -1; sd <= 1; sd += 2) {
            float x = sd * (float) BigTank.LEVER_X;
            box(b, x - 0.07f, DECK, (float) BigTank.LEVER_Z - 0.14f, x + 0.07f, (float) BigTank.LEVER_Y + 0.03f, (float) BigTank.LEVER_Z + 0.14f, DOLIVE);
            // pedals
            float px = sd * 0.2f;
            obox(b, v(px, DECK + 0.2f, -12.45f), v(1, 0, 0), norm(v(0, 1, 0.5f)), norm(v(0, -0.5f, 1)), 0.08f, 0.13f, 0.02f, MAT, STEEL);
            b.tube(v(px, DECK, -12.6f), v(px, DECK + 0.14f, -12.5f), 0.025f, 0.025f, 6, STEEL, false, false);
        }
        // ---- the commander's raised seat behind the turret basket, with a ladder
        float cz = (float) BigTank.COMMANDER_FEET[2], cy = (float) BigTank.COMMANDER_FEET[1];
        box6(b, -0.65f, DECK, cz - 0.55f, 0.65f, cy, cz + 0.55f, new JetMesh.UV[]{WALLP, WALLP, BELLY, GRATE, WALLP, WALLP});
        seat(b, 0, cy, cz);
        for (int i = 1; i <= 2; i++) box(b, -0.4f, DECK + i * 0.32f - 0.03f, cz + 0.55f, 0.4f, DECK + i * 0.32f, cz + 0.75f, STEEL);
        // ---- the map table and the radio desk
        box(b, 2.3f, DECK + 0.9f, -9.0f, 3.7f, DECK + 0.95f, -7.9f, INTSTEEL);
        for (float[] l : new float[][]{{2.38f, -8.92f}, {3.62f, -8.92f}, {2.38f, -7.98f}, {3.62f, -7.98f}})
            b.tube(v(l[0], DECK, l[1]), v(l[0], DECK + 0.9f, l[1]), 0.04f, 0.04f, 6, STEEL, false, false);
        face(lit, v(2.36f, DECK + 0.955f, -7.96f), v(3.64f, DECK + 0.955f, -7.96f), v(3.64f, DECK + 0.955f, -8.94f), v(2.36f, DECK + 0.955f, -8.94f), v(0, 1, 0), MAP);
        box6(b, 4.4f, DECK, -13.35f, 6.6f, DECK + 0.85f, -12.3f, new JetMesh.UV[]{PANEL, PANEL, INTSTEEL, CONSOLE_TOP, PANEL, PANEL});
        box6(b, 4.7f, DECK + 0.85f, -13.3f, 6.3f, DECK + 1.45f, -12.95f, new JetMesh.UV[]{RADIO, RADIO, RADIO, INTSTEEL, RADIO, RADIO});
        for (int i = 0; i < 4; i++) box(lit, 4.85f + i * 0.35f, DECK + 1.2f, -12.94f, 5.05f + i * 0.35f, DECK + 1.3f, -12.93f, i % 2 == 0 ? GREEN : AMBER);
        b.tube(v(6.1f, DECK + 1.45f, -13.1f), v(6.1f, DECK + 2.6f, -13.1f), 0.02f, 0.015f, 5, BLACK, false, true);
        b.tube(v(4.9f, DECK + 0.9f, -12.6f), v(5.25f, DECK + 1.05f, -12.45f), 0.06f, 0.06f, 8, BLACK, true, true);   // handset
        // ---- the medical corner: bed, cabinet with a red cross, drip stand, first-aid box
        float mx0 = -6.5f, mx1 = -4.8f, mz0 = -12.85f, mz1 = -10.15f;
        box(b, mx0, DECK + 0.45f, mz0, mx1, DECK + 0.52f, mz1, STEEL);
        for (float[] l : new float[][]{{mx0 + 0.08f, mz0 + 0.08f}, {mx1 - 0.08f, mz0 + 0.08f}, {mx0 + 0.08f, mz1 - 0.08f}, {mx1 - 0.08f, mz1 - 0.08f}})
            b.tube(v(l[0], DECK, l[1]), v(l[0], DECK + 0.45f, l[1]), 0.04f, 0.04f, 6, STEEL, false, false);
        box6(b, mx0 + 0.05f, DECK + 0.52f, mz0 + 0.05f, mx1 - 0.05f, DECK + 0.68f, mz1 - 0.05f, new JetMesh.UV[]{MATTRESS, MATTRESS, MATTRESS, MATTRESS, MATTRESS, MATTRESS});
        box(b, mx0 + 0.25f, DECK + 0.68f, mz0 + 0.12f, mx1 - 0.25f, DECK + 0.8f, mz0 + 0.55f, WHITE);
        box(b, mx0 + 0.07f, DECK + 0.68f, mz0 + 1.0f, mx1 - 0.07f, DECK + 0.71f, mz1 - 0.1f, BLANKET);
        box6(b, -6.55f, DECK, -13.35f, -5.15f, DECK + 1.35f, -12.95f, new JetMesh.UV[]{WHITE, WHITE, WHITE, WHITE, WHITE, WHITE});
        face(b, v(-6.35f, DECK + 0.55f, -12.94f), v(-5.35f, DECK + 0.55f, -12.94f), v(-5.35f, DECK + 1.25f, -12.94f), v(-6.35f, DECK + 1.25f, -12.94f), v(0, 0, 1), CROSS);
        b.tube(v(-4.95f, DECK, -10.0f), v(-4.95f, DECK + 1.9f, -10.0f), 0.025f, 0.025f, 6, STEEL, false, true);
        b.tube(v(-4.95f, DECK, -10.0f), v(-4.95f, DECK + 0.03f, -10.0f), 0.25f, 0.25f, 10, STEEL, false, true);
        b.tube(v(-5.15f, DECK + 1.85f, -10.0f), v(-4.75f, DECK + 1.85f, -10.0f), 0.02f, 0.02f, 6, STEEL, true, true);
        box(b, -5.12f, DECK + 1.45f, -10.06f, -4.98f, DECK + 1.82f, -9.94f, BLUE);
        box(b, -6.4f, DECK + 0.52f, -10.1f, -5.9f, DECK + 0.76f, -9.75f, RED);
        // a red cross on the floor of the corner, as a marking
        box(lit, -5.75f, DECK + 0.006f, -11.75f, -5.35f, DECK + 0.009f, -10.95f, RED);
        box(lit, -5.95f, DECK + 0.006f, -11.55f, -5.15f, DECK + 0.009f, -11.15f, RED);
        // ---- the ammunition rack: three shelves of shells (bases out), machine-gun ammunition cans at the bottom
        float rx0 = 5.3f, rx1 = 6.55f, rz0 = -6.65f, rz1 = -4.35f;
        for (float[] l : new float[][]{{rx0, rz0}, {rx1, rz0}, {rx0, rz1}, {rx1, rz1}}) box(b, l[0] - 0.05f, DECK, l[1] - 0.05f, l[0] + 0.05f, DECK + 2.3f, l[1] + 0.05f, INTSTEEL);
        box(b, rx0, DECK + 2.25f, rz0, rx1, DECK + 2.3f, rz1, INTSTEEL);
        for (int sh = 0; sh < 3; sh++) {
            float yy = DECK + 0.75f + sh * 0.55f;
            box(b, rx0, yy - 0.2f, rz0, rx1, yy - 0.16f, rz1, INTSTEEL);
            for (int k = 0; k < 7; k++) shell(b, v(rx0 + 0.02f, yy, rz0 + 0.25f + k * 0.3f), v(1, 0, 0), 0.12f);
            box(b, rx0 - 0.02f, yy + 0.08f, rz0, rx0 + 0.02f, yy + 0.12f, rz1, STRAP);
        }
        for (int k = 0; k < 4; k++) box(b, rx0 + 0.15f, DECK, rz0 + 0.12f + k * 0.55f, rx1 - 0.15f, DECK + 0.4f, rz0 + 0.5f + k * 0.55f, AMMOBOX);
        box(lit, rx0 - 0.01f, DECK + 2.05f, rz0 + 0.4f, rx0 + 0.005f, DECK + 2.18f, rz1 - 0.4f, AMBER);
        // ---- bunks on the left gallery (two tiers), lockers and extinguishers on the right
        float bx0 = -6.55f, bx1 = -5.4f, bz0 = 2.65f, bz1 = 5.75f;
        for (float yy : new float[]{DECK + 0.5f, DECK + 1.6f}) {
            box(b, bx0, yy - 0.06f, bz0, bx1, yy, bz1, STEEL);
            box6(b, bx0 + 0.04f, yy, bz0 + 0.04f, bx1 - 0.04f, yy + 0.14f, bz1 - 0.04f, all(MATTRESS));
            box(b, bx0 + 0.04f, yy + 0.14f, bz0 + 1.0f, bx1 - 0.04f, yy + 0.17f, bz1 - 0.06f, BLANKET);
        }
        for (float[] l : new float[][]{{bx0 + 0.04f, bz0 + 0.04f}, {bx1 - 0.04f, bz0 + 0.04f}, {bx0 + 0.04f, bz1 - 0.04f}, {bx1 - 0.04f, bz1 - 0.04f}})
            b.tube(v(l[0], DECK, l[1]), v(l[0], DECK + 2.0f, l[1]), 0.04f, 0.04f, 6, STEEL, false, true);
        for (float z : new float[]{-9.7f, 9.8f}) {
            b.tube(v(6.3f, DECK + 0.05f, z), v(6.3f, DECK + 0.75f, z), 0.13f, 0.13f, 10, EXTING, true, true);
            b.tube(v(6.3f, DECK + 0.75f, z), v(6.3f, DECK + 0.86f, z - 0.06f), 0.035f, 0.035f, 6, BLACK, false, true);
        }
        // ---- lights: strips under the spine and the beams, full bright, in housings
        for (float z0 = -13.0f; z0 < 14.0f; z0 += 4.0f) {
            float z1 = Math.min(z0 + 2.6f, 14.0f);
            if (z1 > BigTank.TURRET_Z - 3.0f && z0 < BigTank.TURRET_Z + 3.0f) continue;
            box(b, -0.16f, CEIL - 0.1f, z0, 0.16f, CEIL, z1, INTSTEEL);
            box6(lit, -0.12f, CEIL - 0.12f, z0 + 0.05f, 0.12f, CEIL - 0.1f, z1 - 0.05f, all(LIGHT));
        }
        for (int sd = -1; sd <= 1; sd += 2) {
            box(lit, sd * 2.2f - 0.5f, CEIL - 0.06f, BigTank.TURRET_Z - 0.1f, sd * 2.2f + 0.5f, CEIL - 0.03f, BigTank.TURRET_Z + 0.1f, LIGHT);
        }
        // the bay: red work lamps on the railings' ends
        for (int sd = -1; sd <= 1; sd += 2) box(lit, sd * 2.9f - 0.07f, DECK + 1.08f, 14.25f, sd * 2.9f + 0.07f, DECK + 1.2f, 14.39f, RED);
    }

    // ================================================================== the turret basket (inside, turns with the turret)
    static void basket(JetMesh.B b) {
        float tz = BigTank.TURRET_Z;
        // floor plate and its rail, the trunk up to the turret, bands on it
        discY(b, 0, DECK + 0.06f, tz, 1.75f, 32, 1, GRATE);
        b.tube(v(0, DECK, tz), v(0, DECK + 0.06f, tz), 1.75f, 1.75f, 32, STEEL, false, false);
        hoopY(b, 0, DECK + 1.0f, tz, 1.78f, 0.035f, 24, AMBER);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * 2 * k / 8 + 0.2;
            if (k == 2 || k == 6) continue;   // gaps to step in
            b.tube(v(1.78f * (float) Math.cos(a), DECK + 0.06f, tz + 1.78f * (float) Math.sin(a)),
                    v(1.78f * (float) Math.cos(a), DECK + 1.0f, tz + 1.78f * (float) Math.sin(a)), 0.03f, 0.03f, 6, AMBER, false, false);
        }
        b.tube(v(0, DECK + 0.06f, tz), v(0, CEIL, tz), 0.5f, 0.5f, 20, INTSTEEL, false, false);
        for (float yy : new float[]{DECK + 0.5f, DECK + 2.6f, DECK + 4.4f}) b.tube(v(0, yy, tz), v(0, yy + 0.08f, tz), 0.53f, 0.53f, 20, STEEL, true, true);
        // the breech (where the loader puts the shell) on the trunk, a hoist chute up into the turret
        double[] br = BigTank.BREECH_REL;
        float bx = (float) br[0], by = (float) br[1], bz = tz + (float) br[2];
        box6(b, bx - 0.25f, by - 0.32f, bz - 0.35f, bx + 0.35f, by + 0.32f, bz + 0.35f, new JetMesh.UV[]{DOLIVE, DOLIVE, DOLIVE, DOLIVE, DOLIVE, DOLIVE});
        discAt(b, v(bx + 0.351f, by, bz), v(1, 0, 0), 0.2f, BORE);
        hoopX(b, bx + 0.36f, by, bz, 0.22f, 0.03f, 12, BRASS);
        b.tube(v(bx + 0.36f, by + 0.25f, bz + 0.3f), v(bx + 0.55f, by + 0.25f, bz + 0.3f), 0.03f, 0.03f, 6, KNOB, false, true);
        box(b, bx - 0.15f, by + 0.32f, bz - 0.2f, bx + 0.2f, CEIL, bz + 0.2f, STEEL);
        // the gunner's seat, his sight (an eyepiece on an arm) and the wheels' housings (the wheels are a separate part)
        float gx = (float) BigTank.GUNNER_REL[0], gz = tz + (float) BigTank.GUNNER_REL[2];
        seat(b, gx, DECK + 0.06f, gz);
        box(b, gx - 0.12f, DECK + 1.45f, gz - 0.85f, gx + 0.12f, DECK + 1.75f, gz - 0.55f, OLIVE);
        b.tube(v(gx, DECK + 1.62f, gz - 0.55f), v(gx, DECK + 1.62f, gz - 0.45f), 0.05f, 0.04f, 10, BLACK, false, true);
        box(b, gx - 0.05f, DECK + 1.75f, gz - 0.75f, gx + 0.05f, CEIL - 0.6f, gz - 0.65f, STEEL);
        b.tube(v(gx, CEIL - 0.6f, gz - 0.7f), v(-0.45f, CEIL - 0.6f, tz), 0.05f, 0.05f, 6, STEEL, false, false);
        for (float[] w : HANDWHEELS) {
            b.tube(v(w[0], w[1], tz + w[2] - 0.12f), v(w[0], w[1], tz + w[2] - 0.32f), 0.05f, 0.05f, 8, STEEL, false, true);
            box(b, w[0] - 0.08f, w[1] - 0.6f, tz + w[2] - 0.45f, w[0] + 0.08f, w[1] - 0.05f, tz + w[2] - 0.3f, DOLIVE);
        }
        // the loader's ready rack on the rail: six shells standing nose up
        float lx = (float) BigTank.LOADER_REL[0], lz = tz + (float) BigTank.LOADER_REL[2];
        float rx = lx + 0.3f, rz = lz + 0.75f;
        box(b, rx - 0.3f, DECK + 0.06f, rz - 0.2f, rx + 0.3f, DECK + 0.12f, rz + 0.2f, STEEL);
        box(b, rx - 0.3f, DECK + 0.65f, rz - 0.2f, rx + 0.3f, DECK + 0.7f, rz + 0.2f, STEEL);
        for (int i = 0; i < 3; i++)
            for (int k = 0; k < 2; k++) shell(b, v(rx - 0.2f + i * 0.2f, DECK + 0.12f, rz - 0.09f + k * 0.18f), v(0, 1, 0), 0.08f);
    }

    /** One hand wheel at the origin, its axis along z (the renderer turns it): rim, spokes, a crank handle. */
    static void handwheel(JetMesh.B b) {
        float r = HANDWHEEL_R;
        for (int i = 0; i < 16; i++) {
            double a0 = Math.PI * 2 * i / 16, a1 = Math.PI * 2 * (i + 1) / 16;
            b.tube(v(r * (float) Math.cos(a0), r * (float) Math.sin(a0), 0), v(r * (float) Math.cos(a1), r * (float) Math.sin(a1), 0), 0.025f, 0.025f, 6, STEEL, false, false);
        }
        for (int k = 0; k < 3; k++) {
            double a = Math.PI * 2 * k / 3;
            b.tube(v(0, 0, 0), v(r * (float) Math.cos(a), r * (float) Math.sin(a), 0), 0.015f, 0.015f, 5, STEEL, false, false);
        }
        b.tube(v(0, 0, -0.02f), v(0, 0, 0.05f), 0.045f, 0.045f, 8, DOLIVE, true, true);
        b.tube(v(r, 0, 0), v(r, 0, 0.14f), 0.025f, 0.025f, 6, KNOB, false, true);
    }

    /** One steering lever at the origin, pointing up (the renderer tilts it): rod, grip, a brake catch. */
    static void lever(JetMesh.B b) {
        float len = (float) BigTank.LEVER_LEN;
        b.tube(v(0, 0, 0), v(0, len - 0.14f, 0), 0.028f, 0.028f, 8, STEEL, true, false);
        b.tube(v(0, len - 0.16f, 0), v(0, len, 0), 0.05f, 0.05f, 10, KNOB, false, true);
        box(b, -0.02f, len - 0.3f, 0.02f, 0.02f, len - 0.2f, 0.07f, RED);
        b.tube(v(-0.06f, 0, 0), v(0.06f, 0, 0), 0.05f, 0.05f, 10, DOLIVE, true, true);
    }

    // ================================================================== the ramp (built closed, standing up; the renderer swings it)
    static void ramp(JetMesh.B b) {
        float z0 = BigTank.HINGE_Z, z1 = z0 + 0.24f, y0 = BigTank.BAY_Y, y1 = BigTank.RAMP_TOP_Y, x = 2.78f;
        // inside face (the walking surface when down): grating tiles; outside: armour; edges
        box6(b, -x, y0, z0, x, y1, z1, new JetMesh.UV[]{FRAME, FRAME, FRAME, FRAME, BELLY, EXT});
        tilesZ(b, z0 - 0.004f, -1, -x, x, 6, y0, y1, 4, GRATE);
        // anti-slip cleats across the walking surface, hazard edges, hinge knuckles, outer ribs
        for (int i = 1; i < 9; i++) {
            float yy = y0 + i * (y1 - y0) / 9f;
            box(b, -x + 0.15f, yy - 0.03f, z0 - 0.05f, x - 0.15f, yy + 0.03f, z0, STEEL);
        }
        box2(b, x - 0.15f, y0, z0 - 0.01f, x, y1, z0, HAZARD);
        for (float k : new float[]{-2.3f, -0.8f, 0.8f, 2.3f}) cylX(b, k - 0.35f, k + 0.35f, y0, z0 + 0.12f, 0.14f, 10, STEEL, STEEL);
        for (float k : new float[]{-1.6f, 0f, 1.6f}) box(b, k - 0.08f, y0 + 0.2f, z1, k + 0.08f, y1 - 0.2f, z1 + 0.08f, EXT);
        box(b, -x + 0.1f, y1 - 0.12f, z1, x - 0.1f, y1, z1 + 0.06f, STEEL);
    }

    // ================================================================== turret, gun, pods (on the roof)
    static float[][] ring(float[][] xz, float y) {
        float[][] r = new float[xz.length][];
        for (int i = 0; i < xz.length; i++) r[i] = v(xz[i][0], y, BigTank.TURRET_Z + xz[i][1]);
        return r;
    }

    static void turret(JetMesh.B b) {
        float tz = BigTank.TURRET_Z;
        float y0 = CEIL + 0.2f, y1 = 9.35f, y2 = 9.95f;
        float[][] lo = {{-1.3f, -3.3f}, {1.3f, -3.3f}, {2.55f, -2.2f}, {2.6f, 2.0f}, {2.0f, 3.3f}, {-2.0f, 3.3f}, {-2.6f, 2.0f}, {-2.55f, -2.2f}};
        float[][] mid = {{-1.4f, -3.6f}, {1.4f, -3.6f}, {2.75f, -2.4f}, {2.8f, 2.1f}, {2.15f, 3.5f}, {-2.15f, 3.5f}, {-2.8f, 2.1f}, {-2.75f, -2.4f}};
        float[][] hi = {{-1.15f, -3.15f}, {1.15f, -3.15f}, {2.4f, -2.15f}, {2.5f, 1.85f}, {1.9f, 3.15f}, {-1.9f, 3.15f}, {-2.5f, 1.85f}, {-2.4f, -2.15f}};
        float[][][] rings = {ring(lo, y0), ring(mid, y1), ring(hi, y2)};
        b.loft(rings, true, EXT, false, false);
        b.cap(rings[2], v(0, 1, 0), EXT);
        b.cap(rings[0], v(0, -1, 0), EXT);
        // cupola with vision blocks and its hatch, a machine gun on top
        float cx = -1.2f, cz = tz + 1.5f;
        b.tube(v(cx, y2 - 0.03f, cz), v(cx, y2 + 0.36f, cz), 0.63f, 0.57f, 16, OLIVE, false, false);
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6 + 0.3;
            float[] out = v((float) Math.cos(a), 0, (float) Math.sin(a));
            float[] c = add(v(cx, y2 + 0.18f, cz), scale(out, 0.6f));
            obox(b, c, v(0, 1, 0), norm(cross(v(0, 1, 0), out)), out, 0.09f, 0.12f, 0.04f, LENS, BLACK);
        }
        b.tube(v(cx, y2 + 0.36f, cz), v(cx, y2 + 0.45f, cz), 0.55f, 0.5f, 16, EXT, false, true);
        box(b, cx - 0.15f, y2 + 0.45f, cz - 0.75f, cx + 0.18f, y2 + 0.72f, cz - 0.22f, DOLIVE);
        b.tube(v(cx + 0.01f, y2 + 0.63f, cz - 0.75f), v(cx + 0.01f, y2 + 0.63f, cz - 1.9f), 0.045f, 0.045f, 8, BLACK, false, true);
        box(b, cx + 0.18f, y2 + 0.48f, cz - 0.6f, cx + 0.42f, y2 + 0.66f, cz - 0.3f, OLIVE);
        // loader's hatch, sight box, smoke dischargers
        b.tube(v(1.1f, y2 - 0.01f, tz + 1.3f), v(1.1f, y2 + 0.08f, tz + 1.3f), 0.5f, 0.48f, 16, EXT, false, true);
        b.tube(v(0.8f, y2 + 0.1f, tz + 1.3f), v(1.4f, y2 + 0.1f, tz + 1.3f), 0.035f, 0.035f, 6, STEEL, true, true);
        box(b, 0.95f, y2 - 0.03f, tz - 2.6f, 1.7f, y2 + 0.45f, tz - 1.8f, OLIVE);
        box(b, 1.02f, y2 + 0.07f, tz - 2.63f, 1.63f, y2 + 0.37f, tz - 2.6f, LENS);
        for (int sd = -1; sd <= 1; sd += 2)
            for (int k = 0; k < 3; k++) {
                float[] a = v(sd * (2.0f + k * 0.18f), 9.5f + k * 0.06f, tz - 2.6f + k * 0.18f);
                float[] dir = norm(v(sd * 0.45f, 0.5f, -0.75f));
                b.tube(a, add(a, scale(dir, 0.55f)), 0.09f, 0.09f, 8, DOLIVE, true, false);
                discAt(b, add(a, scale(dir, 0.551f)), dir, 0.07f, BORE);
            }
        // stowage basket on the turret back, jerrycans and a bedroll; the aerial
        float bz0 = tz + 3.3f, bz1 = tz + 4.2f;
        box(b, -1.7f, 9.1f, bz0, 1.7f, 9.16f, bz1, STEEL);
        for (float x : new float[]{-1.7f, -0.57f, 0.57f, 1.7f}) box(b, x - 0.035f, 9.1f, bz1 - 0.07f, x + 0.035f, 9.7f, bz1, STEEL);
        box(b, -1.72f, 9.66f, bz1 - 0.07f, 1.72f, 9.72f, bz1, STEEL);
        box2(b, 1.66f, 9.1f, bz0, 1.72f, 9.72f, bz1, STEEL);
        box(b, -1.45f, 9.16f, bz0 + 0.08f, -0.7f, 9.66f, bz1 - 0.12f, JERRY);
        box(b, -0.55f, 9.16f, bz0 + 0.08f, 0.2f, 9.66f, bz1 - 0.12f, JERRY);
        cylX(b, 0.35f, 1.55f, 9.42f, (bz0 + bz1) / 2, 0.25f, 10, TARP, TARP);
        b.tube(v(1.6f, 9.85f, tz + 2.4f), v(1.6f, 10.2f, tz + 2.4f), 0.1f, 0.09f, 8, BLACK, false, true);
        b.tube(v(1.6f, 10.2f, tz + 2.4f), v(1.85f, 13.2f, tz + 3.1f), 0.03f, 0.015f, 5, BLACK, false, true);
        for (int sd = -1; sd <= 1; sd += 2) pod(b, sd);
    }

    static void pod(JetMesh.B b, int sd) {
        float px = sd * BigTank.POD_X, py = BigTank.POD_Y, pz = BigTank.POD_Z;
        float x0 = px - 0.54f, x1 = px + 0.54f, y0 = py - 0.51f, y1 = py + 0.51f, z0 = pz - 1.35f, z1 = pz + 1.35f;
        box6(b, x0, y0, z0, x1, y1, z1, new JetMesh.UV[]{EXT, EXT, EXT, EXT, DOLIVE, EXT});
        box(b, x0 - 0.03f, y0 - 0.03f, z0 + 0.38f, x1 + 0.03f, y1 + 0.03f, z0 + 0.5f, DOLIVE);
        box(b, x0 - 0.03f, y0 - 0.03f, z1 - 0.5f, x1 + 0.03f, y1 + 0.03f, z1 - 0.38f, DOLIVE);
        float ax0 = sd * 2.6f, ax1 = sd < 0 ? x1 : x0;
        box(b, ax0, py - 0.22f, pz - 0.6f, ax1, py + 0.22f, pz + 0.6f, STEEL);
        for (int iy = 0; iy < 2; iy++)
            for (int ix = 0; ix < 2; ix++) {
                float tx = px + (ix == 0 ? -0.26f : 0.26f), ty = py + (iy == 0 ? -0.25f : 0.25f);
                b.tube(v(tx, ty, z0 + 0.03f), v(tx, ty, z0 - 0.06f), 0.22f, 0.22f, 12, STEEL, false, false);
                discAtZ(b, tx, ty, z0 - 0.007f, 0.19f, BORE);
                b.tube(v(tx, ty, z0 - 0.015f), v(tx, ty, z0 - 0.26f), 0.15f, 0.0f, 10, TIP, false, false);
            }
    }

    /** The gun cradle (pitches with the barrel but does not recoil): mantlet and coaxial gun. */
    static void mantlet(JetMesh.B b) {
        float y = BigTank.TRUNNION_Y, z = BigTank.TRUNNION_Z;
        box(b, -1.05f, y - 0.46f, z - 0.7f, 1.05f, y + 0.46f, z + 0.25f, EXT);
        box(b, -0.8f, y - 0.34f, z - 0.95f, 0.8f, y + 0.34f, z - 0.7f, EXT);
        b.tube(v(0, y, z - 0.95f), v(0, y, z - 1.25f), 0.5f, 0.42f, 16, DOLIVE, false, false);
        b.tube(v(0.62f, y - 0.16f, z - 0.95f), v(0.62f, y - 0.16f, z - 2.0f), 0.06f, 0.06f, 8, BLACK, false, true);
        b.tube(v(0.62f, y - 0.16f, z - 0.95f), v(0.62f, y - 0.16f, z - 1.25f), 0.12f, 0.12f, 8, DOLIVE, false, true);
        for (int sd = -1; sd <= 1; sd += 2) cylX(b, sd * 1.05f, sd * 1.18f, y, z - 0.15f, 0.26f, 10, STEEL, STEEL);
    }

    /** The barrel (pitches and recoils): 11.5 blocks, thermal sleeve clamps, fume extractor, muzzle brake. */
    static void barrel(JetMesh.B b) {
        float y = BigTank.TRUNNION_Y, z0 = BigTank.TRUNNION_Z - 1.2f, tip = BigTank.BARREL_END_Z;
        float brake = tip + 1.05f;
        float f0 = z0 - 4.0f, f1 = f0 - 1.9f;
        b.tube(v(0, y, z0), v(0, y, f0), 0.34f, 0.32f, 18, BARREL, false, false);
        b.tube(v(0, y, f0), v(0, y, f0 - 0.25f), 0.32f, 0.44f, 18, BARREL, false, false);
        b.tube(v(0, y, f0 - 0.25f), v(0, y, f1), 0.44f, 0.44f, 18, BARREL, false, false);
        b.tube(v(0, y, f1), v(0, y, f1 - 0.25f), 0.44f, 0.3f, 18, BARREL, false, false);
        b.tube(v(0, y, f1 - 0.25f), v(0, y, brake), 0.3f, 0.28f, 18, BARREL, false, false);
        for (float zc : new float[]{z0 - 1.5f, z0 - 3.0f, f1 - 1.6f, f1 - 3.2f})
            b.tube(v(0, y, zc + 0.06f), v(0, y, zc - 0.06f), 0.37f, 0.37f, 18, STEEL, true, true);
        box(b, -0.43f, y - 0.37f, tip, 0.43f, y + 0.37f, brake, MUZZLEP);
        for (int sd = -1; sd <= 1; sd += 2)
            for (float zc : new float[]{tip + 0.28f, tip + 0.7f})
                box(b, sd * 0.42f, y - 0.24f, zc - 0.13f, sd * 0.45f, y + 0.24f, zc + 0.13f, BLACK);
        discAtZ(b, 0, y, tip - 0.004f, 0.24f, BORE);
    }

    // ================================================================== running gear
    static final double TWO_PI = Math.PI * 2;
    /** The two discs of each wheel (x ranges outward of the track centre) and the hub between them. */
    static final float[][] DISCS = {{TRACK_C - 0.95f, TRACK_C - 0.25f}, {TRACK_C + 0.25f, TRACK_C + 0.95f}};

    static void roadWheel(JetMesh.B b, int side) {
        JetMesh.UV face = disc(0, 0, WHEEL_R, 736, 64, 864, 192);
        for (float[] d : DISCS) {
            float xa = side * d[0], xb = side * d[1];
            b.tube(v(xa, 0, 0), v(xb, 0, 0), WHEEL_R, WHEEL_R, 22, RUBBER, false, false);
            discX(b, xa, 0, 0, WHEEL_R, 22, -side, face);
            discX(b, xb, 0, 0, WHEEL_R, 22, side, face);
        }
        b.tube(v(side * DISCS[0][1], 0, 0), v(side * DISCS[1][0], 0, 0), 0.2f, 0.2f, 10, STEEL, false, false);
        b.tube(v(side * DISCS[1][1], 0, 0), v(side * (DISCS[1][1] + 0.12f), 0, 0), 0.22f, 0.17f, 10, STEEL, false, true);
    }

    static void idler(JetMesh.B b, int side) {
        float r = IDLER[2] - 0.01f;
        JetMesh.UV face = disc(0, 0, r, 864, 64, 992, 192);
        for (float[] d : DISCS) {
            float xa = side * d[0], xb = side * d[1];
            b.tube(v(xa, 0, 0), v(xb, 0, 0), r, r, 22, STEEL, false, false);
            discX(b, xa, 0, 0, r, 22, -side, face);
            discX(b, xb, 0, 0, r, 22, side, face);
        }
        b.tube(v(side * DISCS[0][1], 0, 0), v(side * DISCS[1][0], 0, 0), 0.3f, 0.3f, 10, STEEL, false, false);
        b.tube(v(side * DISCS[1][1], 0, 0), v(side * (DISCS[1][1] + 0.13f), 0, 0), 0.3f, 0.24f, 10, DOLIVE, false, true);
    }

    static final int SPROCKET_TEETH = 13;

    static void sprocket(JetMesh.B b, int side) {
        float r = SPROCKET[2] - 0.06f;
        JetMesh.UV face = disc(0, 0, r, 736, 192, 864, 320);
        for (float[] d : new float[][]{{DISCS[0][0], DISCS[0][0] + 0.4f}, {DISCS[1][1] - 0.4f, DISCS[1][1]}}) {
            float xa = side * d[0], xb = side * d[1];
            b.tube(v(xa, 0, 0), v(xb, 0, 0), r, r, 26, STEEL, false, false);
            discX(b, xa, 0, 0, r, 26, -side, face);
            discX(b, xb, 0, 0, r, 26, side, face);
            for (int k = 0; k < SPROCKET_TEETH; k++) {
                double a = TWO_PI * k / SPROCKET_TEETH;
                float[] rad = v(0, (float) Math.cos(a), (float) Math.sin(a)), tan = v(0, -(float) Math.sin(a), (float) Math.cos(a));
                obox(b, add(v(side * (d[0] + d[1]) / 2, 0, 0), scale(rad, r + 0.08f)), v(1, 0, 0), tan, rad,
                        (d[1] - d[0]) / 2, 0.1f, 0.1f, STEEL, STEEL);
            }
        }
        b.tube(v(side * (DISCS[0][0] + 0.4f), 0, 0), v(side * (DISCS[1][1] - 0.4f), 0, 0), 0.65f, 0.65f, 18, DOLIVE, false, false);
        b.tube(v(side * DISCS[1][1], 0, 0), v(side * (DISCS[1][1] + 0.14f), 0, 0), 0.5f, 0.42f, 16, DOLIVE, false, true);
    }

    /** The belt's centre line: the convex hull round the idler, the sprocket and the bottom of the road wheels. */
    static float[][] beltPath() {
        List<float[]> pts = new ArrayList<>();
        float[][] circles = {{IDLER[0], IDLER[1], IDLER[2] + LINK_T / 2}, {SPROCKET[0], SPROCKET[1], SPROCKET[2] + LINK_T / 2},
                {WHEEL_Z[0], WHEEL_Y, WHEEL_R + LINK_T / 2}, {WHEEL_Z[WHEEL_Z.length - 1], WHEEL_Y, WHEEL_R + LINK_T / 2}};
        for (float[] c : circles)
            for (int i = 0; i < 720; i++) {
                double a = TWO_PI * i / 720;
                pts.add(new float[]{c[0] + c[2] * (float) Math.cos(a), c[1] + c[2] * (float) Math.sin(a)});
            }
        pts.sort((p, q) -> p[0] != q[0] ? Float.compare(p[0], q[0]) : Float.compare(p[1], q[1]));
        List<float[]> h = new ArrayList<>();
        for (float[] p : pts) {
            while (h.size() >= 2 && crossZY(h.get(h.size() - 2), h.get(h.size() - 1), p) <= 0) h.remove(h.size() - 1);
            h.add(p);
        }
        int lower = h.size() + 1;
        for (int i = pts.size() - 2; i >= 0; i--) {
            float[] p = pts.get(i);
            while (h.size() >= lower && crossZY(h.get(h.size() - 2), h.get(h.size() - 1), p) <= 0) h.remove(h.size() - 1);
            h.add(p);
        }
        h.remove(h.size() - 1);
        return h.toArray(new float[0][]);
    }

    static float crossZY(float[] o, float[] a, float[] b) {
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    }

    static final float[][] BELT = beltPath();
    static final float[] BELT_S;
    static final float BELT_LEN;
    public static final int LINKS;
    public static final float LINK_PITCH;

    static {
        BELT_S = new float[BELT.length + 1];
        float s = 0;
        for (int i = 0; i < BELT.length; i++) {
            BELT_S[i] = s;
            float[] a = BELT[i], c = BELT[(i + 1) % BELT.length];
            s += (float) Math.hypot(c[0] - a[0], c[1] - a[1]);
        }
        BELT_S[BELT.length] = s;
        BELT_LEN = s;
        LINKS = Math.round(s / 0.55f);
        LINK_PITCH = s / LINKS;
    }

    /** Point {z, y} on the belt at arc length s (wraps). */
    static float[] beltAt(float s) {
        s = ((s % BELT_LEN) + BELT_LEN) % BELT_LEN;
        int lo = 0, hi = BELT.length;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (BELT_S[mid] <= s) lo = mid; else hi = mid;
        }
        float[] a = BELT[lo], c = BELT[(lo + 1) % BELT.length];
        float seg = BELT_S[lo + 1] - BELT_S[lo];
        float k = seg < 1e-6f ? 0 : (s - BELT_S[lo]) / seg;
        return new float[]{a[0] + (c[0] - a[0]) * k, a[1] + (c[1] - a[1]) * k};
    }

    /** One phase of one track: every link with its grouser, guide horn and end connectors. */
    static void tread(JetMesh.B b, int side, int frame) {
        float off = LINK_PITCH * frame / FRAMES;
        float xc = side * TRACK_C;
        for (int i = 0; i < LINKS; i++) {
            float s = i * LINK_PITCH + off;
            float[] p = beltAt(s), pa = beltAt(s - 0.15f), pb = beltAt(s + 0.15f);
            float[] t = norm(v(0, pb[1] - pa[1], pb[0] - pa[0]));
            float[] n = v(0, -t[2], t[1]);
            float[] c = v(xc, p[1], p[0]);
            float[] X = v(1, 0, 0);
            obox(b, c, X, t, n, LINK_HALF_X, LINK_PITCH / 2 - 0.035f, LINK_T / 2, LINK, STEEL);
            obox(b, add(c, scale(n, LINK_T / 2 + 0.035f)), X, t, n, LINK_HALF_X - 0.08f, 0.075f, 0.035f, STEEL, STEEL);
            obox(b, add(c, scale(n, -(LINK_T / 2 + 0.09f))), X, t, n, 0.09f, 0.12f, 0.09f, STEEL, STEEL);
            float[] j = beltAt(s + LINK_PITCH / 2);
            float[] jc = v(0, j[1], j[0]);
            for (float ex : new float[]{side * (TRACK_C - LINK_HALF_X - 0.03f), side * (TRACK_C + LINK_HALF_X + 0.03f)})
                obox(b, add(jc, v(ex, 0, 0)), X, t, n, 0.05f, 0.08f, 0.07f, BLACK, BLACK);
        }
    }

    static JetMesh.Part wheels(int side, int frame, JetMesh.Part road, JetMesh.Part idl, JetMesh.Part spr) {
        double k = (double) frame / FRAMES;
        double aRoad = -k * TWO_PI / 8, aIdler = -k * TWO_PI / 10, aSpr = -k * TWO_PI / SPROCKET_TEETH;
        List<JetMesh.Part> ps = new ArrayList<>();
        for (float z : WHEEL_Z) ps.add(rotX(road, aRoad, 0, WHEEL_Y, z));
        ps.add(rotX(idl, aIdler, 0, IDLER[1], IDLER[0]));
        ps.add(rotX(spr, aSpr, 0, SPROCKET[1], SPROCKET[0]));
        return merge(ps.toArray(new JetMesh.Part[0]));
    }

    // ================================================================== the parts
    public static final JetMesh.Part HULL, LIT, GLASS_PART, TURRET, MANTLET, BARREL_PART, BASKET, HANDWHEEL, LEVER, RAMP;
    public static final JetMesh.Part[] TREAD_R = new JetMesh.Part[FRAMES], TREAD_L = new JetMesh.Part[FRAMES],
            WHEELS_R = new JetMesh.Part[FRAMES], WHEELS_L = new JetMesh.Part[FRAMES];

    static {
        JetMesh.B h = new JetMesh.B(false), lit = new JetMesh.B(false);
        hull(h);
        hall(h);
        deck(h, lit);
        HULL = h.done();
        LIT = lit.done();
        JetMesh.B g = new JetMesh.B(false);
        glass(g);
        GLASS_PART = g.done();
        JetMesh.B tu = new JetMesh.B(false);
        turret(tu);
        TURRET = tu.done();
        JetMesh.B m = new JetMesh.B(false);
        mantlet(m);
        MANTLET = m.done();
        JetMesh.B br = new JetMesh.B(false);
        barrel(br);
        BARREL_PART = br.done();
        JetMesh.B bk = new JetMesh.B(false);
        basket(bk);
        BASKET = bk.done();
        JetMesh.B hw = new JetMesh.B(false);
        handwheel(hw);
        HANDWHEEL = hw.done();
        JetMesh.B lv = new JetMesh.B(false);
        lever(lv);
        LEVER = lv.done();
        JetMesh.B rp = new JetMesh.B(false);
        ramp(rp);
        RAMP = rp.done();
        for (int side = -1; side <= 1; side += 2) {
            JetMesh.B rw = new JetMesh.B(false), id = new JetMesh.B(false), sp = new JetMesh.B(false);
            roadWheel(rw, side);
            idler(id, side);
            sprocket(sp, side);
            JetMesh.Part road = rw.done(), idl = id.done(), spr = sp.done();
            for (int f = 0; f < FRAMES; f++) {
                JetMesh.B tb = new JetMesh.B(false);
                tread(tb, side, f);
                (side > 0 ? TREAD_R : TREAD_L)[f] = tb.done();
                (side > 0 ? WHEELS_R : WHEELS_L)[f] = wheels(side, f, road, idl, spr);
            }
        }
    }

    /** Triangles drawn for one big tank in one frame (for the report and the perf log). */
    public static int triangles() {
        return HULL.triangles() + LIT.triangles() + GLASS_PART.triangles() + TURRET.triangles() + MANTLET.triangles()
                + BARREL_PART.triangles() + BASKET.triangles() + 2 * HANDWHEEL.triangles() + 2 * LEVER.triangles() + RAMP.triangles()
                + TREAD_R[0].triangles() + TREAD_L[0].triangles() + WHEELS_R[0].triangles() + WHEELS_L[0].triangles();
    }
}
