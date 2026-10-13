package ethan.warmachines.entity;

/** Mesh-space points of the fighter jet shared by the flight/weapons code and the model (no game classes, so both sides can load it). */
public final class JetGeometry {
    private JetGeometry() {}
    /** The two cannons at the wing roots. */
    public static final double[] GUN_L = {-1.22, 1.72, -1.0}, GUN_R = {1.22, 1.72, -1.0};
    /** The 4 missiles on the twin-rail launchers under the pylons, in firing order (left outer, right outer, left inner, right inner). */
    public static final double[][] MISSILE_POS = {{-3.01, 1.10, 1.25}, {3.01, 1.10, 1.25}, {-2.49, 1.10, 1.25}, {2.49, 1.10, 1.25}};
    /** The bomb on the belly rack. */
    public static final double[] BOMB_POS = {0, 0.77, -1.10};
}
