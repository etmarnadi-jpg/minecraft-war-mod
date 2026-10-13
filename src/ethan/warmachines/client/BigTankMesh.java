package ethan.warmachines.client;

import ethan.warmachines.entity.BigTank;

import java.util.ArrayList;
import java.util.List;

import static ethan.warmachines.client.JetMesh.add;
import static ethan.warmachines.client.JetMesh.cross;
import static ethan.warmachines.client.JetMesh.dot;
import static ethan.warmachines.client.JetMesh.norm;
import static ethan.warmachines.client.JetMesh.scale;
import static ethan.warmachines.client.JetMesh.sub;

/**
 * The big tank's mesh (war phase 4, SPEC-04), built ONCE into float arrays (JetMesh.Part) and only transformed and
 * submitted each frame by BigTankRenderer.
 *
 * Mesh space (blocks): +x right, +y up, -z front, 0 = the ground under the middle. Hull 12 long (z -6.3..6.15), 6 wide
 * with the side skirts, tracks 13.3 long, deck at 2.6; a cabin 4.6 wide x 2 high x 6 long on the deck (roof 4.6) with
 * sides that lean in and a raked front; a low faceted turret on the cabin roof (top 5.3) with a 9-block barrel, muzzle
 * brake, fume extractor, coaxial gun, two 2 x 2 rocket pods, smoke dischargers, cupola, hatches, stowage basket, aerial.
 *
 * The cabin is a real room built from 0.2 thick wall slabs: grated floor, ceiling with light strips (drawn full
 * bright), panel walls, a dashboard with three screens, side consoles, radio, periscope, steering levers, five seats
 * where BigTank.SEATS puts the riders, an ammunition rack with shells, pipes, the turret ring and the hatch ring.
 * Windows (a 3-pane windscreen at the driver's eye height, two each side, one at the back) are holes in the slabs,
 * filled by translucent panes (GLASS, drawn last).
 *
 * Running gear per side: 7 dual road wheels, an idler, a toothed drive sprocket, 3 return rollers and a closed loop of
 * track links (plate, grouser, guide horn, end connectors). The links and the turning wheels are baked in 8 phases;
 * the renderer picks the phase from how far each track has run, so the treads crawl and the wheels turn.
 *
 * Texture big_tank.png, 512 x 512 (tools/gen_bigtank.py paints it; the two must agree):
 *   outside, planar views at 20 px a block: top u 0..128 v 0..272 (x -3.2..3.2, z -6.8..6.8, front at the top);
 *   right side u 128..400 v 0..108 (front at the right), left side v 108..216 (front at the left), y 5.4 at the top;
 *   front u 128..256 v 216..324, back u 256..384 v 216..324;
 *   inside, planar at 22 px a block: side walls u 0..126 v 280..320, front/back walls u 0..96 v 324..364,
 *   floor u 400..496 v 0..126, ceiling u 400..496 v 130..256;
 *   road wheel, idler and sprocket faces, track link, three screens at u 384..512 v 280..440;
 *   16 x 16 colour patches in the bottom 64 rows (row 0 = v 448).
 */
public final class BigTankMesh {
    private BigTankMesh() {}

    // ------------------------------------------------------------------ dimensions
    static final float CAB_X = 2.3f, IN_X = 2.1f, DECK = 2.6f, IN_FLOOR = 2.7f, IN_TOP = 4.4f, CAB_TOP = 4.6f,
            CAB_Z0 = -3.4f, IN_Z0 = -3.2f, IN_Z1 = 2.4f, CAB_Z1 = 2.6f;
    static final float WF_Y0 = 3.72f, WF_Y1 = 4.32f, WS_Y0 = 3.7f, WS_Y1 = 4.25f, WR_Y0 = 3.7f, WR_Y1 = 4.2f;
    static final float[][] FRONT_PANES = {{-1.95f, -0.69f}, {-0.63f, 0.63f}, {0.69f, 1.95f}};
    static final float[][] SIDE_PANES = {{-1.55f, -0.35f}, {0.35f, 1.55f}};
    static final float[][] REAR_PANES = {{-0.7f, 0.7f}};
    /** Cabin shape: the sides lean in LEAN per block above the deck, the front rakes back RAKE per block. */
    static final float LEAN = 0.06f, RAKE = 0.22f;

    static final float TRACK_C = 2.25f, LINK_HALF_X = 0.7f, LINK_T = 0.08f;
    static final float[] IDLER = {-5.95f, 1.2f, 0.625f}, SPROCKET = {5.85f, 1.25f, 0.7f};
    static final float WHEEL_R = 0.5f, WHEEL_Y = 0.64f;
    static final float[] WHEEL_Z = {-4.35f, -2.9f, -1.45f, 0f, 1.45f, 2.9f, 4.35f};
    static final int FRAMES = 8;
    /** Track run for one road-wheel phase cycle (an 8-hole wheel turns 45 degrees): pi/8 * 2 * r = 0.3927. */
    public static final float WHEEL_PERIOD = (float) (Math.PI / 4 * WHEEL_R);
    public static final float[] TURRET_PIVOT = {0f, 0f, BigTank.TURRET_Z};
    public static final float[] TRUNNION = {0f, BigTank.TRUNNION_Y, BigTank.TRUNNION_Z};
    /** Where the muzzle flash goes (barrel frame). */
    public static final float[] MUZZLE = {0f, BigTank.TRUNNION_Y, BigTank.BARREL_END_Z - 0.15f};

    // ------------------------------------------------------------------ texture (px of 512)
    static final float T = 512f, XH = 3.2f, ZH = 6.8f, YT = 5.4f, PXB = 20f, IPX = 22f;

    static float cl(float x, float a, float b) { return x < a ? a : Math.min(x, b); }

    /** A texture rectangle stretched over (s, t). */
    static JetMesh.UV pt(float u0, float v0, float u1, float v1) {
        return (p, n, s, t, out) -> {
            out[0] = (u0 + 1 + s * (u1 - u0 - 2)) / T;
            out[1] = (v0 + 1 + t * (v1 - v0 - 2)) / T;
        };
    }
    /** A 16 x 16 colour patch (col 0..31, row 0..3 in the bottom 64 rows). */
    static JetMesh.UV pc(int col, int row) { return pt(col * 16, 448 + row * 16, col * 16 + 16, 448 + row * 16 + 16); }

    static final JetMesh.UV GLASS = pc(0, 0), FRAME = pc(1, 0), STEEL = pc(2, 0), RUBBER = pc(3, 0), SEAT = pc(4, 0),
            LIGHT = pc(5, 0), BRASS = pc(6, 0), TIP = pc(7, 0), RED = pc(8, 0), AMBER = pc(9, 0), JERRY = pc(10, 0),
            TARP = pc(11, 0), CABLE = pc(12, 0), BARREL = pc(13, 0), BORE = pc(14, 0), GRILLE = pc(15, 0),
            ROCKET = pc(16, 0), OLIVE = pc(17, 0), INTSTEEL = pc(18, 0), BELLY = pc(19, 0), HAZARD = pc(20, 0),
            CYAN = pc(21, 0), GREEN = pc(22, 0), WHITE = pc(23, 0), BLACK = pc(24, 0), DOLIVE = pc(25, 0),
            STRAP = pc(26, 0), LENSW = pc(27, 0), MUZZLEP = pc(28, 0), LENS = pc(29, 0), KNOB = pc(30, 0), EXTING = pc(31, 0),
            PANEL = pc(0, 1), CONSOLE_TOP = pc(1, 1), SEATBACK = pc(2, 1), RADIO = pc(3, 1), VENT = pc(4, 1);
    static final JetMesh.UV LINK = pt(448, 344, 512, 376),
            SCREEN_A = pt(448, 376, 512, 408), SCREEN_B = pt(384, 408, 448, 440), SCREEN_C = pt(448, 408, 512, 440);

