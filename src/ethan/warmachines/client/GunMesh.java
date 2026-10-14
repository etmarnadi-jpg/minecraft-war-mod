package ethan.warmachines.client;

import static ethan.warmachines.client.JetMesh.patch;

/**
 * The three guns in real 3D (war spec 05 ADDED 3/4), used by the soldiers and by the player's held items:
 * <ul>
 * <li>AK: wooden stock and handguard, black steel receiver with the dust cover, pistol grip, curved magazine, gas tube,
 * front sight and muzzle brake;</li>
 * <li>the rotary machine gun: motor and receiver, a carry handle on top and a second T handle over the barrel collar, an ammo
 * box with its belt feed on the right side (away from the gunner), and the six-barrel cluster with three clamps (a separate part that spins);</li>
 * <li>the pistol: slide, frame, grip, trigger guard.</li>
 * </ul>
 * Gun space, in blocks: +x right, +y up, -z toward the muzzle. Origin: the AK and the pistol at the grip's top (where the
 * trigger hand holds); the machine gun at the top of its carry handle (where the rear hand holds). Textured from
 * {@link Kit#TEXTURE} (the same patches in the camo and black kit pictures).
 */
public final class GunMesh {
    private GunMesh() {}

    /** Drawn scale (the meshes are built a little large and drawn at these sizes). */
    public static final float AK_SCALE = 0.82f, MG_SCALE = 0.9f, PISTOL_SCALE = 1.0f;
    /** A soldier's pistol is drawn larger than life: Minecraft's 4-pixel fists would otherwise swallow a true-size pistol. */
    public static final float SOLDIER_PISTOL_SCALE = 1.6f;
    /** A soldier's AK: 1.4x thicker and taller than the player's (magazine, stock and barrel readable from 20 blocks) but
     *  only 1.22x longer, so the grip stays close enough to the shoulder for a bent trigger arm. The machine gun 1.33x. */
    public static final float SOLDIER_AK_XY = 1.15f, SOLDIER_AK_Z = 1.0f, SOLDIER_MG_SCALE = 1.2f;
    /** The AK: the butt plate's back and the front of the handguard (where the other hand holds), gun space before AK_SCALE. */
    public static final float AK_BUTT_Z = 0.41f, AK_HANDGUARD_Z = -0.33f, AK_MUZZLE_Z = -0.67f, AK_BORE_Y = 0.045f;
    /** The machine gun: the barrel cluster's axis height, the front handle's z, the muzzles' z (before MG_SCALE). */
    public static final float MG_AXIS_Y = -0.19f, MG_FRONT_HANDLE_Z = -0.165f, MG_MUZZLE_Z = -0.95f, MG_BARREL_R = 0.05f;
    public static final float PISTOL_MUZZLE_Z = -0.16f;

    /** The sniper rifle (war spec 08): its muzzle and bore height, the front of its fore-end, the drawn scale. */
    public static final float SNIPER_MUZZLE_Z = -1.0f, SNIPER_BORE_Y = 0.04f, SNIPER_FORE_Z = -0.36f, SNIPER_SCALE = 0.85f;
    /** The spade grips on the Humvee's mounted machine gun: the two grips' centres (gun space, +-x). */
    public static final float SPADE_X = 0.14f, SPADE_Y = MG_AXIS_Y - 0.03f, SPADE_Z = 0.40f;

    public static final JetMesh.Part AK = ak(), MG_BODY = mgBody(), MG_BARRELS = mgBarrels(), PISTOL = pistol(), FLASH = flash(),
            SNIPER = sniper(), MG_SPADES = mgSpades();

    public static int triangles() {
        return AK.triangles() + MG_BODY.triangles() + MG_BARRELS.triangles() + PISTOL.triangles() + SNIPER.triangles() + MG_SPADES.triangles();
    }

