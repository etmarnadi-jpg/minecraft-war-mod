package ethan.warmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;

/**
 * Peace or war (war spec 05). Peace by default. In peace no unit of either side targets the other side.
 * War spec 09: {@link #launch} and {@link #callOff} (the radio, /war, later the command centre's buttons) start and stop it
 * with the chat line, the siren and the scoreboard; {@link #victory} and {@link #defeat} end it with the fanfare or the
 * bell and the 6-line summary. The places (city, base, its gates, the flag, the radar wall) come from phase 10's
 * {@code warwar.sites} file (read at server start, see {@link #loadSites}) or from the setters.
 */
public final class War {
    private War() {}

    private static volatile boolean active;
    /** Game time the war started (for the scoreboard's Time line and the summary). */
    private static volatile long startedAt;
    /** The last war's end: "VICTORY" / "DEFEAT" / "CALLED OFF" (self-test, summary). */
    public static volatile String lastResult = "";
    public static int launches, callOffs, victories, defeats;

    public static boolean active() { return active; }

    /**
     * Ethan, 15 Oct 2026 ("the biggest problem I have is me being left out and everything happening without me"): the sides
     * fight only while he is at the front (or nobody plays: AI-only test wars). In a war without him there, nobody targets,
     * fires at or blasts the other side; the army waits outside the city ({@link WarManager#withHim}).
     */
    public static boolean fighting() { return active && WarManager.withHim(); }

    public static void setActive(boolean on) {
        if (on != active) System.out.println("[war] " + (on ? "WAR: the sides fight" : "peace: nobody targets the other side"));
        active = on;
    }

    public static long startedAt() { return startedAt; }