    /** Outside paint: planar views chosen by the facing (camo, numbers, flag, unit markings painted in place). */
    static final JetMesh.UV EXT = (p, n, s, t, out) -> {
        float ax = Math.abs(n[0]), ay = Math.abs(n[1]), az = Math.abs(n[2]);
        float u, v;
        if (ay >= ax && ay >= az) {
            if (n[1] < 0) {   // undersides: plain dark olive
                out[0] = (19 * 16 + 1 + s * 14) / T;
                out[1] = (448 + 1 + t * 14) / T;
                return;
            }
            u = cl((p[0] + XH) * PXB, 0.5f, 127.5f);
            v = cl((p[2] + ZH) * PXB, 0.5f, 271.5f);
        } else if (ax >= az) {
            boolean right = n[0] > 0;
            u = 128 + cl((right ? ZH - p[2] : p[2] + ZH) * PXB, 0.5f, 271.5f);
            v = cl((YT - p[1]) * PXB, 0.5f, 107.5f) + (right ? 0 : 108);
        } else {
            boolean front = n[2] < 0;
            u = (front ? 128 : 256) + cl((front ? XH - p[0] : p[0] + XH) * PXB, 0.5f, 127.5f);
            v = 216 + cl((YT - p[1]) * PXB, 0.5f, 107.5f);
        }
        out[0] = u / T;
        out[1] = v / T;
    };

