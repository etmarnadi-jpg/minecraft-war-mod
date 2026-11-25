package ethan.warmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * War spec 09, the war's sounds (all vanilla sounds, sent from the server):
 * <ul>
 * <li>the air-raid siren at LAUNCH: 10 s of the raid horn at two alternating pitches with a rising and falling note-block
 *   wail under it, heard by everyone within 400 blocks of the base, the city (or, before phase 10 builds them, of the
 *   player who launched). Each listener gets it from a point 12 blocks toward the siren, so it carries the whole 400.</li>
 * <li>distant battle while the war runs, for a player more than 120 blocks from the fighting: a low boom (pitch 0.4..0.6)
 *   from the city's direction every 3..8 s and faint gunfire pops between, never more than one sound per 20 ticks. Stops
 *   at call-off.</li>
 * <li>the end: VICTORY = goat horns and the raid horn together with fireworks over the castle for 20 s; DEFEAT = a low
 *   bell tolling.</li>
 * </ul>
 */
public final class WarSounds {
    private WarSounds() {}

    public static final int SIREN_TICKS = 200, FANFARE_TICKS = 400, AMBIENT_GAP = 20;
    public static final double SIREN_RANGE = 400, AMBIENT_MIN_DIST = 120;

    // self-test counters
    public static int sirenHorns, sirenWails, sirenListeners, ambientBooms, ambientPops, ambientAfterPeace, fanfareSounds, fireworks, tolls;
    public static long ambientMinGap = Long.MAX_VALUE, sirenStartedAt = -1;

    private static long sirenAt = -1, fanfareAt = -1;
    private static boolean fanfareWin;
    private static final List<Vec3> sirenFrom = new ArrayList<>();
    private static final Map<UUID, long[]> AMB = new ConcurrentHashMap<>();   // next sound, next boom, last sound

    public static void siren(MinecraftServer server) {
        sirenFrom.clear();
        if (War.baseCentre() != null) sirenFrom.add(Vec3.atCenterOf(War.baseCentre()).add(0, 20, 0));
        if (War.cityCentre() != null) sirenFrom.add(Vec3.atCenterOf(War.cityCentre()).add(0, 20, 0));
        if (sirenFrom.isEmpty()) for (ServerPlayer p : server.getPlayerList().getPlayers()) sirenFrom.add(p.position().add(0, 6, 0));
        sirenAt = server.overworld().getGameTime();
        sirenStartedAt = sirenAt;
        AMB.clear();
    }

    /** Phase 11C: the reinforcement wave is called: three long horn calls from the base's side, heard over the whole field. */
    public static int reinfHorns;
    private static long reinfAt = -1;
    private static Vec3 reinfFrom;
    public static void reinforcements(MinecraftServer server, Vec3 from) {
        reinfFrom = from.add(0, 20, 0);
        reinfAt = server.overworld().getGameTime();
    }

    public static void fanfare(MinecraftServer server, boolean win) {
        fanfareAt = server.overworld().getGameTime();
        fanfareWin = win;
    }

    public static void stopAmbience() { AMB.clear(); }

    /** One sound to one player, from a point at most 12 blocks from him toward the source (so it carries any distance). */
    static void send(ServerPlayer p, Holder<SoundEvent> s, SoundSource src, Vec3 from, float vol, float pitch) {
        Vec3 eye = p.getEyePosition();
        Vec3 d = from.subtract(eye);
        double len = d.length();
        Vec3 at = len > 12 ? eye.add(d.scale(12 / len)) : from;
        p.connection.send(new ClientboundSoundPacket(s, src, at.x, at.y, at.z, vol, pitch, p.getRandom().nextLong()));
    }

