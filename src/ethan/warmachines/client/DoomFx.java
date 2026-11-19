package ethan.warmachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ethan.warmachines.entity.Ordnance;
import net.minecraft.util.Mth;

/**
 * Ethan, 16 Oct 2026 ("the power blasts and the balls of doom and the attacks of doom should look exactly like in
 * Fortnite"): Doctor Doom's arcane magic, drawn glowing (additive, full bright) by {@link OrdnanceRenderer}:
 * <ul>
 * <li>DOOM_ORB, an arcane missile: a white-hot core in a green ball in a soft green halo, two rings spinning round it,
 *   green lightning crackling off it and a fading trail behind;</li>
 * <li>DOOM_GIGA, the Mystical Gigabomb: the same, colossal, with three runic rings and more lightning, pulsing;</li>
 * <li>DOOM_BURST: a ball of arcane energy blowing out and fading, a white flash at first, lightning flung outward;</li>
 * <li>DOOM_RING: the shockwave running out over the ground, a low glowing wall that sinks as it goes;</li>
 * <li>DOOM_CIRCLE: the magic circle he casts from: two rings, rune marks between them, a six-pointed star, turning.</li>
 * </ul>
 * Local space: the shot's path along -z (the trail along +z); the circle faces along z; the ring lies flat.
 */
public final class DoomFx {
    private DoomFx() {}

    /** Self-test: effects drawn. */
    public static int drawn;

    /**
     * Two passes (16 Oct 2026: drawn only additive they washed out to white against the sky): pass 0 the coloured magic,
     * blended, so the green stays green ({@code RenderTypes.debugQuads()}); pass 1 the glow round it, additive
     * ({@code RenderTypes.lightning()}). Each piece says which pass it belongs to.
     */
    private static int pass;
    private static boolean glowPiece;

    public static void draw(int kind, float size, int life, float age, PoseStack.Pose p, VertexConsumer vc, int pass) {
        DoomFx.pass = pass;
        glowPiece = false;
        if (pass == 0) drawn++;
        switch (kind) {
            case Ordnance.DOOM_ORB -> orb(p, vc, size, age, false);
            case Ordnance.DOOM_GIGA -> orb(p, vc, size, age, true);
            case Ordnance.DOOM_BURST -> burst(p, vc, size, age / Math.max(1, life));
            case Ordnance.DOOM_RING -> ring(p, vc, size, age / Math.max(1, life));
            case Ordnance.DOOM_CIRCLE -> circle(p, vc, size, age, life);
            default -> {}
        }
    }

    // ------------------------------------------------------------------ pieces
    private static void v(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, float r, float g, float b, float a) {
        if (glowPiece != (pass == 1)) return;
        if (pass == 1) vc.addVertex(p, x, y, z).setColor(r * a, g * a, b * a, a);
        else vc.addVertex(p, x, y, z).setColor(r, g, b, a);
    }

    /** A ball, centre 0, radius rad, one colour (additive: thicker at the middle, so it glows). */
    static void sphere(PoseStack.Pose p, VertexConsumer vc, float rad, float r, float g, float b, float a, int nl, int nm) {
        for (int i = 0; i < nl; i++) {
            double la0 = -Math.PI / 2 + Math.PI * i / nl, la1 = -Math.PI / 2 + Math.PI * (i + 1) / nl;
            for (int j = 0; j < nm; j++) {
                double lo0 = 2 * Math.PI * j / nm, lo1 = 2 * Math.PI * (j + 1) / nm;
                float[][] q = {pt(la0, lo0, rad), pt(la0, lo1, rad), pt(la1, lo1, rad), pt(la1, lo0, rad)};
                for (float[] c : q) v(p, vc, c[0], c[1], c[2], r, g, b, a);
            }
        }
    }

    private static float[] pt(double la, double lo, float r) {
        return new float[]{(float) (Math.cos(la) * Math.cos(lo)) * r, (float) Math.sin(la) * r, (float) (Math.cos(la) * Math.sin(lo)) * r};
    }

