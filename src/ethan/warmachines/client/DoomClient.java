package ethan.warmachines.client;

import ethan.warmachines.DoomPayload;
import ethan.warmachines.ModItems;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;

/**
 * Client side of the Mask of Doom: F (tap / double tap / hold), Space to rise to a fixed height, Shift+Space to dive.
 * The server owns what actually happens; this only reads the keys and steers your own flight.
 */
public final class DoomClient {
    private DoomClient() {}

    public static final double HOVER = 40.0;          // blocks above the take-off ground; the height is then locked
    private static final int HOLD_TICKS = 7;          // held this long = the beam
    private static final int DOUBLE_WINDOW = 6;       // second tap within this = the giant ball

    /** True while you wear the doom armour and can use the powers. */
    public static boolean active;
    /** True while flying (so Shift and Space are steered by us). */
    public static boolean flying;
    /** Reading the real key state inside KeyMappingMixin. */
    public static boolean RAW;
    private static int held, pending = -1;
    private static boolean beaming, slamming;
    /** The locked flight height (a fixed Y, set at take-off, never follows the terrain). */
    public static double lockY = Double.NaN;
    /** Self test counters. */
    public static int sentSingle, sentDouble, sentBeam, sentSlam;

    public static boolean raw(KeyMapping k) {
        RAW = true;
        try { return k.isDown(); } finally { RAW = false; }
    }

    /** Which keys the game must not see while doom is on. */
    public static boolean hides(Minecraft mc, KeyMapping k) {
        if (!active || mc.options == null) return false;
        if (k == mc.options.keyAttack) return true;
        if (k == mc.options.keyJump) return true;
        if (k == mc.options.keyShift) return flying;
        return false;
    }

    private static void send(int action) {
        ClientPlayNetworking.send(new DoomPayload(action));
    }

    private static void reset() {
        active = false; flying = false; held = 0; pending = -1; beaming = false; slamming = false; lockY = Double.NaN;
    }

    /** Called every tick before the game reads its keys. */
    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null || !p.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.DOOM_HELMET)) { reset(); return; }
        if (mc.gui.screen() != null || p.isDeadOrDying() || p.getVehicle() != null) {
            // menus and vehicles: the game gets its keys back
            active = p.getVehicle() == null;
            held = 0; pending = -1; beaming = false; slamming = false; flying = false;
            return;
        }
        active = true;
        // F: the game never sees it while doom is on
        while (mc.options.keyAttack.consumeClick()) { /* eaten */ }
        boolean f = raw(mc.options.keyAttack);
        if (f) {
            held++;
            if (held >= HOLD_TICKS) {
                if (pending >= 0) { send(DoomPayload.SINGLE); sentSingle++; pending = -1; }
                beaming = true;
                send(DoomPayload.BEAM);
                sentBeam++;
            }
        } else {
            if (held > 0 && held < HOLD_TICKS) {
                if (pending >= 0) { send(DoomPayload.DOUBLE); sentDouble++; pending = -1; }
                else pending = 0;
            }
            held = 0;
            beaming = false;
        }
        if (pending >= 0 && !(f && held == 1)) {
            if (++pending > DOUBLE_WINDOW && held == 0) { send(DoomPayload.SINGLE); sentSingle++; pending = -1; }
        }
        flight(mc, p);
    }

    private static void flight(Minecraft mc, LocalPlayer p) {
        Abilities ab = p.getAbilities();
        if (!ab.mayfly) { flying = false; return; }
        boolean jump = raw(mc.options.keyJump), shift = raw(mc.options.keyShift);
        if (jump && !ab.flying) {
            ab.flying = true;
            lockY = groundBelow(mc, p) + HOVER;
            p.setOnGround(false);
            p.onUpdateAbilities();
        }
        flying = ab.flying;
        if (!ab.flying) {
            // the game itself ends flight the moment we touch down, so a dive that just landed still counts
            if (slamming && (p.onGround() || p.verticalCollisionBelow)) { send(DoomPayload.SLAM); sentSlam++; }
            slamming = false; lockY = Double.NaN; return;
        }
        if (Double.isNaN(lockY)) lockY = p.getY();   // already flying (joined in the air): hold here
        if (jump && shift) slamming = true;
        Vec3 v = p.getDeltaMovement();
        if (slamming) {
            if (p.verticalCollisionBelow || p.onGround()) {
                send(DoomPayload.SLAM);
                sentSlam++;
                slamming = false;
                ab.flying = false;
                flying = false;
                lockY = Double.NaN;
                p.onUpdateAbilities();
                return;
            }
            p.setDeltaMovement(v.x, -2.6, v.z);
            return;
        }
        // glide up to the locked height without ever overshooting, then hold it dead still
        double diff = lockY - p.getY();
        double vy = Math.signum(diff) * Math.min(Math.abs(diff), Math.max(0.25, Math.min(1.5, Math.abs(diff) * 0.25)));
        p.setDeltaMovement(v.x, vy, v.z);
    }

    /** Top of the first solid block under the player (the ground the hover height is measured from). */
    public static double groundBelow(Minecraft mc, LocalPlayer p) {
        var level = mc.level;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x = (int) Math.floor(p.getX()), z = (int) Math.floor(p.getZ());
        int top = (int) Math.floor(p.getY());
        int bottom = Math.max(level.getMinY(), top - 320);
        for (int y = top; y >= bottom; y--) {
            var st = level.getBlockState(pos.set(x, y, z));
            if (!st.isAir() && !st.getCollisionShape(level, pos).isEmpty()) return y + 1.0;
        }
        return p.getY() - HOVER;      // nothing below (void): stay where we are
    }
}
