package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * Phase 11C, the fast-rope (Ethan: the paratroopers slide down a rope from each side door): a thick olive rope one block
 * long from y 0 down to y -1 (the renderer stretches it to the ground), and the two short steel arms above the side doors
 * it hangs from, in the helicopter's mesh units. Textured from the soldiers' kit picture (the harness webbing and steel).
 */
public final class RopeMesh {
    private RopeMesh() {}

    public static final float R = 0.055f;
    public static final JetMesh.Part ROPE = rope(), ARMS = arms();

    static JetMesh.Part rope() {
        JetMesh.B b = new JetMesh.B(false);
        b.tube(new float[]{0, 0, 0}, new float[]{0, -1, 0}, R, R, 6, patch(Kit.HARNESS), true, true);
        return b.done();
    }

    static JetMesh.Part arms() {
        JetMesh.B b = new JetMesh.B(false);
        float y = (float) ethan.warmachines.entity.Helicopter.ROPE_Y, z = (float) ethan.warmachines.entity.Helicopter.ROPE_Z,
                x = (float) ethan.warmachines.entity.Helicopter.ROPE_X;
        for (int sd = -1; sd <= 1; sd += 2) {
            b.tube(new float[]{sd * 1.55f, y + 0.12f, z}, new float[]{sd * (x + 0.08f), y + 0.12f, z}, 0.06f, 0.06f, 6, patch(Kit.STEEL), true, true);
            // the hook block the rope hangs from
            b.tube(new float[]{sd * x, y + 0.12f, z}, new float[]{sd * x, y - 0.02f, z}, 0.09f, 0.07f, 6, patch(Kit.GUNMETAL), true, true);
        }
        return b.done();
    }

    public static int triangles() { return ROPE.triangles() + ARMS.triangles(); }
}
