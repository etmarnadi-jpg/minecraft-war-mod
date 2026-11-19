package ethan.warmachines;

import ethan.warmachines.entity.Helicopter;
import ethan.warmachines.entity.Soldier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * War spec 09: the Command Radio's four orders. V (while the radio is in the hand) picks the next one, the use key sends it.
 * The chosen order shows on a line above the hotbar while the radio is held (client: RadarHud).
 * <ol>
 * <li>LAUNCH WAR / CALL OFF ({@link War#launch}, {@link War#callOff})</li>
 * <li>ARTILLERY STRIKE at the crosshair ({@link Artillery})</li>
 * <li>CAPTAIN: calls his helicopter; while it is up, each use gives the next order FOLLOW, ATTACK CITY, RETURN</li>
 * <li>REINFORCE: 6 soldiers (2 riflemen, 2 gunners, a medic, a sniper) come from the nearest base gate and walk to him;
 *   cooldown 60 s, not while 40 or more soldiers the radio brought are alive (its own squads, tagged)</li>
 * </ol>
 * /war launch|stop|status|artillery|captain|reinforce|score do the same.
 */
public final class Radio {
    private Radio() {}

    public static final String[] MODES = {"LAUNCH WAR / CALL OFF", "ARTILLERY STRIKE", "CAPTAIN'S HELICOPTER", "REINFORCE"};
    public static final int REINFORCE_COOLDOWN = 1200, SOLDIER_LIMIT = 40, REINFORCE_N = 6;
    /** Every soldier the radio's REINFORCE brought (the limit counts only these). */
    public static final String SQUAD_TAG = "warmachines_radio_squad";
    private static final Helicopter.Order[] ORDERS = {Helicopter.Order.FOLLOW_PLAYER, Helicopter.Order.ATTACK_CITY, Helicopter.Order.RETURN_BASE};

    private static final Map<UUID, Integer> MODE = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> ORDER = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> REINFORCE_READY = new ConcurrentHashMap<>();
    private static final Map<UUID, RadioPayload> SHOWN = new ConcurrentHashMap<>();
    /** Self-test: each mode's uses, the log of what the radio did, the last reinforcement's soldiers. */
    public static final int[] used = new int[4];
    public static final List<String> log = new ArrayList<>();
    public static final List<Soldier> lastSquad = new ArrayList<>();
    public static int cycles, reinforceRefused;

    public static int mode(ServerPlayer p) { return MODE.getOrDefault(p.getUUID(), 0); }
    public static void setMode(ServerPlayer p, int m) { MODE.put(p.getUUID(), Math.floorMod(m, 4)); show(p, true); }

    public static boolean holding(ServerPlayer p) { return p.getMainHandItem().is(ModItems.COMMAND_RADIO); }

    public static boolean has(ServerPlayer p) {
        if (holding(p) || p.getOffhandItem().is(ModItems.COMMAND_RADIO)) return true;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ModItems.COMMAND_RADIO)) return true;
        return false;
    }

    private static void note(String s) {
        synchronized (log) { log.add(s); if (log.size() > 100) log.remove(0); }
        System.out.println("[war] radio: " + s);
    }

    /** V with the radio in the hand: the next order. */
    public static void cycle(ServerPlayer p) {
        int m = Math.floorMod(mode(p) + 1, 4);
        MODE.put(p.getUUID(), m);
        cycles++;
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.4f, 1.6f);
        note("mode " + (m + 1) + " " + MODES[m]);
        show(p, true);
    }

    /** The use key: carry out the chosen order. */
    public static void use(ServerPlayer p) {
        int m = mode(p);
        used[m]++;
        MinecraftServer server = p.level().getServer();
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.5f, 1.8f);
        switch (m) {
            case 0 -> { if (War.active()) War.callOff(server); else War.launch(server); note(War.active() ? "LAUNCH" : "CALL OFF"); }
            case 1 -> note("artillery " + (Artillery.call(p) != null ? "called" : "refused"));
            case 2 -> captain(p);
            default -> reinforce(p);
        }
        show(p, true);
    }

    /** CAPTAIN: call it, or give it the next order. */
    public static void captain(ServerPlayer p) {
        Helicopter h = Helicopter.captainOf(p);
        // phase 11F: the Captain waiting on the base's helipad (parked, he is not aboard) is called to him like a new one
        if (h == null || h.mode() == Helicopter.Mode.PARKED && p.getVehicle() != h) {
            h = Helicopter.callCaptain(p);
            if (h != null) { ORDER.put(p.getUUID(), -1); p.sendSystemMessage(Component.literal("Captain: on my way to you").withStyle(ChatFormatting.AQUA)); note("captain called"); }
            else note("captain refused");
            return;
        }
        // Ethan, 15 Oct 2026 ("the captain isn't coming to me"): a second press while it is still on its way used to switch it to FOLLOW,
        // which stopped it where it was; now it just says it is coming
        if (h.mode() == Helicopter.Mode.CALL && p.getVehicle() != h) {
            p.sendSystemMessage(Component.literal(String.format(java.util.Locale.ROOT, "Captain: already on my way, %d blocks", (int) h.distanceTo(p))).withStyle(ChatFormatting.AQUA));
            note("captain already coming");
            return;
        }
        int o = Math.floorMod(ORDER.getOrDefault(p.getUUID(), -1) + 1, ORDERS.length);
        ORDER.put(p.getUUID(), o);
        h.radioOrder(ORDERS[o]);
        String name = switch (ORDERS[o]) { case FOLLOW_PLAYER -> "FOLLOW"; case ATTACK_CITY -> "ATTACK CITY"; case RETURN_BASE -> "RETURN TO BASE"; };
        p.sendSystemMessage(Component.literal("Captain: order " + name).withStyle(ChatFormatting.AQUA));
        note("captain order " + name);
    }

    public static int reinforceLeft(ServerPlayer p) {
        long r = REINFORCE_READY.getOrDefault(p.getUUID(), 0L) - p.level().getGameTime();
        return r > 0 ? (int) ((r + 19) / 20) : 0;
    }

    /** REINFORCE: 6 soldiers from the nearest base gate (no base yet: 30 blocks behind him), walking to him. */
    public static List<Soldier> reinforce(ServerPlayer p) {
        ServerLevel l = (ServerLevel) p.level();
        int cd = reinforceLeft(p);
        if (cd > 0) { reinforceRefused++; p.sendSystemMessage(Component.literal("Reinforcements: not ready, " + cd + " s"), true); note("reinforce refused (cooldown)"); return List.of(); }
        // phase 14: only the radio's own squads count (the limit counted every soldier in the world: the War world's base
        // guards, drivers, gunners and aircrew are 110+, so REINFORCE was refused there every time, in war and in peace)
        int alive = 0;
        for (ServerLevel lv : l.getServer().getAllLevels())
            for (var e : lv.getAllEntities()) if (e instanceof Soldier s && s.isAlive() && s.entityTags().contains(SQUAD_TAG)) alive++;
        if (alive + REINFORCE_N > SOLDIER_LIMIT) {
            reinforceRefused++;
            p.sendSystemMessage(Component.literal("Reinforcements: " + alive + " soldiers already out (limit " + SOLDIER_LIMIT + ")"), true);
            note("reinforce refused (" + alive + " alive)");
            return List.of();
        }
        BlockPos gate = null;
        double best = Double.MAX_VALUE;
        for (BlockPos g : War.baseGates()) { double d = g.distSqr(p.blockPosition()); if (d < best) { best = d; gate = g; } }
        Vec3 from;
        if (gate != null && best < 400 * 400) from = Vec3.atBottomCenterOf(gate);
        else {
            Vec3 back = Vec3.directionFromRotation(0, p.getYRot() + 180f).scale(30);
            Vec3 at = p.position().add(back);
            int gy = l.hasChunkAt(BlockPos.containing(at)) ? l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z)) : (int) p.getY();
            from = new Vec3(at.x, gy, at.z);
        }
        Soldier.Kind[] kinds = {Soldier.Kind.RIFLEMAN, Soldier.Kind.RIFLEMAN, Soldier.Kind.GUNNER, Soldier.Kind.GUNNER, Soldier.Kind.MEDIC, Soldier.Kind.SNIPER};
        Vec3 to = p.position().subtract(from);
        Vec3 fwd = to.lengthSqr() < 1 ? new Vec3(0, 0, 1) : to.multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        float yaw = (float) (Math.atan2(fwd.z, fwd.x) * 180 / Math.PI) - 90f;
        lastSquad.clear();
        for (int i = 0; i < kinds.length; i++) {
            Vec3 at = from.add(side.scale((i % 3 - 1) * 1.4)).add(fwd.scale(-(i / 3) * 1.6));
            int gy = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
            at = new Vec3(at.x, Math.max(gy, at.y), at.z);
            Vec3 dest = p.position().add(side.scale((i % 3 - 1) * 1.6)).add(fwd.scale(-2 - (i / 3) * 1.6));
            Soldier s = Soldier.spawn(l, at, kinds[i], BlockPos.containing(dest));
            if (s == null) continue;
            s.setHoldYaw(yaw); s.setYRot(yaw); s.setYHeadRot(yaw); s.setYBodyRot(yaw);
            s.advance(dest);
            s.addTag(SQUAD_TAG);
            lastSquad.add(s);
        }
        REINFORCE_READY.put(p.getUUID(), l.getGameTime() + REINFORCE_COOLDOWN);
        p.sendSystemMessage(Component.literal("Reinforcements: " + lastSquad.size() + " soldiers on the way" + (gate != null ? " from the gate" : "")).withStyle(ChatFormatting.GREEN));
        note("reinforce " + lastSquad.size() + " soldiers from " + Artillery.fmt(from));
        return lastSquad;
    }

    /** The radio line's numbers to this player (when they change, or every second while he holds it). */
    public static void show(ServerPlayer p, boolean force) {
        if (!net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, RadioPayload.TYPE)) return;
        Helicopter h = Helicopter.captainOf(p);
        RadioPayload now = new RadioPayload(mode(p), War.active(), Artillery.cooldownLeft(p), reinforceLeft(p), h == null ? -1 : ORDER.getOrDefault(p.getUUID(), -1));
        if (!force && now.equals(SHOWN.get(p.getUUID()))) return;
        SHOWN.put(p.getUUID(), now);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, now);
    }

    public static void tick(MinecraftServer server) {
        if (server.overworld().getGameTime() % 10 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (holding(p)) show(p, false);
    }

    public static void forget(UUID id) { SHOWN.remove(id); }
}
