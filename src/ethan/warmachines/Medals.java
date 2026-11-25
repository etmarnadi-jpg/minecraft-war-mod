package ethan.warmachines;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * War spec 09: kills, medals and the WAR scoreboard.
 * <ul>
 * <li>Every enemy the player kills (his bullets, shells, rockets, blasts: the kill credit of the damage) counts; a city
 *   siege engine counts as a vehicle destroyed; a kill 100+ blocks away is a long kill; a kill from aboard the jet or a
 *   helicopter (any seat) is an air kill. Villagers do not count.</li>
 * <li>Medals (each once, kept for good): Bronze Star 10 kills, Silver Star 30, Gold Star 75, Tank Buster 3 vehicles,
 *   Sharpshooter 5 long kills, Flag Taker (took the keep), Ace 15 air kills. Each comes with a chat line, a title on the
 *   screen and a firework over him.</li>
 * <li>Kept in {@code warmedals.json} in the game folder; {@code /war score} prints them.</li>
 * <li>While the war runs every player sees a "WAR" sidebar (Military units, City fighters, Your kills, Time), refreshed every
 *   20 ticks. It is sent to each player directly, so nothing is written into the world's own scoreboard.</li>
 * <li>When the war ends each player gets a 6-line summary in chat.</li>
 * </ul>
 */
public final class Medals {
    private Medals() {}

    public static final String OBJ = "warwar";
    public static final double LONG_KILL = 100;

    public static final class Stats {
        public String name = "";
        public int kills, vehicles, longKills, airKills, flags;
        public List<String> medals = new ArrayList<>();
    }

    private static final Map<UUID, Stats> STATS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> WAR_KILLS = new ConcurrentHashMap<>();
    private static final Map<UUID, List<String>> WAR_MEDALS = new ConcurrentHashMap<>();
    private static final Set<UUID> SIDEBAR = ConcurrentHashMap.newKeySet();
    private static boolean loaded, dirty;
    /** This war: city fighters the military killed, military units the city killed. */
    public static int militaryKills, cityKills;
    /** Self-test: the last summary lines, medals given, the sidebar lines last sent, files written. */
    public static final List<String> lastSummary = new ArrayList<>();
    public static int medalsGiven, filesWritten, sidebarUpdates;
    public static volatile String lastMedal = "";
    public static volatile int lastMilitaryUnits, lastCityFighters;

    public static Stats stats(ServerPlayer p) {
        load();
        Stats s = STATS.computeIfAbsent(p.getUUID(), k -> new Stats());
        s.name = p.getName().getString();
        return s;
    }

    public static int warKills(ServerPlayer p) { return WAR_KILLS.getOrDefault(p.getUUID(), 0); }

