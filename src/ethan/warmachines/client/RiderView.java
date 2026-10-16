package ethan.warmachines.client;

import ethan.warmachines.PerfStats;
import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.FighterJet;
import ethan.warmachines.entity.GunMount;
import ethan.warmachines.entity.Helicopter;
import ethan.warmachines.entity.Humvee;
import ethan.warmachines.entity.Machine;
import ethan.warmachines.entity.Transport;
import ethan.warmachines.entity.TroopTruck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * War phase 11D, step 0: the view from every seat of every vehicle (Ethan, 14 Oct: "it should be best visibility, and when
 * in the copter and one of the cars and some of the cars there is no visibility").
 * <ul>
 * <li>The rider's own vehicle, in first person only, is drawn without the parts that stand between his eyes and the world:
 * the Humvees' and the truck's windows, pillars, roofs and canvas tops (their glass was drawn solid), the gun Humvee's
 * shield wings for the gunner, the helicopter's glass bubble, window frames, roof and the cockpit seat backs, the big
 * tank's glass-hall frame (posts, ribs, roof beams, gun-port hoops). Everyone else (and the rider in third person) sees the
 * whole vehicle as before.</li>
 * <li>The camera sits a little higher where the eye was level with a door top, the helicopter's instrument panel or the
 * Humvee gun: high enough to look over it, never more than {@link #MAX_LIFT}.</li>
 * <li>A wider field of view in every vehicle seat (eased in and out, never narrower than the player's own setting).</li>
 * <li>No hand in a seat where the hands are on the controls or a mounted gun (driver, pilot, gunner).</li>
 * </ul>
 * Measured by the self-test T-VIS (with and without the vehicle, new and old view).
 */
public final class RiderView {
    private RiderView() {}

    /** Self-test: the vehicle the local player is in (seat, or walking in the big tank) is not drawn at all (the "without" frame). */
    public static volatile boolean hideForTest;
    /** Self-test: the old view (the full vehicle drawn for its rider, the game's own camera and field of view): the "before" frame. */
    public static volatile boolean classicView;

    /** The field of view in a vehicle seat, and the most the camera is lifted. */
    public static final float FOV = 90f;
    public static final double MAX_LIFT = 0.7;
    /** Self-test: frames the hand was not drawn in a seat, the last lift and the last wanted eye height. */
    public static volatile int handHidden;
    public static volatile double lastLift, lastEye;

    private static float seat, seatO;

    /** True when this vehicle is the one the local player sits in (or walks in: the big tank). */
    public static boolean isLocalRidersVehicle(Entity vehicle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || vehicle == null) return false;
        return mc.player.getVehicle() == vehicle || InsideTank.tank() == vehicle;
    }

    /** Self-test only: skip drawing this vehicle entirely. */
    public static boolean hiddenForTest(Entity vehicle) {
        return hideForTest && isLocalRidersVehicle(vehicle);
    }

    /** True when this vehicle is drawn for its own rider looking out in first person: the cut-away parts are used. */
    public static boolean cutFor(Entity vehicle) {
        if (classicView) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getCameraEntity() != mc.player || !mc.options.getCameraType().isFirstPerson()) return false;
        return isLocalRidersVehicle(vehicle);
    }

    /** True when the local player is this gun Humvee's gunner. */
    public static boolean isGunner(Entity vehicle) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && vehicle instanceof Humvee h && h.gun && h.seatNumberOf(mc.player) == Humvee.GUNNER;
    }

    // ------------------------------------------------------------------ the cut-away parts
    /** Which quads of a part to leave out, by the quad's box (lo, hi) and centre (c), in the part's own units. */
    interface Drop { boolean drop(float[] lo, float[] hi, float[] c); }

    private static final Map<String, Map<JetMesh.Part, JetMesh.Part>> CUTS = new java.util.HashMap<>();
    /** Self-test / log: quads left out per rule (the last part cut with it). */
    public static final Map<String, Integer> dropped = new java.util.concurrent.ConcurrentHashMap<>();

    /** A copy of the part without the quads the rule drops; built once per part and rule (the meshes are quads of 4 vertices). */
    static JetMesh.Part cut(JetMesh.Part src, String rule, Drop d) {
        Map<JetMesh.Part, JetMesh.Part> m = CUTS.computeIfAbsent(rule, k -> new IdentityHashMap<>());
        JetMesh.Part got = m.get(src);
        if (got != null) return got;
        float[] v = src.v;
        int stride = 32;   // 4 vertices of 8 floats
        float[] out = new float[v.length];
        int n = 0, gone = 0;
        float[] lo = new float[3], hi = new float[3], c = new float[3];
        for (int q = 0; q + stride <= v.length; q += stride) {
            lo[0] = lo[1] = lo[2] = Float.MAX_VALUE; hi[0] = hi[1] = hi[2] = -Float.MAX_VALUE; c[0] = c[1] = c[2] = 0;
            for (int k = 0; k < 4; k++) for (int a = 0; a < 3; a++) {
                float p = v[q + k * 8 + a];
                lo[a] = Math.min(lo[a], p); hi[a] = Math.max(hi[a], p); c[a] += p * 0.25f;
            }
            if (d.drop(lo, hi, c)) { gone++; continue; }
            System.arraycopy(v, q, out, n, stride);
            n += stride;
        }
        JetMesh.Part p = new JetMesh.Part(java.util.Arrays.copyOf(out, n), n / 8, src.coloured);
        m.put(src, p);
        dropped.merge(rule, gone, Integer::sum);
        return p;
    }

    /** The Humvees (mesh units, before the 1.2 scale): everything that stands up above the beltline (windows, pillars, roof, canvas, bows). */
    private static final float BELT = MotorMesh.BELT;
    private static final Drop HUMVEE = (lo, hi, c) -> lo[1] > BELT - 0.06f && hi[1] > BELT + 0.1f;
    /** The gun Humvee's turret (turret units): the shield's wings, glass and side plates; the ring, post, gun and ammo stay. */
    private static final Drop TURRET = (lo, hi, c) -> c[1] > 0.3f && (c[2] < -0.75f || Math.abs(c[0]) > 0.6f);
    /** The truck: the cab's windows, roof, visor and mirrors, its back wall, the canvas and bows over the bed. */
    private static final Drop TRUCK = (lo, hi, c) -> (lo[1] > 1.88f && hi[1] > 2.0f) || (Math.abs(c[2] + 1.70f) < 0.012f && c[1] > 1.9f && hi[1] > 3.0f)
            || (Math.abs(c[0] - 1.05f) < 0.15f && Math.abs(c[2] + 1.75f) < 0.15f && hi[1] > 2.5f);   // the exhaust stack behind the cab
    /** The helicopter (its own units): over the cockpit and the cabin, everything that reaches up past the pilot's eye
     *  (the roof, the cockpit roof, the engine housing and mast on it, the window frames, the cockpit seat backs); the
     *  instrument panel and glare shield, the floor, the door guns' arms and the tail boom stay. Whole pieces go (a piece
     *  that starts above the floor and reaches up there), so nothing is left half cut. */
    private static final float HELI_TAIL = HeliMesh.gz(2.55f);
    private static final Drop HELI = (lo, hi, c) -> c[2] < HELI_TAIL && hi[1] > 2.9f && (lo[1] > 1.6f || c[1] > 2.38f);
    /** Phase 14 (withme run 17's pictures: at the Captain's ramp gun his eyes are above the top of the ramp's opening, and
     *  looking out he saw the inside of the tail cone, a dark ring round the boom, straight over his sights): for the
     *  Captain's helicopter also the tail cone behind the ramp gun (above the ramp; the gun's post, the ramp, the boom
     *  and the fin stay). Vis runs 4 and 5: with only the cone gone the boom and fin hung in the sky over his sights, cut
     *  off at the front; so the whole tail behind the ramp goes from his own view (the cone, the boom, the fin, the
     *  stabiliser, the tail rotor in {@link HeliRenderer}); the ramp and the gun's post stay. */
    private static final float CONE_FROM = 3.55f;
    private static final Drop HELI_CAPTAIN = (lo, hi, c) -> HELI.drop(lo, hi, c) || c[2] > CONE_FROM && hi[1] > 1.3f;
    /** The big tank's glass hall: the posts, ribs and bars, the roof beams, top edges and spine, the inner turret ring, the gun-port hoops. */
    private static final Drop BIG_TANK = (lo, hi, c) -> {
        float gx = 6.75f;
        boolean inHall = Math.abs(c[0]) < gx + 0.25f && c[2] > -14.0f && c[2] < 14.8f;
        if (!inHall) return false;
        if (lo[1] > BigTank.SILL_Y - 0.01f && c[1] < BigTank.CEIL_Y + 0.3f && (hi[1] - lo[1] > 0.5f || lo[1] >= BigTank.CEIL_Y - 0.3f)) return true;
        for (double[] p : BigTank.MG_PIVOT) {
            float sd = Math.signum((float) p[0]);
            if (Math.abs(c[0] - sd * gx) < 0.2f && Math.abs(Math.hypot(c[1] - (p[1] + 0.15), c[2] - p[2]) - 0.62) < 0.12) return true;
        }
        return false;
    };

    public static JetMesh.Part humvee(JetMesh.Part p) { return cut(p, "humvee", HUMVEE); }
    public static JetMesh.Part turret(JetMesh.Part p) { return cut(p, "turret", TURRET); }
    public static JetMesh.Part truck(JetMesh.Part p) { return cut(p, "truck", TRUCK); }
    public static JetMesh.Part heli(JetMesh.Part p) { return cut(p, "heli", HELI); }
    public static JetMesh.Part heliCaptain(JetMesh.Part p) { return cut(p, "heli-captain", HELI_CAPTAIN); }
    public static JetMesh.Part bigTank(JetMesh.Part p) { return cut(p, "bigtank", BIG_TANK); }

    /** Builds the cut-away parts at start-up (not on the first frame a player sits in a vehicle). */
    public static void warmUp() {
        long t0 = System.nanoTime();
        humvee(MotorMesh.HUMVEE_BODY); humvee(MotorMesh.HUMVEE_HARDTOP); humvee(MotorMesh.HUMVEE_TROOP);
        turret(MotorMesh.HUMVEE_TURRET); truck(MotorMesh.TRUCK);
        heli(HeliMesh.BODY); heliCaptain(HeliMesh.BODY_CAPTAIN); heli(HeliMesh.INSIDE); heliCaptain(HeliMesh.INSIDE_CAPTAIN);
        bigTank(BigTankMesh.HULL);
        System.out.println("[warmachines] rider views ready in " + (System.nanoTime() - t0) / 1_000_000 + " ms, quads left out: " + dropped);
    }

    // ------------------------------------------------------------------ the camera
    /** The local player's vehicle when he looks out of it in first person (not the jet: JetView has its own camera), or null. */
    static Entity ridden(Minecraft mc) {
        if (classicView || mc.player == null || mc.getCameraEntity() != mc.player || !mc.options.getCameraType().isFirstPerson()) return null;
        Entity v = mc.player.getVehicle();
        if (v instanceof FighterJet || !(v instanceof Machine)) return null;
        return v;
    }

    /**
     * The height (blocks above the vehicle's origin) the rider's eye should be at least, so he looks over what is right in
     * front of it; NaN = leave the camera where the game puts it.
     */
    static double wantEye(Entity v, LocalPlayer p) {
        int s = v instanceof Machine m ? m.seatNumberOf(p) : -1;
        if (v instanceof Humvee h) {
            if (h.gun && s == Humvee.GUNNER) return 3.45;   // over the gun's spade grips and sights, not behind them
            return s <= 1 ? 2.10 : 2.15;                    // over the door tops
        }
        if (v instanceof TroopTruck) return s <= 1 ? 2.85 : 3.30;   // over the dashboard and the nose; over the bed's sides
        if (v instanceof Helicopter h) return s == 0 ? 3.10 : s >= h.firstCabinSeat() ? 3.20 : Double.NaN;   // over the glare shield and the panel
        return Double.NaN;
    }

    /** Called after the game placed the camera (not the jet): the camera's new position, or null to leave it. */
    public static Vec3 align(Entity camEntity, Vec3 pos, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!(camEntity instanceof LocalPlayer p) || pos == null) return null;
        Entity v = ridden(mc);
        if (v == null) return null;
        long t0 = System.nanoTime();
        double want = wantEye(v, p);
        Vec3 r = null;
        lastLift = 0;
        if (!Double.isNaN(want)) {
            double vy = Mth.lerp(partial, v.yo, v.getY());
            double eye = pos.y - vy;
            lastEye = eye;
            double lift = Mth.clamp(want - eye, 0.0, MAX_LIFT);
            if (lift > 0.001) { r = pos.add(0, lift, 0); lastLift = lift; }
        }
        PerfStats.CLIENT.add("rider-view", t0);
        return r;
    }

    /** End of each client tick: ease the wider field of view in and out (half a second). */
    public static void tick(Minecraft mc) {
        seatO = seat;
        float want = ridden(mc) != null ? 1f : 0f;
        seat += Mth.clamp(want - seat, -0.1f, 0.1f);
    }

    /** The field of view: the game's own, blended toward {@link #FOV} while in a vehicle seat (never narrower than his own). */
    public static float fov(float partial, float vanilla) {
        float s = Mth.lerp(partial, seatO, seat);
        if (s <= 0.0005f || classicView || vanilla >= FOV) return vanilla;
        return Mth.lerp(s, vanilla, FOV);
    }

    /** True when no hand or held item is drawn: the rider's hands are on the controls or on a mounted gun. */
    public static boolean hideHand(Minecraft mc) {
        if (classicView || mc.player == null) return false;
        Entity v = mc.player.getVehicle();
        if (!(v instanceof Machine m) || v instanceof FighterJet) return false;
        if (m.getControllingPassenger() == mc.player) return true;
        if (v instanceof GunMount g && (g.isGunSeat(mc.player) || g.isDriverSeat(mc.player))) return true;
        if (v instanceof Transport && m.seatNumberOf(mc.player) == 0) return true;
        // a passenger: his hand is down unless he holds a gun to fire from the seat (a tank or car item in the hand
        // filled the lower right of the passengers' view)
        return !(mc.player.getMainHandItem().getItem() instanceof ethan.warmachines.item.GunItem);
    }
}