    /** LAUNCH: war, the chat line, the 10 s siren, the scoreboard. False if already at war. */
    public static boolean launch(MinecraftServer server) {
        if (active) return false;
        setActive(true);
        launches++;
        startedAt = server.overworld().getGameTime();
        lastResult = "";
        server.getPlayerList().broadcastSystemMessage(Component.literal("WAR! The army is moving out.").withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD), false);
        WarSounds.siren(server);
        Medals.warStarted(server);
        return true;
    }

    /** CALL OFF: peace, the chat line, the summary. False if already at peace. */
    public static boolean callOff(MinecraftServer server) {
        if (!active) return false;
        callOffs++;
        server.getPlayerList().broadcastSystemMessage(Component.literal("Call off. The army returns to base.").withStyle(net.minecraft.ChatFormatting.AQUA), false);
        finish(server, "CALLED OFF");
        return true;
    }

    /** The military won (all defenders down, or the keep's flag taken: {@link Flag}). */
    public static void victory(MinecraftServer server, String how) {
        if (!active) return;
        victories++;
        server.getPlayerList().broadcastSystemMessage(Component.literal("VICTORY! " + how).withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD), false);
        WarSounds.fanfare(server, true);
        finish(server, "VICTORY");
    }

    /** The city won. */
    public static void defeat(MinecraftServer server, String how) {
        if (!active) return;
        defeats++;
        server.getPlayerList().broadcastSystemMessage(Component.literal("DEFEAT. " + how).withStyle(net.minecraft.ChatFormatting.DARK_RED, net.minecraft.ChatFormatting.BOLD), false);
        WarSounds.fanfare(server, false);
        finish(server, "DEFEAT");
    }

    private static void finish(MinecraftServer server, String result) {
        lastResult = result;
        long secs = (server.overworld().getGameTime() - startedAt) / 20;
        setActive(false);
        Medals.warEnded(server, result, secs);
        WarSounds.stopAmbience();
    }

    /**
     * Phase 11E: the world closed (or the next one is opening). Nothing of the last world's war carries over: before, the
     * war flag stayed on, so the next world opened in the same game went to war by itself, with the old world's places.
     */
    public static void serverReset() {
        if (active) System.out.println("[war] the world closed during a war: peace for the next world");
        active = false; startedAt = 0; lastResult = "";
        cityCentre = cityGate = null; baseCentre = flag = radarWall = null;
        radarWallFacing = net.minecraft.core.Direction.SOUTH;
        BASE_GATES.clear();
        ethan.warmachines.entity.Helicopter.helipad = null;
        ethan.warmachines.entity.Helicopter.clearAll();
        WarManager.reset();
        Flag.serverReset();
        Militia.reset();
        KeepDefence.reset();
        Sandbags.reset();
        Smoke.clearAll();
        Artillery.serverReset();
        Projectiles.clearAll();
        Shockwaves.clearAll();
        WarSounds.stopAmbience();
        WarBuild.clearSites();
    }

    // ---- the city (phase 6; the builder of phase 10 sets these when it builds the city, the war manager reads them) ----
    private static volatile BlockPos cityCentre, cityGate;

    /** Where the city is: its centre (the keep) and its main gate. Defenders rush military units that come within
     *  {@link ethan.warmachines.entity.VillageDefender#RUSH_RADIUS} blocks of the centre; golems within
     *  {@link Golems#WAR_RADIUS} blocks of it join the war and walk to the gate. Null = no city (the old village and
     *  every golem elsewhere stay out of the war). */
    public static void setCity(BlockPos centre, BlockPos gate) {
        cityCentre = centre;
        cityGate = gate != null ? gate : centre;
        System.out.println("[war] city " + (centre == null ? "cleared" : "centre " + centre.toShortString() + ", gate " + cityGate.toShortString()));
    }

    public static BlockPos cityCentre() { return cityCentre; }
    public static BlockPos cityGate() { return cityGate; }

    // ---- war spec 09: the base, its gates, the keep's flag, the command centre's radar wall ----
    private static volatile BlockPos baseCentre, flag, radarWall;
    private static volatile net.minecraft.core.Direction radarWallFacing = net.minecraft.core.Direction.SOUTH;
    private static final List<BlockPos> BASE_GATES = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void setBase(BlockPos centre, List<BlockPos> gates) {
        baseCentre = centre;
        BASE_GATES.clear();
        if (gates != null) BASE_GATES.addAll(gates);
    }
    public static BlockPos baseCentre() { return baseCentre; }
    public static List<BlockPos> baseGates() { return BASE_GATES; }

    /** The keep's flag (the banner block); null = no flag. */
    public static void setFlag(BlockPos p) { flag = p; Flag.newFlag(); }
    public static BlockPos flag() { return flag; }

    /** The command centre's 3 x 3 map wall: the top-left item frame's block and the way the frames face. */
    public static void setRadarWall(BlockPos topLeft, net.minecraft.core.Direction facing) { radarWall = topLeft; if (facing != null) radarWallFacing = facing; }
    public static BlockPos radarWall() { return radarWall; }
    public static net.minecraft.core.Direction radarWallFacing() { return radarWallFacing; }

    /**
     * Reads {@code warwar.sites} in the game folder (phase 10 writes it). One place per line, "name x y z":
     * {@code city x y z}, {@code citygate x y z}, {@code base x y z}, {@code basegate x y z} (any number),
     * {@code flag x y z}, {@code radarwall x y z facing}, {@code helipad x y z}. Unknown lines are skipped.
     */
    public static void loadSites() {
        var f = WarBuild.sitesFile();   // phase 11E: the open world's own file
        if (!java.nio.file.Files.exists(f)) return;
        try {
            BlockPos city = null, cgate = null, base = null;
            List<BlockPos> gates = new ArrayList<>();
            for (String line : java.nio.file.Files.readAllLines(f)) {
                String[] w = line.trim().split("\\s+");
                if (w.length < 4) continue;
                BlockPos p;
                try { p = new BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3])); }
                catch (NumberFormatException e) { continue; }
                switch (w[0].toLowerCase(java.util.Locale.ROOT)) {
                    case "city" -> city = p;
                    case "citygate" -> cgate = p;
                    case "base" -> base = p;
                    case "basegate" -> gates.add(p);
                    case "flag" -> flag = p;
                    case "radarwall" -> { radarWall = p; if (w.length > 4) { var d = net.minecraft.core.Direction.byName(w[4]); if (d != null) radarWallFacing = d; } }
                    case "helipad" -> ethan.warmachines.entity.Helicopter.helipad = net.minecraft.world.phys.Vec3.atBottomCenterOf(p);
                    default -> {}
                }
            }
            if (city != null) setCity(city, cgate);
            if (base != null || !gates.isEmpty()) setBase(base, gates);
            System.out.println("[war] sites read: city " + city + ", base " + base + ", " + gates.size() + " base gates, flag " + flag + ", radar wall " + radarWall);
        } catch (Exception e) {
            System.out.println("[war] warwar.sites could not be read: " + e);
        }
    }
}
