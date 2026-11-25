package ethan.warmachines.client;

import ethan.warmachines.ModItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

/**
 * Ethan, 16 Oct 2026 ("give me a jetpack in the game"): the jetpack worn in the chest slot (the kit puts it on). Hold Space
 * (or press it again in the air) to fly up; a quick tap is still an ordinary jump;
 * let go and it hovers where it is; hold Shift to go down; W/A/S/D fly that way (fast). On the ground it is off and he walks.
 * Leaving a helicopter or any vehicle in the air with it on, it hovers at once (no parachute, no fall). Fuel (Ethan, 16 Oct
 * 2026 evening: with the jetpack and guns it was over for the soldiers on the ground): 25 s in the air from full
 * (PlayerBalance.JET_FUEL_TICKS), refilled four times as fast on the ground or aboard a vehicle; empty, it cannot climb or
 * hover and lets him down slowly (he can still steer); it will not light again until a fifth is back. No fall damage. Your own flight runs here, on your game (the server lets a single-player world fly);
 * the flames and the sound are on your game too.
 */
public final class JetpackClient {
    private JetpackClient() {}

    /** Most speed up, down and along the ground (blocks a tick: 11, 12 and 18 blocks a second). */
    public static final double UP_MAX = 0.55, DOWN_MAX = 0.6, FLY_MAX = 0.9;
    /** How fast it gets there: up and down, and along (blocks a tick, each tick). */
    private static final double V_ACCEL = 0.07, H_ACCEL = 0.09;

    /** True while the jetpack holds him in the air (it took off, not yet landed). */
    public static boolean flying;
    /** Fuel left, in ticks of flight. */
    public static int fuel = ethan.warmachines.PlayerBalance.JET_FUEL_TICKS;
    /** Self-test: times it ran dry in the air. */
    public static int dry;
    private static boolean lowSaid;
    /** True while Space is held in flight (full flames). */
    public static boolean thrusting;
    private static double vy;
    private static boolean wasRiding, jumpWas, wasWorn;
    /** Self-test: how many times the keys line was shown (once each time he puts it on). */
    public static int hints;
    private static int jumpHeld;
    /** Space held this many ticks (from the ground) lights it; a tap is a plain jump. */
    public static final int HOLD_TO_FLY = 6;
    /** Self-test: take-offs, landings, hovers started by leaving a vehicle in the air; the highest it went since the last reset. */
    public static int takeOffs, landings, airHovers;
    public static double topY = -1e9;

