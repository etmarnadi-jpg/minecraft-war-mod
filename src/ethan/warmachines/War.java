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

    // ---- the city (phase 6; the builder of phase 10 sets these when it builds the city, the war manager reads them) ----
    private static volatile net.minecraft.core.BlockPos cityCentre, cityGate;

    /** Where the city is: its centre (the keep) and its main gate. Defenders rush military units that come within
     *  {@link ethan.warmachines.entity.VillageDefender#RUSH_RADIUS} blocks of the centre; golems within
     *  {@link Golems#WAR_RADIUS} blocks of it join the war and walk to the gate. Null = no city (the old village and
     *  every golem elsewhere stay out of the war). Not saved: whoever builds or loads the city sets it. */
    public static void setCity(net.minecraft.core.BlockPos centre, net.minecraft.core.BlockPos gate) {
        cityCentre = centre;
        cityGate = gate != null ? gate : centre;
        System.out.println("[war] city " + (centre == null ? "cleared" : "centre " + centre.toShortString() + ", gate " + cityGate.toShortString()));
    }

    public static net.minecraft.core.BlockPos cityCentre() { return cityCentre; }
    public static net.minecraft.core.BlockPos cityGate() { return cityGate; }
}