    public static void tick(MinecraftServer server) {
        long t0 = System.nanoTime();
        ServerLevel ow = server.overworld();
        long now = ow.getGameTime();
        // ---- the siren ----
        if (sirenAt >= 0) {
            long t = now - sirenAt;
            if (t >= SIREN_TICKS) sirenAt = -1;
            else {
                boolean horn = t % 40 == 0, wail = t % 3 == 0;
                if (horn || wail) {
                    int heard = 0;
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                        Vec3 near = nearest(p, sirenFrom, SIREN_RANGE);
                        if (near == null) continue;
                        heard++;
                        if (horn) { send(p, SoundEvents.RAID_HORN, SoundSource.AMBIENT, near, 1.0f, (t / 40) % 2 == 0 ? 0.85f : 1.05f); sirenHorns++; }
                        if (wail) {
                            double ph = (t % 40) / 40.0;
                            float pitch = (float) (0.55 + 1.3 * (ph < 0.5 ? ph * 2 : (1 - ph) * 2));
                            send(p, SoundEvents.NOTE_BLOCK_PLING, SoundSource.AMBIENT, near, 0.55f, pitch);
                            sirenWails++;
                        }
                    }
                    sirenListeners = Math.max(sirenListeners, heard);
                }
            }
        }
        // ---- the reinforcements' horn ----
        if (reinfAt >= 0) {
            long t = now - reinfAt;
            if (t > 120) reinfAt = -1;
            else if (t % 40 == 0) for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                send(p, SoundEvents.RAID_HORN, SoundSource.AMBIENT, reinfFrom, 1.0f, t == 80 ? 0.7f : 0.9f);
                reinfHorns++;
            }
        }
        // ---- the end: fanfare or bell ----
        if (fanfareAt >= 0) {
            long t = now - fanfareAt;
            if (t >= FANFARE_TICKS) fanfareAt = -1;
            else endSounds(server, t);
        }
        // ---- distant battle ----
        if (War.active()) ambience(server, now);
        else if (!AMB.isEmpty()) AMB.clear();
        PerfStats.SERVER.add("war-sounds", t0);
    }

    private static Vec3 nearest(ServerPlayer p, List<Vec3> from, double range) {
        Vec3 best = null;
        double bd = range * range;
        for (Vec3 v : from) { double d = v.distanceToSqr(p.position()); if (d <= bd) { bd = d; best = v; } }
        return best;
    }

    /** Where the fighting is: the city, else the last artillery strike. */
    public static Vec3 fightPoint() {
        if (War.cityCentre() != null) return Vec3.atCenterOf(War.cityCentre());
        return Artillery.lastTarget;
    }

    private static void ambience(MinecraftServer server, long now) {
        Vec3 fight = fightPoint();
        if (fight == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.position().distanceTo(fight) <= AMBIENT_MIN_DIST) continue;
            long[] s = AMB.computeIfAbsent(p.getUUID(), k -> new long[]{now + 20, now + 60, -1});
            if (now < s[0]) continue;
            var r = p.getRandom();
            boolean boom = now >= s[1];
            if (boom) {
                send(p, SoundEvents.GENERIC_EXPLODE, SoundSource.AMBIENT, fight, 0.35f, 0.4f + r.nextFloat() * 0.2f);
                ambientBooms++;
                s[1] = now + 60 + r.nextInt(101);   // the next boom in 3..8 s
            } else {
                send(p, Holder.direct(SoundEvents.FIREWORK_ROCKET_BLAST_FAR), SoundSource.AMBIENT, fight, 0.22f, 1.5f + r.nextFloat() * 0.4f);
                ambientPops++;
            }
            if (!War.active()) ambientAfterPeace++;
            if (s[2] >= 0) ambientMinGap = Math.min(ambientMinGap, now - s[2]);
            s[2] = now;
            s[0] = now + AMBIENT_GAP + r.nextInt(30);
        }
    }

    private static void endSounds(MinecraftServer server, long t) {
        ServerLevel ow = server.overworld();
        Vec3 castle = War.flag() != null ? Vec3.atCenterOf(War.flag()) : War.cityCentre() != null ? Vec3.atCenterOf(War.cityCentre()) : null;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Vec3 at = fanfareWin && castle != null ? castle : p.position().add(0, 8, 0);
            if (fanfareWin) {
                if (t % 40 == 0) {   // a horn chord: two goat horns and the raid horn
                    send(p, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0), SoundSource.RECORDS, at, 1.0f, 1.0f);
                    send(p, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(2), SoundSource.RECORDS, at, 0.8f, 1.26f);
                    send(p, SoundEvents.RAID_HORN, SoundSource.RECORDS, at, 0.6f, 1.5f);
                    fanfareSounds += 3;
                }
            } else if (t % 50 == 0) {
                send(p, Holder.direct(SoundEvents.BELL_BLOCK), SoundSource.AMBIENT, p.position().add(0, 6, 0), 1.2f, 0.5f);
                tolls++;
            }
        }
        if (fanfareWin && t % 20 == 0) {
            var r = ow.getRandom();
            List<Vec3> over = new ArrayList<>();
            if (castle != null) over.add(castle);
            else for (ServerPlayer p : server.getPlayerList().getPlayers()) over.add(p.position());
            for (Vec3 c : over) {
                ServerLevel l = ow;
                for (int i = 0; i < 2; i++) {
                    Vec3 at = c.add(r.nextInt(17) - 8, 2, r.nextInt(17) - 8);
                    if (!l.hasChunkAt(BlockPos.containing(at))) continue;
                    Medals.firework(l, at, new int[]{0xFFD700, 0x3A6B35, 0xFFFFFF}, r.nextInt(2) + 1);
                    fireworks++;
                }
            }
        }
    }
}