    public static boolean worn(LocalPlayer p) {
        return p != null && p.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.JETPACK);
    }

    /** Space and Shift are the jetpack's while it flies (the game would sneak, raise the shield or start creative flight). */
    public static boolean hides(Minecraft mc, KeyMapping k) {
        if (!flying || mc.options == null) return false;
        return k == mc.options.keyJump || k == mc.options.keyShift;
    }

    private static void off() { flying = false; thrusting = false; vy = 0; }

    /** Every client tick, before the game reads its keys and moves the player. */
    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) { off(); wasRiding = false; jumpWas = false; jumpHeld = 0; return; }
        boolean worn = worn(p);
        if (worn && !wasWorn) {   // put on (or given by the kit): the keys, once, above the hotbar
            p.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Jetpack on: hold Space to fly up, let go to hover, Shift to go down, W A S D to fly")
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
            hints++;
        }
        wasWorn = worn;
        boolean riding = p.getVehicle() != null;
        int full = ethan.warmachines.PlayerBalance.JET_FUEL_TICKS;
        if (!flying && (p.onGround() || riding)) { fuel = Math.min(full, fuel + ethan.warmachines.PlayerBalance.JET_REFILL); if (fuel > full / 2) lowSaid = false; }
        boolean left = wasRiding && !riding;
        wasRiding = riding;
        boolean screen = mc.gui.screen() != null;
        boolean jump = !screen && DoomClient.raw(mc.options.keyJump), shift = !screen && DoomClient.raw(mc.options.keyShift);
        // full run 1 (16 Oct evening): Space was only read while he was off a vehicle, so the Space that gets him out of a car
        // counted as a fresh press in the air and lit the jetpack; it is read all the time now, and riding never counts as held
        boolean pressed = jump && !jumpWas;
        jumpWas = jump;
        jumpHeld = jump && !riding ? jumpHeld + 1 : 0;
        if (!worn || riding || p.isSpectator() || p.isDeadOrDying() || p.getAbilities().flying || DoomClient.active
                || p.isInWater() || p.isInLava() || p.onClimbable()) { off(); return; }
        Vec3 v = p.getDeltaMovement();
        if (!flying) {
            if (fuel < full / 5) return;   // not enough to light
            // off a vehicle up in the air: it hovers at once
            if (left && !p.onGround() && p.getY() - DoomClient.groundBelow(mc, p) > 2.0) { flying = true; vy = 0; airHovers++; }
            // in the air: Space held (from the jump) or pressed again: it lights
            else if (!p.onGround() && (pressed || jumpHeld >= HOLD_TO_FLY)) { flying = true; vy = Math.max(v.y, -0.2); takeOffs++; }
            else return;
        }
        if (p.onGround() && (!jump || fuel == 0)) { landings++; off(); return; }
        // the fuel: empty, it lets him down slowly whatever he presses
        if (fuel > 0 && --fuel == 0) { dry++; p.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Jetpack out of fuel: coming down").withStyle(net.minecraft.ChatFormatting.RED)); }
        if (fuel == full / 4 && !lowSaid) { lowSaid = true; p.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Jetpack fuel low: land soon").withStyle(net.minecraft.ChatFormatting.GOLD)); }
        // up, down, or hold still in the air (empty: down slowly)
        if (fuel == 0) vy = Math.max(-0.3, vy - 0.03);
        else if (jump) vy = Math.min(UP_MAX, vy + V_ACCEL);
        else if (shift) vy = Math.max(-DOWN_MAX, vy - V_ACCEL);
        else vy = Math.abs(vy) < 0.02 ? 0 : vy * 0.75;
        if (p.verticalCollision && vy > 0 && !p.onGround()) vy = 0;   // a ceiling
        // along: W/A/S/D where he looks (flat), quick to speed up, gentle to stop
        float fwd = (!screen && DoomClient.raw(mc.options.keyUp) ? 1 : 0) - (!screen && DoomClient.raw(mc.options.keyDown) ? 1 : 0);
        float side = (!screen && DoomClient.raw(mc.options.keyLeft) ? 1 : 0) - (!screen && DoomClient.raw(mc.options.keyRight) ? 1 : 0);
        double hx = v.x * 0.9, hz = v.z * 0.9;
        if (fwd != 0 || side != 0) {
            double yaw = Math.toRadians(p.getYRot());
            double len = Math.sqrt(fwd * fwd + side * side);
            double f = fwd / len, s = side / len;
            double dx = -Math.sin(yaw) * f + Math.cos(yaw) * s, dz = Math.cos(yaw) * f + Math.sin(yaw) * s;
            hx += dx * H_ACCEL;
            hz += dz * H_ACCEL;
        }
        double h = Math.sqrt(hx * hx + hz * hz);
        if (h > FLY_MAX) { hx *= FLY_MAX / h; hz *= FLY_MAX / h; }
        p.setDeltaMovement(hx, vy, hz);
        p.resetFallDistance();
        thrusting = jump && fuel > 0;
        topY = Math.max(topY, p.getY());
        effects(mc, p, jump && fuel > 0, shift);
    }

    /** The two nozzles' flames and smoke, and the roar (louder while climbing). */
    private static void effects(Minecraft mc, LocalPlayer p, boolean jump, boolean shift) {
        var level = mc.level;
        float yaw = p.yBodyRot * Mth.DEG_TO_RAD;
        double bx = Mth.sin(yaw) * 0.38, bz = -Mth.cos(yaw) * 0.38;   // behind his back
        double sx = Mth.cos(yaw) * 0.17, sz = Mth.sin(yaw) * 0.17;    // to each side
        int n = jump ? 2 : shift ? 0 : 1;
        for (int side = -1; side <= 1; side += 2) {
            double x = p.getX() + bx + sx * side, y = p.getY() + 0.62, z = p.getZ() + bz + sz * side;
            for (int i = 0; i < n; i++) level.addParticle(ParticleTypes.FLAME, x, y, z, (p.getRandom().nextDouble() - 0.5) * 0.02, -0.25 - p.getRandom().nextDouble() * 0.15, (p.getRandom().nextDouble() - 0.5) * 0.02);
            if (p.tickCount % 2 == 0) level.addParticle(ParticleTypes.SMOKE, x, y - 0.3, z, 0, -0.08, 0);
        }
        if (p.tickCount % (jump ? 4 : 8) == 0)
            level.playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.BLAZE_BURN, SoundSource.PLAYERS, jump ? 0.35f : 0.15f, jump ? 1.4f : 1.1f, false);
    }
}