    /** A flat band round the axis (ax: 0 = in the x-y plane, facing z; 1 = in the x-z plane, flat), radii r0..r1. */
    static void band(PoseStack.Pose p, VertexConsumer vc, int ax, float r0, float r1, float off, float r, float g, float b, float a0, float a1, int n) {
        for (int j = 0; j < n; j++) {
            double t0 = 2 * Math.PI * j / n, t1 = 2 * Math.PI * (j + 1) / n;
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0), c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            if (ax == 0) {
                v(p, vc, c0 * r0, s0 * r0, off, r, g, b, a0); v(p, vc, c1 * r0, s1 * r0, off, r, g, b, a0);
                v(p, vc, c1 * r1, s1 * r1, off, r, g, b, a1); v(p, vc, c0 * r1, s0 * r1, off, r, g, b, a1);
            } else {
                v(p, vc, c0 * r0, off, s0 * r0, r, g, b, a0); v(p, vc, c1 * r0, off, s1 * r0, r, g, b, a0);
                v(p, vc, c1 * r1, off, s1 * r1, r, g, b, a1); v(p, vc, c0 * r1, off, s0 * r1, r, g, b, a1);
            }
        }
    }

    /** A thick line from a to b (two crossed quads, so it shows from every side). */
    static void line(PoseStack.Pose p, VertexConsumer vc, float[] a, float[] b, float w, float r, float g, float bl, float al) {
        float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        float[] s1 = JetMesh.norm(JetMesh.cross(new float[]{dx, dy, dz}, Math.abs(dy) > 0.9f * Math.sqrt(dx * dx + dy * dy + dz * dz) ? new float[]{1, 0, 0} : new float[]{0, 1, 0}));
        float[] s2 = JetMesh.norm(JetMesh.cross(new float[]{dx, dy, dz}, s1));
        for (float[] s : new float[][]{s1, s2}) {
            v(p, vc, a[0] - s[0] * w, a[1] - s[1] * w, a[2] - s[2] * w, r, g, bl, al);
            v(p, vc, a[0] + s[0] * w, a[1] + s[1] * w, a[2] + s[2] * w, r, g, bl, al);
            v(p, vc, b[0] + s[0] * w, b[1] + s[1] * w, b[2] + s[2] * w, r, g, bl, al);
            v(p, vc, b[0] - s[0] * w, b[1] - s[1] * w, b[2] - s[2] * w, r, g, bl, al);
        }
    }

    /** Lightning: n jagged arcs from radius r0 out to r1, new every two ticks. */
    static void bolts(PoseStack.Pose p, VertexConsumer vc, int n, float r0, float r1, float w, int seed, float a) {
        java.util.Random rnd = new java.util.Random(seed * 7919L);
        for (int k = 0; k < n; k++) {
            float[] d = JetMesh.norm(new float[]{(float) rnd.nextGaussian(), (float) rnd.nextGaussian(), (float) rnd.nextGaussian()});
            float[] prev = JetMesh.scale(d, r0);
            int segs = 5;
            for (int i = 1; i <= segs; i++) {
                float t = r0 + (r1 - r0) * i / segs;
                float j = (r1 - r0) * 0.16f;
                float[] q = {d[0] * t + (float) rnd.nextGaussian() * j, d[1] * t + (float) rnd.nextGaussian() * j, d[2] * t + (float) rnd.nextGaussian() * j};
                line(p, vc, prev, q, w * (1.2f - 0.15f * i), 0.62f, 1f, 0.62f, a);
                prev = q;
            }
        }
    }

    // ------------------------------------------------------------------ the effects
    static void orb(PoseStack.Pose p, VertexConsumer vc, float s, float age, boolean giga) {
        float pulse = 1f + (giga ? 0.07f : 0.05f) * Mth.sin(age * 1.3f);
        float r = 0.5f * s * pulse;
        // inside out (each layer is blended over the one inside it): the white-hot core, the green ball, the green haze
        sphere(p, vc, r * 0.55f, 0.92f, 1.0f, 0.90f, 1.0f, 6, 10);
        sphere(p, vc, r, 0.12f, 0.95f, 0.30f, 0.62f, 8, 14);
        sphere(p, vc, r * 1.35f, 0.05f, 0.75f, 0.20f, 0.30f, 8, 14);
        glowPiece = true;                                               // the soft glow round it (additive)
        sphere(p, vc, r * 2.0f, 0.06f, 0.55f, 0.16f, 0.22f, 8, 14);
        glowPiece = false;
        // the rings turning round it
        int rings = giga ? 3 : 2;
        for (int k = 0; k < rings; k++) {
            PoseStack.Pose q = p.copy();
            q.rotate(new org.joml.Quaternionf().rotateXYZ(age * (0.21f + 0.07f * k) + k * 1.1f, age * (0.13f + 0.05f * k) + k * 2.0f, k * 0.7f));
            band(q, vc, 0, r * 1.45f, r * (giga ? 1.62f : 1.55f), 0f, 0.25f, 1f, 0.40f, 0.85f, 0.85f, 28);
            if (giga) for (int t = 0; t < 16; t++) {   // rune marks on the giant's rings
                double a = 2 * Math.PI * t / 16;
                float c = (float) Math.cos(a), sn = (float) Math.sin(a);
                line(q, vc, new float[]{c * r * 1.66f, sn * r * 1.66f, 0}, new float[]{c * r * 1.80f, sn * r * 1.80f, 0}, 0.03f * s, 0.45f, 1f, 0.55f, 0.9f);
            }
        }
        // the lightning crackling off it
        bolts(p, vc, giga ? 7 : 3, r * 0.8f, r * (giga ? 2.6f : 2.2f), 0.025f * s, (int) (age / 2), 0.9f);
        // the trail behind it
        int n = 12;
        float len = (giga ? 2.5f : 4.5f) * s;
        for (int j = 0; j < n; j++) {
            double t0 = 2 * Math.PI * j / n, t1 = 2 * Math.PI * (j + 1) / n;
            float c0 = (float) Math.cos(t0) * r * 1.1f, s0 = (float) Math.sin(t0) * r * 1.1f, c1 = (float) Math.cos(t1) * r * 1.1f, s1 = (float) Math.sin(t1) * r * 1.1f;
            v(p, vc, c0, s0, 0, 0.15f, 0.95f, 0.35f, 0.55f); v(p, vc, c1, s1, 0, 0.15f, 0.95f, 0.35f, 0.55f);
            v(p, vc, 0, 0, len, 0.05f, 0.6f, 0.2f, 0f); v(p, vc, 0, 0, len, 0.05f, 0.6f, 0.2f, 0f);
        }
    }

    static void burst(PoseStack.Pose p, VertexConsumer vc, float s, float f) {
        f = Mth.clamp(f, 0f, 1f);
        float grow = 1f - (1f - f) * (1f - f) * (1f - f);
        float fade = (float) Math.pow(1f - f, 1.4);
        float r = s * (0.25f + 0.75f * grow);
        if (f < 0.35f) sphere(p, vc, s * 0.45f * (1f - f / 0.35f), 0.95f, 1f, 0.95f, 1f, 8, 12);   // the white flash
        sphere(p, vc, r * 0.8f, 0.15f, 1.0f, 0.35f, 0.55f * fade, 10, 16);
        sphere(p, vc, r, 0.05f, 0.80f, 0.22f, 0.35f * fade, 10, 16);
        band(p, vc, 1, r * 0.9f, r * 1.15f, 0f, 0.3f, 1f, 0.45f, 0.9f * fade, 0f, 40);              // its edge running out flat
        glowPiece = true;
        sphere(p, vc, r * 1.25f, 0.06f, 0.6f, 0.18f, 0.25f * fade, 10, 16);                       // the glow round it
        glowPiece = false;
        bolts(p, vc, 6, r * 0.3f, r * 1.25f, 0.035f * Math.max(1f, s * 0.25f), (int) (f * 12), fade);
    }

    static void ring(PoseStack.Pose p, VertexConsumer vc, float s, float f) {
        f = Mth.clamp(f, 0f, 1f);
        float grow = 1f - (1f - f) * (1f - f);
        float fade = 1f - f;
        float r = Math.max(0.3f, s * grow);
        band(p, vc, 1, r - 1.6f, r, 0.15f, 0.1f, 1f, 0.3f, 0f, 0.9f * fade, 64);                   // the bright front over the ground
        band(p, vc, 1, r, r + 0.5f, 0.15f, 0.5f, 1f, 0.6f, 0.9f * fade, 0f, 64);
        // a low glowing wall that sinks as it goes
        float h = 1.6f * fade;
        int n = 64;
        for (int j = 0; j < n; j++) {
            double t0 = 2 * Math.PI * j / n, t1 = 2 * Math.PI * (j + 1) / n;
            float c0 = (float) Math.cos(t0) * r, s0 = (float) Math.sin(t0) * r, c1 = (float) Math.cos(t1) * r, s1 = (float) Math.sin(t1) * r;
            v(p, vc, c0, 0.1f, s0, 0.15f, 1f, 0.35f, 0.8f * fade); v(p, vc, c1, 0.1f, s1, 0.15f, 1f, 0.35f, 0.8f * fade);
            v(p, vc, c1, h, s1, 0.1f, 0.7f, 0.25f, 0f); v(p, vc, c0, h, s0, 0.1f, 0.7f, 0.25f, 0f);
        }
    }

    static void circle(PoseStack.Pose p, VertexConsumer vc, float s, float age, int life) {
        float a = Math.min(1f, age / 2f) * Mth.clamp((life - age) / 3f, 0f, 1f);
        if (a <= 0f) return;
        PoseStack.Pose q = p.copy();
        q.rotate(new org.joml.Quaternionf().rotateZ(age * 0.12f));
        band(q, vc, 0, s * 0.94f, s, 0f, 0.2f, 1f, 0.38f, a, a, 48);
        band(q, vc, 0, s * 0.80f, s * 0.84f, 0f, 0.2f, 1f, 0.38f, a, a, 48);
        band(q, vc, 0, s * 0.36f, s * 0.40f, 0f, 0.2f, 1f, 0.38f, a, a, 32);
        for (int t = 0; t < 24; t++) {   // the rune marks between the outer rings
            double an = 2 * Math.PI * t / 24;
            float c = (float) Math.cos(an), sn = (float) Math.sin(an);
            float r0 = s * (t % 3 == 0 ? 0.85f : 0.87f), r1 = s * (t % 3 == 0 ? 0.93f : 0.90f);
            line(q, vc, new float[]{c * r0, sn * r0, 0}, new float[]{c * r1, sn * r1, 0}, 0.018f * s, 0.4f, 1f, 0.5f, a);
        }
        for (int tri = 0; tri < 2; tri++)   // the six-pointed star
            for (int k = 0; k < 3; k++) {
                double a0 = Math.PI / 2 + tri * Math.PI + 2 * Math.PI * k / 3, a1 = Math.PI / 2 + tri * Math.PI + 2 * Math.PI * (k + 1) / 3;
                line(q, vc, new float[]{(float) Math.cos(a0) * s * 0.80f, (float) Math.sin(a0) * s * 0.80f, 0},
                        new float[]{(float) Math.cos(a1) * s * 0.80f, (float) Math.sin(a1) * s * 0.80f, 0}, 0.02f * s, 0.25f, 1f, 0.4f, a);
            }
        glowPiece = true;
        band(q, vc, 0, 0f, s * 0.3f, 0f, 0.6f, 1f, 0.7f, 0.8f * a, 0.1f * a, 24);   // the glow in the middle
        band(q, vc, 0, s * 0.9f, s * 1.08f, 0f, 0.1f, 0.8f, 0.3f, 0.4f * a, 0f, 48);
        glowPiece = false;
    }
}
