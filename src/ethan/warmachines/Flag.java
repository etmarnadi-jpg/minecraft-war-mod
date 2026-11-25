package ethan.warmachines;

import ethan.warmachines.entity.VillageDefender;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * War spec 09: capture the flag. The keep's flag (a banner, its place from phase 10's sites: {@link War#flag}) is checked
 * every 10 ticks while the war runs. A military unit (a soldier, a machine, the player) within 4 blocks with no city
 * fighter within 18 adds 10 to the capture (200 = taken, so 10 s); contested (city fighters within 18) or the city alone
 * there takes 10 off. The banner turns to the army's green bit by bit, a boss bar "CAPTURING THE KEEP" shows to everyone,
 * and when it is full the army wins ({@link War#victory}) and the players there earn the Flag Taker medal. Once taken,
 * city fighters alone at the flag for 10 s take it back (the banner and the count reset). In peace nothing changes.
 * Three knights are kept posted at the flag while the war runs.
 * Phase 11: the flag stands on a tower on the keep's roof, 33 above the hall, and soldiers on foot cannot climb ladders;
 * so the keep itself counts: a military unit within {@link #HALL} blocks of the flag's column, anywhere from the hall's
 * floor ({@link #DEPTH} below the flag) up to the flag, takes it as one at the flag does; a city fighter within 18 of the
 * column in that same height contests it. Aircraft and the men aboard them never count for the army ({@link #airborne}).
 */
public final class Flag {
    private Flag() {}

    public static final double TAKE = 4, CONTEST = 18, HALL = 6, DEPTH = 36;
    public static final int FULL = 200, STEP = 10, EVERY = 10, KNIGHTS = 3;

    public static int progress, recapture, stage;
    public static boolean captured;
    /** Self-test: batches counted, the counts at the flag in the last batch, when the capture finished, recaptures. */
    public static int batches, lastMil, lastCity, recaptures, knightsPosted;
    public static long capturedAt = -1;
    private static BannerPatternLayers original;
    private static ServerBossEvent bar;
    private static boolean wasWar;

    /** A new flag: forget the old banner's look. */
    public static void newFlag() { original = null; reset(); }
    /** Phase 11E: the world closed: nothing of its flag (colours, war state, the bar) carries into the next world. */
    public static void serverReset() { reset(); wasWar = false; original = null; bar = null; }

    public static void reset() {
        progress = 0; recapture = 0; captured = false; capturedAt = -1;
        if (bar != null) { bar.removeAllPlayers(); bar.setVisible(false); }
        stage = -1;
    }

    private static ServerBossEvent bar() {
        if (bar == null) bar = new ServerBossEvent(java.util.UUID.nameUUIDFromBytes("warmachines-flag".getBytes()),
                Component.literal("CAPTURING THE KEEP"), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
        return bar;
    }

    public static boolean barVisible() { return bar != null && bar.isVisible() && !bar.getPlayers().isEmpty(); }
    public static float barProgress() { return bar == null ? 0 : bar.getProgress(); }

    public static void tick(MinecraftServer server) {
        BlockPos f = War.flag();
        if (f == null) return;
        ServerLevel l = server.overworld();
        long now = l.getGameTime();
        if (now % EVERY != 0) return;
        if (!War.active()) { wasWar = false; if (bar != null && bar.isVisible()) { bar.removeAllPlayers(); bar.setVisible(false); } return; }
        if (!l.hasChunkAt(f)) return;
        if (!wasWar) { wasWar = true; reset(); }   // a new war: the count starts at 0 and the banner as built
        // phase 14 (Ethan: nothing of the war happens without him): while the fight waits for him the count holds
        if (!War.fighting()) return;
        long t0 = System.nanoTime();
        batches++;
        Vec3 c = Vec3.atCenterOf(f);
        int mil = 0, city = 0;
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(CONTEST).expandTowards(0, -DEPTH, 0), e -> e.isAlive() && !e.isSpectator())) {
            Side.Team t = Side.of(e);
            if (t == Side.Team.MILITARY && airborne(e)) continue;   // a gunship or jet over the keep, or a man under a canopy, takes nothing
            double dx = e.getX() - c.x, dz = e.getZ() - c.z, h2 = dx * dx + dz * dz, dy = e.getY() - c.y;
            boolean keep = dy >= -DEPTH && dy <= 3;   // in the keep, under the flag, or up at it
            if (t == Side.Team.MILITARY && (e.distanceToSqr(c) <= TAKE * TAKE || keep && h2 <= HALL * HALL)) mil++;
            else if (t == Side.Team.CITY && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)
                    && !(e instanceof ethan.warmachines.entity.VillageDefender vd && vd.king())   // the King on his throne holds the hall's end, not the flag
                    && (e.distanceToSqr(c) <= CONTEST * CONTEST || keep && h2 <= CONTEST * CONTEST)) city++;
        }
        lastMil = mil;
        lastCity = city;
        if (!captured) {
            if (mil > 0 && city == 0) progress = Math.min(FULL, progress + STEP);
            else if (city > 0) progress = Math.max(0, progress - STEP);
            colour(l, f, progress * 4 / FULL);
            ServerBossEvent b = bar();
            b.setProgress(progress / (float) FULL);
            b.setName(Component.literal(mil > 0 && city > 0 ? "THE KEEP IS CONTESTED" : "CAPTURING THE KEEP"));
            boolean show = progress > 0;
            if (show) { for (ServerPlayer p : server.getPlayerList().getPlayers()) b.addPlayer(p); b.setVisible(true); }
            else if (b.isVisible()) { b.removeAllPlayers(); b.setVisible(false); }
            if (progress >= FULL) {
                captured = true;
                capturedAt = now;
                b.setName(Component.literal("THE KEEP IS TAKEN"));
                System.out.println("[war] flag: the keep is taken");
                // phase 11E: the medal reaches as far as the capture does (the keep's hall under the flag counted for the
                // capture but was outside the old 18-block sphere), and still everyone within 18 of the flag
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    double dx = p.getX() - c.x, dz = p.getZ() - c.z, dy = p.getY() - c.y;
                    boolean inKeep = dy >= -DEPTH && dy <= 3 && dx * dx + dz * dz <= HALL * HALL;
                    if (p.level() == l && (p.distanceToSqr(c) <= CONTEST * CONTEST || inKeep)) Medals.flagTaken(p);
                }
                War.victory(server, "The keep's flag is taken.");
            }
        } else {
            if (city > 0 && mil == 0) recapture += STEP; else recapture = 0;
            if (recapture >= FULL) {
                recaptures++;
                System.out.println("[war] flag: the city took the keep back");
                server.getPlayerList().broadcastSystemMessage(Component.literal("The city has taken the keep back!").withStyle(net.minecraft.ChatFormatting.RED), false);
                reset();
                colour(l, f, 0);
            }
        }
        if (now % 200 == 0) postKnights(l, c);
        PerfStats.SERVER.add("flag", t0);
    }

    /** Aircraft, anyone aboard one, and paratroopers still under their canopy or on a fast-rope (phase 11: a gunship circling over the keep took it at 1:08). */
    static boolean airborne(LivingEntity e) {
        Entity v = e.getRootVehicle();
        if (e instanceof ethan.warmachines.entity.Soldier so && so.onRope()) return true;   // phase 11C: still on a fast-rope
        return e instanceof ethan.warmachines.entity.Helicopter || e instanceof ethan.warmachines.entity.FighterJet
                || v instanceof ethan.warmachines.entity.Helicopter || v instanceof ethan.warmachines.entity.FighterJet || v instanceof ethan.warmachines.entity.Parachute;
    }

    /** The banner: 0 as built, 1..3 the army's green climbing up it, 4 all green with a black border. */
    private static void colour(ServerLevel l, BlockPos f, int st) {
        if (st == stage) return;
        if (!(l.getBlockEntity(f) instanceof BannerBlockEntity be)) { if (stage != -2) System.out.println("[war] flag: no banner at " + f.toShortString() + " (the count runs, nothing to colour)"); stage = -2; return; }
        if (original == null) original = be.getPatterns();   // as built (kept until a new flag is set)
        stage = st;
        HolderGetter<BannerPattern> g = l.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
        BannerPatternLayers.Builder b = new BannerPatternLayers.Builder();
        if (st < 4 && original != null) {
            List<BannerPatternLayers.Layer> keep = original.layers();
            int room = BannerBlockEntity.MAX_PATTERNS - (st == 3 ? 2 : st > 0 ? 1 : 0);
            for (int i = Math.max(0, keep.size() - room); i < keep.size(); i++) b.add(keep.get(i));
        }
        switch (st) {
            case 1 -> add(b, g, BannerPatterns.STRIPE_BOTTOM);
            case 2 -> add(b, g, BannerPatterns.HALF_HORIZONTAL_MIRROR);
            case 3 -> { add(b, g, BannerPatterns.HALF_HORIZONTAL_MIRROR); add(b, g, BannerPatterns.STRIPE_TOP); }
            case 4 -> { add(b, g, BannerPatterns.BASE); b.addIfRegistered(g, BannerPatterns.BORDER, DyeColor.BLACK); }
            default -> {}
        }
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BANNER.white());
        stack.set(net.minecraft.core.component.DataComponents.BANNER_PATTERNS, b.build());
        be.applyComponentsFromItemStack(stack);
        be.setChanged();
        System.out.println("[war] flag: banner stage " + st + " (" + be.getPatterns().layers().size() + " layers)");
        var bs = l.getBlockState(f);
        l.sendBlockUpdated(f, bs, bs, 3);
    }

    private static void add(BannerPatternLayers.Builder b, HolderGetter<BannerPattern> g, ResourceKey<BannerPattern> k) {
        b.addIfRegistered(g, k, DyeColor.GREEN);
    }

    /** Three city knights keep their post at the flag. */
    private static void postKnights(ServerLevel l, Vec3 c) {
        List<VillageDefender> knights = l.getEntitiesOfClass(VillageDefender.class, new AABB(c, c).inflate(120, 60, 120).expandTowards(0, -DEPTH, 0),
                d -> d.isAlive() && d.rank() == VillageDefender.Rank.KNIGHT);
        // their post is the keep's hall floor under the flag (phase 11: the flag's own spot, 33 up on a tower, cannot be
        // walked to; the knights never got there and the hall, which counts as the flag, stood empty)
        BlockPos cc = War.cityCentre();
        BlockPos post = cc != null ? BlockPos.containing(c.x, cc.getY() + 1, c.z) : BlockPos.containing(c);
        int at = 0;
        for (VillageDefender d : knights) if (d.post() != null && d.post().closerThan(post, 6)) at++;
        knights.sort(java.util.Comparator.comparingDouble(d -> d.distanceToSqr(c)));
        for (VillageDefender d : knights) {
            if (at >= KNIGHTS) break;
            if (d.post() != null && d.post().closerThan(post, 6)) continue;
            d.setPost(post);
            at++;
            knightsPosted++;
        }
    }
}
