package ethan.warmachines.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/**
 * War spec 07B: numbered seats for the machines that had only Minecraft's "first in drives" order (the car and the small
 * tank). Who sits where is decided by the server and synced as a string (the helicopter's and the transports' way), so
 * the player's game knows who drives.
 */
final class SeatTable {
    private final Mob owner;
    private final EntityDataAccessor<String> key;
    final int[] ids;
    /** The seat the next rider goes to (set around startRiding), -1 = the first free one. */
    int pending = -1;

    SeatTable(Mob owner, int n, EntityDataAccessor<String> key) {
        this.owner = owner;
        this.key = key;
        this.ids = new int[n];
        java.util.Arrays.fill(ids, -1);
    }

    int of(Entity e) {
        if (e == null) return -1;
        for (int i = 0; i < ids.length; i++) if (ids[i] == e.getId()) return i;
        return -1;
    }

    Entity occupant(int s) {
        if (s < 0 || s >= ids.length || ids[s] < 0) return null;
        // phase 11E: from the rider list, not the world: while a saved vehicle loads, its riders are aboard before the
        // world knows them, and a world lookup took every earlier rider's seat for free (riders overwrote each other's seats)
        for (Entity e : owner.getPassengers()) if (e.getId() == ids[s]) return e;
        return null;
    }

    boolean free(int s) { return s >= 0 && s < ids.length && occupant(s) == null; }

    int firstFree() {
        for (int i = 0; i < ids.length; i++) if (free(i)) return i;
        return -1;
    }

    /** Server: a rider was added. */
    void added(Entity e) {
        int s = pending >= 0 ? pending : firstFree();
        if (s < 0) for (int i = 0; i < ids.length; i++) if (ids[i] == e.getId()) { s = i; break; }
        if (s >= 0) { ids[s] = e.getId(); sync(); }
    }

    /** Server: a rider just added goes in seat s (the big tank chooses by kind). */
    void put(Entity e, int s) {
        for (int i = 0; i < ids.length; i++) if (ids[i] == e.getId()) ids[i] = -1;
        ids[s] = e.getId();
        sync();
    }

    /** Server: a rider left. */
    void removed(Entity e) {
        int s = of(e);
        if (s >= 0) { ids[s] = -1; sync(); }
    }

    /** Server: a rider already aboard moves to a free seat. */
    boolean move(Entity e, int s) {
        int old = of(e);
        if (old < 0 || old == s || !free(s)) return false;
        ids[old] = -1;
        ids[s] = e.getId();
        sync();
        return true;
    }

    void sync() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.length; i++) { if (i > 0) sb.append(','); sb.append(ids[i]); }
        owner.getEntityData().set(key, sb.toString());
    }

    /** Client: read the synced copy. */
    void read(SynchedEntityData data) {
        String[] p = data.get(key).split(",");
        java.util.Arrays.fill(ids, -1);
        for (int i = 0; i < Math.min(p.length, ids.length); i++) {
            try { ids[i] = Integer.parseInt(p[i].trim()); } catch (NumberFormatException ignored) {}
        }
    }
}