    // ------------------------------------------------------------------ sniper rifle (war spec 08)
    /**
     * A bolt-action sniper rifle: the long olive stock with its thumbhole grip, raised cheek piece and the butt pad, the
     * action with the bolt handle on the right, a long scope on two rings with its turrets and lens caps, the heavy
     * free-floating barrel with a muzzle brake, the folding bipod under the fore-end. Origin at the grip's top, as the AK.
     */
    static JetMesh.Part sniper() {
        JetMesh.B b = new JetMesh.B(false);
        // the stock: butt, the comb with the cheek piece, the grip, the fore-end
        loftCapped(b, new float[][][]{rect(0.028f, -0.02f, 0.06f, 0.08f), rect(0.03f, -0.06f, 0.075f, 0.25f), rect(0.033f, -0.1f, 0.075f, 0.44f)}, Kit.SNIPER);
        b.box(v(-0.036f, -0.105f, 0.44f), v(0.036f, 0.08f, 0.47f), patch(Kit.GRIP));                    // the recoil pad
        b.box(v(-0.024f, 0.075f, 0.22f), v(0.024f, 0.098f, 0.40f), patch(Kit.SNIPER));                  // the cheek piece
        loftCapped(b, new float[][][]{
                {v(-0.02f, 0f, 0.03f), v(0.02f, 0f, 0.03f), v(0.02f, 0f, 0.08f), v(-0.02f, 0f, 0.08f)},
                {v(-0.021f, -0.12f, 0.07f), v(0.021f, -0.12f, 0.07f), v(0.021f, -0.12f, 0.12f), v(-0.021f, -0.12f, 0.12f)}}, Kit.SNIPER);
        loftCapped(b, new float[][][]{rect(0.03f, -0.03f, 0.03f, 0.08f), rect(0.03f, -0.035f, 0.03f, -0.20f), rect(0.026f, -0.03f, 0.028f, SNIPER_FORE_Z)}, Kit.SNIPER);
        // the action, the bolt handle, the magazine, the trigger guard
        b.tube(v(0, 0.045f, 0.09f), v(0, 0.045f, -0.18f), 0.026f, 0.026f, 10, patch(Kit.GUNMETAL), true, true);
        b.tube(v(0.02f, 0.05f, 0.04f), v(0.08f, 0.02f, 0.06f), 0.008f, 0.008f, 6, patch(Kit.GUNMETAL), false, false);
        b.ellipsoid(v(0.085f, 0.018f, 0.062f), 0.016f, 0.016f, 0.016f, -90, 90, 0, 360, 4, 8, patch(Kit.GUNMETAL));
        b.box(v(-0.022f, -0.09f, -0.12f), v(0.022f, -0.03f, -0.04f), patch(Kit.MAG));
        b.box(v(-0.007f, -0.05f, -0.03f), v(0.007f, -0.04f, 0.04f), patch(Kit.STEEL));
        // the barrel (heavy, tapering) and its muzzle brake
        b.tube(v(0, SNIPER_BORE_Y, -0.18f), v(0, SNIPER_BORE_Y, SNIPER_MUZZLE_Z + 0.07f), 0.019f, 0.015f, 10, patch(Kit.GUNMETAL), false, false);
        b.tube(v(0, SNIPER_BORE_Y, SNIPER_MUZZLE_Z + 0.07f), v(0, SNIPER_BORE_Y, SNIPER_MUZZLE_Z), 0.022f, 0.022f, 10, patch(Kit.PARK), true, true);
        b.box(v(-0.024f, SNIPER_BORE_Y - 0.006f, SNIPER_MUZZLE_Z + 0.02f), v(0.024f, SNIPER_BORE_Y + 0.006f, SNIPER_MUZZLE_Z + 0.05f), patch(Kit.GUNMETAL));
        // the scope: the tube, the bell at each end, two rings, the elevation and windage turrets, the lenses
        float sy = 0.13f;
        b.tube(v(0, sy, 0.13f), v(0, sy, -0.24f), 0.022f, 0.022f, 12, patch(Kit.SCOPE), false, false);
        b.tube(v(0, sy, 0.13f), v(0, sy, 0.19f), 0.022f, 0.03f, 12, patch(Kit.SCOPE), false, true);
        b.tube(v(0, sy, -0.24f), v(0, sy, -0.33f), 0.025f, 0.038f, 12, patch(Kit.SCOPE), false, true);
        b.tube(v(0, sy, 0.192f), v(0, sy, 0.195f), 0.026f, 0.026f, 12, patch(Kit.SCOPE_LENS), false, true);
        b.tube(v(0, sy, -0.332f), v(0, sy, -0.335f), 0.034f, 0.034f, 12, patch(Kit.SCOPE_LENS), false, true);
        for (float z : new float[]{0.04f, -0.15f}) {
            b.box(v(-0.03f, 0.065f, z - 0.015f), v(0.03f, sy - 0.01f, z + 0.015f), patch(Kit.GUNMETAL));
            b.tube(v(0, sy, z - 0.016f), v(0, sy, z + 0.016f), 0.028f, 0.028f, 12, patch(Kit.GUNMETAL), true, true);
        }
        b.tube(v(0, sy + 0.02f, -0.05f), v(0, sy + 0.045f, -0.05f), 0.016f, 0.016f, 10, patch(Kit.SCOPE), false, true);
        b.tube(v(0.02f, sy, -0.05f), v(0.045f, sy, -0.05f), 0.016f, 0.016f, 10, patch(Kit.SCOPE), false, true);
        // the bipod, legs folded forward under the fore-end
        for (int sx = -1; sx <= 1; sx += 2)
            b.tube(v(sx * 0.02f, -0.04f, SNIPER_FORE_Z + 0.03f), v(sx * 0.03f, -0.055f, SNIPER_FORE_Z - 0.20f), 0.008f, 0.007f, 6, patch(Kit.PARK), true, true);
        b.box(v(-0.03f, -0.05f, SNIPER_FORE_Z + 0.01f), v(0.03f, -0.03f, SNIPER_FORE_Z + 0.05f), patch(Kit.PARK));
        return b.done();
    }