    /** Inside paint: floor grating, ceiling panels, wall panels (planar, by facing). */
    static final JetMesh.UV INT = (p, n, s, t, out) -> {
        float ax = Math.abs(n[0]), ay = Math.abs(n[1]), az = Math.abs(n[2]);
        float u, v;
        if (ay >= ax && ay >= az) {
            u = 400 + cl((p[0] + 2.15f) * IPX, 0.5f, 95.5f);
            v = cl((p[2] + 3.25f) * IPX, 0.5f, 125.5f) + (n[1] > 0 ? 0 : 130);
        } else if (ax >= az) {
            u = cl((p[2] + 3.25f) * IPX, 0.5f, 125.5f);
            v = 280 + cl((4.45f - p[1]) * IPX, 0.5f, 39.5f);
        } else {
            u = cl((p[0] + 2.15f) * IPX, 0.5f, 95.5f);
            v = 324 + cl((4.45f - p[1]) * IPX, 0.5f, 39.5f);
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

    /** A closed ring of tubes (a hoop) about the y axis at height y. */
    static void hoopY(JetMesh.B b, float cx, float y, float cz, float r, float tr, int n, JetMesh.UV map) {
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            b.tube(v(cx + r * (float) Math.cos(a0), y, cz + r * (float) Math.sin(a0)),
                    v(cx + r * (float) Math.cos(a1), y, cz + r * (float) Math.sin(a1)), tr, tr, 6, map, false, false);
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

    /** A disc in the y-z plane at x facing nx. */
    static void discX(JetMesh.B b, float x, float cy, float cz, float r, int n, float nx, JetMesh.UV map) {
        b.cap(JetMesh.ringX(x, v(x, cy, cz), r, n), v(nx, 0, 0), map);
    }

    /** A horizontal cylinder along x (side*x0 .. side*x1), radius r, at (cy, cz), with both ends closed. */
    static void cylX(JetMesh.B b, float x0, float x1, float cy, float cz, float r, int segs, JetMesh.UV side, JetMesh.UV ends) {
        b.tube(v(x0, cy, cz), v(x1, cy, cz), r, r, segs, side, false, false);
        float sg = Math.signum(x1 - x0);
        discX(b, x0, cy, cz, r, segs, -sg, ends);
        discX(b, x1, cy, cz, r, segs, sg, ends);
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

    /** The cabin shape: x drawn in toward the top, the front pushed back toward the top. */
    static float[] warpPoint(float x, float y, float z) {
        float h = Math.max(0f, y - DECK);
        float sx = 1f - LEAN * h / CAB_X;
        float w = cl((-2.6f - z) / 0.6f, 0f, 1f);
        return new float[]{x * sx, y, z + RAKE * h * w};
    }

    /** Applies warpPoint to every corner and re-derives each quad's flat normal (keeping its side). */
    static JetMesh.Part warp(JetMesh.Part src) {
        float[] a = src.v.clone();
        for (int q = 0; q < a.length; q += 32) {
            float[][] P = new float[4][];
            for (int k = 0; k < 4; k++) {
                int i = q + k * 8;
                P[k] = warpPoint(a[i], a[i + 1], a[i + 2]);
            }
            float[] f = cross(sub(P[2], P[0]), sub(P[3], P[1]));
            float[] old = {a[q + 5] + a[q + 13] + a[q + 21] + a[q + 29], a[q + 6] + a[q + 14] + a[q + 22] + a[q + 30],
                    a[q + 7] + a[q + 15] + a[q + 23] + a[q + 31]};
            boolean flat = Math.abs(a[q + 5] - a[q + 13]) + Math.abs(a[q + 6] - a[q + 14]) + Math.abs(a[q + 7] - a[q + 15]) < 1e-4f
                    && Math.abs(a[q + 5] - a[q + 21]) + Math.abs(a[q + 6] - a[q + 22]) + Math.abs(a[q + 7] - a[q + 23]) < 1e-4f;
            float[] nn = null;
            if (flat && JetMesh.len(f) > 1e-7f) {
                nn = norm(f);
                if (dot(nn, old) < 0) nn = scale(nn, -1);
            }
            for (int k = 0; k < 4; k++) {
                int i = q + k * 8;
                a[i] = P[k][0]; a[i + 1] = P[k][1]; a[i + 2] = P[k][2];
                if (nn != null) { a[i + 5] = nn[0]; a[i + 6] = nn[1]; a[i + 7] = nn[2]; }
            }
        }
        return new JetMesh.Part(a, a.length / 8, src.coloured);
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

    // ================================================================== the hull
    static void hull(JetMesh.B b) {
        // lower hull between the tracks: nose plate, sloped glacis, deck, rear plate
        prism(b, new float[][]{{-5.55f, 0.55f}, {5.7f, 0.6f}, {6.15f, 1.0f}, {6.15f, 2.45f}, {6.0f, 2.6f}, {-4.6f, 2.6f}, {-6.3f, 1.5f}},
                -1.55f, 1.55f, EXT);
        // sponsons over the tracks (the deck reaches out to the skirts)
        prism(b, new float[][]{{-5.3f, 2.12f}, {6.15f, 2.12f}, {6.15f, 2.5f}, {6.05f, 2.6f}, {-4.6f, 2.6f}}, -3.05f, 3.05f, EXT);
        for (int sd = -1; sd <= 1; sd += 2) {
            float xa = sd * 1.5f, xb = sd * 3.05f;
            // front mudguards over the idlers, rear mudguards over the sprockets
            prism(b, new float[][]{{-6.6f, 1.9f}, {-5.3f, 2.1f}, {-5.3f, 2.16f}, {-6.6f, 1.96f}}, xa, xb, EXT);
            prism(b, new float[][]{{6.1f, 2.1f}, {6.75f, 2.0f}, {6.75f, 2.06f}, {6.1f, 2.16f}}, xa, xb, EXT);
            // side skirts: 5 armour panels with rubber flaps, bolted to a rail
            float xs0 = sd * 2.98f, xs1 = sd * 3.1f;
            prism(b, new float[][]{{-5.0f, 1.0f}, {-3.32f, 1.0f}, {-3.32f, 2.12f}, {-5.45f, 2.12f}}, xs0, xs1, EXT);
            float[][] pz = {{-3.28f, -1.22f}, {-1.18f, 0.88f}, {0.92f, 2.98f}, {3.02f, 5.4f}};
            for (float[] z : pz) box(b, xs0, 1.0f, z[0], xs1, 2.12f, z[1], EXT);
            box(b, sd * 3.0f, 0.86f, -5.0f, sd * 3.07f, 1.0f, 5.4f, RUBBER);
            box(b, sd * 3.04f, 2.05f, -5.45f, sd * 3.14f, 2.14f, 5.42f, DOLIVE);
            for (float z = -4.6f; z < 5.3f; z += 0.7f) box(b, sd * 3.1f, 1.92f, z - 0.04f, sd * 3.13f, 1.98f, z + 0.04f, STEEL);
            // headlights on the front mudguards, with a guard bar
            box(b, sd * 2.25f, 2.1f, -5.62f, sd * 2.8f, 2.38f, -5.3f, OLIVE);
            box(b, sd * 2.3f, 2.14f, -5.64f, sd * 2.5f, 2.34f, -5.6f, LENSW);
            box(b, sd * 2.55f, 2.14f, -5.64f, sd * 2.75f, 2.34f, -5.6f, LENSW);
            box(b, sd * 2.2f, 2.4f, -5.78f, sd * 2.85f, 2.44f, -5.72f, STEEL);
            box(b, sd * 2.2f, 2.16f, -5.78f, sd * 2.24f, 2.44f, -5.72f, STEEL);
            box(b, sd * 2.81f, 2.16f, -5.78f, sd * 2.85f, 2.44f, -5.72f, STEEL);
            // tail lights and exhausts at the back
            box(b, sd * 2.4f, 2.18f, 6.15f, sd * 2.8f, 2.36f, 6.25f, RED);
            box(b, sd * 1.65f, 1.95f, 6.15f, sd * 2.35f, 2.42f, 6.45f, DOLIVE);
            box(b, sd * 1.72f, 2.0f, 6.45f, sd * 2.28f, 2.37f, 6.47f, VENT);
            // tow hooks front and back
            box(b, sd * 0.95f, 1.0f, -6.15f, sd * 1.25f, 1.28f, -5.8f, STEEL);
            b.tube(v(sd * 1.1f, 1.1f, -6.15f), v(sd * 1.1f, 1.1f, -6.42f), 0.07f, 0.07f, 8, BLACK, false, true);
            box(b, sd * 0.95f, 1.0f, 6.1f, sd * 1.25f, 1.28f, 6.4f, STEEL);
            // tow cable along the sponson top, with its eyes
            b.tube(v(sd * 2.72f, 2.66f, -3.0f), v(sd * 2.72f, 2.66f, 5.2f), 0.065f, 0.065f, 8, CABLE, true, true);
            b.tube(v(sd * 2.55f, 2.66f, -3.1f), v(sd * 2.55f, 2.66f, 5.3f), 0.065f, 0.065f, 8, CABLE, true, true);
            box(b, sd * 2.45f, 2.6f, -3.35f, sd * 2.82f, 2.74f, -3.05f, STEEL);
            box(b, sd * 2.45f, 2.6f, 5.2f, sd * 2.82f, 2.74f, 5.5f, STEEL);
            // intake grille on the sponson beside the engine
            box(b, sd * 1.85f, 2.6f, 3.3f, sd * 2.35f, 2.64f, 5.3f, GRILLE);
            // return rollers (mostly behind the skirts)
            for (float z : new float[]{-2.4f, 0f, 2.4f}) {
                float yt = 1.905f + (z + 5.95f) / 11.8f * (2.03f - 1.905f);
                cylX(b, sd * 1.7f, sd * 2.8f, yt - LINK_T / 2 - 0.13f, z, 0.13f, 10, STEEL, DOLIVE);
            }
            // final drive housing between hull and sprocket, idler arm at the front
            cylX(b, sd * 1.5f, sd * 1.65f, SPROCKET[1], SPROCKET[2], 0.42f, 12, DOLIVE, DOLIVE);
            cylX(b, sd * 1.5f, sd * 1.65f, IDLER[1], IDLER[2], 0.3f, 10, DOLIVE, DOLIVE);
            // suspension arms to each road wheel
            for (float z : WHEEL_Z) box(b, sd * 1.48f, WHEEL_Y - 0.08f, z + 0.05f, sd * 1.62f, WHEEL_Y + 0.38f, z + 0.42f, DOLIVE);
        }
        // spare track links on the glacis (3 rows of 2)
        float[] along = norm(v(0, 1.1f, 1.7f)), out = norm(v(0, 1.7f, -1.1f));
        for (int r = 0; r < 3; r++)
            for (int sd = -1; sd <= 1; sd += 2) {
                float[] base = add(v(0, 1.5f, -6.3f), scale(along, 0.45f + r * 0.42f));
                float[] c = add(add(base, scale(out, 0.05f)), v(sd * 0.68f, 0, 0));
                obox(b, c, v(1, 0, 0), along, out, 0.6f, 0.17f, 0.045f, LINK, STEEL);
                obox(b, add(c, scale(out, 0.06f)), v(1, 0, 0), along, out, 0.56f, 0.04f, 0.025f, STEEL, STEEL);
            }
        // splash guard and a driver's hatch on the front deck
        float[] sgc = v(0, 2.7f, -4.3f);
        obox(b, sgc, v(1, 0, 0), norm(v(0, 1, -0.35f)), norm(v(0, 0.35f, 1)), 2.0f, 0.1f, 0.025f, EXT, EXT);
        box(b, -0.9f, 2.6f, -4.1f, 0.9f, 2.65f, -3.5f, EXT);
        box(b, -0.95f, 2.6f, -4.15f, -0.85f, 2.68f, -3.45f, STEEL);
        box(b, 0.85f, 2.6f, -4.15f, 0.95f, 2.68f, -3.45f, STEEL);
        // engine deck: two big grilles, access hatch, handles
        box(b, -1.75f, 2.6f, 3.3f, -0.25f, 2.66f, 5.6f, GRILLE);
        box(b, 0.25f, 2.6f, 3.3f, 1.75f, 2.66f, 5.6f, GRILLE);
        box(b, -0.2f, 2.6f, 3.4f, 0.2f, 2.64f, 5.5f, EXT);
        for (float z : new float[]{3.6f, 5.2f}) b.tube(v(-0.12f, 2.68f, z), v(0.12f, 2.68f, z), 0.025f, 0.025f, 6, STEEL, true, true);
        // tarp roll strapped behind the cabin
        cylX(b, -1.9f, 1.9f, 2.88f, 2.95f, 0.28f, 14, TARP, TARP);
        for (float x : new float[]{-1.3f, 0f, 1.3f}) cylX(b, x - 0.06f, x + 0.06f, 2.88f, 2.95f, 0.295f, 14, STRAP, STRAP);
        // jerrycans on the back plate
        for (int sd = -1; sd <= 1; sd += 2) {
            box6(b, sd * 0.35f, 1.3f, 6.15f, sd * 0.9f, 2.15f, 6.5f, new JetMesh.UV[]{JERRY, JERRY, JERRY, JERRY, JERRY, JERRY});
            box(b, sd * 0.3f, 1.65f, 6.15f, sd * 0.95f, 1.72f, 6.53f, STRAP);
            box(b, sd * 0.55f, 2.15f, 6.38f, sd * 0.7f, 2.25f, 6.46f, BLACK);
        }
    }

    // ================================================================== the cabin shell (warped afterwards)
    static final JetMesh.UV[] FRONT_WALL = {FRAME, FRAME, FRAME, FRAME, EXT, INT}, REAR_WALL = {FRAME, FRAME, FRAME, FRAME, INT, EXT};

    /** A wall in the x-y plane between z0 and z1 with rectangular window holes (x ranges, y0..y1). */
    static void wallZ(JetMesh.B b, float z0, float z1, float xa, float xb, float[][] holes, float hy0, float hy1, JetMesh.UV[] m) {
        box6(b, xa, DECK, z0, xb, hy0, z1, m);
        box6(b, xa, hy1, z0, xb, IN_TOP, z1, m);
        float x = xa;
        for (float[] h : holes) {
            box6(b, x, hy0, z0, h[0], hy1, z1, m);
            x = h[1];
        }
        box6(b, x, hy0, z0, xb, hy1, z1, m);
    }

    static void wallX(JetMesh.B b, float x0, float x1, float za, float zb, float[][] holes, float hy0, float hy1, JetMesh.UV[] m) {
        box6(b, x0, DECK, za, x1, hy0, zb, m);
        box6(b, x0, hy1, za, x1, IN_TOP, zb, m);
        float z = za;
        for (float[] h : holes) {
            box6(b, x0, hy0, z, x1, hy1, h[0], m);
            z = h[1];
        }
        box6(b, x0, hy0, z, x1, hy1, zb, m);
    }

    static void shell(JetMesh.B b) {
        wallZ(b, CAB_Z0, IN_Z0, -CAB_X, CAB_X, FRONT_PANES, WF_Y0, WF_Y1, FRONT_WALL);
        wallZ(b, IN_Z1, CAB_Z1, -CAB_X, CAB_X, REAR_PANES, WR_Y0, WR_Y1, REAR_WALL);
        wallX(b, IN_X, CAB_X, IN_Z0, IN_Z1, SIDE_PANES, WS_Y0, WS_Y1, new JetMesh.UV[]{INT, EXT, FRAME, FRAME, FRAME, FRAME});
        wallX(b, -CAB_X, -IN_X, IN_Z0, IN_Z1, SIDE_PANES, WS_Y0, WS_Y1, new JetMesh.UV[]{EXT, INT, FRAME, FRAME, FRAME, FRAME});
        // roof slab (outside: roof; underneath: the ceiling panels)
        box6(b, -CAB_X - 0.04f, IN_TOP, CAB_Z0 - 0.04f, CAB_X + 0.04f, CAB_TOP, CAB_Z1 + 0.04f, new JetMesh.UV[]{EXT, EXT, INT, EXT, EXT, EXT});
        // armoured window frames standing out of the outer skin, and a sun visor over the windscreen
        for (float[] h : FRONT_PANES) frameZ(b, CAB_Z0, -1, h[0], h[1], WF_Y0, WF_Y1);
        for (float[] h : REAR_PANES) frameZ(b, CAB_Z1, 1, h[0], h[1], WR_Y0, WR_Y1);
        for (float[] h : SIDE_PANES) {
            frameX(b, CAB_X, 1, h[0], h[1], WS_Y0, WS_Y1);
            frameX(b, -CAB_X, -1, h[0], h[1], WS_Y0, WS_Y1);
        }
        box(b, -2.05f, 4.33f, CAB_Z0 - 0.2f, 2.05f, 4.39f, CAB_Z0 + 0.02f, EXT);
        // roof hatches at the front corners, with hinges and handles
        for (int sd = -1; sd <= 1; sd += 2) {
            box(b, sd * 1.25f, CAB_TOP, -2.45f, sd * 1.85f, CAB_TOP + 0.06f, -1.75f, EXT);
            b.tube(v(sd * 1.3f, CAB_TOP + 0.07f, -1.7f), v(sd * 1.8f, CAB_TOP + 0.07f, -1.7f), 0.045f, 0.045f, 8, STEEL, true, true);
            b.tube(v(sd * 1.45f, CAB_TOP + 0.1f, -2.3f), v(sd * 1.65f, CAB_TOP + 0.1f, -2.3f), 0.025f, 0.025f, 6, STEEL, true, true);
        }
        // a lip round the roof edge
        box(b, -CAB_X - 0.06f, CAB_TOP - 0.06f, CAB_Z1 - 0.02f, CAB_X + 0.06f, CAB_TOP + 0.04f, CAB_Z1 + 0.1f, DOLIVE);
        // grab handles under the side windows
        for (int sd = -1; sd <= 1; sd += 2)
            for (float z : new float[]{-2.6f, 1.9f}) {
                box(b, sd * 2.27f, 3.36f, z - 0.32f, sd * 2.34f, 3.42f, z + 0.32f, STEEL);
            }
    }

    static void frameZ(JetMesh.B b, float z, int sgn, float x0, float x1, float y0, float y1) {
        float za = z, zb = z + sgn * 0.05f, w = 0.07f;
        box(b, x0 - w, y0 - w, za, x1 + w, y0, zb, FRAME);
        box(b, x0 - w, y1, za, x1 + w, y1 + w, zb, FRAME);
        box(b, x0 - w, y0, za, x0, y1, zb, FRAME);
        box(b, x1, y0, za, x1 + w, y1, zb, FRAME);
    }

    static void frameX(JetMesh.B b, float x, int sgn, float z0, float z1, float y0, float y1) {
        float xa = x, xb = x + sgn * 0.05f, w = 0.07f;
        box(b, xa, y0 - w, z0 - w, xb, y0, z1 + w, FRAME);
        box(b, xa, y1, z0 - w, xb, y1 + w, z1 + w, FRAME);
        box(b, xa, y0, z0 - w, xb, y1, z0, FRAME);
        box(b, xa, y0, z1, xb, y1, z1 + w, FRAME);
    }

    /** The window panes: thin slabs in the middle of each hole, a hair into the frame. */
    static void glass(JetMesh.B g) {
        for (float[] h : FRONT_PANES) box(g, h[0] - 0.01f, WF_Y0 - 0.01f, -3.31f, h[1] + 0.01f, WF_Y1 + 0.01f, -3.29f, GLASS);
        for (float[] h : REAR_PANES) box(g, h[0] - 0.01f, WR_Y0 - 0.01f, 2.49f, h[1] + 0.01f, WR_Y1 + 0.01f, 2.51f, GLASS);
        for (float[] h : SIDE_PANES) {
            box(g, 2.19f, WS_Y0 - 0.01f, h[0] - 0.01f, 2.21f, WS_Y1 + 0.01f, h[1] + 0.01f, GLASS);
            box(g, -2.21f, WS_Y0 - 0.01f, h[0] - 0.01f, -2.19f, WS_Y1 + 0.01f, h[1] + 0.01f, GLASS);
        }
    }

    // ================================================================== the room inside
    /** Inner front wall z at height y (the raked front). */
    static float wallZAt(float y) { return IN_Z0 + RAKE * (y - DECK); }

    static void interior(JetMesh.B b, JetMesh.B lit) {
        // grated floor
        box6(b, -IN_X, DECK, IN_Z0, IN_X, IN_FLOOR, IN_Z1, new JetMesh.UV[]{STEEL, STEEL, BELLY, INT, STEEL, STEEL});
        // dashboard (knee room under it), its legs, switches, three screens in bezels
        box6(b, -1.55f, 3.38f, -3.15f, 1.55f, 3.48f, -2.8f, new JetMesh.UV[]{INTSTEEL, INTSTEEL, INTSTEEL, CONSOLE_TOP, INTSTEEL, INTSTEEL});
        box(b, -1.55f, IN_FLOOR, -3.1f, -1.4f, 3.38f, -2.85f, INTSTEEL);
        box(b, 1.4f, IN_FLOOR, -3.1f, 1.55f, 3.38f, -2.85f, INTSTEEL);
        box(b, -1.5f, 3.33f, -2.84f, 1.5f, 3.38f, -2.78f, BLACK);
        float[][] scr = {{-1.12f, -0.44f}, {-0.32f, 0.32f}, {0.44f, 1.12f}};
        JetMesh.UV[] screenTex = {SCREEN_A, SCREEN_B, SCREEN_C};
        float ya = 3.49f, yb = 3.7f;
        float za = wallZAt(ya) + 0.06f, zb = wallZAt(yb) + 0.06f;
        float[] up = norm(v(0, yb - ya, zb - za)), nrm = norm(cross(v(1, 0, 0), up));
        if (nrm[2] < 0) nrm = scale(nrm, -1);
        for (int i = 0; i < 3; i++) {
            float cx = (scr[i][0] + scr[i][1]) / 2, hw = (scr[i][1] - scr[i][0]) / 2;
            float[] c = v(cx, (ya + yb) / 2, (za + zb) / 2);
            obox(b, add(c, scale(nrm, -0.03f)), v(1, 0, 0), up, nrm, hw + 0.04f, (yb - ya) / 2 + 0.04f, 0.025f, BLACK, INTSTEEL);
            float[] f = add(c, scale(nrm, 0.0f));
            float[] p0 = add(f, add(v(-hw + 0.02f, 0, 0), scale(up, -(yb - ya) / 2 + 0.02f)));
            float[] p1 = add(f, add(v(hw - 0.02f, 0, 0), scale(up, -(yb - ya) / 2 + 0.02f)));
            float[] p2 = add(f, add(v(hw - 0.02f, 0, 0), scale(up, (yb - ya) / 2 - 0.02f)));
            float[] p3 = add(f, add(v(-hw + 0.02f, 0, 0), scale(up, (yb - ya) / 2 - 0.02f)));
            face(lit, p0, p1, p2, p3, nrm, screenTex[i]);
        }
        // switches and warning lamps on the dash
        for (int i = 0; i < 9; i++) {
            float x = -1.4f + i * 0.35f;
            box(b, x - 0.03f, 3.48f, -2.92f, x + 0.03f, 3.53f, -2.86f, i % 3 == 0 ? RED : STEEL);
        }
        for (int i = 0; i < 6; i++) {
            float x = -1.3f + i * 0.52f;
            box(lit, x - 0.04f, 3.48f, -3.02f, x + 0.04f, 3.5f, -2.96f, i % 3 == 0 ? RED : i % 3 == 1 ? AMBER : GREEN);
        }
        // steering levers either side of the driver's legs
        for (int sd = -1; sd <= 1; sd += 2) {
            b.tube(v(sd * 0.48f, IN_FLOOR, -2.62f), v(sd * 0.48f, 3.3f, -2.5f), 0.03f, 0.03f, 6, STEEL, false, false);
            b.tube(v(sd * 0.48f, 3.3f, -2.5f), v(sd * 0.48f, 3.42f, -2.48f), 0.045f, 0.045f, 8, KNOB, true, true);
        }
        // side consoles (right) and the radio stack (left)
        box6(b, 1.55f, IN_FLOOR, -3.1f, 2.1f, 3.3f, -1.95f, new JetMesh.UV[]{PANEL, PANEL, INTSTEEL, CONSOLE_TOP, PANEL, PANEL});
        box6(b, -2.1f, IN_FLOOR, -3.1f, -1.6f, 3.55f, -2.0f, new JetMesh.UV[]{RADIO, RADIO, INTSTEEL, INTSTEEL, RADIO, RADIO});
        for (int i = 0; i < 3; i++) box(lit, -1.62f, 3.3f - i * 0.18f, -2.8f + i * 0.2f, -1.59f, 3.34f - i * 0.18f, -2.72f + i * 0.2f, GREEN);
        b.tube(v(-1.85f, 3.55f, -2.2f), v(-1.85f, 3.85f, -2.2f), 0.02f, 0.02f, 6, BLACK, false, true);   // radio aerial lead
        // periscope hanging from the ceiling, right of the driver
        box(b, 0.55f, 3.95f, -2.78f, 0.92f, IN_TOP, -2.45f, INTSTEEL);
        box(b, 0.6f, 3.98f, -2.45f, 0.87f, 4.18f, -2.4f, BLACK);
        box(b, 0.64f, 4.02f, -2.4f, 0.83f, 4.14f, -2.39f, LENS);
        for (int sd = -1; sd <= 1; sd += 2)
            b.tube(v(0.735f + sd * 0.19f, 4.0f, -2.6f), v(0.735f + sd * 0.3f, 3.95f, -2.6f), 0.025f, 0.025f, 6, KNOB, false, true);
        // seats
        for (int i = 0; i < 5; i++) seat(b, BigTank.SEATS[i][0], BigTank.SEATS[i][2]);
        // ammunition rack on the back wall: two rows of shells, bases out
        box(b, -1.35f, IN_FLOOR, 2.32f, 1.35f, 3.65f, 2.4f, INTSTEEL);
        box(b, -1.35f, IN_FLOOR, 1.85f, -1.28f, 3.65f, 2.32f, INTSTEEL);
        box(b, 1.28f, IN_FLOOR, 1.85f, 1.35f, 3.65f, 2.32f, INTSTEEL);
        box(b, -1.35f, 3.6f, 1.85f, 1.35f, 3.65f, 2.32f, INTSTEEL);
        for (float y : new float[]{2.9f, 3.3f}) {
            box(b, -1.28f, y - 0.16f, 1.95f, 1.28f, y - 0.13f, 2.32f, INTSTEEL);
            for (int k = 0; k < 7; k++) {
                float x = -1.05f + k * 0.35f;
                b.tube(v(x, y, 2.32f), v(x, y, 2.0f), 0.115f, 0.115f, 10, BRASS, false, true);
                b.tube(v(x, y, 2.0f), v(x, y, 1.9f), 0.1f, 0.085f, 10, TIP, false, false);
                b.tube(v(x, y, 1.9f), v(x, y, 1.78f), 0.085f, 0.02f, 10, TIP, false, false);
            }
            box(b, -1.28f, y + 0.12f, 1.82f, 1.28f, y + 0.16f, 1.86f, STRAP);
        }
        // fire extinguisher, first-aid box
        b.tube(v(1.85f, 2.78f, 2.0f), v(1.85f, 3.45f, 2.0f), 0.11f, 0.11f, 10, EXTING, true, true);
        b.tube(v(1.85f, 3.45f, 2.0f), v(1.85f, 3.55f, 1.95f), 0.03f, 0.03f, 6, BLACK, false, true);
        box(b, -2.08f, 3.3f, 1.4f, -1.9f, 3.6f, 1.9f, WHITE);
        box(b, -1.9f, 3.42f, 1.6f, -1.89f, 3.48f, 1.7f, RED);
        // pipes along the ceiling corners, with clamps
        for (int sd = -1; sd <= 1; sd += 2) {
            b.tube(v(sd * 1.86f, 4.24f, -2.8f), v(sd * 1.86f, 4.24f, 2.3f), 0.045f, 0.045f, 8, STEEL, true, true);
            b.tube(v(sd * 1.74f, 4.3f, -2.8f), v(sd * 1.74f, 4.3f, 2.3f), 0.03f, 0.03f, 8, RED, true, true);
            for (float z = -2.4f; z < 2.3f; z += 1.1f) box(b, sd * 1.66f, 4.2f, z - 0.03f, sd * 1.93f, IN_TOP, z + 0.03f, INTSTEEL);
            b.tube(v(sd * 1.86f, 4.24f, 2.3f), v(sd * 1.86f, IN_FLOOR, 2.3f), 0.045f, 0.045f, 8, STEEL, false, false);
        }
        // light strips in the ceiling (full bright) in their housings
        for (int sd = -1; sd <= 1; sd += 2) {
            box(b, sd * 0.72f, 4.34f, -2.7f, sd * 1.08f, IN_TOP, 1.7f, INTSTEEL);
            box6(lit, sd * 0.76f, 4.32f, -2.65f, sd * 1.04f, 4.34f, 1.65f, all(LIGHT));
        }
        // turret ring and the hatch ring under the cupola
        annulusY(b, 0f, IN_TOP - 0.005f, BigTank.TURRET_Z, 1.32f, 1.52f, 32, -1, HAZARD);
        b.tube(v(0, IN_TOP - 0.12f, BigTank.TURRET_Z), v(0, IN_TOP, BigTank.TURRET_Z), 1.52f, 1.52f, 32, INTSTEEL, false, false);
        hoopY(b, -0.7f, IN_TOP - 0.06f, 0.9f, 0.44f, 0.045f, 16, STEEL);
        b.cap(ringY(-0.7f, IN_TOP - 0.02f, 0.9f, 0.42f, 16), v(0, -1, 0), STEEL);
        b.tube(v(-0.9f, IN_TOP - 0.1f, 0.9f), v(-0.5f, IN_TOP - 0.1f, 0.9f), 0.025f, 0.025f, 6, KNOB, true, true);
        // grab bars on the walls by the back seats
        for (int sd = -1; sd <= 1; sd += 2)
            b.tube(v(sd * 2.0f, 3.5f, -0.3f), v(sd * 2.0f, 3.5f, 0.3f), 0.025f, 0.025f, 6, STEEL, true, true);
    }

    static float[][] ringY(float cx, float y, float cz, float r, int n) {
        float[][] p = new float[n][];
        for (int j = 0; j < n; j++) {
            double th = Math.PI * 2 * j / n;
            p[j] = v(cx + r * (float) Math.cos(th), y, cz + r * (float) Math.sin(th));
        }
        return p;
    }

    /** A crew seat whose cushion top is where a sitting rider's thighs rest (hips at the seat point). */
    static void seat(JetMesh.B b, float x, float z) {
        box(b, x - 0.16f, IN_FLOOR, z - 0.12f, x + 0.16f, 2.93f, z + 0.12f, INTSTEEL);
        box(b, x - 0.3f, 2.9f, z - 0.3f, x + 0.3f, 2.95f, z + 0.3f, STEEL);
        box6(b, x - 0.31f, 2.95f, z - 0.31f, x + 0.31f, 3.1f, z + 0.29f, new JetMesh.UV[]{SEAT, SEAT, SEAT, SEATBACK, SEAT, SEAT});
        // a low back (top 0.6 above the cushion, no headrest): a rider looking back sees the cabin over it, not a wall
        box6(b, x - 0.3f, 3.1f, z + 0.17f, x + 0.3f, 3.7f, z + 0.3f, new JetMesh.UV[]{SEAT, SEAT, SEAT, SEAT, SEATBACK, SEAT});
        box(b, x - 0.32f, 3.0f, z + 0.3f, x + 0.32f, 3.73f, z + 0.35f, INTSTEEL);
        box(b, x - 0.05f, 3.7f, z + 0.25f, x + 0.05f, 3.73f, z + 0.29f, STEEL);
        // belts
        box(b, x - 0.2f, 3.15f, z + 0.16f, x - 0.15f, 3.66f, z + 0.17f, STRAP);
        box(b, x + 0.15f, 3.15f, z + 0.16f, x + 0.2f, 3.66f, z + 0.17f, STRAP);
    }

    // ================================================================== turret, gun, pods
    static void turret(JetMesh.B b) {
        float y0 = CAB_TOP + 0.06f, y1 = 4.88f, y2 = 5.3f;
        float[][] lo = {{-0.75f, -2.0f}, {0.75f, -2.0f}, {1.45f, -1.35f}, {1.5f, 1.2f}, {1.15f, 2.0f}, {-1.15f, 2.0f}, {-1.5f, 1.2f}, {-1.45f, -1.35f}};
        float[][] mid = {{-0.8f, -2.18f}, {0.8f, -2.18f}, {1.58f, -1.45f}, {1.62f, 1.25f}, {1.22f, 2.12f}, {-1.22f, 2.12f}, {-1.62f, 1.25f}, {-1.58f, -1.45f}};
        float[][] hi = {{-0.66f, -1.9f}, {0.66f, -1.9f}, {1.36f, -1.3f}, {1.42f, 1.12f}, {1.08f, 1.9f}, {-1.08f, 1.9f}, {-1.42f, 1.12f}, {-1.36f, -1.3f}};
        float[][][] rings = {ring(lo, y0), ring(mid, y1), ring(hi, y2)};
        b.loft(rings, true, EXT, false, false);
        b.cap(rings[2], v(0, 1, 0), EXT);
        b.cap(rings[0], v(0, -1, 0), EXT);
        // turret ring collar on the roof
        b.tube(v(0, CAB_TOP, 0), v(0, y0 + 0.02f, 0), 1.58f, 1.58f, 32, DOLIVE, false, false);
        // cupola with vision blocks and its hatch; a remote machine gun on top
        float cx = -0.7f, cz = 0.9f;
        b.tube(v(cx, y2 - 0.02f, cz), v(cx, y2 + 0.24f, cz), 0.42f, 0.38f, 16, OLIVE, false, false);
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6 + 0.3;
            float[] out = v((float) Math.cos(a), 0, (float) Math.sin(a));
            float[] c = add(v(cx, y2 + 0.12f, cz), scale(out, 0.4f));
            obox(b, c, v(0, 1, 0), norm(cross(v(0, 1, 0), out)), out, 0.06f, 0.08f, 0.03f, LENS, BLACK);
        }
        b.tube(v(cx, y2 + 0.24f, cz), v(cx, y2 + 0.3f, cz), 0.37f, 0.33f, 16, EXT, false, true);
        b.tube(v(cx - 0.3f, y2 + 0.31f, cz + 0.25f), v(cx + 0.3f, y2 + 0.31f, cz + 0.25f), 0.04f, 0.04f, 8, STEEL, true, true);
        box(b, cx - 0.1f, y2 + 0.3f, cz - 0.5f, cx + 0.12f, y2 + 0.48f, cz - 0.15f, DOLIVE);
        b.tube(v(cx + 0.01f, y2 + 0.42f, cz - 0.5f), v(cx + 0.01f, y2 + 0.42f, cz - 1.25f), 0.03f, 0.03f, 8, BLACK, false, true);
        box(b, cx + 0.12f, y2 + 0.32f, cz - 0.4f, cx + 0.28f, y2 + 0.44f, cz - 0.2f, OLIVE);
        // loader's hatch (right)
        b.tube(v(0.65f, y2 - 0.01f, 0.75f), v(0.65f, y2 + 0.05f, 0.75f), 0.34f, 0.32f, 16, EXT, false, true);
        b.tube(v(0.45f, y2 + 0.07f, 0.75f), v(0.85f, y2 + 0.07f, 0.75f), 0.025f, 0.025f, 6, STEEL, true, true);
        // sight box on the roof front-right
        box(b, 0.55f, y2 - 0.02f, -1.55f, 1.0f, y2 + 0.3f, -1.05f, OLIVE);
        box(b, 0.6f, y2 + 0.05f, -1.57f, 0.95f, y2 + 0.25f, -1.55f, LENS);
        // smoke dischargers: 3 tubes each front cheek, angled out and up
        for (int sd = -1; sd <= 1; sd += 2)
            for (int k = 0; k < 3; k++) {
                float[] a = v(sd * (1.18f + k * 0.12f), 4.98f + k * 0.04f, -1.6f + k * 0.12f);
                float[] dir = norm(v(sd * 0.45f, 0.5f, -0.75f));
                b.tube(a, add(a, scale(dir, 0.36f)), 0.06f, 0.06f, 8, DOLIVE, true, false);
                discAt(b, add(a, scale(dir, 0.361f)), dir, 0.045f, BORE);
            }
        // stowage basket on the turret back, with jerrycans and a bedroll
        float bz0 = 1.95f, bz1 = 2.55f;
        box(b, -1.1f, 4.74f, bz0, 1.1f, 4.78f, bz1, STEEL);
        for (float x : new float[]{-1.1f, -0.37f, 0.37f, 1.1f}) box(b, x - 0.025f, 4.74f, bz1 - 0.05f, x + 0.025f, 5.15f, bz1, STEEL);
        box(b, -1.12f, 5.12f, bz1 - 0.05f, 1.12f, 5.16f, bz1, STEEL);
        box(b, -1.12f, 4.74f, bz0, -1.08f, 5.16f, bz1, STEEL);
        box(b, 1.08f, 4.74f, bz0, 1.12f, 5.16f, bz1, STEEL);
        box(b, -1.12f, 5.12f, bz0, -1.08f, 5.16f, bz1, STEEL);
        box(b, 1.08f, 5.12f, bz0, 1.12f, 5.16f, bz1, STEEL);
        box(b, -0.95f, 4.78f, bz0 + 0.05f, -0.45f, 5.12f, bz1 - 0.08f, JERRY);
        box(b, -0.35f, 4.78f, bz0 + 0.05f, 0.15f, 5.12f, bz1 - 0.08f, JERRY);
        cylX(b, 0.25f, 1.02f, 4.95f, (bz0 + bz1) / 2, 0.17f, 10, TARP, TARP);
        // aerial
        b.tube(v(1.05f, 5.2f, 1.55f), v(1.05f, 5.42f, 1.55f), 0.07f, 0.06f, 8, BLACK, false, true);
        b.tube(v(1.05f, 5.42f, 1.55f), v(1.2f, 7.5f, 2.05f), 0.022f, 0.012f, 5, BLACK, false, true);
        // rocket pods (2 x 2 tubes each) on arms either side
        for (int sd = -1; sd <= 1; sd += 2) pod(b, sd);
    }

    static float[][] ring(float[][] xz, float y) {
        float[][] r = new float[xz.length][];
        for (int i = 0; i < xz.length; i++) r[i] = v(xz[i][0], y, xz[i][1]);
        return r;
    }

    static void discAt(JetMesh.B b, float[] c, float[] n, float r, JetMesh.UV map) {
        float[] up = Math.abs(n[1]) > 0.9f ? v(1, 0, 0) : v(0, 1, 0);
        float[] u = norm(cross(n, up)), w = cross(u, n);
        float[][] ring = new float[10][];
        for (int j = 0; j < 10; j++) {
            double th = Math.PI * 2 * j / 10;
            ring[j] = add(c, add(scale(u, r * (float) Math.cos(th)), scale(w, r * (float) Math.sin(th))));
        }
        b.cap(ring, n, map);
    }

    static void pod(JetMesh.B b, int sd) {
        float px = sd * BigTank.POD_X, py = BigTank.POD_Y, pz = BigTank.POD_Z;
        float x0 = px - 0.36f, x1 = px + 0.36f, y0 = py - 0.34f, y1 = py + 0.34f, z0 = pz - 0.9f, z1 = pz + 0.9f;
        box6(b, x0, y0, z0, x1, y1, z1, new JetMesh.UV[]{EXT, EXT, EXT, EXT, DOLIVE, EXT});
        // reinforcing bands and the arm to the turret
        box(b, x0 - 0.02f, y0 - 0.02f, z0 + 0.25f, x1 + 0.02f, y1 + 0.02f, z0 + 0.33f, DOLIVE);
        box(b, x0 - 0.02f, y0 - 0.02f, z1 - 0.33f, x1 + 0.02f, y1 + 0.02f, z1 - 0.25f, DOLIVE);
        float ax0 = sd * 1.42f, ax1 = sd < 0 ? x1 : x0;
        box(b, ax0, py - 0.15f, pz - 0.4f, ax1, py + 0.15f, pz + 0.4f, STEEL);
        // tube mouths with rocket noses
        for (int iy = 0; iy < 2; iy++)
            for (int ix = 0; ix < 2; ix++) {
                float tx = px + (ix == 0 ? -0.17f : 0.17f), ty = py + (iy == 0 ? -0.17f : 0.17f);
                b.tube(v(tx, ty, z0 + 0.02f), v(tx, ty, z0 - 0.04f), 0.15f, 0.15f, 12, STEEL, false, false);
                discAtZ(b, tx, ty, z0 - 0.005f, 0.13f, BORE);
                b.tube(v(tx, ty, z0 - 0.01f), v(tx, ty, z0 - 0.17f), 0.1f, 0.0f, 10, TIP, false, false);
            }
    }

    static void discAtZ(JetMesh.B b, float x, float y, float z, float r, JetMesh.UV map) {
        discAt(b, v(x, y, z), v(0, 0, -1), r, map);
    }

    /** The gun cradle (pitches with the barrel but does not recoil): mantlet and coaxial gun. */
    static void mantlet(JetMesh.B b) {
        float y = BigTank.TRUNNION_Y, z = BigTank.TRUNNION_Z;
        box(b, -0.62f, y - 0.27f, z - 0.42f, 0.62f, y + 0.27f, z + 0.15f, EXT);
        box(b, -0.48f, y - 0.2f, z - 0.58f, 0.48f, y + 0.2f, z - 0.42f, EXT);
        b.tube(v(0, y, z - 0.58f), v(0, y, z - 0.75f), 0.3f, 0.25f, 16, DOLIVE, false, false);
        // coaxial machine gun
        b.tube(v(0.38f, y - 0.1f, z - 0.58f), v(0.38f, y - 0.1f, z - 1.25f), 0.04f, 0.04f, 8, BLACK, false, true);
        b.tube(v(0.38f, y - 0.1f, z - 0.58f), v(0.38f, y - 0.1f, z - 0.75f), 0.075f, 0.075f, 8, DOLIVE, false, true);
        // trunnion caps
        for (int sd = -1; sd <= 1; sd += 2) cylX(b, sd * 0.62f, sd * 0.7f, y, z - 0.1f, 0.16f, 10, STEEL, STEEL);
    }

    /** The barrel (pitches and recoils): 9 blocks, thermal sleeve clamps, fume extractor, muzzle brake. */
    static void barrel(JetMesh.B b) {
        float y = BigTank.TRUNNION_Y, z0 = BigTank.TRUNNION_Z - 0.7f, tip = BigTank.BARREL_END_Z;
        float brake = tip + 0.68f;
        b.tube(v(0, y, z0), v(0, y, -5.5f), 0.215f, 0.2f, 16, BARREL, false, false);
        b.tube(v(0, y, -5.5f), v(0, y, -5.66f), 0.2f, 0.275f, 16, BARREL, false, false);
        b.tube(v(0, y, -5.66f), v(0, y, -6.85f), 0.275f, 0.275f, 16, BARREL, false, false);
        b.tube(v(0, y, -6.85f), v(0, y, -7.0f), 0.275f, 0.19f, 16, BARREL, false, false);
        b.tube(v(0, y, -7.0f), v(0, y, brake), 0.19f, 0.175f, 16, BARREL, false, false);
        for (float zc : new float[]{-3.8f, -4.7f, -7.9f, -9.0f})
            b.tube(v(0, y, zc + 0.04f), v(0, y, zc - 0.04f), 0.23f, 0.23f, 16, STEEL, true, true);
        // muzzle brake: a block with two side vents each side, and the dark bore
        box(b, -0.27f, y - 0.23f, tip, 0.27f, y + 0.23f, brake, MUZZLEP);
        for (int sd = -1; sd <= 1; sd += 2)
            for (float zc : new float[]{tip + 0.18f, tip + 0.45f})
                box(b, sd * 0.26f, y - 0.15f, zc - 0.08f, sd * 0.285f, y + 0.15f, zc + 0.08f, BLACK);
        discAtZ(b, 0, y, tip - 0.003f, 0.15f, BORE);
    }

    // ================================================================== running gear
    static final double TWO_PI = Math.PI * 2;

    /** A dual road wheel at the origin (side = +1 right, -1 left): two rubber-tyred discs with dished hubs. */
    static void roadWheel(JetMesh.B b, int side) {
        JetMesh.UV face = disc(0, 0, WHEEL_R, 384, 280, 448, 344);
        for (float[] d : new float[][]{{1.62f, 2.08f}, {2.42f, 2.88f}}) {
            float xa = side * d[0], xb = side * d[1];
            b.tube(v(xa, 0, 0), v(xb, 0, 0), WHEEL_R, WHEEL_R, 20, RUBBER, false, false);
            discX(b, xa, 0, 0, WHEEL_R, 20, -side, face);
            discX(b, xb, 0, 0, WHEEL_R, 20, side, face);
        }
        b.tube(v(side * 2.08f, 0, 0), v(side * 2.42f, 0, 0), 0.14f, 0.14f, 10, STEEL, false, false);
        b.tube(v(side * 2.88f, 0, 0), v(side * 2.96f, 0, 0), 0.15f, 0.12f, 10, STEEL, false, true);
    }

    static void idler(JetMesh.B b, int side) {
        float r = IDLER[2] - 0.01f;
        JetMesh.UV face = disc(0, 0, r, 448, 280, 512, 344);
        for (float[] d : new float[][]{{1.62f, 2.08f}, {2.42f, 2.88f}}) {
            float xa = side * d[0], xb = side * d[1];
            b.tube(v(xa, 0, 0), v(xb, 0, 0), r, r, 20, STEEL, false, false);
            discX(b, xa, 0, 0, r, 20, -side, face);
            discX(b, xb, 0, 0, r, 20, side, face);
        }
        b.tube(v(side * 2.08f, 0, 0), v(side * 2.42f, 0, 0), 0.2f, 0.2f, 10, STEEL, false, false);
        b.tube(v(side * 2.88f, 0, 0), v(side * 2.97f, 0, 0), 0.2f, 0.16f, 10, DOLIVE, false, true);
    }

    static final int SPROCKET_TEETH = 11;

    static void sprocket(JetMesh.B b, int side) {
        float r = SPROCKET[2] - 0.04f;
        JetMesh.UV face = disc(0, 0, r, 384, 344, 448, 408);
        for (float[] d : new float[][]{{1.62f, 1.9f}, {2.6f, 2.88f}}) {
            float xa = side * d[0], xb = side * d[1];
            b.tube(v(xa, 0, 0), v(xb, 0, 0), r, r, 22, STEEL, false, false);
            discX(b, xa, 0, 0, r, 22, -side, face);
            discX(b, xb, 0, 0, r, 22, side, face);
            for (int k = 0; k < SPROCKET_TEETH; k++) {
                double a = TWO_PI * k / SPROCKET_TEETH;
                float[] rad = v(0, (float) Math.cos(a), (float) Math.sin(a)), tan = v(0, -(float) Math.sin(a), (float) Math.cos(a));
                obox(b, add(v(side * (d[0] + d[1]) / 2, 0, 0), scale(rad, r + 0.06f)), v(1, 0, 0), tan, rad,
                        (d[1] - d[0]) / 2, 0.075f, 0.08f, STEEL, STEEL);
            }
        }
        b.tube(v(side * 1.9f, 0, 0), v(side * 2.6f, 0, 0), 0.45f, 0.45f, 16, DOLIVE, false, false);
        b.tube(v(side * 2.88f, 0, 0), v(side * 2.98f, 0, 0), 0.36f, 0.3f, 16, DOLIVE, false, true);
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
        // monotone chain: lower hull left to right (front to back along the bottom), then the upper back to the front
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
        LINKS = Math.round(s / 0.39f);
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
            float[] p = beltAt(s), pa = beltAt(s - 0.12f), pb = beltAt(s + 0.12f);
            float[] t = norm(v(0, pb[1] - pa[1], pb[0] - pa[0]));
            float[] n = v(0, -t[2], t[1]);   // outward for the counter-clockwise loop (bottom run: down)
            float[] c = v(xc, p[1], p[0]);
            float[] X = v(1, 0, 0);
            obox(b, c, X, t, n, LINK_HALF_X, LINK_PITCH / 2 - 0.025f, LINK_T / 2, LINK, STEEL);
            obox(b, add(c, scale(n, LINK_T / 2 + 0.025f)), X, t, n, LINK_HALF_X - 0.06f, 0.055f, 0.025f, STEEL, STEEL);
            obox(b, add(c, scale(n, -(LINK_T / 2 + 0.065f))), X, t, n, 0.065f, 0.09f, 0.065f, STEEL, STEEL);
            float[] j = beltAt(s + LINK_PITCH / 2);
            float[] jc = v(0, j[1], j[0]);
            for (float ex : new float[]{side * (TRACK_C - LINK_HALF_X - 0.02f), side * (TRACK_C + LINK_HALF_X + 0.02f)})
                obox(b, add(jc, v(ex, 0, 0)), X, t, n, 0.04f, 0.06f, 0.055f, BLACK, BLACK);
        }
    }

    /** One phase of the turning wheels of one side: 7 road wheels, the idler, the sprocket. */
    static JetMesh.Part wheels(int side, int frame, JetMesh.Part road, JetMesh.Part idl, JetMesh.Part spr) {
        double k = (double) frame / FRAMES;
        // forward travel turns the wheels top-forward: negative about +x
        double aRoad = -k * TWO_PI / 8, aIdler = -k * TWO_PI / 10, aSpr = -k * TWO_PI / SPROCKET_TEETH;
        List<JetMesh.Part> ps = new ArrayList<>();
        for (float z : WHEEL_Z) ps.add(rotX(road, aRoad, 0, WHEEL_Y, z));
        ps.add(rotX(idl, aIdler, 0, IDLER[1], IDLER[0]));
        ps.add(rotX(spr, aSpr, 0, SPROCKET[1], SPROCKET[0]));
        return merge(ps.toArray(new JetMesh.Part[0]));
    }

    // ================================================================== the parts
    public static final JetMesh.Part HULL, LIT, GLASS_PART, TURRET, MANTLET, BARREL_PART;
    public static final JetMesh.Part[] TREAD_R = new JetMesh.Part[FRAMES], TREAD_L = new JetMesh.Part[FRAMES],
            WHEELS_R = new JetMesh.Part[FRAMES], WHEELS_L = new JetMesh.Part[FRAMES];

    static {
        JetMesh.B h = new JetMesh.B(false);
        hull(h);
        JetMesh.B sh = new JetMesh.B(false);
        shell(sh);
        JetMesh.B in = new JetMesh.B(false), lit = new JetMesh.B(false);
        interior(in, lit);
        HULL = merge(h.done(), warp(sh.done()), in.done());
        LIT = lit.done();
        JetMesh.B g = new JetMesh.B(false);
        glass(g);
        GLASS_PART = warp(g.done());
        JetMesh.B tu = new JetMesh.B(false);
        turret(tu);
        TURRET = tu.done();
        JetMesh.B m = new JetMesh.B(false);
        mantlet(m);
        MANTLET = m.done();
        JetMesh.B br = new JetMesh.B(false);
        barrel(br);
        BARREL_PART = br.done();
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
                + BARREL_PART.triangles() + TREAD_R[0].triangles() + TREAD_L[0].triangles() + WHEELS_R[0].triangles() + WHEELS_L[0].triangles();
    }
}
