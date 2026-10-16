package ethan.warmachines;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Phase 14 (Ethan: "a lot of lag"; the flight recorder's top server cost in a war was ItemEntity.tick, the thousands of
 * blocks the war's blasts break, every one dropping all of its materials): every 2 s, settled items of the same kind
 * lying within the same 4 x 4 x 4 blocks around the city and the road are put together into one stack (up to a full
 * stack). Nothing is lost: every item is still there to pick up, only in fewer, fuller stacks, so the game moves a
 * fraction of the entities each tick. Items still flying out of a blast (younger than 5 s) are left alone, so the blast
 * looks the same.
 */
public final class ItemSweep {
    private ItemSweep() {}

    /** Self-test and log: items merged away in all, and the item count seen at the last sweep. */
    public static int merged, lastSeen;

    public static void sweep(ServerLevel l) {
        if (WarBuild.cityCentre == null) return;
        long t = System.nanoTime();
        try {
            Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
            Vec3 b = WarBuild.baseCentre == null ? c : Vec3.atCenterOf(WarBuild.baseCentre);
            // the city, the base and the ground between them (the war is fought there)
            AABB box = new AABB(Math.min(c.x, b.x) - 260, l.getMinY(), Math.min(c.z, b.z) - 260,
                    Math.max(c.x, b.x) + 260, l.getMaxY(), Math.max(c.z, b.z) + 260);
            List<ItemEntity> items = l.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && e.getAge() > 100 && e.onGround() && !e.hasPickUpDelay());
            lastSeen = items.size();
            if (items.size() < 200) return;   // a few items cost nothing: leave them as they fell
            Map<Long, ItemEntity> keep = new HashMap<>();
            for (ItemEntity e : items) {
                ItemStack st = e.getItem();
                if (st.isEmpty() || st.getCount() >= st.getMaxStackSize()) continue;
                long cell = ((long) (e.getBlockX() >> 2) & 0xFFFFF) | (((long) (e.getBlockZ() >> 2) & 0xFFFFF) << 20) | (((long) (e.getBlockY() >> 2) & 0x3FF) << 40)
                        | ((long) (net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(st.getItem()) & 0x3FFF) << 50);
                ItemEntity k = keep.get(cell);
                if (k == null || !k.isAlive()) { keep.put(cell, e); continue; }
                ItemStack ks = k.getItem();
                if (!ItemStack.isSameItemSameComponents(ks, st)) continue;
                int room = ks.getMaxStackSize() - ks.getCount();
                if (room <= 0) { keep.put(cell, e); continue; }
                int move = Math.min(room, st.getCount());
                ItemStack nk = ks.copy(); nk.grow(move); k.setItem(nk);
                if (move >= st.getCount()) { e.discard(); merged++; }
                else { ItemStack ne = st.copy(); ne.shrink(move); e.setItem(ne); keep.put(cell, e); }
            }
        } finally {
            PerfStats.SERVER.add("item-sweep", t);
        }
    }
}