    private static java.nio.file.Path file() { return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("warmedals.json"); }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!java.nio.file.Files.exists(file())) return;
            var type = new com.google.gson.reflect.TypeToken<Map<String, Stats>>() {}.getType();
            Map<String, Stats> m = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(file()), type);
            if (m != null) m.forEach((k, v) -> { if (v.medals == null) v.medals = new ArrayList<>(); STATS.put(UUID.fromString(k), v); });
        } catch (Exception e) { System.out.println("[war] warmedals.json could not be read: " + e); }
    }

    public static synchronized void save() {
        if (!dirty) return;
        dirty = false;
        try {
            Map<String, Stats> m = new LinkedHashMap<>();
            STATS.forEach((k, v) -> m.put(k.toString(), v));
            java.nio.file.Files.writeString(file(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(m));
            filesWritten++;
        } catch (Exception e) { System.out.println("[war] warmedals.json could not be written: " + e); }
    }

    /** Every death: who gets the credit (ServerLivingEntityEvents.AFTER_DEATH). */
    public static void onDeath(LivingEntity victim, DamageSource source) {
        if (victim.level().isClientSide()) return;
        Side.Team vt = Side.of(victim);
        if (vt == Side.Team.NONE || victim instanceof net.minecraft.world.entity.npc.villager.AbstractVillager) return;
        Entity killer = source.getEntity();
        Side.Team kt = Side.of(killer);
        if (War.active()) {
            if (vt == Side.Team.CITY && kt == Side.Team.MILITARY) militaryKills++;
            if (vt == Side.Team.MILITARY && kt == Side.Team.CITY) cityKills++;
        }
        if (vt == Side.Team.CITY && killer instanceof ServerPlayer p) credit(p, victim);
    }

    /** One enemy killed by this player. */
    public static void credit(ServerPlayer p, LivingEntity victim) {
        Stats s = stats(p);
        s.kills++;
        WAR_KILLS.merge(p.getUUID(), 1, Integer::sum);
        if (victim instanceof ethan.warmachines.entity.SiegeEngine) s.vehicles++;
        if (victim.distanceTo(p) >= LONG_KILL) s.longKills++;
        // phase 14: from any seat (since 15 Oct he never flies: the AI pilot does, he rides and fires the guns; counting only
        // kills at the controls left the Ace medal out of reach)
        if (p.getVehicle() instanceof ethan.warmachines.entity.FighterJet || p.getVehicle() instanceof ethan.warmachines.entity.Helicopter)
            s.airKills++;
        dirty = true;
        check(p, s);
    }

    /** The keep was taken with this player there. */
    public static void flagTaken(ServerPlayer p) {
        Stats s = stats(p);
        s.flags++;
        dirty = true;
        check(p, s);
    }

    /** Ethan, 16 Oct 2026: he struck the last blow on the King of Stonehaven. */
    public static void kingSlain(ServerPlayer p) {
        award(p, stats(p), "Kingslayer", "slew the King of Stonehaven");
    }

    private static void check(ServerPlayer p, Stats s) {
        if (s.kills >= 10) award(p, s, "Bronze Star", "10 kills");
        if (s.kills >= 30) award(p, s, "Silver Star", "30 kills");
        if (s.kills >= 75) award(p, s, "Gold Star", "75 kills");
        if (s.vehicles >= 3) award(p, s, "Tank Buster", "3 vehicles destroyed");
        if (s.longKills >= 5) award(p, s, "Sharpshooter", "5 kills at 100+ blocks");
        if (s.flags >= 1) award(p, s, "Flag Taker", "took the keep");
        if (s.airKills >= 15) award(p, s, "Ace", "15 kills from the jet or a helicopter");
    }

    private static void award(ServerPlayer p, Stats s, String medal, String why) {
        if (s.medals.contains(medal)) return;
        s.medals.add(medal);
        WAR_MEDALS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(medal);
        medalsGiven++;
        lastMedal = medal;
        dirty = true;
        save();
        p.level().getServer().getPlayerList().broadcastSystemMessage(Component.literal(p.getName().getString() + " earned the " + medal + " (" + why + ")")
                .withStyle(ChatFormatting.GOLD), false);
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 60, 20));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(Component.literal(why).withStyle(ChatFormatting.WHITE)));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal(medal.toUpperCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        firework((ServerLevel) p.level(), p.position().add(0, 1, 0), new int[]{0xFFD700, 0xFFFFFF}, 1);
        System.out.println("[war] medal: " + p.getName().getString() + " " + medal + " (" + why + ")");
    }

    /** A firework rocket going up from this point (the medals and the victory). */
    public static void firework(ServerLevel l, Vec3 at, int[] colors, int flight) {
        var ints = new it.unimi.dsi.fastutil.ints.IntArrayList(colors);
        var boom = new net.minecraft.world.item.component.FireworkExplosion(net.minecraft.world.item.component.FireworkExplosion.Shape.LARGE_BALL,
                ints, new it.unimi.dsi.fastutil.ints.IntArrayList(new int[]{0xFFFFFF}), true, true);
        var st = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FIREWORK_ROCKET);
        st.set(net.minecraft.core.component.DataComponents.FIREWORKS, new net.minecraft.world.item.component.Fireworks(flight, List.of(boom)));
        l.addFreshEntity(new net.minecraft.world.entity.projectile.FireworkRocketEntity(l, st, at.x, at.y, at.z, false));
    }

    // ------------------------------------------------------------------ the war's start and end
    public static void warStarted(MinecraftServer server) {
        load();
        WAR_KILLS.clear();
        WAR_MEDALS.clear();
        militaryKills = 0;
        cityKills = 0;
    }

    public static void warEnded(MinecraftServer server, String result, long secs) {
        lastSummary.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            List<String> mine = WAR_MEDALS.getOrDefault(p.getUUID(), List.of());
            String[] lines = {
                    "==== THE WAR IS OVER: " + result + " ====",
                    "Time: " + clock(secs),
                    "The army's kills: " + militaryKills + " city fighters",
                    "The city's kills: " + cityKills + " of our units",
                    "Your kills: " + warKills(p),
                    "Medals earned: " + (mine.isEmpty() ? "none this war" : String.join(", ", mine))};
            ChatFormatting[] style = {ChatFormatting.GOLD, ChatFormatting.WHITE, ChatFormatting.GREEN, ChatFormatting.RED, ChatFormatting.AQUA, ChatFormatting.YELLOW};
            for (int i = 0; i < lines.length; i++) p.sendSystemMessage(Component.literal(lines[i]).withStyle(style[i]));
            if (lastSummary.isEmpty()) lastSummary.addAll(List.of(lines));
            System.out.println("[war] summary for " + p.getName().getString() + ": " + String.join(" | ", lines));
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) hideSidebar(p);
        SIDEBAR.clear();
        dirty = true;
        save();
    }

    static String clock(long secs) { return String.format(java.util.Locale.ROOT, "%d:%02d", secs / 60, secs % 60); }

    // ------------------------------------------------------------------ the sidebar
    private static final String[] LINES = {"Military units", "City fighters", "Your kills", "Time"};
    private static Objective objective;

    private static Objective objective() {
        if (objective == null)
            objective = new Objective(new net.minecraft.world.scores.Scoreboard(), OBJ, ObjectiveCriteria.DUMMY,
                    Component.literal("WAR").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), ObjectiveCriteria.RenderType.INTEGER, false, null);
        return objective;
    }

    private static void hideSidebar(ServerPlayer p) {
        if (!SIDEBAR.contains(p.getUUID())) return;
        p.connection.send(new ClientboundSetObjectivePacket(objective(), ClientboundSetObjectivePacket.METHOD_REMOVE));
    }

    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        if (now % 100 == 0 && dirty) save();
        if (!War.active() || now % 20 != 0) return;
        long t0 = System.nanoTime();
        int mil = 0, city = 0;
        for (ServerLevel l : server.getAllLevels())
            for (Entity e : l.getAllEntities()) {
                if (!(e instanceof LivingEntity le) || !le.isAlive() || e instanceof net.minecraft.world.entity.player.Player
                        || e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager) continue;
                Side.Team t = Side.of(e);
                if (t == Side.Team.MILITARY) mil++;
                else if (t == Side.Team.CITY) city++;
            }
        lastMilitaryUnits = mil;
        lastCityFighters = city;
        String time = clock((now - War.startedAt()) / 20);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (SIDEBAR.add(p.getUUID())) {
                p.connection.send(new ClientboundSetObjectivePacket(objective(), ClientboundSetObjectivePacket.METHOD_ADD));
                p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, objective()));
            }
            String[] vals = {String.valueOf(mil), String.valueOf(city), String.valueOf(warKills(p)), time};
            for (int i = 0; i < LINES.length; i++)
                p.connection.send(new ClientboundSetScorePacket(LINES[i], OBJ, LINES.length - i, Optional.empty(),
                        Optional.of(new FixedFormat(Component.literal(vals[i]).withStyle(i == 3 ? ChatFormatting.YELLOW : ChatFormatting.WHITE)))));
        }
        sidebarUpdates++;
        PerfStats.SERVER.add("war-scoreboard", t0);
    }

    /** A player leaves: his sidebar is gone with him. */
    public static void forget(UUID id) { SIDEBAR.remove(id); }

    /** /war score */
    public static List<String> scoreLines(ServerPlayer p) {
        Stats s = stats(p);
        List<String> out = new ArrayList<>();
        out.add("== " + s.name + ": " + s.kills + " kills, " + s.vehicles + " vehicles destroyed, " + s.longKills + " long kills, " + s.airKills + " air kills, keep taken " + s.flags + " ==");
        out.add("This war: " + warKills(p) + " kills" + (War.active() ? " (the war is on, " + clock((p.level().getGameTime() - War.startedAt()) / 20) + ")" : ""));
        out.add("Medals: " + (s.medals.isEmpty() ? "none yet (Bronze Star at 10 kills)" : String.join(", ", new LinkedHashSet<>(s.medals))));
        return out;
    }

    /** Self-test: forget this player's lifetime numbers (the test world starts clean). */
    public static void resetFor(ServerPlayer p) {
        STATS.remove(p.getUUID());
        WAR_KILLS.remove(p.getUUID());
        WAR_MEDALS.remove(p.getUUID());
        dirty = true;
    }

}