    // ------------------------------------------------------------------ the mounted gun's spade grips (war spec 08)
    /** Behind the machine gun's motor: the back plate, two spade grips (one each side) on arms, the butterfly trigger. */
    static JetMesh.Part mgSpades() {
        JetMesh.B b = new JetMesh.B(false);
        float ay = MG_AXIS_Y;
        b.box(v(-0.17f, ay - 0.07f, 0.29f), v(0.17f, ay + 0.07f, 0.33f), patch(Kit.GUNMETAL));
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * SPADE_X;
            b.tube(v(x, ay, 0.31f), v(x, ay - 0.03f, SPADE_Z - 0.01f), 0.016f, 0.016f, 8, patch(Kit.STEEL), false, false);
            b.tube(v(x, SPADE_Y - 0.09f, SPADE_Z), v(x, SPADE_Y + 0.09f, SPADE_Z), 0.028f, 0.028f, 10, patch(Kit.GRIP), true, true);
            b.tube(v(x, SPADE_Y + 0.09f, SPADE_Z), v(x, SPADE_Y + 0.09f, 0.31f), 0.012f, 0.012f, 6, patch(Kit.STEEL), false, false);
            b.tube(v(x, SPADE_Y - 0.09f, SPADE_Z), v(x, SPADE_Y - 0.09f, 0.31f), 0.012f, 0.012f, 6, patch(Kit.STEEL), false, false);
        }
        // the butterfly trigger between the grips
        b.box(v(-0.06f, SPADE_Y - 0.01f, 0.33f), v(0.06f, SPADE_Y + 0.03f, 0.36f), patch(Kit.STEEL));
        // the ring sight on top of the receiver
        b.tube(v(0, -0.05f, -0.06f), v(0, 0.06f, -0.06f), 0.008f, 0.008f, 6, patch(Kit.STEEL), false, false);
        b.tube(v(0, 0.08f, -0.064f), v(0, 0.08f, -0.056f), 0.04f, 0.04f, 14, patch(Kit.STEEL), true, true);
        return b.done();
    }

    private static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }

    /** A box section with corners at y0..y1, half width hw, at z: four points (for lofts). */
    private static float[][] rect(float hw, float y0, float y1, float z) {
        return new float[][]{v(-hw, y1, z), v(hw, y1, z), v(hw, y0, z), v(-hw, y0, z)};
    }

    private static void loftCapped(JetMesh.B b, float[][][] rings, float[] r) {
        b.loft(rings, true, patch(r), false, false);
        b.cap(rings[0], JetMesh.norm(JetMesh.sub(centre(rings[0]), centre(rings[1]))), patch(r));
        b.cap(rings[rings.length - 1], JetMesh.norm(JetMesh.sub(centre(rings[rings.length - 1]), centre(rings[rings.length - 2]))), patch(r));
    }

    private static float[] centre(float[][] ring) {
        float[] c = new float[3];
        for (float[] p : ring) { c[0] += p[0]; c[1] += p[1]; c[2] += p[2]; }
        return JetMesh.scale(c, 1f / ring.length);
    }

    // ------------------------------------------------------------------ AK
    static JetMesh.Part ak() {
        JetMesh.B b = new JetMesh.B(false);
        // receiver (black steel) with the rounded dust cover on top and the rear sight block
        b.box(v(-0.033f, -0.005f, -0.20f), v(0.033f, 0.07f, 0.125f), patch(Kit.GUNMETAL));
        b.tube(v(0, 0.068f, 0.125f), v(0, 0.068f, -0.17f), 0.03f, 0.03f, 10, patch(Kit.PARK), true, true);
        b.box(v(-0.02f, 0.07f, -0.215f), v(0.02f, 0.105f, -0.17f), patch(Kit.GUNMETAL));
        b.box(v(-0.006f, 0.105f, -0.205f), v(0.006f, 0.115f, -0.185f), patch(Kit.STEEL));
        // charging handle on the right
        b.box(v(0.033f, 0.03f, -0.10f), v(0.06f, 0.045f, -0.085f), patch(Kit.STEEL));
        // wooden stock: slim at the receiver, taller and dropped at the butt
        loftCapped(b, new float[][][]{rect(0.026f, 0.0f, 0.07f, 0.12f), rect(0.028f, -0.03f, 0.068f, 0.25f), rect(0.033f, -0.075f, 0.062f, 0.40f)}, Kit.WOOD);
        b.box(v(-0.035f, -0.078f, 0.40f), v(0.035f, 0.065f, 0.415f), patch(Kit.GUNMETAL));   // butt plate
        // pistol grip (dark), slanted back
        loftCapped(b, new float[][][]{
                {v(-0.021f, 0f, 0.03f), v(0.021f, 0f, 0.03f), v(0.021f, 0f, 0.085f), v(-0.021f, 0f, 0.085f)},
                {v(-0.022f, -0.13f, 0.075f), v(0.022f, -0.13f, 0.075f), v(0.022f, -0.13f, 0.13f), v(-0.022f, -0.13f, 0.13f)}}, Kit.GRIP);
        // trigger guard and trigger
        b.box(v(-0.008f, -0.045f, -0.03f), v(0.008f, -0.035f, 0.035f), patch(Kit.STEEL));
        b.box(v(-0.008f, -0.045f, -0.035f), v(0.008f, -0.005f, -0.025f), patch(Kit.STEEL));
        b.box(v(-0.004f, -0.035f, 0.0f), v(0.004f, -0.005f, 0.01f), patch(Kit.STEEL));
        // the curved magazine (the AK's banana): sections along a curve down and forward
        float[][] mc = {{-0.005f, -0.10f}, {-0.06f, -0.112f}, {-0.115f, -0.135f}, {-0.165f, -0.168f}, {-0.205f, -0.207f}};
        float[][][] mag = new float[mc.length][][];
        for (int i = 0; i < mc.length; i++) {
            float dy, dz;
            if (i == 0) { dy = mc[1][0] - mc[0][0]; dz = mc[1][1] - mc[0][1]; }
            else { dy = mc[i][0] - mc[i - 1][0]; dz = mc[i][1] - mc[i - 1][1]; }
            float l = (float) Math.sqrt(dy * dy + dz * dz);
            float ny = -dz / l, nz = dy / l;   // across the curve
            float half = 0.034f + 0.004f * i;
            float hw = 0.02f;
            float y = mc[i][0], z = mc[i][1];
            mag[i] = new float[][]{v(-hw, y + ny * half, z + nz * half), v(hw, y + ny * half, z + nz * half), v(hw, y - ny * half, z - nz * half), v(-hw, y - ny * half, z - nz * half)};
        }
        loftCapped(b, mag, Kit.MAG);
        // lower handguard (wood) around the barrel, upper handguard over the gas tube
        loftCapped(b, new float[][][]{rect(0.031f, -0.01f, 0.07f, -0.20f), rect(0.031f, -0.005f, 0.07f, -0.30f), rect(0.028f, 0.0f, 0.066f, -0.42f)}, Kit.WOOD);
        loftCapped(b, new float[][][]{rect(0.021f, 0.07f, 0.108f, -0.215f), rect(0.019f, 0.07f, 0.104f, -0.36f)}, Kit.WOOD);
        b.box(v(-0.03f, -0.012f, -0.43f), v(0.03f, 0.075f, -0.415f), patch(Kit.GUNMETAL));   // handguard retainer
        // gas tube and gas block, barrel, front sight and muzzle brake
        b.tube(v(0, 0.088f, -0.36f), v(0, 0.088f, -0.47f), 0.013f, 0.013f, 8, patch(Kit.PARK), false, true);
        b.box(v(-0.018f, 0.03f, -0.475f), v(0.018f, 0.1f, -0.445f), patch(Kit.GUNMETAL));
        b.tube(v(0, AK_BORE_Y, -0.42f), v(0, AK_BORE_Y, -0.62f), 0.0135f, 0.0135f, 8, patch(Kit.PARK), false, false);
        b.box(v(-0.016f, 0.025f, -0.59f), v(0.016f, 0.065f, -0.56f), patch(Kit.GUNMETAL));
        b.box(v(-0.005f, 0.065f, -0.583f), v(0.005f, 0.105f, -0.573f), patch(Kit.GUNMETAL));   // front sight post
        b.tube(v(0, AK_BORE_Y, -0.62f), v(0, AK_BORE_Y, AK_MUZZLE_Z), 0.019f, 0.017f, 8, patch(Kit.GUNMETAL), true, true);
        return b.done();
    }

    // ------------------------------------------------------------------ rotary machine gun
    static JetMesh.Part mgBody() {
        JetMesh.B b = new JetMesh.B(false);
        float ay = MG_AXIS_Y;
        // receiver housing and the motor behind it
        b.box(v(-0.072f, ay - 0.085f, -0.13f), v(0.072f, -0.085f, 0.16f), patch(Kit.GUNMETAL));
        b.tube(v(0, ay, 0.16f), v(0, ay, 0.27f), 0.062f, 0.055f, 14, patch(Kit.PARK), false, true);
        b.tube(v(0, ay + 0.0f, 0.27f), v(0, ay, 0.30f), 0.03f, 0.03f, 10, patch(Kit.STEEL), false, true);
        // the rotor housing at the front of the receiver (does not turn)
        b.tube(v(0, ay, -0.13f), v(0, ay, -0.20f), 0.085f, 0.085f, 16, patch(Kit.PARK), true, true);
        // carry handle on top (the rear hand): a long bar along the gun on two posts, longer than a fist so both ends show
        b.tube(v(0, 0f, 0.16f), v(0, 0f, -0.12f), 0.03f, 0.03f, 10, patch(Kit.GRIP), true, true);
        b.tube(v(0, -0.087f, 0.145f), v(0, 0f, 0.145f), 0.018f, 0.018f, 8, patch(Kit.STEEL), false, false);
        b.tube(v(0, -0.087f, -0.105f), v(0, 0f, -0.105f), 0.018f, 0.018f, 8, patch(Kit.STEEL), false, false);
        // the T handle (the front hand) on a post on top of the rotor housing, its bar across the gun
        float fz = MG_FRONT_HANDLE_Z;
        b.tube(v(0, ay + 0.08f, fz), v(0, -0.01f, fz), 0.02f, 0.018f, 8, patch(Kit.STEEL), false, false);
        b.tube(v(-0.17f, 0f, fz), v(0.17f, 0f, fz), 0.03f, 0.03f, 10, patch(Kit.GRIP), true, true);
        // trigger grip under the rear handle and the trigger button
        b.box(v(-0.02f, -0.035f, 0.02f), v(0.02f, -0.012f, 0.05f), patch(Kit.STEEL));
        // ammo box on the right side (gun +x), its lid, and the feed chute into the receiver with rounds in it
        b.box(v(0.085f, ay - 0.17f, -0.06f), v(0.25f, ay + 0.03f, 0.15f), patch(Kit.AMMOBOX));
        b.box(v(0.083f, ay + 0.03f, -0.065f), v(0.252f, ay + 0.045f, 0.155f), patch(Kit.PARK));
        b.box(v(0.15f, ay - 0.12f, -0.07f), v(0.19f, ay - 0.04f, -0.06f), patch(Kit.STEEL));   // latch
        JetMesh.hose(b, new float[][]{{0.17f, ay + 0.045f, 0.04f}, {0.15f, ay + 0.10f, 0.03f}, {0.10f, ay + 0.09f, 0.02f}, {0.07f, ay + 0.05f, 0.01f}}, 0.026f, patch(Kit.BELT));
        return b.done();
    }

    /** The six barrels round the axis, the spindle and the three clamps: the part that spins. Axis = z, at x = y = 0. */
    static JetMesh.Part mgBarrels() {
        JetMesh.B b = new JetMesh.B(false);
        float z0 = -0.20f, z1 = MG_MUZZLE_Z;
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6;
            float x = (float) Math.sin(a) * MG_BARREL_R, y = (float) Math.cos(a) * MG_BARREL_R;
            b.tube(v(x, y, z0), v(x, y, z1), 0.0165f, 0.0155f, 8, patch(Kit.STEEL), false, true);
            b.tube(v(x, y, z1 + 0.004f), v(x, y, z1 - 0.004f), 0.0075f, 0.0075f, 6, patch(Kit.GUNMETAL), false, true);   // the dark bore at the muzzle
        }
        b.tube(v(0, 0, z0), v(0, 0, z1 + 0.04f), 0.02f, 0.02f, 8, patch(Kit.PARK), false, true);
        for (float cz : new float[]{-0.40f, -0.62f, -0.87f}) {
            float w = cz < -0.8f ? 0.03f : 0.022f;
            b.tube(v(0, 0, cz + w), v(0, 0, cz - w), 0.073f, 0.073f, 18, patch(Kit.GUNMETAL), true, true);
        }
        // a marker stripe on one barrel so the spin reads even at a glance
        b.box(v(-0.006f, MG_BARREL_R + 0.012f, -0.50f), v(0.006f, MG_BARREL_R + 0.02f, -0.30f), patch(Kit.BRASS));
        return b.done();
    }

    // ------------------------------------------------------------------ pistol
    static JetMesh.Part pistol() {
        JetMesh.B b = new JetMesh.B(false);
        b.box(v(-0.017f, 0.012f, -0.155f), v(0.017f, 0.055f, 0.03f), patch(Kit.GUNMETAL));        // slide
        b.box(v(-0.0175f, 0.036f, -0.06f), v(0.0175f, 0.05f, -0.01f), patch(Kit.PARK));           // ejection port side
        b.box(v(-0.015f, -0.008f, -0.13f), v(0.015f, 0.014f, 0.02f), patch(Kit.PARK));             // frame and dust cover
        b.box(v(-0.005f, 0.055f, -0.15f), v(0.005f, 0.066f, -0.14f), patch(Kit.STEEL));          // front sight
        b.box(v(-0.012f, 0.055f, 0.012f), v(0.012f, 0.066f, 0.024f), patch(Kit.STEEL));          // rear sight
        loftCapped(b, new float[][][]{
                {v(-0.018f, 0f, -0.01f), v(0.018f, 0f, -0.01f), v(0.018f, 0f, 0.035f), v(-0.018f, 0f, 0.035f)},
                {v(-0.019f, -0.11f, 0.01f), v(0.019f, -0.11f, 0.01f), v(0.019f, -0.11f, 0.062f), v(-0.019f, -0.11f, 0.062f)}}, Kit.GRIP);
        b.box(v(-0.006f, -0.035f, -0.06f), v(0.006f, -0.028f, -0.005f), patch(Kit.PARK));       // trigger guard
        b.box(v(-0.006f, -0.035f, -0.065f), v(0.006f, -0.005f, -0.058f), patch(Kit.PARK));
        b.tube(v(0, 0.035f, -0.155f), v(0, 0.035f, PISTOL_MUZZLE_Z), 0.008f, 0.008f, 6, patch(Kit.GUNMETAL), false, true);
        return b.done();
    }

    // ------------------------------------------------------------------ muzzle flash (full bright, coloured): a star of
    // crossed petals and a short cone, pointing along -z from the origin, length 1
    static JetMesh.Part flash() {
        JetMesh.B b = new JetMesh.B(true);
        float[] hot = {1f, 0.95f, 0.7f, 1f}, mid = {1f, 0.62f, 0.15f, 0.9f}, end = {1f, 0.35f, 0.05f, 0f};
        for (int k = 0; k < 4; k++) {
            double a = Math.PI * k / 4;
            float cx = (float) Math.cos(a), cy = (float) Math.sin(a);
            float w = 0.22f;
            b.cquad(new float[][]{v(0, 0, 0), v(cx * w, cy * w, -0.35f), v(0, 0, -1f), v(-cx * w, -cy * w, -0.35f)},
                    new float[][]{hot, mid, end, mid});
        }
        for (int k = 0; k < 6; k++) {   // the side burst of the muzzle brake
            double a = Math.PI * 2 * k / 6;
            float cx = (float) Math.cos(a), cy = (float) Math.sin(a);
            b.cquad(new float[][]{v(0, 0, -0.05f), v(cx * 0.35f - cy * 0.06f, cy * 0.35f + cx * 0.06f, -0.12f), v(cx * 0.45f, cy * 0.45f, -0.1f), v(cx * 0.35f + cy * 0.06f, cy * 0.35f - cx * 0.06f, -0.12f)},
                    new float[][]{hot, mid, end, mid});
        }
        return b.done();
    }
}
