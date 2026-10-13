package ethan.warmachines;

/**
 * Peace or war (war spec 05). Set by phase 11 (the LAUNCH WAR and CALL OFF buttons); peace by default. In peace no unit of
 * either side targets the other side.
 */
public final class War {
    private War() {}

    private static volatile boolean active;

    public static boolean active() { return active; }

    public static void setActive(boolean on) {
        if (on != active) System.out.println("[war] " + (on ? "WAR: the sides fight" : "peace: nobody targets the other side"));
        active = on;
    }
}
