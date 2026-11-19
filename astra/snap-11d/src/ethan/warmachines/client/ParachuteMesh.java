package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * The parachute (war phase 7): a round canopy 5 blocks across in 16 gores, white and olive by turns, billowing between
 * its seams, with the vent at the top; drawn both inside and out. Sixteen suspension lines run from the skirt to the
 * two risers at the rider's shoulders. Built once around the rider's feet (y 0): the skirt at 4.9, the crown at 6.5.
 * Textured from the soldiers' kit picture (Kit row 2).
 */
public final class ParachuteMesh {
    private ParachuteMesh() {}

    public static final float R = 2.5f, SKIRT_Y = 4.9f, CROWN_Y = 6.5f, RISER_Y = 1.45f;
    static final int GORES = 16, LAT = 7, PER = 3;

    public static final JetMesh.Part CANOPY = canopy(), LINES = lines();

    /** A point on the canopy: lat 0 (skirt) .. 1 (vent), lon in radians; the cloth bulges out between the seams. */
    static float[] point(float lat, double lon, double seamLon) {
        double a = lat * Math.PI / 2 * 0.92;   // 0 at the skirt, near the top at the vent
        double bulge = 1 + 0.05 * Math.sin(Math.PI * Math.min(1, Math.abs(lon - seamLon) / (Math.PI * 2 / GORES))) ;
        float r = (float) (R * Math.cos(a) * bulge * (lat < 0.01f ? 0.97 : 1));
        float y = SKIRT_Y + (CROWN_Y - SKIRT_Y) * (float) Math.sin(a);
        return new float[]{r * (float) Math.sin(lon), y, -r * (float) Math.cos(lon)};
    }

    static JetMesh.Part canopy() {
        JetMesh.B b = new JetMesh.B(false);
        float[] c = {0, SKIRT_Y - 0.8f, 0};
        for (int g = 0; g < GORES; g++) {
            double l0 = Math.PI * 2 * g / GORES;
            float[] uv = g % 2 == 0 ? Kit.CANOPY_W : Kit.CANOPY_O;
            float[][][] rings = new float[LAT + 1][PER + 1][];
            for (int i = 0; i <= LAT; i++)
                for (int j = 0; j <= PER; j++) rings[i][j] = point((float) i / LAT, l0 + Math.PI * 2 / GORES * j / PER, l0);
            for (int side = 0; side < 2; side++)
                for (int i = 0; i < LAT; i++)
                    for (int j = 0; j < PER; j++) {
                        float[][] P = {rings[i][j], rings[i][j + 1], rings[i + 1][j + 1], rings[i + 1][j]};
                        float[][] N = new float[4][];
                        for (int k = 0; k < 4; k++) {
                            float[] n = JetMesh.norm(JetMesh.sub(P[k], c));
                            N[k] = side == 0 ? n : JetMesh.scale(n, -1);
                        }
                        b.quad(P, N, new float[]{(float) j / PER, (float) (j + 1) / PER, (float) (j + 1) / PER, (float) j / PER},
                                new float[]{(float) i / LAT, (float) i / LAT, (float) (i + 1) / LAT, (float) (i + 1) / LAT}, patch(uv));
                    }
            // a seam tape at the gore's edge
            for (int i = 0; i < LAT; i++)
                b.tube(JetMesh.scale(rings[i][0], 1.004f), JetMesh.scale(rings[i + 1][0], 1.004f), 0.025f, 0.025f, 4, patch(Kit.CORD), false, false);
        }
        // the skirt hem
        for (int g = 0; g < GORES * PER; g++) {
            double a0 = Math.PI * 2 * g / (GORES * PER), a1 = Math.PI * 2 * (g + 1) / (GORES * PER);
            int gi = g / PER;
            double seam = Math.PI * 2 * gi / GORES;
            b.tube(point(0, a0, seam), point(0, a1, seam), 0.04f, 0.04f, 5, patch(Kit.CORD), false, false);
        }
        return b.done();
    }

    static JetMesh.Part lines() {
        JetMesh.B b = new JetMesh.B(false);
        for (int g = 0; g < GORES; g++) {
            double lon = Math.PI * 2 * g / GORES;
            float[] top = point(0, lon, lon);
            float side = Math.sin(lon) >= 0 ? 1 : -1;
            float[] riser = {0.22f * side, RISER_Y + 0.55f, 0.02f};
            b.tube(top, riser, 0.012f, 0.012f, 4, patch(Kit.CORD), false, false);
        }
        for (int sd = -1; sd <= 1; sd += 2)   // the risers down to the harness at the shoulders
            b.tube(new float[]{0.22f * sd, RISER_Y + 0.55f, 0.02f}, new float[]{0.20f * sd, RISER_Y, 0.04f}, 0.03f, 0.03f, 6, patch(Kit.HARNESS), true, true);
        return b.done();
    }

    public static int triangles() { return CANOPY.triangles() + LINES.triangles(); }
}
