package ethan.warmachines;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The power blast drawn as a real thick beam: long fully-lit green blocks (display entities) laid end to end along the aim line,
 * widening with distance so it never fills the screen up close. Rebuilt every tick so it follows the crosshair.
 */
public final class BeamFx {
    private BeamFx() {}

    public static final String TAG = "warmachines_beamfx";

    private record Layer(String block, double width, double roll, boolean glass) {}
    // gritty emerald body at two angles (an eight-sided bar), a hot lime core and a soft glass glow around it
    private static final Layer[] LAYERS = {
            new Layer("minecraft:lime_stained_glass", 2.6, 0.0, true),
            new Layer("minecraft:lime_stained_glass", 2.6, Math.PI / 4, true),
            new Layer("minecraft:emerald_block", 1.5, 0.0, false),
            new Layer("minecraft:emerald_block", 1.5, Math.PI / 4, false),
            new Layer("minecraft:lime_concrete", 0.7, 0.0, false),
    };
    /** Segment ranges along the beam (blocks from the hand) and how much wider each is than the base width. */
    private static final double[][] SEGMENTS = {{4, 14, 0.45}, {14, 40, 0.85}, {40, 130, 1.5}};

    private static final class State {
        final List<Display.BlockDisplay> parts = new ArrayList<>();
        long lastTick;
        ServerLevel level;
    }

    private static final Map<UUID, State> ACTIVE = new HashMap<>();
    /** Counters the self test reads. */
    public static int shown, removed;

    /** Test/debug: the saved data of the first piece. */
    public static String describe(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null || s.parts.isEmpty()) return "none";
        Display.BlockDisplay e = s.parts.get(Math.min(7, s.parts.size() - 1));
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, s.level.registryAccess());
        e.saveWithoutId(out);
        var tg = out.buildResult();
        return "removed=" + e.isRemoved() + " pos=" + e.position() + " block=" + tg.get("block_state") + " transformation=" + tg.get("transformation") + " motion=" + tg.get("Motion");
    }

    public static int partsFor(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        return s == null ? 0 : s.parts.size();
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    private static CompoundTag transformation(Vec3 dir, double width, double roll, double length) {
        Quaternionf q = new Quaternionf().rotationTo(0f, 0f, 1f, (float) dir.x, (float) dir.y, (float) dir.z);
        q.mul(new Quaternionf().rotateZ((float) roll));
        Vector3f offset = q.transform(new Vector3f((float) (-width / 2), (float) (-width / 2), 0f));
        CompoundTag t = new CompoundTag();
        t.put("left_rotation", floats(q.x, q.y, q.z, q.w));
        t.put("right_rotation", floats(0f, 0f, 0f, 1f));
        t.put("scale", floats((float) width, (float) width, (float) length));
        t.put("translation", floats(offset.x, offset.y, offset.z));
        return t;
    }

    private static void apply(Display.BlockDisplay e, ServerLevel l, CompoundTag change) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, l.registryAccess());
        e.saveWithoutId(out);
        CompoundTag tag = out.buildResult();
        tag.merge(change);
        e.load(TagValueInput.create(ProblemReporter.DISCARDING, l.registryAccess(), tag));
    }

    /** Draws (or moves) the beam for this tick from {@code from} along {@code dir}, {@code len} blocks long. */
    public static void show(ServerPlayer p, Vec3 from, Vec3 dir, double len, long now) {
        ServerLevel l = p.level();
        State s = ACTIVE.get(p.getUUID());
        if (s != null && s.level != l) { clear(p.getUUID()); s = null; }
        boolean fresh = s == null;
        if (fresh) { s = new State(); s.level = l; ACTIVE.put(p.getUUID(), s); shown++; }
        s.lastTick = now;
        var rnd = p.getRandom();
        int idx = 0;
        for (double[] seg : SEGMENTS) {
            double d0 = seg[0], d1 = Math.min(seg[1], len);
            boolean live = d1 > d0 + 0.5;
            for (Layer layer : LAYERS) {
                Display.BlockDisplay e;
                if (fresh) {
                    e = EntityTypes.BLOCK_DISPLAY.create(l, EntitySpawnReason.COMMAND);
                    if (e == null) continue;
                    e.addTag(TAG);
                    CompoundTag init = new CompoundTag();
                    init.putString("block_state", layer.block());
                    CompoundTag br = new CompoundTag();
                    br.putInt("sky", 15); br.putInt("block", 15);
                    init.put("brightness", br);
                    init.putFloat("view_range", 6f);
                    init.putFloat("shadow_radius", 0f);
                    init.putInt("teleport_duration", 1);
                    init.putInt("interpolation_duration", 1);
                    init.putInt("start_interpolation", 0);
                    s.parts.add(e);
                    apply(e, l, init);
                    l.addFreshEntity(e);
                } else {
                    e = s.parts.get(idx);
                }
                idx++;
                // a little flicker in the thickness so it feels alive, not a rigid bar
                double w = layer.width() * seg[2] * (0.94 + rnd.nextDouble() * 0.12);
                double roll = layer.roll() + (layer.glass() ? 0 : (rnd.nextDouble() - 0.5) * 0.15);
                Vec3 start = from.add(dir.scale(d0));
                CompoundTag change = new CompoundTag();
                ListTag pos = new ListTag();
                pos.add(DoubleTag.valueOf(start.x)); pos.add(DoubleTag.valueOf(start.y)); pos.add(DoubleTag.valueOf(start.z));
                change.put("Pos", pos);
                change.put("transformation", transformation(dir, live ? w : 0.001, roll, live ? d1 - d0 + 0.3 : 0.001));
                change.putInt("start_interpolation", 0);
                apply(e, l, change);
            }
        }
    }

    private static void clear(UUID id) {
        State s = ACTIVE.remove(id);
        if (s == null) return;
        for (Display.BlockDisplay e : s.parts) if (!e.isRemoved()) e.discard();
        removed++;
    }

    /** Removes the beam of anyone who stopped firing it (called every server tick). */
    public static void tick(long now) {
        if (ACTIVE.isEmpty()) return;
        for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
            State s = ACTIVE.get(id);
            if (now - s.lastTick > 2) clear(id);
        }
    }

    public static void stop(ServerPlayer p) { clear(p.getUUID()); }

    /** After a crash or a quit in the middle of a beam: delete any beam pieces left in the world. */
    public static void sweep(net.minecraft.server.MinecraftServer server) {
        for (ServerLevel l : server.getAllLevels()) {
            List<net.minecraft.world.entity.Entity> old = new ArrayList<>();
            for (net.minecraft.world.entity.Entity e : l.getAllEntities()) if (e.entityTags().contains(TAG) && !isLive(e)) old.add(e);
            for (var e : old) e.discard();
        }
    }

    private static boolean isLive(net.minecraft.world.entity.Entity e) {
        for (State s : ACTIVE.values()) if (s.parts.contains(e)) return true;
        return false;
    }
}
