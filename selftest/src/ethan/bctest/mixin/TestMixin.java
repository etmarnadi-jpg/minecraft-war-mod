package ethan.bctest.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Throwaway end-to-end check of the real Bedrock Controls mod inside a test world.
@Mixin(Minecraft.class)
public abstract class TestMixin implements ethan.bctest.Acc {
    @org.spongepowered.asm.mixin.Shadow protected int missTime;
    public int bctest$miss() { return missTime; }
    private static int n = -1, waiting = 0, syncWait = 0, groundWait = 0, hitWait = 0, hitWait5 = 0, jShiftUp = -1;
    private static Zombie z;
    private static ServerPlayer sp;
    private static float zStartHp;
    private static final InputConstants.Key F = InputConstants.getKey("key.keyboard.f");

    /** Debug runs only: BCTEST_ONLY=bigtank in the environment runs just the big tank checks. The full suite never sets it. */
    private static final boolean ONLY_BIG = "bigtank".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only: BCTEST_ONLY=soldiers runs just the soldier checks (phase 5). */
    private static final boolean ONLY_SOLDIERS = "soldiers".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only: BCTEST_ONLY=city runs just the city checks (phase 6). */
    private static final boolean ONLY_CITY = "city".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only: BCTEST_ONLY=heli runs just the helicopter checks (phase 7). */
    private static final boolean ONLY_HELI = "heli".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only: BCTEST_ONLY=more runs just the phase 8 checks (medic, sniper, engineer, Humvees, truck, howitzer, city units). */
    private static final boolean ONLY_MORE = "more".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only (phase 8B): BCTEST_ONLY=jetview runs just the jet view checks (SPEC-03B), =open just the open vehicles
     *  checks (SPEC-07B), =jet the phase 3 jet checks and then both phase 8B stages. */
    private static final boolean ONLY_JV = "jetview".equals(System.getenv("BCTEST_ONLY"));
    private static final boolean ONLY_OPEN = "open".equals(System.getenv("BCTEST_ONLY"));
    private static final boolean ONLY_JET = "jet".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only (phase 8C): BCTEST_ONLY=walk runs just the walk-in big tank checks (SPEC-04B); =bigtank runs the
     *  phase 4 big tank checks and then these. */
    private static final boolean ONLY_WALK = "walk".equals(System.getenv("BCTEST_ONLY"));
    private static final boolean ONLY_WARFEEL = "warfeel".equals(System.getenv("BCTEST_ONLY"));
    private static final boolean ONLY_WARBUILD = "warbuild".equals(System.getenv("BCTEST_ONLY")), ONLY_WARBUILD2 = "warbuild2".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only (phase 11): BCTEST_ONLY=war runs just the war checks T-F1..T-F5, =fair one AI-only fairness war (BCTEST_SEED). */
    private static final boolean ONLY_WAR = "war".equals(System.getenv("BCTEST_ONLY")) || "tactics".equals(System.getenv("BCTEST_ONLY")), ONLY_FAIR = "fair".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only (phase 11D): BCTEST_ONLY=vis runs just the view-from-every-seat checks (T-VIS). */
    private static final boolean ONLY_VIS = "vis".equals(System.getenv("BCTEST_ONLY"));
    /** Debug runs only (phase 12): BCTEST_ONLY=perf runs just the performance measurement (PerfTests) on "War world". */
    private static final boolean ONLY_PERF = "perf".equals(System.getenv("BCTEST_ONLY"));
    /** War phase 11E: the fix round's checks T-E1..T-E10 alone (ethan.bctest.FixTests; full runs run them at the end too). */
    private static final boolean ONLY_FIX = "fix11e".equals(System.getenv("BCTEST_ONLY"));
    /** Phase 14: BCTEST_ONLY=withme runs just the war played like Ethan (WithHimTests) on "War world". */
    private static final boolean ONLY_WITHME = "withme".equals(System.getenv("BCTEST_ONLY"));
    /** Ethan, 16 Oct 2026: BCTEST_ONLY=jetpack runs just the jetpack checks (JetpackTests). */
    private static final boolean ONLY_JETPACK = "jetpack".equals(System.getenv("BCTEST_ONLY"));
    private static boolean jetpackDone;
    /** Ethan, 16 Oct 2026: BCTEST_ONLY=king runs just the King checks (KingTests). */
    private static final boolean ONLY_KING = "king".equals(System.getenv("BCTEST_ONLY"));
    private static boolean kingDone;
    /** Ethan, 16 Oct 2026: BCTEST_ONLY=doom runs just the Doom look and attack checks (DoomLookTests). */
    private static final boolean ONLY_DOOM = "doom".equals(System.getenv("BCTEST_ONLY"));
    /** Ethan, 16 Oct 2026: BCTEST_ONLY=drive runs just the hangar jet and small tank driving checks (DriveTests) on "War world". */
    private static final boolean ONLY_DRIVE = "drive".equals(System.getenv("BCTEST_ONLY"));
    private static boolean driveDone;
    /** Ethan, 16 Oct 2026 ("find the sweet spot"): BCTEST_ONLY=balance runs just his health and damage checks (BalanceTests). */
    private static final boolean ONLY_BALANCE = "balance".equals(System.getenv("BCTEST_ONLY"));
    private static boolean balanceDone;
    private static boolean doomDone;
    private static boolean withDone;
    private static boolean fixDone;
    private static boolean visDone;
    private static final boolean FULL_RUN = System.getenv("BCTEST_ONLY") == null || System.getenv("BCTEST_ONLY").isEmpty();

    private static void log(String s) { System.out.println("[BCTEST] " + s); }
    private static volatile int srvAck = -1;
    private static int barrierAt = -1, barrierWait = 0;
    /** True while the server has not yet run the tasks posted before this client tick (then n is held). */
    private static boolean serverBehind(Minecraft mc) {
        if (barrierAt != n) { barrierAt = n; barrierWait = 0; final int k = n; mc.getSingleplayerServer().execute(() -> srvAck = k); }
        if (srvAck != n && barrierWait++ < 200) { n--; return true; }
        if (barrierWait > 2) log("dbg the server was behind at n=" + n + ": waited " + barrierWait + " ticks");
        return false;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void bctest$tick(CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        // phase 14: the test's wars do not wait for the test player (only WithHimTests plays the war as Ethan does)
        ethan.warmachines.WarManager.aiOnly = !ethan.bctest.WithHimTests.active;
        // phase 14 (complaint 1: "the self-test steps that used to drive"): the game never lets him drive (T-E13 and the
        // withme war check that). The older machine checks (tank, car, jet, big tank, open vehicles) test how the machines
        // move and shoot with the test player at the controls, so the test-only switch is on for them and off for the view,
        // war-feel, build, war and with-him checks; FixTests sets it itself
        if (!(vStage == CLIMB.length + 16 && !fixDone)) ethan.warmachines.entity.Machine.TEST_PLAYER_MAY_DRIVE = playerMayDrive();
        try {
            if (n == -2 || mc.player == null || mc.getSingleplayerServer() == null || mc.gui.screen() != null) {
                if (mc.player != null && mc.player.isDeadOrDying() && waiting++ > 20) { mc.player.respawn(); waiting = 0; }
                return;
            }
            if (mc.player.isDeadOrDying()) return;
            n++;
            // Ethan's jetpack (16 Oct 2026) is worn from the kit: the old checks run without it (it waits in the ender chest; the
            // jetpack checks put it on themselves), so the parachute, armour and on-foot checks see him as before
            if (n == 1) mc.getSingleplayerServer().execute(() -> {
                var np = gp(mc);
                var chest = net.minecraft.world.entity.EquipmentSlot.CHEST;
                if (np.getItemBySlot(chest).is(ethan.warmachines.ModItems.JETPACK)) {
                    var jp = np.getItemBySlot(chest).copy();
                    np.setItemSlot(chest, net.minecraft.world.item.ItemStack.EMPTY);
                    np.getEnderChestInventory().addItem(jp);
                    log("dbg the kit's jetpack taken off for the old checks (into the ender chest)");
                }
            });
            // full run 1 of 16 Oct evening: the jetpack was on him again by check 38 (not at n 1), so Space lifted him off the
            // pistol, AK and Doom spots and 38 and 27-36 failed; kept off through all the old checks, and the tick it came back logged
            if (n > 1 && n % 10 == 0 && gTest < 8 && vStage == 0) { final int k = n; mc.getSingleplayerServer().execute(() -> {
                var np = gp(mc);
                var chest = net.minecraft.world.entity.EquipmentSlot.CHEST;
                if (np.getItemBySlot(chest).is(ethan.warmachines.ModItems.JETPACK)) {
                    var jp = np.getItemBySlot(chest).copy();
                    np.setItemSlot(chest, net.minecraft.world.item.ItemStack.EMPTY);
                    np.getEnderChestInventory().addItem(jp);
                    log("dbg the jetpack was on him again at n=" + k + ": taken off for the old checks");
                }
            }); }
            // the saved player can join in mid-air and fall for 2 s (seen in phase 5: from y 91 to 56; the zombie was put at
            // y 91 and F swung at air): the old tests start once the player stands on the ground
            if (n == 0 && !(ONLY_BIG || ONLY_SOLDIERS) && !mc.player.onGround() && groundWait++ < 400) {
                if (groundWait == 1) log("dbg waiting for the player to land (client y " + mc.player.getY() + ")");
                n--;
                return;
            }
            if ((ONLY_BIG || ONLY_SOLDIERS || ONLY_CITY || ONLY_HELI || ONLY_MORE || ONLY_JV || ONLY_OPEN || ONLY_JET || ONLY_WALK || ONLY_WARFEEL || ONLY_WARBUILD || ONLY_WARBUILD2 || ONLY_WAR || ONLY_FAIR || ONLY_VIS || ONLY_PERF || ONLY_FIX || ONLY_WITHME || ONLY_JETPACK || ONLY_KING || ONLY_DOOM || ONLY_DRIVE || ONLY_BALANCE) && n >= 40) { if (n == 40) { mc.options.keyShift.setDown(false); log("BCTEST_ONLY=" + System.getenv("BCTEST_ONLY") + ": only those checks run (a quick debug run, not the full suite)"); gTest = 8; vStage = 0; vT = 0; } vehicleTests(mc); return; }
            // phase 11C: the tank and car checks (10-14) post server work at n 190/240/262/270 and judge it a few client ticks
            // later; in the 11C full run the server ran 14+ client ticks behind just after the world loaded (check 12's server
            // line came after check 14's), so 12 and 14 failed on a race. Hold the count here until the server has run
            // everything posted before (at most 200 ticks).
            if ((n == 192 || n == 241 || n == 263 || n == 271) && serverBehind(mc)) return;
            if (n == 0) {
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    sp = server.getPlayerList().getPlayers().get(0);
                    boolean kit = kitCount(sp, ethan.warmachines.ModItems.AK) >= 1 && kitCount(sp, ethan.warmachines.ModItems.PISTOL) >= 1 && kitCount(sp, ethan.warmachines.ModItems.MACHINE_GUN) >= 1 && kitCount(sp, ethan.warmachines.ModItems.TANK) >= 1 && kitCount(sp, ethan.warmachines.ModItems.CAR) >= 1;
                    log((kit ? "PASS" : "FAIL") + " 0: starter kit given on joining the world (AK=" + kitCount(sp, ethan.warmachines.ModItems.AK) + " tank=" + kitCount(sp, ethan.warmachines.ModItems.TANK) + " car=" + kitCount(sp, ethan.warmachines.ModItems.CAR) + ")");
                    int jets = kitCount(sp, ethan.warmachines.ModItems.FIGHTER_JET);
                    log((jets == 1 ? "PASS" : "FAIL") + " T-J0: the starter kit has one fighter jet (" + jets + ")");
                    int rl = count(sp, ethan.warmachines.ModItems.ROCKET_LAUNCHER) + (sp.getEnderChestInventory().countItem(ethan.warmachines.ModItems.ROCKET_LAUNCHER));
                    log((rl == 0 ? "PASS" : "FAIL") + " T-G6a: after joining there is no rocket launcher in the bag or ender chest (" + rl + ")");
                    sp.setPermanentlyInvulnerable(true);
                    sp.setHealth(20f);
                    sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                    Vec3 look = sp.getLookAngle();
                    Vec3 d = new Vec3(look.x, 0, look.z).normalize();
                    Vec3 pos = sp.position().add(d.scale(2.0));
                    // clear the space between the player and the zombie, whatever the saved game has there (rock, trees)
                    {
                        Vec3 sd = new Vec3(-d.z, 0, d.x);
                        for (int k = 0; k <= 4; k++) for (int w = -1; w <= 1; w++) for (int h = 0; h <= 3; h++)
                            sp.level().setBlock(BlockPos.containing(sp.getX() + d.x * k + sd.x * w, sp.getY() + h, sp.getZ() + d.z * k + sd.z * w), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    }
                    z = net.minecraft.world.entity.EntityTypes.ZOMBIE.spawn(sp.level(), BlockPos.containing(pos), EntitySpawnReason.COMMAND);
                    z.setNoAi(true);
                    z.snapTo(pos.x, sp.getY(), pos.z);
                    zStartHp = z.getHealth();
                    log("setup ok, zombie hp " + zStartHp);
                });
                return;
            }
            if (z == null) { n = 0; return; }
            // a busy client can join a step behind the server and fall (seen once in phase 5: client y 56, server y 91, so F
            // hit air): wait until the client stands where the server put the player, sending the position again now and then
            if (n >= 1 && n < 20 && mc.player.position().distanceTo(z.position()) > 4 && syncWait < 300) {
                if (syncWait++ % 20 == 0) {
                    log("dbg the client player is at " + mc.player.position() + ", the server's at " + sp.position() + ": sending the position again");
                    var s0 = sp;
                    mc.getSingleplayerServer().execute(() -> s0.connection.teleport(s0.getX(), s0.getY(), s0.getZ(), s0.getYRot(), s0.getXRot()));
                }
                n--;
                return;
            }
            if (n < 60) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(z.getX(), z.getY() + 1.2, z.getZ()));
            if (n == 20) mc.options.keyShift.setDown(true);
            if (n == 30) log((mc.player.isUsingItem() ? "PASS" : "FAIL") + " 1: Shift raises shield (using=" + mc.player.isUsingItem() + ")");
            if (n == 39) log("dbg hit=" + mc.hitResult + " type=" + (mc.hitResult==null?null:mc.hitResult.getType()) + " player=" + mc.player.position() + " rot=" + mc.player.getXRot() + "/" + mc.player.getYRot() + " zombie=" + z.position() + " zHurt=" + z.hurtTime + " missTime=" + ((ethan.bctest.Acc) mc).bctest$miss() + " strength=" + mc.player.getAttackStrengthScale(0f) + " main=" + mc.player.getMainHandItem());
            if (n == 40) { KeyMapping.click(F); }
            if (n >= 40 && n <= 46) log("dbg n=" + n + " strength=" + mc.player.getAttackStrengthScale(0f) + " zRemoved=" + z.isRemoved() + " zHp=" + z.getHealth() + " hurt=" + z.hurtTime + " diff=" + mc.getSingleplayerServer().getWorldData().getDifficulty() + " zInv=" + z.isInvulnerable());
            // phase 11B: a busy server takes the hit a few ticks late (phase 11's full run: 20 -> 20 at n 46, and the zombie
            // had 18 when check 5 began): wait up to 100 more ticks for it, Shift still held, before judging
            if (n == 46 && z.getHealth() >= zStartHp && hitWait < 100) { hitWait++; n--; return; }
            if (n == 46) {
                log((z.getHealth() < zStartHp ? "PASS" : "FAIL") + " 2: F hit the zombie while Shift held (hp " + zStartHp + " -> " + z.getHealth() + (hitWait > 0 ? ", the hit landed " + hitWait + " ticks late" : "") + ")");
                log((mc.player.isUsingItem() ? "PASS" : "FAIL") + " 3: shield still up after the hit (using=" + mc.player.isUsingItem() + ")");
            }
            if (n == 50) mc.options.keyShift.setDown(false);
            if (n == 60) log((!mc.player.isUsingItem() ? "PASS" : "FAIL") + " 4: releasing Shift lowers shield (using=" + mc.player.isUsingItem() + ")");
            if (n == 70) { zStartHp = z.getHealth(); mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(z.getX(), z.getY() + 1.2, z.getZ())); }
            if (n == 90) { KeyMapping.click(F); }
            // phase 14 full run 1: 16 -> 16 at n 96, the same late hit as check 2 on a busy server: wait up to 100 more ticks
            if (n == 96 && z.getHealth() >= zStartHp && hitWait5 < 100) { hitWait5++; n--; return; }
            if (n == 96) log((z.getHealth() < zStartHp ? "PASS" : "FAIL") + " 5: F alone still hits (hp " + zStartHp + " -> " + z.getHealth() + (hitWait5 > 0 ? ", the hit landed " + hitWait5 + " ticks late" : "") + ")");
            if (n == 100) mc.getSingleplayerServer().execute(() -> sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE, 8)));
            if (n == 110) mc.options.keyShift.setDown(true);
            if (n == 120) log((!mc.player.isUsingItem() ? "PASS" : "FAIL") + " 6: Shift with blocks in hand only sneaks, no shield (using=" + mc.player.isUsingItem() + ")");
            if (n == 125) { mc.options.keyShift.setDown(false); }
            warTests(mc);
        } catch (Throwable t) {
            log("ERROR " + t);
            t.printStackTrace();
            n = -2;
        }
    }

    // ---------- war machines checks ----------
    private static Vec3 startPos;
    private static Vec3 dir;            // fixed horizontal forward direction for the whole weapons test
    private static BlockPos glass, glass2;
    private static net.minecraft.world.entity.Entity veh;
    private static Vec3 vStart;
    /** Phase 14: the kit goes in the bag, and what does not fit waits in his ender chest (giveKit); both count. */
    private static int kitCount(ServerPlayer p, net.minecraft.world.item.Item it) { return count(p, it) + p.getEnderChestInventory().countItem(it); }
    private static int count(ServerPlayer p, net.minecraft.world.item.Item it) {
        int c = 0; var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(it)) c += inv.getItem(i).getCount();
        return c;
    }
    private static void aim(Minecraft mc, Vec3 t) { mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, t); }
    private static Vec3 c(BlockPos b) { return new Vec3(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5); }
    private static int bulletsBefore, shellsBefore;
    private static float pitch0, yaw0;
    private static Vec3 cp;
    private static int rockStart;
    private static Zombie z2;
    private static float z2Hp;

    private static void shot(Minecraft mc, String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, c -> log("shot " + name));
    }

    private void warTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (n < 130) return;
        if (n == 130) {
            mc.player.setYRot(-90f); mc.player.setXRot(0f);
            server.execute(() -> {
                sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                sp.getInventory().clearContent();
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ethan.warmachines.ModItems.AK));
                sp.getInventory().add(new ItemStack(ethan.warmachines.ModItems.BULLET, 64));
                sp.getInventory().add(new ItemStack(ethan.warmachines.ModItems.TANK_SHELL, 8));
                Vec3 look = sp.getLookAngle();
                dir = new Vec3(1, 0, 0);
                startPos = sp.position();
                var level = sp.level();
                // flat stone arena: 40 behind to 140 ahead (east), 25 wide, 8 tall
                int px = (int) Math.floor(sp.getX()), py = (int) Math.floor(sp.getY()), pz = (int) Math.floor(sp.getZ());
                for (int x = px - 40; x <= px + 140; x++) for (int zz = pz - 12; zz <= pz + 12; zz++) {
                    level.setBlock(new BlockPos(x, py - 1, zz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                    for (int h = 0; h <= 8; h++) level.setBlock(new BlockPos(x, py + h, zz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    if (x % 5 == 0 && zz % 5 == 0) level.setBlock(new BlockPos(x, py + 5, zz), net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState(), 2);
                }
                Vec3 side = new Vec3(-dir.z, 0, dir.x);
                // glass target 8 blocks to the side at eye level
                Vec3 eye = sp.getEyePosition();
                glass = BlockPos.containing(eye.x + side.x * 8, eye.y, eye.z + side.z * 8);
                for (int d = 1; d <= 9; d++) for (int h = -1; h <= 1; h++) {
                    BlockPos bp = BlockPos.containing(eye.x + side.x * d, eye.y + h, eye.z + side.z * d);
                    level.setBlock(bp, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(glass, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(), 2);
                bulletsBefore = count(sp, ethan.warmachines.ModItems.BULLET);
                log("war setup ok, bullets " + bulletsBefore + " glass " + glass + " dir " + dir);
            });
            return;
        }
        if (glass == null) { n = 130; return; }
        // 7/8: AK fired by holding the use key, destroys the glass with an explosion
        if (n >= 132 && n < 152) aim(mc, c(glass));
        if (n == 140) mc.options.keyUse.setDown(true);
        if (n == 150) mc.options.keyUse.setDown(false);
        if (n == 145) shot(mc, "ak.png");
        if (n == 156) {
            server.execute(() -> {
                boolean gone = sp.level().getBlockState(glass).isAir();
                int left = count(sp, ethan.warmachines.ModItems.BULLET);
                log((!gone ? "PASS" : "FAIL") + " 7 (adapted): AK bullets no longer explode, the glass is still there (air=" + gone + ")");
                log((left == bulletsBefore ? "PASS" : "FAIL") + " 8: infinite ammo, bullets not used (" + bulletsBefore + " -> " + left + ")");
                // zombie target on the other side
                Vec3 side = new Vec3(dir.z, 0, -dir.x);
                Vec3 pos = sp.position().add(side.scale(6));
                for (int k = 0; k <= 7; k++) for (int w = -1; w <= 1; w++) for (int h = 0; h <= 3; h++) {
                    Vec3 fw = new Vec3(-side.z, 0, side.x);
                    sp.level().setBlock(BlockPos.containing(sp.getX() + side.x * k + fw.x * w, sp.getY() + h, sp.getZ() + side.z * k + fw.z * w), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
                z2 = net.minecraft.world.entity.EntityTypes.ZOMBIE.spawn(sp.level(), BlockPos.containing(pos), EntitySpawnReason.COMMAND);
                z2.setNoAi(true); z2.snapTo(pos.x, sp.getY(), pos.z); z2Hp = z2.getHealth();
            });
        }
        if (z2 == null) return;
        if (n >= 158 && n < 178) aim(mc, new Vec3(z2.getX(), z2.getY() + 1.2, z2.getZ()));
        if (n == 160) mc.options.keyUse.setDown(true);
        if (n == 172) mc.options.keyUse.setDown(false);
        if (n == 180) {
            boolean ok = z2.isRemoved() || z2.isDeadOrDying() || z2.getHealth() < z2Hp;
            log((ok ? "PASS" : "FAIL") + " 9: gun shots damaged the zombie (hp " + z2Hp + " -> " + z2.getHealth() + ")");
        }
        // tank
        if (n == 190) {
            server.execute(() -> {
                sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                var t = ethan.warmachines.ModEntities.TANK.create(sp.level(), EntitySpawnReason.COMMAND);
                float yaw = (float) (Math.toDegrees(Math.atan2(-dir.x, dir.z)));
                t.snapTo(sp.getX(), sp.getY(), sp.getZ(), yaw, 0f);
                sp.level().addFreshEntity(t);
                sp.startRiding(t);
                veh = t; vStart = t.position();
                // phase 14 full runs 1 and 2 (8 -> 24): he picked up a dropped stack of 16 shells on the drive (the starter kit
                // drops what fits neither his bag nor his ender chest at his feet); loose shells near the drive are cleared first
                var loose = sp.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, sp.getBoundingBox().inflate(80),
                        ie -> ie.getItem().is(ethan.warmachines.ModItems.TANK_SHELL));
                if (!loose.isEmpty()) log("dbg check 13: cleared " + loose.size() + " loose shell stack(s) near the drive");
                loose.forEach(net.minecraft.world.entity.Entity::discard);
                shellsBefore = count(sp, ethan.warmachines.ModItems.TANK_SHELL);
            });
        }
        if (n == 196) log((mc.player.getVehicle() instanceof ethan.warmachines.entity.Tank ? "PASS" : "FAIL") + " 10: tank mounted (vehicle=" + mc.player.getVehicle() + ")");
        if (n == 198) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        if (n == 203 || n == 225) shot(mc, "tank" + n + ".png");
        if (n == 197) mc.options.keyUp.setDown(true);
        if (n == 237) { mc.options.keyUp.setDown(false); double dist = veh.position().distanceTo(vStart); log((dist > 4 ? "PASS" : "FAIL") + " 11: tank drove " + String.format("%.1f", dist) + " blocks in 40 ticks"); }
        if (n == 240) {
            server.execute(() -> {
                // glass 25 blocks ahead of where the tank is now, with a cleared 3x3 corridor to it
                double ey = sp.getEyeY();
                for (int d = 3; d <= 24; d++) for (int w = -1; w <= 1; w++) for (int h = -1; h <= 1; h++) {
                    Vec3 side = new Vec3(-dir.z, 0, dir.x);
                    sp.level().setBlock(BlockPos.containing(sp.getX() + dir.x * d + side.x * w, ey + h, sp.getZ() + dir.z * d + side.z * w),
                            net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
                glass2 = BlockPos.containing(sp.getX() + dir.x * 25, ey, sp.getZ() + dir.z * 25);
                sp.level().setBlock(glass2, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(), 2);
            });
        }
        if (n >= 243 && n < 262 && glass2 != null) aim(mc, c(glass2));
        if (n == 246) mc.options.keyUse.setDown(true);
        if (n == 249) mc.options.keyUse.setDown(false);
        if (n == 262) {
            server.execute(() -> {
                boolean gone = sp.level().getBlockState(glass2).isAir();
                int left = count(sp, ethan.warmachines.ModItems.TANK_SHELL);
                log((gone ? "PASS" : "FAIL") + " 12: tank shell exploded the glass 25 blocks away (air=" + gone + ")");
                log((left == shellsBefore ? "PASS" : "FAIL") + " 13: infinite ammo, shells not used (" + shellsBefore + " -> " + left + ")");
                sp.stopRiding(); veh.discard();
            });
        }
        // car
        if (n == 270) {
            server.execute(() -> {
                var t = ethan.warmachines.ModEntities.CAR.create(sp.level(), EntitySpawnReason.COMMAND);
                float yaw = (float) (Math.toDegrees(Math.atan2(-dir.x, dir.z)));
                t.snapTo(startPos.x - dir.x * 10, startPos.y, startPos.z - dir.z * 10, yaw, 0f);
                sp.level().addFreshEntity(t);
                sp.startRiding(t);
                veh = t; vStart = t.position();
            });
        }
        if (n >= 270 && n <= 282 && veh != null) log("dbg v n=" + n + " pos=" + veh.position() + " dm=" + veh.getDeltaMovement() + " startPos=" + startPos + " dir=" + dir);
        if (n == 276) log((mc.player.getVehicle() instanceof ethan.warmachines.entity.Car ? "PASS" : "FAIL") + " 14: car mounted (vehicle=" + mc.player.getVehicle() + ")");
        if (n == 272) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        if (n == 281 || n == 300) shot(mc, "car" + n + ".png");
        if (n == 277) { mc.options.keyUp.setDown(true); vStart = veh.position(); }
        if (n >= 277 && n % 10 == 0 && n <= 317) log("dbg car n=" + n + " dist=" + String.format("%.1f", veh.position().distanceTo(vStart)));
        if (n == 317) { mc.options.keyUp.setDown(false); double dist = veh.position().distanceTo(vStart); log((dist > 25 ? "PASS" : "FAIL") + " 15: car drove " + String.format("%.1f", dist) + " blocks in 40 ticks (" + String.format("%.0f", dist / 2.0) + " blocks/sec)"); }
        if (n == 325) { server.execute(() -> { sp.stopRiding(); veh.discard();
            long c = server.getRecipeManager().getRecipes().stream().filter(r -> r.id().toString().contains("warmachines")).count();
            long rr = server.getRecipeManager().getRecipes().stream().filter(r -> r.id().toString().contains("rocket_launcher")).count();
            log((c == 20 && rr == 0 ? "PASS" : "FAIL") + " 16 (adapted): all 20 crafting recipes loaded (phase 3 added the fighter jet, phase 4 the big tank, phase 7 the helicopter, phase 8 the sniper rifle, two Humvees, the troop truck and the howitzer, phase 9 the radio, two smoke grenades and the flare gun), none for the rocket launcher (" + c + ", rocket " + rr + ")"); }); }
        if (n == 335) {
            server.execute(() -> { sp.setPermanentlyInvulnerable(false); sp.getInventory().clearContent(); sp.kill(sp.level()); });
        }
        if (n == 345) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                boolean kit = count(np, ethan.warmachines.ModItems.AK) == 1 && count(np, ethan.warmachines.ModItems.PISTOL) == 1 && count(np, ethan.warmachines.ModItems.MACHINE_GUN) == 1 && count(np, ethan.warmachines.ModItems.TANK) == 1 && count(np, ethan.warmachines.ModItems.CAR) == 1 && count(np, ethan.warmachines.ModItems.ROCKET_LAUNCHER) == 0;
                log((kit ? "PASS" : "FAIL") + " 17 (adapted, no rocket launcher): kit back after dying and respawning (AK=" + count(np, ethan.warmachines.ModItems.AK) + " tank=" + count(np, ethan.warmachines.ModItems.TANK) + ")");
                float hp = np.getHealth();
                np.hurtServer(np.level(), np.level().damageSources().fall(), 8f);
                log((np.getHealth() == hp ? "PASS" : "FAIL") + " 18: no fall damage (hp " + hp + " -> " + np.getHealth() + ")");
                np.hurtServer(np.level(), np.level().damageSources().generic(), 4f);
                log((np.getHealth() < hp ? "PASS" : "FAIL") + " 19: other damage still works (hp " + np.getHealth() + ")");
            });
        }
        if (n == 355) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                np.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ethan.warmachines.ModItems.AK));
            });
        }
        if (n == 362) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                cp = np.position();
                for (int x = 0; x <= 30; x++) for (int zz = -2; zz <= 2; zz++) {
                    np.level().setBlock(BlockPos.containing(cp.x + x, cp.y - 1, cp.z + zz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                    for (int h = 0; h <= 4; h++) if (x > 0 || zz != 0) np.level().setBlock(BlockPos.containing(cp.x + x, cp.y + h, cp.z + zz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
                var cow = net.minecraft.world.entity.EntityTypes.COW.spawn(np.level(), BlockPos.containing(cp.x + 6, cp.y, cp.z), EntitySpawnReason.COMMAND);
                cow.setNoAi(true); cow.snapTo(cp.x + 6, cp.y, cp.z);
                int shots = 0;
                while (cow.isAlive() && shots < 20) {
                    Vec3 tgt = new Vec3(cow.getX(), cow.getY() + 0.7, cow.getZ());
                    Vec3 d = tgt.subtract(np.getEyePosition()).normalize();
                    ethan.warmachines.Shooting.shoot(np, np.getEyePosition(), d, 150, 0f, 7f, 0f,
                            net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_BLAST, 1f, 1f);
                    shots++;
                }
                // bullets do not explode any more: set off a small blast where the cow fell to check the drops survive it
                ethan.warmachines.Shooting.blast(np.level(), np, new Vec3(cp.x + 6.5, cp.y + 0.5, cp.z + 0.5), 1.2f);
                log("cow dead=" + !cow.isAlive() + " after " + shots + " shots, cow hp " + cow.getHealth());
            });
        }
        if (n == 375) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var box = new net.minecraft.world.phys.AABB(cp.x + 6, cp.y, cp.z, cp.x + 6, cp.y + 1, cp.z).inflate(8);
                int meat = 0;
                for (var ie : np.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
                    var st = ie.getItem();
                    if (st.is(Items.BEEF) || st.is(Items.LEATHER)) meat += st.getCount();
                }
                log((meat > 0 ? "PASS" : "FAIL") + " 20 (adapted): the animal's drops stay after an explosion (" + meat + " beef/leather)");
                // blocks: an oak log shot with a gun round and another with a tank shell must both drop
                for (int k = 0; k < 2; k++) {
                    BlockPos lp = BlockPos.containing(cp.x + 10 + k * 8, cp.y, cp.z);
                    np.level().setBlock(lp, net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState(), 2);
                    Vec3 tgt = new Vec3(lp.getX() + 0.5, lp.getY() + 0.5, lp.getZ() + 0.5);
                    if (k == 0) {
                        ethan.warmachines.Shooting.blast(np.level(), np, tgt, 1.2f);   // gun-round sized blast right on the log
                    } else {
                        ethan.warmachines.Shooting.blast(np.level(), np, tgt, 6f);   // tank-shell sized blast right on the log
                    }
                }
            });
        }
        if (n == 378) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                for (int k = 0; k < 2; k++) {
                    var box = new net.minecraft.world.phys.AABB(cp.x + 10 + k * 8 - 3, cp.y - 1, cp.z - 3, cp.x + 10 + k * 8 + 3, cp.y + 3, cp.z + 3);
                    int logs = 0;
                    for (var ie : np.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) if (ie.getItem().is(Items.OAK_LOG)) logs += ie.getItem().getCount();
                    log((logs > 0 ? "PASS" : "FAIL") + " 22" + (k == 0 ? "a" : "b") + ": exploded block drops its material (" + (k == 0 ? "small blast" : "tank shell") + ": " + logs + " logs)");
                }
            });
        }
        if (n == 382) { pitch0 = mc.player.getXRot(); yaw0 = mc.player.getYRot(); mc.options.keyUse.setDown(true); }
        if (n == 397) { mc.options.keyUse.setDown(false); log((Math.abs(mc.player.getXRot() - pitch0) < 0.01 && Math.abs(mc.player.getYRot() - yaw0) < 0.01 ? "PASS" : "FAIL") + " 21: gun does not climb when firing (pitch " + pitch0 + " -> " + mc.player.getXRot() + ")"); }
        if (n == 404) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                np.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                for (int x = -5; x <= 5; x++) for (int y = -2; y <= 8; y++) for (int z = -5; z <= 5; z++)
                    np.level().setBlock(BlockPos.containing(cp.x + 22 + x, cp.y + y + 1, cp.z + z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                rockStart = 0;
                for (int x = -5; x <= 5; x++) for (int y = -2; y <= 8; y++) for (int z = -5; z <= 5; z++)
                    if (!np.level().getBlockState(BlockPos.containing(cp.x + 22 + x, cp.y + y + 1, cp.z + z)).isAir()) rockStart++;
                Vec3 tgt = new Vec3(cp.x + 22, cp.y + 3, cp.z);
                ethan.warmachines.Projectiles.launch(np, ethan.warmachines.Projectiles.Kind.ROCKET, np.getEyePosition().add(0, -0.3, 0), tgt);
            });
        }
        if (n == 422) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                int left = 0;
                for (int x = -5; x <= 5; x++) for (int y = -2; y <= 8; y++) for (int z = -5; z <= 5; z++)
                    if (!np.level().getBlockState(BlockPos.containing(cp.x + 22 + x, cp.y + y + 1, cp.z + z)).isAir()) left++;
                log((rockStart - left >= 20 && rockStart - left <= 500 ? "PASS" : "FAIL") + " 23 (adapted, phase 2): the tank rocket (direct 25, one blast of 5) blows a hole, no longer a huge one (" + (rockStart - left) + " of " + rockStart + " blocks gone, want 20..500)");
            });
        }
        if (n == 430) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                int before = count(np, ethan.warmachines.ModItems.CAR);
                var car = ethan.warmachines.ModEntities.CAR.create(np.level(), EntitySpawnReason.COMMAND);
                car.snapTo(np.getX() - 6, np.getY(), np.getZ(), 0f, 0f);
                np.level().addFreshEntity(car);
                boolean first = car.hurtServer(np.level(), np.level().damageSources().playerAttack(np), 1f);
                boolean stillThere = !car.isRemoved();
                car.hurtServer(np.level(), np.level().damageSources().playerAttack(np), 1f);
                int after = count(np, ethan.warmachines.ModItems.CAR);
                log((stillThere && car.isRemoved() && after == before + 1 ? "PASS" : "FAIL") + " 24: hit it twice and it packs into the inventory (first hit kept it=" + stillThere + ", removed after 2nd=" + car.isRemoved() + ", cars " + before + " -> " + after + ")");
            });
        }
        if (n == 440) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var car = ethan.warmachines.ModEntities.CAR.create(np.level(), EntitySpawnReason.COMMAND);
                car.snapTo(np.getX(), np.getY(), np.getZ(), 0f, 0f);
                np.level().addFreshEntity(car);
                np.startRiding(car);
            });
        }
        if (n == 448) { log("dbg riding=" + (mc.player.getVehicle() != null)); mc.options.keyShift.setDown(true); }
        if (n == 458) { mc.options.keyShift.setDown(false); log((mc.player.getVehicle() == null ? "PASS" : "FAIL") + " 25: Shift gets you out of the car (vehicle=" + mc.player.getVehicle() + ")"); }
        if (n == 462) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var car = ethan.warmachines.ModEntities.CAR.create(np.level(), EntitySpawnReason.COMMAND);
                car.snapTo(np.getX(), np.getY(), np.getZ(), 0f, 0f);
                np.level().addFreshEntity(car);
                np.startRiding(car);
            });
        }
        if (n == 470) mc.options.keyJump.setDown(true);
        if (n == 472) mc.options.keyJump.setDown(false);
        if (n == 480) { log((mc.player.getVehicle() == null ? "PASS" : "FAIL") + " 26: Space gets you out of the car (vehicle=" + mc.player.getVehicle() + ")"); }
        newTests(mc);
    }

    // ---------- rocket far, pistol, AK flash, Mask of Doom ----------
    private static final InputConstants.Key RKEY = InputConstants.getKey("key.keyboard.r");
    private static BlockPos sc;
    private static double y0, maxHov, wobMin, wobMax;
    private static final java.util.List<net.minecraft.world.entity.animal.golem.IronGolem> golems = new java.util.ArrayList<>();
    private static volatile boolean golemsJudged;
    private static volatile int golemHitAt = -1;
    private static final int HH = (int) ethan.warmachines.client.DoomClient.HOVER;
    private static int wallStart, singles0, doubles0, slams0, started0, broke0, beam0, stops0, exploded0, farMark;
    private static Zombie bz;
    private static BlockPos deathPos;

    private static int countBlocks(net.minecraft.server.level.ServerLevel l, net.minecraft.world.level.block.Block b, int x0, int y0_, int z0, int x1, int y1, int z1) {
        int c = 0;
        for (int x = x0; x <= x1; x++) for (int y = y0_; y <= y1; y++) for (int z = z0; z <= z1; z++)
            if (l.getBlockState(new BlockPos(x, y, z)).is(b)) c++;
        return c;
    }

    private static void buildWall(net.minecraft.server.level.ServerLevel l) {
        for (int x = 0; x < 3; x++) for (int y = 0; y < 9; y++) for (int z = -4; z <= 4; z++)
            l.setBlock(new BlockPos(sc.getX() + 35 + x, (int) y0 + HH - 4 + y, sc.getZ() + z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
    }

    private static int wallCount(net.minecraft.server.level.ServerLevel l) {
        return countBlocks(l, net.minecraft.world.level.block.Blocks.STONE, sc.getX() + 35, (int) y0 + HH - 4, sc.getZ() - 4, sc.getX() + 37, (int) y0 + HH + 4, sc.getZ() + 4);
    }

    private void newTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (n < 486) return;
        // ---- rocket flies far, pistol breaks exactly one block, AK muzzle fire ----
        if (n == 486) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var l = np.level();
                Vec3 from = new Vec3(cp.x, cp.y + 150, cp.z);
                Vec3 target = new Vec3(cp.x + 150, cp.y + 150, cp.z);
                if (!l.hasChunkAt(BlockPos.containing(target))) { log("SKIP 40: far target chunk not loaded"); farMark = -1; return; }
                for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++)
                    l.setBlock(BlockPos.containing(target.add(dx, dy, dz)), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                farMark = ethan.warmachines.Projectiles.exploded;
                ethan.warmachines.Projectiles.farthestTravel = 0;
                ethan.warmachines.Projectiles.launch(np, ethan.warmachines.Projectiles.Kind.ROCKET, from, target);
                Vec3 imp = ethan.warmachines.Shooting.shoot(np, from, new Vec3(1, 0, 0), 600, 0f, 5f, 0f, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_BLAST, 1f, 1f, 0);
                log((imp != null && imp.x - from.x > 140 ? "PASS" : "FAIL") + " 41: a bullet travels far (hit at " + (imp == null ? "nothing" : String.format("%.0f", imp.x - from.x)) + " blocks)");
            });
        }
        if (n == 548) {
            server.execute(() -> {
                if (farMark < 0) return;
                boolean ok = ethan.warmachines.Projectiles.exploded > farMark && ethan.warmachines.Projectiles.farthestTravel > 140;
                log((ok ? "PASS" : "FAIL") + " 40: the missile flew far before blowing up (" + String.format("%.0f", ethan.warmachines.Projectiles.farthestTravel) + " blocks away from me)");
            });
        }
        if (n == 520) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var l = np.level();
                np.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ethan.warmachines.ModItems.PISTOL));
                for (int z = -2; z <= 2; z++) for (int y = 0; y <= 4; y++)
                    l.setBlock(BlockPos.containing(cp.x + 14, cp.y + y, cp.z + z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                np.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(cp.x + 14.5, cp.y + 2.5, cp.z + 0.5));
                wallStart = countBlocks(l, net.minecraft.world.level.block.Blocks.STONE, (int) cp.x + 8, (int) cp.y, (int) cp.z - 3, (int) cp.x + 20, (int) cp.y + 5, (int) cp.z + 3);
                ethan.warmachines.Weapons.handleFire(np);
            });
        }
        if (n == 524) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var l = np.level();
                int after = countBlocks(l, net.minecraft.world.level.block.Blocks.STONE, (int) cp.x + 8, (int) cp.y, (int) cp.z - 3, (int) cp.x + 20, (int) cp.y + 5, (int) cp.z + 3);
                int drops = 0;
                for (var ie : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(cp.x + 10, cp.y - 1, cp.z - 4, cp.x + 18, cp.y + 6, cp.z + 4)))
                    if (ie.getItem().is(Items.COBBLESTONE)) drops += ie.getItem().getCount();
                log((wallStart - after == 1 ? "PASS" : "FAIL") + " 38: the pistol breaks exactly one block (" + wallStart + " -> " + after + " stone, " + drops + " cobblestone dropped)");
            });
        }
        if (n == 527) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                np.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ethan.warmachines.ModItems.AK));
            });
            mc.options.keyUse.setDown(true);
        }
        if (n == 531) shot(mc, "ak_fire.png");
        if (n >= 529 && n <= 533) {
            // looked for on 5 ticks while the trigger is held (the light lasts 3 ticks after each shot; full run 1 of phase 7
            // looked on one tick only and missed it once on a busy start)
            final boolean last = n == 533;
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var eye = np.blockPosition();
                for (int dx = -3; dx <= 3; dx++) for (int dy = -2; dy <= 3; dy++) for (int dz = -3; dz <= 3; dz++)
                    if (np.level().getBlockState(eye.offset(dx, dy, dz)).is(net.minecraft.world.level.block.Blocks.LIGHT)) akLight = true;
                if (last) log((akLight ? "PASS" : "FAIL") + " 39: the AK lights up the muzzle (light block at the barrel while firing)");
            });
        }
        if (n == 534) mc.options.keyUse.setDown(false);
        if (n == 560) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                boolean light = false;
                var eye = np.blockPosition();
                for (int dx = -3; dx <= 3; dx++) for (int dy = -2; dy <= 3; dy++) for (int dz = -3; dz <= 3; dz++)
                    if (np.level().getBlockState(eye.offset(dx, dy, dz)).is(net.minecraft.world.level.block.Blocks.LIGHT)) light = true;
                log((!light ? "PASS" : "FAIL") + " 39b: the muzzle light goes away after firing stops");
            });
        }
        doomTests(mc, n - 600);
    }

    private void doomTests(Minecraft mc, int t) {
        var server = mc.getSingleplayerServer();
        if (t < 0) return;
        if (t == 0) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var l = np.level();
                y0 = Math.floor(cp.y) + 100;
                sc = new BlockPos((int) Math.floor(cp.x), (int) y0, (int) Math.floor(cp.z) + 80);
                for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++)
                    l.setBlock(new BlockPos(sc.getX() + x, (int) y0 - 1, sc.getZ() + z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) for (int y = 0; y < 3; y++)
                    l.setBlock(new BlockPos(sc.getX() + x, (int) y0 + y, sc.getZ() + z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                np.teleportTo(sc.getX() + 0.5, y0, sc.getZ() + 0.5);
                np.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ethan.warmachines.ModItems.MASK_OF_DOOM));
                np.setPermanentlyInvulnerable(true);
            });
        }
        if (t == 6) { mc.player.setYRot(-90f); mc.player.setXRot(0f); }
        if (t == 12) { KeyMapping.click(RKEY); }
        if (t == 20) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                boolean on = ethan.warmachines.Doom.isDoom(np) && np.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(ethan.warmachines.ModItems.DOOM_HELMET)
                        && np.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ethan.warmachines.ModItems.DOOM_CHESTPLATE)
                        && np.getAbilities().mayfly && np.getMaxHealth() >= 199f + ethan.warmachines.WarMachines.PLAYER_HP - 20;
                log((on ? "PASS" : "FAIL") + " 27: R with the mask in hand turns doom on (armour on, max health " + np.getMaxHealth() + ", can fly " + np.getAbilities().mayfly + ")");
            });
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        if (t == 25) { mc.options.keyJump.setDown(true); maxHov = 0; }
        if (t > 25 && t <= 85) maxHov = Math.max(maxHov, mc.player.getY() - y0);
        if (t == 85) {
            double h = mc.player.getY() - y0;
            log((Math.abs(h - ethan.warmachines.client.DoomClient.HOVER) <= 1.5 && maxHov <= ethan.warmachines.client.DoomClient.HOVER + 1.5 ? "PASS" : "FAIL") + " 28: holding Space rises to one fixed height (" + String.format("%.2f", h) + " above the ground, highest " + String.format("%.2f", maxHov) + ")");
            mc.options.keyJump.setDown(false);
            shot(mc, "doom_hover.png");
        }
        if (t == 90) { wobMin = 1e9; wobMax = -1e9; }
        if (t >= 90 && t <= 105) { wobMin = Math.min(wobMin, mc.player.getY()); wobMax = Math.max(wobMax, mc.player.getY()); }
        if (t == 105) {
            double h = mc.player.getY() - y0;
            log((Math.abs(h - ethan.warmachines.client.DoomClient.HOVER) <= 1.5 && wobMax - wobMin < 0.05 ? "PASS" : "FAIL") + " 29: after letting go of Space I keep hovering perfectly still (" + String.format("%.2f", h) + " above the ground, wobble " + String.format("%.3f", wobMax - wobMin) + ")");
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        }
        // tap F: green balls
        if (t == 108) {
            server.execute(() -> {
                var l = server.getPlayerList().getPlayers().get(0).level();
                buildWall(l);
                wallStart = wallCount(l);
                singles0 = ethan.warmachines.Doom.singles; doubles0 = ethan.warmachines.Doom.doubles;
                exploded0 = ethan.warmachines.Projectiles.exploded;
            });
        }
        if (t == 112) mc.options.keyAttack.setDown(true);
        if (t == 114) mc.options.keyAttack.setDown(false);
        if (t == 118) shot(mc, "doom_balls.png");
        if (t == 150) {
            server.execute(() -> {
                var l = server.getPlayerList().getPlayers().get(0).level();
                int now = wallCount(l);
                boolean ok = ethan.warmachines.Doom.singles == singles0 + 1 && ethan.warmachines.Doom.doubles == doubles0 && wallStart - now >= 40 && ethan.warmachines.Projectiles.exploded > exploded0;
                log((ok ? "PASS" : "FAIL") + " 30: one tap of F launches green balls that blow things up (singles " + (ethan.warmachines.Doom.singles - singles0) + ", wall " + wallStart + " -> " + now + ")");
            });
        }
        // double tap: the giant ball
        if (t == 153) {
            server.execute(() -> {
                var l = server.getPlayerList().getPlayers().get(0).level();
                buildWall(l);
                wallStart = wallCount(l);
                singles0 = ethan.warmachines.Doom.singles; doubles0 = ethan.warmachines.Doom.doubles;
                started0 = ethan.warmachines.Shockwaves.started;
            });
        }
        if (t == 157) mc.options.keyAttack.setDown(true);
        if (t == 159) mc.options.keyAttack.setDown(false);
        if (t == 161) mc.options.keyAttack.setDown(true);
        if (t == 163) mc.options.keyAttack.setDown(false);
        if (t == 168) shot(mc, "doom_giant.png");
        if (t == 215) {
            server.execute(() -> {
                var l = server.getPlayerList().getPlayers().get(0).level();
                int now = wallCount(l);
                boolean ok = ethan.warmachines.Doom.doubles == doubles0 + 1 && ethan.warmachines.Doom.singles == singles0 && wallStart - now >= 200 && ethan.warmachines.Shockwaves.started > started0;
                log((ok ? "PASS" : "FAIL") + " 31: two taps of F launch one giant ball that blows up far more (doubles " + (ethan.warmachines.Doom.doubles - doubles0) + ", singles " + (ethan.warmachines.Doom.singles - singles0) + ", wall " + wallStart + " -> " + now + ")");
            });
        }
        // hold F: the 10 second beam
        if (t == 220) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var l = np.level();
                buildWall(l);
                l.setBlock(new BlockPos(sc.getX() + 20, (int) y0 + HH - 1, sc.getZ()), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                bz = net.minecraft.world.entity.EntityTypes.ZOMBIE.spawn(l, new BlockPos(sc.getX() + 20, (int) y0 + HH, sc.getZ()), EntitySpawnReason.COMMAND);
                bz.setNoAi(true);
                bz.snapTo(sc.getX() + 20.5, y0 + HH, sc.getZ() + 0.5);
                beam0 = ethan.warmachines.Doom.beamTicksFired; stops0 = ethan.warmachines.Doom.beamStops;
            });
        }
        if (t == 226) mc.options.keyAttack.setDown(true);
        if (t == 245) {
            shot(mc, "doom_beam.png");
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                int parts = ethan.warmachines.BeamFx.partsFor(np);
                log("dbg beam piece: " + ethan.warmachines.BeamFx.describe(np));
                log((parts >= 9 ? "PASS" : "FAIL") + " 32b: the power blast is drawn as a thick green beam (" + parts + " pieces)");
            });
        }
        if (t == 470) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                int parts = ethan.warmachines.BeamFx.partsFor(np);
                int stray = 0;
                for (var e : np.level().getAllEntities()) if (e.entityTags().contains(ethan.warmachines.BeamFx.TAG)) stray++;
                log((parts == 0 && stray == 0 ? "PASS" : "FAIL") + " 33b: the beam pieces are gone when the blast stops (" + parts + " kept, " + stray + " in the world)");
            });
        }
        if (t == 250) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        if (t == 256) {
            shot(mc, "doom_beam_side.png");
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                log("dbg beam256: parts=" + ethan.warmachines.BeamFx.partsFor(np) + " player=" + np.position() + " " + ethan.warmachines.BeamFx.describe(np));
            });
        }
        if (t == 258) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (t == 260) {
            server.execute(() -> log((bz == null || !bz.isAlive() || bz.getHealth() < 20f ? "PASS" : "FAIL") + " 32: holding F fires the green beam and burns what is in it (fired " + (ethan.warmachines.Doom.beamTicksFired - beam0) + " ticks, zombie " + (bz == null ? "?" : String.valueOf(bz.isAlive() ? bz.getHealth() : 0)) + ")"));
        }
        if (t == 460) {
            int fired = ethan.warmachines.Doom.beamTicksFired - beam0;
            int stops = ethan.warmachines.Doom.beamStops - stops0;
            log((fired >= 195 && fired <= 205 && stops == 1 ? "PASS" : "FAIL") + " 33: the beam runs 10 seconds then stops while F is still held (fired " + fired + " ticks, stops " + stops + ")");
            mc.options.keyAttack.setDown(false);
        }
        // Shift + Space: dive and earthquake
        if (t == 480) {
            server.execute(() -> {
                var l = server.getPlayerList().getPlayers().get(0).level();
                for (int dx : new int[]{8, 20}) for (int h = 0; h < 3; h++)
                    l.setBlock(new BlockPos(sc.getX() + dx, (int) y0 + h, sc.getZ() + 6), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState(), 2);
                slams0 = ethan.warmachines.Doom.slams; started0 = ethan.warmachines.Shockwaves.started; broke0 = ethan.warmachines.Shockwaves.blocksBroken;
            });
        }
        if (t == 486) { mc.options.keyShift.setDown(true); mc.options.keyJump.setDown(true); }
        if (t == 490) shot(mc, "doom_dive.png");
        if (t == 500) { mc.options.keyShift.setDown(false); mc.options.keyJump.setDown(false); }
        if (t == 503) shot(mc, "doom_quake.png");
        if (t == 530) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                var l = np.level();
                boolean crater = l.getBlockState(new BlockPos(sc.getX(), (int) y0 - 1, sc.getZ())).isAir() || np.getY() < y0 - 0.5;
                boolean far = !l.getBlockState(new BlockPos(sc.getX() + 20, (int) y0, sc.getZ() + 6)).is(net.minecraft.world.level.block.Blocks.OAK_LOG);
                log("dbg slam client: sentSlam=" + ethan.warmachines.client.DoomClient.sentSlam + " flying=" + ethan.warmachines.client.DoomClient.flying + " active=" + ethan.warmachines.client.DoomClient.active + " lockY=" + ethan.warmachines.client.DoomClient.lockY);
                log("dbg slam: center=" + ethan.warmachines.Shockwaves.lastCenter + " lastR=" + ethan.warmachines.Shockwaves.lastRadius + " player=" + np.position() + " sc=" + sc + " log8=" + l.getBlockState(new BlockPos(sc.getX() + 8, (int) y0, sc.getZ() + 6)) + " log20=" + l.getBlockState(new BlockPos(sc.getX() + 20, (int) y0, sc.getZ() + 6)) + " log20b=" + l.getBlockState(new BlockPos(sc.getX() + 20, (int) y0 + 1, sc.getZ() + 6)) + " platform@20=" + l.getBlockState(new BlockPos(sc.getX() + 20, (int) y0 - 1, sc.getZ() + 6)));
                boolean ok = ethan.warmachines.Doom.slams == slams0 + 1 && ethan.warmachines.Shockwaves.started > started0 && ethan.warmachines.Shockwaves.blocksBroken - broke0 > 30 && far && np.isAlive();
                log((ok ? "PASS" : "FAIL") + " 34: Shift+Space dives, explodes and the green quake breaks things far away (slams " + (ethan.warmachines.Doom.slams - slams0) + ", quake broke " + (ethan.warmachines.Shockwaves.blocksBroken - broke0) + ", log 20 away gone " + far + ", crater " + crater + ")");
            });
        }
        // switching items keeps doom
        if (t == 540) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                np.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            });
        }
        if (t == 550) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                boolean ok = ethan.warmachines.Doom.isDoom(np) && np.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(ethan.warmachines.ModItems.DOOM_HELMET) && np.getAbilities().mayfly;
                log((ok ? "PASS" : "FAIL") + " 35: I can switch to any item and keep the doom power");
                np.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ethan.warmachines.ModItems.MASK_OF_DOOM));
            });
        }
        // R again: doom off
        if (t == 560) KeyMapping.click(RKEY);
        if (t == 570) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                boolean off = !ethan.warmachines.Doom.isDoom(np) && np.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()
                        && np.getMaxHealth() < ethan.warmachines.WarMachines.PLAYER_HP + 1 && !np.getAbilities().mayfly && count(np, ethan.warmachines.ModItems.MASK_OF_DOOM) >= 1;
                log((off ? "PASS" : "FAIL") + " 36: R again turns doom off (armour gone, max health " + np.getMaxHealth() + ", can fly " + np.getAbilities().mayfly + ", mask kept)");
            });
        }
        // dying while in doom: no armour dropped, mask comes back
        if (t == 600) KeyMapping.click(RKEY);
        if (t == 612) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                log("dbg doom again=" + ethan.warmachines.Doom.isDoom(np));
                np.setPermanentlyInvulnerable(false);
                deathPos = np.blockPosition();
                np.kill(np.level());
            });
        }
        if (t == 650) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                int dropped = 0;
                for (var ie : np.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(deathPos).inflate(10)))
                    if (ethan.warmachines.Doom.isArmour(ie.getItem())) dropped++;
                boolean ok = !ethan.warmachines.Doom.isDoom(np) && dropped == 0 && count(np, ethan.warmachines.ModItems.MASK_OF_DOOM) >= 1 && np.getMaxHealth() < ethan.warmachines.WarMachines.PLAYER_HP + 1;
                log((ok ? "PASS" : "FAIL") + " 37: after dying the doom power is off, no armour dropped, the mask is back (dropped armour " + dropped + ")");
            });
        }
        // iron golems: hit one and all of them come for the player
        if (t == 640) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                golems.clear();
                for (int i = 0; i < 5; i++) {
                    var g = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.spawn(np.level(), BlockPos.containing(np.getX() + 20 + i * 6, np.getY(), np.getZ() + 10), EntitySpawnReason.COMMAND);
                    if (g != null) { g.setNoAi(false); golems.add(g); }
                }
            });
        }
        // the hit waits until the player has respawned from test 37 (a busy game respawns late; a dead player's provoke is dropped)
        if (t >= 645 && t <= 660 && golemHitAt < 0) {
            final int tt = t;
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                if (golemHitAt >= 0 || (!np.isAlive() && tt < 660)) return;
                if (!golems.isEmpty()) golems.get(0).hurtServer(np.level(), np.level().damageSources().playerAttack(np), 1f);
                golemHitAt = tt;
            });
        }
        // the golems are turned on the player every 10 SERVER ticks; a busy client's 10 ticks can be fewer, so look each tick
        // until all are on (or 23 ticks pass, before the gun tests at 670)
        if (golemHitAt >= 0 && (t >= golemHitAt + 10 || t == 668) && t <= 668 && !golemsJudged) {
            final int tt = t;
            server.execute(() -> {
                if (golemsJudged) return;
                var np = server.getPlayerList().getPlayers().get(0);
                int on = 0;
                for (var g : golems) if (g.isAlive() && g.getTarget() == np) on++;
                boolean all = golems.size() >= 4 && on == golems.size();
                if (!all && tt < 668) return;
                golemsJudged = true;
                log((all ? "PASS" : "FAIL") + " 42: hitting one iron golem makes all of them come after me (" + on + " of " + golems.size() + ", " + (tt - golemHitAt) + " client ticks after the hit at " + golemHitAt + ")"
                        + (all ? "" : "; player alive " + np.isAlive() + ", mode " + np.gameMode() + ", targets " + golems.stream().map(g -> String.valueOf(g.getTarget())).toList()));
                for (var g : golems) g.discard();
            });
        }
        if (t >= 670) gunTests(mc, t - 670);
    }

    // ---------- war phase 1: magazines, reload, ammo display, balance, no rocket launcher (SPEC-01 T-G1..T-G7) ----------
    private static final InputConstants.Key VKEY = InputConstants.getKey("key.keyboard.v");
    private static BlockPos ga;                     // gun arena centre (floor level)
    private static int gStage = 0, gT = 0, gTest = 0;
    private static long mGame0, mFirstShot;
    private static int mShots0, mReload0, mDone0, mDry0, mEmptyFired, mEmptyT, mHalf;
    private static boolean mNoExtra, mHudOk1, mHudOk2;
    private static String mHud1 = "", mHud2 = "";
    private static final Object[][] MAG = {
            {"T-G1", 0, ethan.warmachines.ModItems.AK, 45, 45},   // magazines raised 13 Oct (Ethan): AK 30 -> 45, MG 100 -> 200, pistol 12 -> 17
            {"T-G2a", 1, ethan.warmachines.ModItems.MACHINE_GUN, 200, 70},
            {"T-G2b", 2, ethan.warmachines.ModItems.PISTOL, 17, 30}};

    private static ServerPlayer gp(Minecraft mc) { return mc.getSingleplayerServer().getPlayerList().getPlayers().get(0); }
    private static int fired() { return ethan.warmachines.Shooting.shotsFired; }

    private void gunTests(Minecraft mc, int g) {
        var server = mc.getSingleplayerServer();
        if (g == 0) {
            server.execute(() -> {
                var np = gp(mc);
                var l = np.level();
                np.setPermanentlyInvulnerable(true);
                np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                ga = np.blockPosition().above(30);
                for (int x = -20; x <= 40; x++) for (int z = -12; z <= 12; z++) {
                    l.setBlock(ga.offset(x, -1, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                    for (int h = 0; h <= 7; h++) l.setBlock(ga.offset(x, h, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    if (x % 6 == 0 && z % 6 == 0) l.setBlock(ga.offset(x, 6, z), net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState(), 2);
                }
                np.teleportTo(ga.getX() + 0.5, ga.getY(), ga.getZ() + 0.5);
                var inv = np.getInventory();
                inv.clearContent();
                inv.setItem(0, new ItemStack(ethan.warmachines.ModItems.AK));
                inv.setItem(1, new ItemStack(ethan.warmachines.ModItems.MACHINE_GUN));
                inv.setItem(2, new ItemStack(ethan.warmachines.ModItems.PISTOL));
                ethan.warmachines.Weapons.refill(np);
                log("gun arena at " + ga);
            });
            gTest = 0; gStage = 0; gT = 0;
            return;
        }
        if (ga == null) return;
        if (gTest < MAG.length) { magTest(mc, (String) MAG[gTest][0], (int) MAG[gTest][1], (ethan.warmachines.item.GunItem) MAG[gTest][2], (int) MAG[gTest][3], (int) MAG[gTest][4]); return; }
        if (gTest == 3) { balanceTests(mc); gTest = 4; gT = 0; return; }
        if (gTest == 4) { if (++gT >= 10) { gTest = 5; gStage = 0; gT = 0; } return; }
        if (gTest == 5) { vKeyTest(mc); return; }
        if (gTest == 6) { noLauncherTests(mc); return; }
        if (gTest == 7) {
            log((mHudOk1 && mHudOk2 ? "PASS" : "FAIL") + " T-G7: the ammo display shows on screen (while firing: \"" + mHud1 + "\", while reloading: \"" + mHud2 + "\"; screenshots hud_ak.png, hud_reload.png)");
            gTest = 8; vStage = 0; vT = 0;
            return;
        }
        if (gTest == 8) vehicleTests(mc);
    }

    /** Hold R with the gun in hand: it fires exactly one magazine, stops, reloads by itself and fires again. */
    private void magTest(Minecraft mc, String name, int slot, ethan.warmachines.item.GunItem gun, int mag, int reload) {
        var server = mc.getSingleplayerServer();
        gT++;
        mc.player.setYRot(-90f); mc.player.setXRot(-35f);   // into the empty sky
        if (gStage == 0) {
            if (gT == 1) {
                mc.player.getInventory().setSelectedSlot(slot);
                server.execute(() -> ethan.warmachines.Weapons.refill(gp(mc)));
            }
            if (gT == 6) {
                mShots0 = fired(); mReload0 = ethan.warmachines.Weapons.reloadsStarted; mDone0 = ethan.warmachines.Weapons.reloadsDone;
                mDry0 = ethan.warmachines.Weapons.dryClicks; mNoExtra = true;
                mGame0 = server.overworld().getGameTime(); mFirstShot = -1;
                mc.options.keyUse.setDown(true);
                // the key's fire packet is also given to the server every server tick: on a busy Mac the client's packets can
                // arrive more than the 2-tick grace apart and stretch the measured rate (seen 13 Oct: AK 95 for 87)
                holdOnServer(sv -> { var pl = sv.getPlayerList().getPlayers(); if (!pl.isEmpty()) ethan.warmachines.Weapons.handleFire(pl.get(0)); });
                gStage = 1; gT = 0;
            }
            return;
        }
        int f = fired() - mShots0;
        if (gStage == 1) {
            // the client can see two shots land between two of its ticks: then the first was one cooldown before the last
            if (f >= 1 && mFirstShot < 0) mFirstShot = ethan.warmachines.Weapons.lastShotAt - (long) (f - 1) * gun.cooldownTicks;
            // f >= 7, not == 7: a busy client can see the count jump from 6 to 8 (13 Oct run 3: no hud_ak.png, text "")
            if (slot == 0 && f >= 7 && mHud1.isEmpty()) {
                mHud1 = ethan.warmachines.client.WarMachinesClient.hudText;
                mHudOk1 = mHud1.startsWith("AK ") && mHud1.endsWith("/45") && System.currentTimeMillis() - ethan.warmachines.client.WarMachinesClient.hudDrawnAt < 1000;
                shot(mc, "hud_ak.png");
            }
            if (ethan.warmachines.Weapons.reloadsStarted > mReload0) { mEmptyFired = f; mEmptyT = gT; gStage = 2; gT = 0; return; }
            if (gT > mag * gun.cooldownTicks * 2 + 60) { log("FAIL " + name + ": never ran empty (fired " + f + ")"); mc.options.keyUse.setDown(false); serverHold = null; gTest++; gStage = 0; gT = 0; }
            return;
        }
        if (gStage == 2) {
            // judged by the server: once the reload is done the gun may fire again (13 Oct, phase 5 run 2: a busy client was
            // still at tick 67 of the 70-tick reload when the server had finished it and fired the next round)
            if (gT < reload - 3 && f != mEmptyFired && ethan.warmachines.Weapons.reloadsDone == mDone0) mNoExtra = false;
            if (slot == 0 && gT == 10) {
                mHud2 = ethan.warmachines.client.WarMachinesClient.hudText;
                mHudOk2 = mHud2.contains("RELOADING") && ethan.warmachines.client.WarMachinesClient.hudColor == 0xFFFF9A1E;
                shot(mc, "hud_reload.png");
            }
            if (gT == reload + 15) {
                var np = gp(mc);
                var a = ethan.warmachines.Weapons.ammo(np, gun);
                boolean reloaded = ethan.warmachines.Weapons.reloadsDone > mDone0;
                long took = ethan.warmachines.Weapons.lastReloadTicks;
                int again = f - mEmptyFired;
                int dry = ethan.warmachines.Weapons.dryClicks - mDry0;
                int want = (mag - 1) * gun.cooldownTicks;
                long serverTicks = a.reloadStartedAt - mFirstShot;   // first shot to the last (the reload starts on the last shot)
                boolean rateOk = Math.abs(serverTicks - want) <= 2;
                boolean ok = rateOk && mEmptyFired == mag && mNoExtra && reloaded && Math.abs(took - reload) <= 1 && again > 0 && a.inMag == mag - again && dry == 1;
                log((ok ? "PASS" : "FAIL") + " " + name + ": " + gun + " with R held fired " + mEmptyFired + " of " + mag + " in " + serverTicks + " server ticks from first to last shot (want " + want + "; " + mEmptyT + " client ticks), then nothing while reloading (" + (mNoExtra ? "no extra round" : "EXTRA ROUND") + ", 1 dry click: " + dry
                        + "), reloaded by itself in " + took + " ticks (want " + reload + "), then fired " + again + " more with no new press (magazine " + a.inMag + "/" + mag + "; trigger held by the key and on the server)");
                mc.options.keyUse.setDown(false); serverHold = null;
                gTest++; gStage = 0; gT = 0;
            }
        }
    }

    /** T-G3 and T-G4: hits to kill a zombie, no blocks broken by AK or machine gun, the pistol breaks one. */
    private void balanceTests(Minecraft mc) {
        mc.getSingleplayerServer().execute(() -> {
            var np = gp(mc);
            var l = np.level();
            int[] hits = new int[3];
            ethan.warmachines.item.GunItem[] guns = {ethan.warmachines.ModItems.AK, ethan.warmachines.ModItems.PISTOL, ethan.warmachines.ModItems.MACHINE_GUN};
            for (int k = 0; k < 3; k++) {
                var gun = guns[k];
                var zb = net.minecraft.world.entity.EntityTypes.ZOMBIE.spawn(l, ga.offset(8, 0, 0), EntitySpawnReason.COMMAND);
                zb.setNoAi(true); zb.setBaby(false);
                for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) zb.setItemSlot(slot, ItemStack.EMPTY);
                zb.snapTo(ga.getX() + 8.5, ga.getY(), ga.getZ() + 0.5);
                while (zb.isAlive() && hits[k] < 30) {
                    Vec3 tgt = new Vec3(zb.getX(), zb.getY() + 1.0, zb.getZ());
                    Vec3 d = tgt.subtract(np.getEyePosition()).normalize();
                    if (ethan.warmachines.Shooting.shoot(np, np.getEyePosition(), d, gun.range, 0f, gun.damage, gun.blastPower, gun.sound, gun.pitch, 1f, 0) != null) hits[k]++;
                    else break;
                }
                zb.discard();
            }
            boolean dmgOk = hits[0] >= 3 && hits[0] <= 5 && hits[1] >= 3 && hits[2] >= 4;   // 13 Oct (Ethan): AK 8, pistol 8, MG 6 a round
            log((dmgOk ? "PASS" : "FAIL") + " T-G3a: a 20 HP zombie takes " + hits[0] + " AK hits (want 3..5), " + hits[1] + " pistol hits (want 3+), " + hits[2] + " machine gun hits (want 4+)");
            // stone wall 12 ahead: 30 AK shots and 30 machine gun shots break nothing
            for (int z = -2; z <= 2; z++) for (int y = 0; y <= 4; y++) l.setBlock(ga.offset(12, y, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
            int before = countBlocks(l, net.minecraft.world.level.block.Blocks.STONE, ga.getX() + 9, ga.getY(), ga.getZ() - 4, ga.getX() + 15, ga.getY() + 6, ga.getZ() + 4);
            for (var gun : new ethan.warmachines.item.GunItem[]{ethan.warmachines.ModItems.AK, ethan.warmachines.ModItems.MACHINE_GUN})
                for (int i = 0; i < 30; i++) {
                    Vec3 d = new Vec3(ga.getX() + 12.0, ga.getY() + 2.5, ga.getZ() + 0.5).subtract(np.getEyePosition()).normalize();
                    ethan.warmachines.Shooting.shoot(np, np.getEyePosition(), d, gun.range, gun.spreadDeg, gun.damage, gun.blastPower, gun.sound, gun.pitch, 1f, gun.flash);
                }
            int after = countBlocks(l, net.minecraft.world.level.block.Blocks.STONE, ga.getX() + 9, ga.getY(), ga.getZ() - 4, ga.getX() + 15, ga.getY() + 6, ga.getZ() + 4);
            log((before == after && before == 25 ? "PASS" : "FAIL") + " T-G3b: 30 AK and 30 machine gun shots at a stone wall broke nothing (" + before + " -> " + after + " stone)");
            // pistol through the real fire path: exactly one block
            for (int z = -2; z <= 2; z++) for (int y = 0; y <= 4; y++) l.setBlock(ga.offset(16, y, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
            for (int z = -2; z <= 2; z++) for (int y = 0; y <= 4; y++) l.setBlock(ga.offset(12, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            int pb = countBlocks(l, net.minecraft.world.level.block.Blocks.STONE, ga.getX() + 13, ga.getY(), ga.getZ() - 4, ga.getX() + 19, ga.getY() + 6, ga.getZ() + 4);
            np.getInventory().setSelectedSlot(2);
            ethan.warmachines.Weapons.refill(np);
            np.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(ga.getX() + 16.5, ga.getY() + 2.5, ga.getZ() + 0.5));
            ethan.warmachines.Weapons.handleFire(np);
            int pa = countBlocks(l, net.minecraft.world.level.block.Blocks.STONE, ga.getX() + 13, ga.getY(), ga.getZ() - 4, ga.getX() + 19, ga.getY() + 6, ga.getZ() + 4);
            log((pb - pa == 1 ? "PASS" : "FAIL") + " T-G4: the pistol breaks exactly one block (" + pb + " -> " + pa + " stone, held " + np.getMainHandItem() + ")");
            for (int z = -2; z <= 2; z++) for (int y = 0; y <= 4; y++) l.setBlock(ga.offset(16, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        });
    }

    /** T-G5: V with a half-empty AK reloads; switching item cancels it; V with a full magazine does nothing. */
    private void vKeyTest(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        gT++;
        mc.player.setYRot(-90f); mc.player.setXRot(-35f);
        if (gStage == 0) {
            if (gT == 1) { mc.player.getInventory().setSelectedSlot(0); server.execute(() -> ethan.warmachines.Weapons.refill(gp(mc))); }
            if (gT == 6) { mShots0 = fired(); mc.options.keyUse.setDown(true); gStage = 1; gT = 0; }
            return;
        }
        if (gStage == 1) {
            if (fired() - mShots0 >= 15 || gT > 100) { mc.options.keyUse.setDown(false); gStage = 2; gT = 0; }
            return;
        }
        var np = gp(mc);
        var ak = ethan.warmachines.ModItems.AK;
        if (gStage == 2 && gT == 5) {
            mHalf = ethan.warmachines.Weapons.ammo(np, ak).inMag;
            mReload0 = ethan.warmachines.Weapons.reloadsStarted; mDone0 = ethan.warmachines.Weapons.reloadsCancelled;
            KeyMapping.click(VKEY);
            g5Wait = 0;
        }
        if (gStage == 2 && gT == 9) {
            var a = ethan.warmachines.Weapons.ammo(np, ak);
            boolean started = ethan.warmachines.Weapons.reloadsStarted == mReload0 + 1 && a.reloading();
            // a busy server can take more than 4 client ticks to read the V press: wait up to 30 more ticks for it
            if (!started && g5Wait++ < 30) { gT--; return; }
            log((started ? "PASS" : "FAIL") + " T-G5a: V with " + mHalf + "/30 in the AK starts the reload (reloading=" + a.reloading() + ")");
            mc.player.getInventory().setSelectedSlot(1);   // swap to the machine gun
            g5Wait = 0;
        }
        if (gStage == 2 && gT == 14) {
            var a = ethan.warmachines.Weapons.ammo(np, ak);
            boolean cancelled = ethan.warmachines.Weapons.reloadsCancelled == mDone0 + 1 && !a.reloading() && a.inMag == mHalf;
            // phase 12: the same race as T-G5a (full run of 15 Oct: the server had not read the swap 5 client ticks later, and
            // T-G5d then found the reload cancelled): wait up to 30 more ticks for the server
            if (!cancelled && g5Wait++ < 30) { gT--; return; }
            log((cancelled ? "PASS" : "FAIL") + " T-G5b: swapping to another item cancels the reload (reloading=" + a.reloading() + ", AK still " + a.inMag + "/45)");
            mReload0 = ethan.warmachines.Weapons.reloadsStarted;
            KeyMapping.click(VKEY);   // machine gun magazine is full: nothing should happen
        }
        if (gStage == 2 && gT == 18) {
            var mg = ethan.warmachines.Weapons.ammo(np, ethan.warmachines.ModItems.MACHINE_GUN);
            boolean none = ethan.warmachines.Weapons.reloadsStarted == mReload0 && !mg.reloading();
            log((none ? "PASS" : "FAIL") + " T-G5c: V with a full magazine does nothing (machine gun " + mg.inMag + "/200, reloading=" + mg.reloading() + ")");
            mc.player.getInventory().setSelectedSlot(0);
        }
        if (gStage == 2 && gT == 70) {
            var a = ethan.warmachines.Weapons.ammo(np, ak);
            log((!a.reloading() && a.inMag == mHalf ? "PASS" : "FAIL") + " T-G5d: back on the AK the cancelled reload did not finish by itself (" + a.inMag + "/45)");
            gTest = 6; gStage = 0; gT = 0;
        }
    }

    private int g5Wait;

    /** T-G6: /warkit and respawn never give a rocket launcher back; magazines full after respawn; not in any creative tab. */
    private void noLauncherTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        gT++;
        if (gT == 1) {
            server.execute(() -> {
                var np = gp(mc);
                np.getInventory().add(new ItemStack(ethan.warmachines.ModItems.ROCKET_LAUNCHER));
                int had = count(np, ethan.warmachines.ModItems.ROCKET_LAUNCHER);
                server.getCommands().performPrefixedCommand(np.createCommandSourceStack(), "warkit");
                int left = count(np, ethan.warmachines.ModItems.ROCKET_LAUNCHER);
                boolean kit = count(np, ethan.warmachines.ModItems.AK) >= 1 && count(np, ethan.warmachines.ModItems.PISTOL) >= 1 && count(np, ethan.warmachines.ModItems.MACHINE_GUN) >= 1 && count(np, ethan.warmachines.ModItems.TANK) >= 1;
                log((had == 1 && left == 0 && kit ? "PASS" : "FAIL") + " T-G6b: /warkit gives the kit and takes the rocket launcher away (" + had + " -> " + left + ")");
                // creative tabs
                boolean inTab = false, akInTab = false;
                var flags = mc.player.connection.enabledFeatures();
                net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(flags, true, mc.player.connection.registryAccess());
                for (var tab : net.minecraft.world.item.CreativeModeTabs.allTabs()) {
                    for (var st : tab.getDisplayItems()) { if (st.is(ethan.warmachines.ModItems.ROCKET_LAUNCHER)) inTab = true; if (st.is(ethan.warmachines.ModItems.AK)) akInTab = true; }
                    for (var st : tab.getSearchTabDisplayItems()) if (st.is(ethan.warmachines.ModItems.ROCKET_LAUNCHER)) inTab = true;
                }
                log((!inTab && akInTab ? "PASS" : "FAIL") + " T-G6c: the rocket launcher is in no creative tab (found=" + inTab + ", AK found=" + akInTab + ")");
                // respawn with keep-inventory on: the launcher must still be swept out, and magazines are full again
                try { server.getCommands().getDispatcher().execute("gamerule keep_inventory true", server.createCommandSourceStack().withSuppressedOutput()); }
                catch (Exception e) {
                    try { server.getCommands().getDispatcher().execute("gamerule keepInventory true", server.createCommandSourceStack().withSuppressedOutput()); }
                    catch (Exception e2) { log("dbg gamerule failed: " + e2); }
                }
                np.getInventory().add(new ItemStack(ethan.warmachines.ModItems.ROCKET_LAUNCHER));
                ethan.warmachines.Weapons.ammo(np, ethan.warmachines.ModItems.AK).inMag = 10;
                log("dbg before death: rocket launchers " + count(np, ethan.warmachines.ModItems.ROCKET_LAUNCHER) + ", AK magazine " + ethan.warmachines.Weapons.ammo(np, ethan.warmachines.ModItems.AK).inMag);
                np.setPermanentlyInvulnerable(false);
                np.kill(np.level());
            });
        }
        if (gT == 60) {
            server.execute(() -> {
                var np = gp(mc);
                int rl = count(np, ethan.warmachines.ModItems.ROCKET_LAUNCHER);
                int mag = ethan.warmachines.Weapons.ammo(np, ethan.warmachines.ModItems.AK).inMag;
                boolean kept = count(np, ethan.warmachines.ModItems.AK) >= 1;
                int full = ethan.warmachines.ModItems.AK.magazine;   // 45 since 13 Oct (was 30)
                log((np.isAlive() && rl == 0 && mag == full ? "PASS" : "FAIL") + " T-G6d: after dying and respawning (bag kept=" + kept + ") no rocket launcher (" + rl + ") and the AK magazine is full (" + mag + "/" + full + ")");
            });
        }
        if (gT == 64) { gTest = 7; gT = 0; }
    }

    // ---------- war phase 2: climbing, crater, tank shell, rockets on F, damage rules (SPEC-02 T-V1..T-V7) ----------
    private static BlockPos va, vb;                 // lane arena (floor top) and the thick crater arena
    private static int vStage = 0, vT = 0, vTop, vSalvo0, vLaunch0, vExpl0, vAlt0, vShell0, vFarRim, vDepth, vDepthC;
    private static net.minecraft.world.entity.Entity tv;   // the server's vehicle in the current check
    private static float vMaxTilt, vMaxTiltSrv, vMaxTiltOther, vHp0, vPHp0;
    private static double vMinY;
    private static boolean vShot;
    private static Vec3 vImpact;
    private static final java.util.List<Long> vSalvoTimes = new java.util.ArrayList<>();
    private static long vLastSalvo;
    private static BlockPos vG1, vG2;
    // trials: name, vehicle (0 tank, 1 car, 2 AI tank), wall height, should it get on top
    private static final Object[][] CLIMB = {
            // spec 07B: the tank climbs 9 (was 7), the car 4 (was 3); the "it stops" walls are one higher
            {"T-V1a", 0, 3, true}, {"T-V1b", 0, 7, true}, {"T-V1e", 0, 9, true}, {"T-V1c", 0, 10, false},
            {"T-V2a", 1, 3, true}, {"T-V2c", 1, 4, true}, {"T-V2b", 1, 5, false}, {"T-V1d", 2, 7, true}};
    private static final net.minecraft.world.level.block.state.BlockState STONE = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
    private static final net.minecraft.world.level.block.state.BlockState AIR = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();

    /** Flat stone lane at va, with a stone wall of height h from x=8 to x=15 (all 15 wide). */
    private static void lane(net.minecraft.server.level.ServerLevel l, int h) {
        for (int x = -6; x <= 34; x++) for (int z = -7; z <= 7; z++) {
            l.setBlock(va.offset(x, -1, z), STONE, 2);
            for (int y = 0; y <= 14; y++) l.setBlock(va.offset(x, y, z), x >= 8 && x <= 15 && y < h ? STONE : AIR, 2);
            if (x % 6 == 0 && z % 6 == 0) l.setBlock(va.offset(x, h > 0 && x >= 8 && x <= 15 ? h + 5 : 5, z), net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState(), 2);
        }
    }

    private static void dropVehicle(ServerPlayer np) {
        if (np.getVehicle() != null) np.stopRiding();
        if (tv != null) { tv.discard(); tv = null; }
    }

    private static net.minecraft.world.entity.Entity spawnVehicle(ServerPlayer np, int kind, double x, double y, double z, boolean ride) {
        net.minecraft.world.entity.Entity t = kind == 1 ? ethan.warmachines.ModEntities.CAR.create(np.level(), EntitySpawnReason.COMMAND)
                : ethan.warmachines.ModEntities.TANK.create(np.level(), EntitySpawnReason.COMMAND);
        t.snapTo(x, y, z, -90f, 0f);   // facing +x (east)
        np.level().addFreshEntity(t);
        if (ride) { np.teleportTo(x, y, z); np.startRiding(t); }
        return t;
    }

    /** The older checks (before the view checks, then the open vehicles and the walk-in big tank) drive the machines themselves. */
    private static boolean playerMayDrive() {
        int s = vStage - CLIMB.length;
        return s <= 10 || s == 11 && visDone || s == 12;
    }

    private void vehicleTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        vT++;
        if (vStage == 0) {
            if (vT == 1) server.execute(() -> {
                var np = gp(mc);
                np.setPermanentlyInvulnerable(true);
                np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                np.getInventory().clearContent();
                va = np.blockPosition().above(60);
                vb = va.offset(0, 0, 40);
                log("vehicle arena at " + va + ", crater arena at " + vb);
            });
            // the jet quick run starts where the full run has already taken the saved player's Mask of Doom off (13 Oct: T-J6 and T-J10a failed with it on)
            if (vT == 2 && ONLY_JET) mc.getSingleplayerServer().execute(() -> { var np = gp(mc); if (ethan.warmachines.Doom.isDoom(np)) { ethan.warmachines.Doom.deactivate(np, false); log("dbg jet quick run: the Mask of Doom was on, taken off"); } });
            if (vT == 3) { vStage = ONLY_FIX || ONLY_WITHME || ONLY_JETPACK || ONLY_KING || ONLY_DOOM || ONLY_DRIVE || ONLY_BALANCE ? CLIMB.length + 16 : ONLY_PERF ? CLIMB.length + 17 : ONLY_WAR || ONLY_FAIR ? CLIMB.length + 15 : ONLY_WARBUILD || ONLY_WARBUILD2 ? CLIMB.length + 14 : ONLY_WARFEEL ? CLIMB.length + 13 : ONLY_WALK ? CLIMB.length + 12 : ONLY_VIS ? CLIMB.length + 11 : ONLY_JV ? CLIMB.length + 10 : ONLY_OPEN ? CLIMB.length + 11 : ONLY_JET ? CLIMB.length + 4 : ONLY_MORE ? CLIMB.length + 9 : ONLY_HELI ? CLIMB.length + 8 : ONLY_CITY ? CLIMB.length + 7 : ONLY_SOLDIERS ? CLIMB.length + 6 : ONLY_BIG ? CLIMB.length + 5 : 1; vT = 0; }
            return;
        }
        if (va == null) return;
        if (vStage >= 1 && vStage <= CLIMB.length) { climbTrial(mc, vStage - 1); return; }
        if (vStage == CLIMB.length + 1) { craterTest(mc); return; }
        if (vStage == CLIMB.length + 2) { rocketTest(mc); return; }
        if (vStage == CLIMB.length + 3) { damageTest(mc); return; }
        if (vStage == CLIMB.length + 4) { jetTests(mc); return; }
        if (ONLY_JET && vStage == CLIMB.length + 5) { vStage = CLIMB.length + 10; vT = 0; }   // the jet checks, then phase 8B
        if (vStage == CLIMB.length + 5) { bigTankTests(mc); if (ONLY_BIG && vStage == CLIMB.length + 6) { vStage = CLIMB.length + 12; vT = 0; } return; }
        if (vStage == CLIMB.length + 6) { soldierTests(mc); return; }
        if (vStage == CLIMB.length + 7) { cityTests(mc); return; }
        if (vStage == CLIMB.length + 8) { heliTests(mc); return; }
        if (vStage == CLIMB.length + 9) { moreTests(mc); return; }
        if (vStage == CLIMB.length + 10) { if (ethan.bctest.JetViewTests.tick(mc, va)) { nextStage(mc); if (ONLY_JV) vStage = CLIMB.length + 16; } return; }
        if (vStage == CLIMB.length + 11 && !visDone && (FULL_RUN || ONLY_VIS || ONLY_JET)) { if (ethan.bctest.VisTests.tick(mc, va)) { visDone = true; vT = 0; if (ONLY_VIS) vStage = CLIMB.length + 16; } return; }
        if (vStage == CLIMB.length + 11) { if (ethan.bctest.OpenTests.tick(mc, va)) nextStage(mc); return; }
        if (vStage == CLIMB.length + 12) { if (ethan.bctest.BigTankWalkTests.tick(mc, va)) nextStage(mc); return; }
        if (vStage == CLIMB.length + 13) { if (ethan.bctest.WarFeelTests.tick(mc, va)) nextStage(mc); return; }
        if (vStage == CLIMB.length + 14) {   // phase 10: Stonehaven and Fort Iron (full runs and BCTEST_ONLY=warbuild / warbuild2 only)
            if (!(FULL_RUN || ONLY_WARBUILD || ONLY_WARBUILD2)) { nextStage(mc); return; }
            if (ethan.bctest.WarBuildTests.tick(mc, va, ONLY_WARBUILD2)) nextStage(mc);
            return;
        }
        if (vStage == CLIMB.length + 15) {   // phase 11: the war (full runs, BCTEST_ONLY=war and =fair)
            if (!(FULL_RUN || ONLY_WAR || ONLY_FAIR)) { nextStage(mc); return; }
            if (ethan.bctest.WarTests.tick(mc, va, ONLY_FAIR)) nextStage(mc);
            return;
        }
        if (vStage == CLIMB.length + 16 && (FULL_RUN || ONLY_JETPACK) && !jetpackDone) { if (ethan.bctest.JetpackTests.tick(mc)) jetpackDone = true; return; }   // Ethan, 16 Oct 2026
        if (vStage == CLIMB.length + 16 && (FULL_RUN || ONLY_KING) && !kingDone) { if (ethan.bctest.KingTests.tick(mc)) kingDone = true; return; }   // Ethan, 16 Oct 2026
        if (vStage == CLIMB.length + 16 && (FULL_RUN || ONLY_FIX) && !fixDone) { if (ethan.bctest.FixTests.tick(mc)) fixDone = true; return; }   // phase 11E
        if (vStage == CLIMB.length + 16 && (FULL_RUN || ONLY_WITHME) && !withDone) { if (ethan.bctest.WithHimTests.tick(mc)) withDone = true; return; }   // phase 14
        if (vStage == CLIMB.length + 16 && (FULL_RUN || ONLY_DRIVE) && !driveDone) { if (ethan.bctest.DriveTests.tick(mc)) driveDone = true; return; }   // Ethan, 16 Oct 2026
        if (vStage == CLIMB.length + 16 && (FULL_RUN || ONLY_BALANCE) && !balanceDone) { if (ethan.bctest.BalanceTests.tick(mc)) balanceDone = true; return; }   // Ethan, 16 Oct 2026
        if (vStage == CLIMB.length + 16 && (FULL_RUN || ONLY_DOOM) && !doomDone) { if (ethan.bctest.DoomLookTests.tick(mc)) doomDone = true; return; }   // Ethan, 16 Oct 2026 (last: its blasts)
        if (vStage == CLIMB.length + 16) { log("DONE"); n = -2; }
        if (vStage == CLIMB.length + 17) { if (ethan.bctest.PerfTests.tick(mc)) vStage = CLIMB.length + 16; return; }
    }

    private void nextStage(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        vStage++; vT = 0;
    }

    /** T-V1, T-V2: drive at a wall; on top within 6 s, or stopped at a wall above the limit. */
    private void climbTrial(Minecraft mc, int i) {
        var server = mc.getSingleplayerServer();
        String name = (String) CLIMB[i][0];
        int kind = (int) CLIMB[i][1], h = (int) CLIMB[i][2];
        boolean expectTop = (boolean) CLIMB[i][3];
        boolean ai = kind == 2;
        if (vT == 1) {
            server.execute(() -> {
                var np = gp(mc);
                dropVehicle(np);
                lane(np.level(), h);
                if (ai) np.teleportTo(va.getX() + 0.5, va.getY(), va.getZ() - 6.0);
                tv = spawnVehicle(np, kind, va.getX() + 1.5, va.getY(), va.getZ() + 0.5, !ai);
            });
            vTop = -1; vMaxTilt = 0; vMaxTiltSrv = 0; vMaxTiltOther = 0; vShot = false;
            return;
        }
        if (tv == null) return;
        if (vT == 8) {
            if (!ai && !(mc.player.getVehicle() instanceof ethan.warmachines.entity.Machine)) log("dbg " + name + ": not riding yet");
            if (!ai) mc.options.keyUp.setDown(true);
        }
        // the climb picture: camera behind the driver's head, the driver looks sideways at the wall (a side view of
        // the tank). The camera must stay the player's: the game ignores the driver's keys while it looks from elsewhere.
        if (name.equals("T-V1b") && vT == 2) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        if (name.equals("T-V1b") && vT >= 8) { mc.player.setYRot(0f); mc.player.setXRot(12f); }
        if (vT < 8) return;
        final net.minecraft.world.entity.Entity srv = tv;
        if (ai) server.execute(() -> ((ethan.warmachines.entity.Machine) srv).autopilot(-90f, 1f));
        // the driver's game moves a player-driven machine; the server moves the AI's
        net.minecraft.world.entity.Entity cv = ai ? mc.level.getEntity(srv.getId()) : mc.player.getVehicle();
        net.minecraft.world.entity.Entity m = ai ? srv : cv;
        if (m instanceof ethan.warmachines.entity.Machine mm) vMaxTilt = Math.max(vMaxTilt, mm.tilt);
        if (srv instanceof ethan.warmachines.entity.Machine sm) vMaxTiltSrv = Math.max(vMaxTiltSrv, sm.syncedPitch());
        if (ai && cv instanceof ethan.warmachines.entity.Machine om) vMaxTiltOther = Math.max(vMaxTiltOther, om.tilt);
        if (name.equals("T-V1b") && !vShot && m instanceof ethan.warmachines.entity.Machine mm && mm.tilt >= 30f) {
            vShot = true;
            shot(mc, "tank_climb.png");
            log("dbg T-V6 picture taken at tilt " + String.format("%.1f", mm.tilt) + " deg, height " + String.format("%.2f", m.getY() - va.getY()));
        }
        int t = vT - 8;
        if (m != null && vTop < 0 && m.getY() >= va.getY() + h - 0.05 && m.getX() > va.getX() + 8 && m.onGround()) {
            vTop = t;
            mc.options.keyUp.setDown(false);
            if (ai) server.execute(() -> ((ethan.warmachines.entity.Machine) srv).autopilotStop());
        }
        if (t % 20 == 0 && m != null) log("dbg " + name + " t=" + t + " pos=" + String.format("%.2f %.2f", m.getX() - va.getX(), m.getY() - va.getY()) + " tilt=" + String.format("%.1f", m instanceof ethan.warmachines.entity.Machine mm ? mm.tilt : -1f) + " obstacle=" + (m instanceof ethan.warmachines.entity.Machine mm ? mm.lastObstacle : -1));
        if ((expectTop && vTop >= 0 && t >= vTop + 4) || t >= 120) {
            String who = kind == 0 ? "tank" : kind == 1 ? "car" : "AI-driven tank (autopilot, no rider)";
            String where = m == null ? "?" : String.format("x %.1f, height %.2f", m.getX() - va.getX(), m.getY() - va.getY());
            boolean ok = expectTop ? vTop >= 0 && vTop <= 120 : vTop < 0 && m != null && m.getY() < va.getY() + 1.2;
            log((ok ? "PASS" : "FAIL") + " " + name + ": " + who + " at a " + h + "-block wall: " + (vTop >= 0 ? "on top in " + vTop + " ticks (" + String.format("%.1f", vTop / 20.0) + " s)" : "not on top after 6 s, it stops")
                    + " (want " + (expectTop ? "on top within 6 s" : "it stops") + "; " + where + ", most tilt " + String.format("%.1f", vMaxTilt) + " deg, server sync " + String.format("%.1f", vMaxTiltSrv)
                    + (ai ? ", seen by the client " + String.format("%.1f", vMaxTiltOther) : "") + ")");
            if (name.equals("T-V1b"))
                log((vShot ? "PASS" : "FAIL") + " T-V6: picture of the tank climbing nose-up taken (tank_climb.png, tilt reached " + String.format("%.1f", vMaxTilt) + " deg, others see " + String.format("%.1f", vMaxTiltSrv) + " deg)");
            nextStage(mc);
        }
    }

    /** T-V3: the shell digs a crater 5+ deep, the tank and driver take nothing, then the tank drives through and out. */
    private void craterTest(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (vT == 1) {
            server.execute(() -> {
                var np = gp(mc);
                var l = np.level();
                dropVehicle(np);
                for (int x = -8; x <= 50; x++) for (int z = -14; z <= 14; z++) {
                    for (int y = -16; y <= -1; y++) l.setBlock(vb.offset(x, y, z), STONE, 2);
                    for (int y = 0; y <= 12; y++) l.setBlock(vb.offset(x, y, z), AIR, 2);
                    if (x % 6 == 0 && z % 6 == 0) l.setBlock(vb.offset(x, 6, z), net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState(), 2);
                }
                tv = spawnVehicle(np, 0, vb.getX() + 1.5, vb.getY(), vb.getZ() + 0.5, true);
                np.setPermanentlyInvulnerable(false);
                np.setHealth(np.getMaxHealth());   // his full health (PlayerBalance.HP): at 20 of 60 he healed during the check
                vShell0 = ethan.warmachines.Shooting.shellsFired;
            });
            return;
        }
        if (tv == null) return;
        Vec3 aimAt = new Vec3(vb.getX() + 20.5, vb.getY(), vb.getZ() + 0.5);
        if (vT >= 8 && vT <= 14) aim(mc, aimAt);
        if (vT == 9) server.execute(() -> { vHp0 = ((ethan.warmachines.entity.Machine) tv).getHealth(); vPHp0 = gp(mc).getHealth(); });
        if (vT == 10) mc.options.keyUse.setDown(true);
        if (vT == 12) mc.options.keyUse.setDown(false);
        if (vT == 30) {
            server.execute(() -> {
                var np = gp(mc);
                var l = np.level();
                vImpact = ethan.warmachines.Shooting.lastShellImpact;
                vDepth = 0; vDepthC = 0; vFarRim = 0;
                for (int x = 0; x <= 50; x++) for (int z = -12; z <= 12; z++) {
                    int d = 0;
                    while (d < 16 && l.getBlockState(vb.offset(x, -1 - d, z)).isAir()) d++;
                    if (d > vDepth) vDepth = d;
                    if (d > 0 && x > vFarRim && Math.abs(z) <= 2) vFarRim = x;
                    if (vImpact != null && x == Math.floor(vImpact.x) - vb.getX() && z == Math.floor(vImpact.z) - vb.getZ()) vDepthC = d;
                }
                float hp = ((ethan.warmachines.entity.Machine) tv).getHealth(), php = np.getHealth();
                boolean fired = ethan.warmachines.Shooting.shellsFired == vShell0 + 1;
                boolean ok = fired && vDepth >= 5 && hp == vHp0 && php == vPHp0 && np.getVehicle() == tv;
                log((ok ? "PASS" : "FAIL") + " T-V3a: the tank shell 20 blocks ahead dug a crater " + vDepth + " deep (" + vDepthC + " under the impact; want 5+), far rim at x+" + vFarRim
                        + "; tank hp " + vHp0 + " -> " + hp + ", driver hp " + vPHp0 + " -> " + php + " (want no damage); crater settling (as the big tank's): "
                        + ethan.warmachines.entity.Tank.lastSettled + " blocks settled in " + String.format("%.2f", ethan.warmachines.PerfStats.SERVER.maxMs("tank-crater")) + " ms; impact " + (vImpact == null ? "none" : String.format("x+%.1f y%+.1f", vImpact.x - vb.getX(), vImpact.y - vb.getY())));
                np.setPermanentlyInvulnerable(true);
            });
        }
        if (vT == 35) { mc.options.keyUp.setDown(true); vMinY = 1e9; vTop = -1; }
        if (vT > 35) {
            var cv = mc.player.getVehicle();
            int t = vT - 35;
            if (cv != null) {
                vMinY = Math.min(vMinY, cv.getY());
                if (t % 20 == 0) log("dbg crater t=" + t + " pos=" + String.format("%.2f %.2f", cv.getX() - vb.getX(), cv.getY() - vb.getY()) + " obstacle=" + ((ethan.warmachines.entity.Machine) cv).lastObstacle + " climbing=" + ((ethan.warmachines.entity.Machine) cv).climbing + " blocked=" + ((ethan.warmachines.entity.Machine) cv).climbBlocked);
                if (vTop < 0 && vFarRim > 0 && cv.getX() > vb.getX() + vFarRim + 1.5 && cv.getY() >= vb.getY() - 0.05 && cv.onGround()) vTop = t;
            }
            if (vTop >= 0 || t >= 400) {
                double deep = vb.getY() - vMinY;
                boolean ok = vTop >= 0 && deep >= 3;
                log((ok ? "PASS" : "FAIL") + " T-V3b: the tank drove into its own crater (down to " + String.format("%.1f", deep) + " blocks below the ground) and out the far side "
                        + (vTop >= 0 ? "in " + vTop + " ticks (" + String.format("%.1f", vTop / 20.0) + " s, want 20 s or less)" : "NOT within 20 s (at " + (cv == null ? "?" : String.format("x+%.1f y%+.1f", cv.getX() - vb.getX(), cv.getY() - vb.getY())) + ")"));
                nextStage(mc);
            }
        }
    }

    /** T-V4: F while driving fires a salvo of 2 rockets that land, keeps its 50-tick cooldown, and never hits or mines. */
    private static int vExplSeen;
    private static long vG0, vHeldUntil;
    private void rocketTest(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (vT == 1) {
            server.execute(() -> {
                var np = gp(mc);
                dropVehicle(np);
                lane(np.level(), 0);
                // where the rockets land: thick ground and a backstop, so no rocket flies out through a fresh hole
                // (the backstop is 10 thick: a rocket's blast digs about 3 blocks into it, the next rocket must not get through)
                for (int x = 22; x <= 44; x++) for (int z = -8; z <= 8; z++) for (int y = -10; y <= 12; y++)
                    np.level().setBlock(va.offset(x, y, z), y < 0 || x >= 34 ? STONE : AIR, 2);
                np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);   // one click breaks a block in creative
                np.teleportTo(va.getX() + 0.5, va.getY(), va.getZ() - 5.5);
                vG1 = va.offset(3, 1, -6);
                np.level().setBlock(vG1, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(), 2);
            });
            return;
        }
        if (vG1 == null) return;
        // control: on foot, one click of F breaks the glass
        if (vT >= 4 && vT <= 8) aim(mc, c(vG1));
        // the click waits (up to 5 s) until this game shows the glass and him beside it: full run 2 of phase 7 clicked
        // before the busy client had them and missed (the glass was still there)
        if (vT == 6) {
            boolean ready = mc.level.getBlockState(vG1).is(net.minecraft.world.level.block.Blocks.GLASS) && mc.player.distanceToSqr(c(vG1)) < 36;
            if (ready || vWaitA >= 100) { aim(mc, c(vG1)); KeyMapping.click(F); vWaitA = 0;
                log("dbg T-V4a click: holding " + mc.player.getMainHandItem() + ", looking at " + (mc.hitResult == null ? "nothing" : mc.hitResult.getType() + (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bh ? " " + bh.getBlockPos().toShortString() + " (glass " + vG1.toShortString() + ")" : "")) + ", ready " + ready + ", screen " + mc.gui.screen()); }
            else { vWaitA++; vT--; }
        }
        if (vT == 10) {
            server.execute(() -> {
                var np = gp(mc);
                boolean broke = np.level().getBlockState(vG1).isAir();
                log((broke ? "PASS" : "FAIL") + " T-V4a (control): on foot, one click of F breaks a glass block in creative (broken=" + broke + ")");
                tv = spawnVehicle(np, 0, va.getX() + 1.5, va.getY(), va.getZ() + 0.5, true);
                vG2 = BlockPos.containing(va.getX() + 4.5, va.getY() + 2, va.getZ() + 0.5);
                np.level().setBlock(vG2, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(), 2);
                vSalvo0 = ethan.warmachines.entity.Tank.salvos;
            });
        }
        if (vT >= 16 && vT <= 30 && vG2 != null) aim(mc, c(vG2));
        if (vT == 20 || vT == 24) KeyMapping.click(F);
        if (vT == 30) {
            boolean riding = mc.player.getVehicle() instanceof ethan.warmachines.entity.Tank;
            server.execute(() -> {
                var np = gp(mc);
                boolean there = np.level().getBlockState(vG2).is(net.minecraft.world.level.block.Blocks.GLASS);
                log((there && riding && ethan.warmachines.entity.Tank.salvos == vSalvo0 ? "PASS" : "FAIL") + " T-V4b: while driving the tank, clicks of F do not hit or break anything (glass still there=" + there + ", riding=" + riding + ", no salvo from a click=" + (ethan.warmachines.entity.Tank.salvos == vSalvo0) + ")");
                np.level().setBlock(vG2, AIR, 2);
            });
        }
        Vec3 ground = new Vec3(va.getX() + 31.5, va.getY(), va.getZ() + 0.5);
        if (vT >= 32 && vT <= 100) aim(mc, ground);
        if (vT == 35) {
            vSalvo0 = ethan.warmachines.entity.Tank.salvos; vLaunch0 = ethan.warmachines.Projectiles.launched;
            vExpl0 = ethan.warmachines.Projectiles.exploded; vExplSeen = vExpl0; vAlt0 = ethan.warmachines.client.WarMachinesClient.altSent;
            vSalvoTimes.clear(); vLastSalvo = ethan.warmachines.entity.Tank.lastSalvoAt;
            vG0 = server.overworld().getGameTime();
            mc.options.keyAttack.setDown(true);
        }
        // timed in server ticks (the salvo cooldown is server time; the test game may run slower than its client
        // when the Mac is busy): hold F for 60 server ticks, judge 40 server ticks later
        long gt = vT > 35 ? server.overworld().getGameTime() - vG0 : -1;
        if (vT > 35 && ethan.warmachines.Projectiles.exploded != vExplSeen) {
            vExplSeen = ethan.warmachines.Projectiles.exploded;
            log("dbg T-V4c t=" + vT + " blast #" + (vExplSeen - vExpl0) + " at " + (ethan.warmachines.Projectiles.lastBlastAt == null ? "?" : ethan.warmachines.Projectiles.lastBlastAt.subtract(Vec3.atLowerCornerOf(va))));
        }
        if (vT > 35 && ethan.warmachines.entity.Tank.lastSalvoAt != vLastSalvo) { vLastSalvo = ethan.warmachines.entity.Tank.lastSalvoAt; vSalvoTimes.add(vLastSalvo); }
        if (vT > 35 && vHeldUntil < 0 && gt >= 60) { mc.options.keyAttack.setDown(false); vHeldUntil = gt; }   // held 60 server ticks
        if (vT == 35) vHeldUntil = -1;
        if (vT > 35 && (gt >= 100 || vT >= 400)) {
            int salvos = ethan.warmachines.entity.Tank.salvos - vSalvo0, rockets = ethan.warmachines.Projectiles.launched - vLaunch0;
            int landed = ethan.warmachines.Projectiles.exploded - vExpl0, sent = ethan.warmachines.client.WarMachinesClient.altSent - vAlt0;
            long gap = vSalvoTimes.size() >= 2 ? vSalvoTimes.get(1) - vSalvoTimes.get(0) : -1;
            boolean ok = salvos == 2 && rockets == 4 && landed >= 4 && gap >= 50 && gap <= 52;
            log("dbg T-V4c expired=" + ethan.warmachines.Projectiles.expired + " unloaded=" + ethan.warmachines.Projectiles.unloaded + " ownerGone=" + ethan.warmachines.Projectiles.ownerGone
                    + " lastBlast=" + (ethan.warmachines.Projectiles.lastBlastAt == null ? "none" : ethan.warmachines.Projectiles.lastBlastAt.subtract(Vec3.atLowerCornerOf(va))));
            log((ok ? "PASS" : "FAIL") + " T-V4c: holding F for 60 ticks fired " + salvos + " salvos, " + rockets + " rockets (want 2 and 4), " + landed + " landed, " + gap + " ticks between salvos (cooldown 50), " + sent + " rocket requests sent, F held " + vHeldUntil + " server ticks (" + (vT - 35) + " client ticks to the end)");
            server.execute(() -> gp(mc).setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
            nextStage(mc);
        }
    }

    /** T-V5: AK bullets do x0.2 to the tank (10 bullets = 8..12), 100 bullets never kill it (HP 600); blasts x0.5, golems x0.5. */
    private void damageTest(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (vT == 1) {
            server.execute(() -> {
                var np = gp(mc);
                dropVehicle(np);
                lane(np.level(), 0);
                np.teleportTo(va.getX() + 0.5, va.getY(), va.getZ() + 0.5);
                tv = spawnVehicle(np, 0, va.getX() + 10.5, va.getY(), va.getZ() + 0.5, false);
            });
        }
        if (vT == 6) {
            server.execute(() -> {
                var np = gp(mc);
                var tank = (ethan.warmachines.entity.Tank) tv;
                var ak = ethan.warmachines.ModItems.AK;
                float max = tank.getMaxHealth(), h0 = tank.getHealth();
                int hits = 0;
                // phase 14 (friendly fire off, bug 16): the tank is his own side's, so his bullets and blasts do nothing to it;
                // a city golem standing where he stands fires them instead
                var foe = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(np.level(), EntitySpawnReason.COMMAND);
                foe.snapTo(np.getX(), np.getY(), np.getZ(), 0f, 0f);
                for (int i = 0; i < 100; i++) {
                    Vec3 d = new Vec3(tank.getX(), tank.getY() + 1.0, tank.getZ()).subtract(np.getEyePosition()).normalize();
                    if (ethan.warmachines.Shooting.shoot(foe, np.getEyePosition(), d, ak.range, 0f, ak.damage, ak.blastPower, ak.sound, ak.pitch, 0.3f, 0) != null) hits++;
                    if (i == 9) {
                        float lost = h0 - tank.getHealth();
                        float wantLo = 10 * ak.damage * 0.2f * 0.8f, wantHi = 10 * ak.damage * 0.2f * 1.2f;   // x0.2 on the tank (8..12 at the old AK 5; 13 Oct AK 8)
                        log((lost >= wantLo && lost <= wantHi && hits == 10 ? "PASS" : "FAIL") + " T-V5a: 10 AK bullets (" + ak.damage + " each) took " + lost + " from the tank (want " + f1(wantLo) + ".." + f1(wantHi) + ")");
                    }
                }
                boolean alive = tank.isAlive() && !tank.isRemoved();
                log((alive && max == 600f && hits == 100 ? "PASS" : "FAIL") + " T-V5b: the tank (max HP " + max + ") lives through 100 AK bullets (hp " + h0 + " -> " + tank.getHealth() + ", alive=" + alive + ")");
                float a = tank.getHealth();
                tank.damageCooldownTime = 0;
                tank.hurtServer(np.level(), np.level().damageSources().explosion(foe, foe), 10f);
                float b = tank.getHealth();
                var golem = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(np.level(), EntitySpawnReason.COMMAND);
                golem.snapTo(tank.getX() + 4, tank.getY(), tank.getZ() + 4, 0f, 0f);
                tank.damageCooldownTime = 0;
                tank.hurtServer(np.level(), np.level().damageSources().mobAttack(golem), 40f);
                float c2 = tank.getHealth();
                boolean ok = Math.abs((a - b) - 5f) < 0.01f && Math.abs((b - c2) - 20f) < 0.01f && tank.isAlive();
                log((ok ? "PASS" : "FAIL") + " T-V5c: a blast of 10 takes " + (a - b) + " (want 5, x0.5), an iron golem hit of 40 takes " + (b - c2) + " (want 20, x0.5)");
                dropVehicle(np);
            });
        }
        if (vT == 10) nextStage(mc);
    }

    // ---------- war phase 3: the fighter jet (SPEC-03 T-J1..T-J8) ----------
    private static int jStage = 0, jT = 0, jLift, j60, jTurnDone, jLevel, jStall, jSmoothTicks, jOv0, jRounds0, jHits0, jLand0, jHard0, jEj0, jCrash0;
    private static BlockPos jR;                         // runway centre (floor top), 200 x 15 stone in the sky
    private static net.minecraft.world.entity.Entity jv; // the server's jet in the current check
    private static float jMaxDy, jMaxDp, jMaxDr, jMinRoll, jTarget, jMinPitch, jHp0, jHp1;
    private static double jMinSpd, jMinMove, jMaxMove, jPitchStep;
    private static volatile long jG0 = -1;
    private static long jFirst = -1;
    private static int jWaitG;
    private static boolean jShot, jFlag, jFlag2;
    private static Vec3 jPrev;
    private static net.minecraft.world.entity.monster.zombie.Husk jHusk;

    private static ethan.warmachines.entity.FighterJet cj(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof ethan.warmachines.entity.FighterJet j ? j : null;
    }

    private static ethan.warmachines.entity.FighterJet jetAt(ServerPlayer np, double x, double y, double z, boolean ride) {
        if (np.getVehicle() != null) np.stopRiding();
        if (jv != null) jv.discard();
        var j = ethan.warmachines.ModEntities.FIGHTER_JET.create(np.level(), EntitySpawnReason.COMMAND);
        j.snapTo(x, y, z, -90f, 0f);   // nose east (+x), along the runway
        np.level().addFreshEntity(j);
        if (ride) { np.teleportTo(x, y + 2, z); np.startRiding(j); }
        jv = j;
        return j;
    }

    private void jetNext(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyUse.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        jStage++; jT = 0; jFlag = false; jFlag2 = false;
    }

    /** Smoothness: the biggest change of heading, pitch and bank between two ticks (T-J2b, over 600+ ticks). */
    private static void smooth(ethan.warmachines.entity.FighterJet j) {
        jMaxDy = Math.max(jMaxDy, Math.abs(net.minecraft.util.Mth.wrapDegrees(j.getYRot() - j.yRotO)));
        jMaxDp = Math.max(jMaxDp, Math.abs(j.getXRot() - j.xRotO));
        jMaxDr = Math.max(jMaxDr, Math.abs(j.roll - j.rollO));
        jSmoothTicks++;
    }

    private void jetTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        jT++;
        switch (jStage) {
            case 0 -> {   // the runway, daylight, a jet with the player in it
                if (jT == 1) server.execute(() -> {
                    var np = gp(mc);
                    dropVehicle(np);
                    var l = np.level();
                    jR = va.above(25);
                    for (int x = -100; x <= 100; x++) for (int z = -7; z <= 7; z++) {
                        l.setBlock(jR.offset(x, -1, z), STONE, 2);
                        for (int y = 0; y <= 6; y++) if (!l.getBlockState(jR.offset(x, y, z)).isAir()) l.setBlock(jR.offset(x, y, z), AIR, 2);
                    }
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 6000");
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    np.setPermanentlyInvulnerable(true);
                    jetAt(np, jR.getX() - 89.5, jR.getY(), jR.getZ() + 0.5, true);
                    log("jet runway at " + jR + " (" + ethan.warmachines.client.JetMesh.triangles() + " triangles in the jet mesh)");
                });
                if (jT == 10) { jLift = -1; j60 = -1; jMaxDy = jMaxDp = jMaxDr = 0; jSmoothTicks = 0; jetNext(mc); }
            }
            case 1 -> {   // T-J1: throttle up (W), look up 12 at speed 1.0, lift off, climb 60 in a gentle right-hand circle
                var j = cj(mc);
                if (j == null) { if (jT > 100) { log("FAIL T-J1: the player is not in the jet"); jetNext(mc); } return; }
                if (jT == 2) { mc.options.keyUp.setDown(true); mc.player.setYRot(-90f); mc.player.setXRot(0f); }
                if (j.throttle >= 0.999f) mc.options.keyUp.setDown(false);
                int t = jT - 2;
                if (jLift < 0) {
                    mc.player.setYRot(-90f);
                    mc.player.setXRot(j.spd >= 1.0 ? -12f : 0f);
                    if (!j.onGround() && j.getY() > jR.getY() + 0.3) { jLift = t; log("dbg T-J1 lift-off at t=" + t + " speed " + String.format("%.2f", j.spd) + " x+" + String.format("%.1f", j.getX() - jR.getX())); }
                } else {
                    mc.player.setYRot(j.getYRot() + 12f);   // a gentle right turn keeps it over loaded land
                    mc.player.setXRot(-20f);
                    smooth(j);
                    if (j60 < 0 && j.getY() >= jR.getY() + 60) j60 = t;
                }
                if (t % 40 == 0) log("dbg T-J1 t=" + t + " speed " + String.format("%.2f", j.spd) + " thr " + String.format("%.2f", j.throttle) + " height " + String.format("%.1f", j.getY() - jR.getY()) + " pitch " + String.format("%.1f", -j.getXRot()) + " roll " + String.format("%.1f", j.roll) + " chunkHolds " + ethan.warmachines.entity.FighterJet.chunkHolds);
                if ((j60 >= 0 && t >= j60 + 5) || t >= 620) {
                    boolean ok = jLift >= 0 && jLift <= 200 && j60 >= 0 && j60 <= 600;
                    String hud = ethan.warmachines.client.WarMachinesClient.jetHudText;
                    boolean hudOk = hud.contains("SPD") && hud.contains("km/h") && hud.contains("ALT") && hud.contains("THR") && hud.contains("GUN")
                            && System.currentTimeMillis() - ethan.warmachines.client.WarMachinesClient.jetHudDrawnAt < 2000;
                    log((hudOk && ethan.warmachines.client.WarMachinesClient.jetControlSent > 100 ? "PASS" : "FAIL") + " T-J HUD: the pilot sees \"" + hud + "\"; control messages sent " + ethan.warmachines.client.WarMachinesClient.jetControlSent);
                    log((ok ? "PASS" : "FAIL") + " T-J1: W throttles up, lift-off " + (jLift >= 0 ? "after " + jLift + " ticks" : "NEVER") + " (want 200 or less), 60 blocks above the runway " + (j60 >= 0 ? "after " + j60 + " ticks" : "NOT reached") + " (want 600 or less)");
                    jetNext(mc);
                }
            }
            case 2 -> {   // T-J2: a 90 degree left turn banks past 40 and levels to under 5 within 3 s
                var j = cj(mc);
                if (j == null) { log("FAIL T-J2: not in the jet"); jetNext(mc); return; }
                smooth(j);
                if (jT == 1) { j.throttle = 0.7f; jMinRoll = 0; jTurnDone = -1; jLevel = -1; jShot = false; }
                if (jT < 40) { mc.player.setYRot(j.getYRot() + 12f); mc.player.setXRot(0f); }
                if (jT == 20) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                if (jT == 40) { jTarget = j.getYRot() - 90f; log("dbg T-J2 turn starts: speed " + String.format("%.2f", j.spd) + " roll " + String.format("%.1f", j.roll)); }
                if (jT >= 40) {
                    mc.player.setYRot(jTarget); mc.player.setXRot(0f);
                    jMinRoll = Math.min(jMinRoll, j.roll);
                    if (!jShot && j.roll <= -35f) { jShot = true; shot(mc, "jet_banking.png"); log("dbg banking picture at roll " + String.format("%.1f", j.roll)); }
                    if (jTurnDone < 0 && Math.abs(net.minecraft.util.Mth.wrapDegrees(jTarget - j.getYRot())) < 1.5f) jTurnDone = jT;
                    if (jTurnDone >= 0 && jLevel < 0 && Math.abs(j.roll) < 5f) jLevel = jT;
                }
                if ((jLevel >= 0 && jT >= jLevel + 5) || jT >= 260) {
                    boolean ok = jMinRoll < -40f && jTurnDone >= 0 && jLevel >= 0 && jLevel - jTurnDone <= 60;
                    log((ok ? "PASS" : "FAIL") + " T-J2: 90 degree left turn: bank peaked at " + String.format("%.1f", -jMinRoll) + " deg (want over 40), turn done after " + (jTurnDone - 40) + " ticks, level (under 5 deg) "
                            + (jLevel >= 0 ? (jLevel - jTurnDone) + " ticks after the turn" : "NEVER") + " (want 60 or less)");
                    jetNext(mc);
                }
            }
            case 3 -> {   // T-J3: stall (throttle 0, nose level): nose drops gently, keeps moving, no jump
                var j = cj(mc);
                if (j == null) { log("FAIL T-J3: not in the jet"); jetNext(mc); return; }
                smooth(j);
                if (jT == 1) { j.throttle = 0f; jMinSpd = 9; jMinPitch = 99; jMinMove = 9; jMaxMove = 0; jPitchStep = 0; jStall = -1; jPrev = j.position(); return; }
                mc.player.setYRot(j.getYRot() + 6f); mc.player.setXRot(0f);
                double mv = j.position().distanceTo(jPrev); jPrev = j.position();
                if (jStall < 0 || jT <= jStall + 80) {
                    jMinSpd = Math.min(jMinSpd, j.spd); jMinMove = Math.min(jMinMove, mv); jMaxMove = Math.max(jMaxMove, mv);
                    jMinPitch = Math.min(jMinPitch, -j.getXRot()); jPitchStep = Math.max(jPitchStep, Math.abs(j.getXRot() - j.xRotO));
                }
                if (jStall < 0 && j.spd < ethan.warmachines.entity.FighterJet.STALL) { jStall = jT; log("dbg T-J3 stall at t=" + jT + " height " + String.format("%.1f", j.getY() - jR.getY())); }
                if (jT % 20 == 0) log("dbg T-J3 t=" + jT + " speed " + String.format("%.2f", j.spd) + " pitch " + String.format("%.1f", -j.getXRot()) + " height " + String.format("%.1f", j.getY() - jR.getY()) + " move " + String.format("%.2f", mv));
                if (!jFlag && ((jStall >= 0 && jT >= jStall + 80) || jT >= 400)) {
                    jFlag = true;
                    boolean ok = jStall >= 0 && jMinPitch <= -10f && jMinMove >= 0.1 && jMaxMove <= 4.0 && jPitchStep <= 6.0;
                    log((ok ? "PASS" : "FAIL") + " T-J3: stall at throttle 0: speed fell to " + String.format("%.2f", jMinSpd) + " (stall below 0.7), the nose dropped gently to " + String.format("%.1f", jMinPitch)
                            + " deg (want -10 or lower, at most " + String.format("%.1f", jPitchStep) + " deg a tick), moved " + String.format("%.2f", jMinMove) + ".." + String.format("%.2f", jMaxMove) + " blocks a tick (want 0.1..4: no freeze, no jump), no error");
                    j.throttle = 0.6f;
                }
                // fly on (recovered, circling) until the smoothness log has 600 ticks
                if (jFlag && (jSmoothTicks >= 600 || jT >= 900)) {
                    boolean ok = jSmoothTicks >= 600 && jMaxDy <= 6f && jMaxDp <= 6f && jMaxDr <= 6f;
                    log((ok ? "PASS" : "FAIL") + " T-J2b: smoothness over " + jSmoothTicks + " flying ticks: biggest change in one tick heading " + String.format("%.2f", jMaxDy) + ", pitch " + String.format("%.2f", jMaxDp) + ", bank " + String.format("%.2f", jMaxDr) + " deg (want 6 or less each)");
                    jetNext(mc);
                }
            }
            case 4 -> {   // T-J4: cannons: 60 rounds a round a tick, overheat, 40 ticks cool, firing again; about 4 per hit
                if (jT == 1) { jG0 = -1; jWaitG = 0; }
                if (jT == 1) server.execute(() -> {
                    var np = gp(mc);
                    jetAt(np, jR.getX() - 89.5, jR.getY(), jR.getZ() + 0.5, true);
                    if (jHusk != null) jHusk.discard();
                    jHusk = net.minecraft.world.entity.EntityTypes.HUSK.create(np.level(), EntitySpawnReason.COMMAND);
                    jHusk.snapTo(jR.getX() + 10.5, jR.getY(), jR.getZ() + 0.5, 90f, 0f);
                    jHusk.setNoAi(true);
                    jHusk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
                    jHusk.setHealth(1000f);
                    np.level().addFreshEntity(jHusk);
                });
                if (jHusk == null || jT < 4) return;
                if (jT <= 200) aim(mc, new Vec3(jHusk.getX(), jHusk.getY() + 1.0, jHusk.getZ()));
                if (jT == 20) {
                    server.execute(() -> {
                        jHp0 = jHusk.getHealth(); jRounds0 = ethan.warmachines.entity.FighterJet.rounds; jHits0 = ethan.warmachines.Shooting.cannonHits;
                        jOv0 = ethan.warmachines.entity.FighterJet.overheats; jG0 = server.overworld().getGameTime();
                        jCool0 = ethan.warmachines.entity.FighterJet.roundsWhileCooling;
                    });
                }
                // the server stores the start at jT 20 in its own time; a busy server can run it after jT 22 (full run 5: the
                // client read the old 0, so the check ran at once, before a round was fired): wait for it, up to 100 ticks
                if (jT == 22 && jG0 < 0 && jWaitG++ < 100) { jT--; return; }
                if (jT == 22) mc.options.keyUse.setDown(true);
                long gt = jT > 22 ? server.overworld().getGameTime() - jG0 : -1;
                if (jT > 22 && !jFlag && ethan.warmachines.entity.FighterJet.overheats > jOv0) {
                    jFlag = true;
                    log("dbg T-J4 overheat after " + (ethan.warmachines.entity.FighterJet.lastOverheatTick - jG0) + " server ticks, " + (ethan.warmachines.entity.FighterJet.roundsAtOverheat - jRounds0) + " rounds");
                }
                if (jFlag && !jFlag2 && server.overworld().getGameTime() >= ethan.warmachines.entity.FighterJet.lastOverheatTick + 38) {
                    jFlag2 = true;
                    jLand0 = ethan.warmachines.entity.FighterJet.rounds - ethan.warmachines.entity.FighterJet.roundsAtOverheat;   // rounds while cooling
                }
                if (jT > 22 && jFirst < 0 && ethan.warmachines.entity.FighterJet.rounds > jRounds0) jFirst = ethan.warmachines.entity.FighterJet.burstStartTick - jG0;
                if (jT > 22 && gt >= 130) {
                    mc.options.keyUse.setDown(false);
                    final boolean overheated = jFlag, cooledChecked = jFlag2;
                    final long first = jFirst;
                    jFirst = -1;
                    server.execute(() -> {
                        float hp1 = jHusk.getHealth();
                        // counted by the server in game time (rounds less than 40 ticks after the overheat), not by this thread's clock
                        int coolingRounds = ethan.warmachines.entity.FighterJet.roundsWhileCooling - jCool0;
                        int hits = ethan.warmachines.Shooting.cannonHits - jHits0, rounds = ethan.warmachines.entity.FighterJet.rounds - jRounds0;
                        int before = ethan.warmachines.entity.FighterJet.roundsAtOverheat - jRounds0;
                        long ovAt = ethan.warmachines.entity.FighterJet.lastOverheatTick - jG0 - Math.max(0, first) + 1;   // ticks from the first round to the overheat, both counted
                        float per = hits > 0 ? (jHp0 - hp1) / hits : 0f;
                        boolean ok = overheated && first >= 0 && before == 60 && ovAt >= 57 && ovAt <= 66 && cooledChecked && coolingRounds == 0 && rounds > 60 && hits > 0 && per >= 3.0f && per <= 4.05f;
                        log((ok ? "PASS" : "FAIL") + " T-J4: holding the trigger fired " + before + " rounds in " + ovAt + " server ticks from the first round (first round " + first + " ticks after the press), then overheated (want 60 in about 60), " + coolingRounds + " rounds while cooling (want 0), "
                                + (rounds - before) + " more after cooling (want some); the husk 100 blocks ahead was hit " + hits + " of " + rounds + " times, " + String.format("%.2f", per) + " per hit (want about 4; husk armour takes a little)");
                        jHusk.discard(); jHusk = null;
                    });
                    jetNext(mc);
                }
            }
            case 5 -> {   // T-J5a: soft landing at speed 0.9, descent about 0.2, rolls out and brakes; T-J5b: hard dive damages, does not kill
                if (jT == 1) server.execute(() -> { jetAt(gp(mc), jR.getX() - 89.5, jR.getY() + 12, jR.getZ() + 0.5, true); jLand0 = ethan.warmachines.entity.FighterJet.landings; jHard0 = ethan.warmachines.entity.FighterJet.hardLandings; });
                var j = cj(mc);
                if (jT < 3) return;
                if (j == null) { if (jT > 60) { log("FAIL T-J5: not in the jet"); jetNext(mc); } return; }
                if (!jFlag) {   // first sight: set up the approach
                    // a busy server moves the pilot into the new jet 12 blocks up a few ticks late: until then he still sits in
                    // the last check's jet on the runway, whose standing on the ground is not this landing (full run 2, phase 6)
                    if (j.getY() - jR.getY() < 8) { if (jT > 100) { log("FAIL T-J5a: never got into the jet 12 blocks up"); jetNext(mc); } return; }
                    jFlag = true; jLevel = -1; jStall = -1;
                    j.spd = 0.9; j.throttle = 0.133f;
                    server.execute(() -> jHp0 = ((ethan.warmachines.entity.FighterJet) jv).getHealth());
                }
                mc.player.setYRot(-90f);
                if (jLevel < 0) {
                    mc.player.setXRot(13f);
                    if (j.onGround()) { jLevel = jT; mc.options.keyDown.setDown(true); log("dbg T-J5a touchdown: descent " + String.format("%.3f", ethan.warmachines.entity.FighterJet.lastTouchdownDescent) + " speed " + String.format("%.2f", ethan.warmachines.entity.FighterJet.lastTouchdownSpeed) + " x+" + String.format("%.1f", j.getX() - jR.getX())); }
                } else {
                    mc.player.setXRot(0f);
                    if (jStall < 0 && j.spd < 0.05) jStall = jT;
                }
                if (jT % 20 == 0) log("dbg T-J5a t=" + jT + " speed " + String.format("%.2f", j.spd) + " height " + String.format("%.2f", j.getY() - jR.getY()) + " pitch " + String.format("%.1f", -j.getXRot()) + " ground " + j.onGround());
                if ((jStall >= 0 && jT >= jStall + 10) || jT >= 400) {
                    mc.options.keyDown.setDown(false);
                    final int stopT = jLevel >= 0 && jStall >= 0 ? jStall - jLevel : -1;
                    server.execute(() -> {
                        float hp = ((ethan.warmachines.entity.FighterJet) jv).getHealth();
                        int soft = ethan.warmachines.entity.FighterJet.landings - jLand0, hard = ethan.warmachines.entity.FighterJet.hardLandings - jHard0;
                        boolean ok = soft == 1 && hard == 0 && hp == jHp0 && ethan.warmachines.entity.FighterJet.lastTouchdownDescent < 0.35 && stopT >= 0 && stopT <= 140;
                        log((ok ? "PASS" : "FAIL") + " T-J5a: landed at descent " + String.format("%.3f", ethan.warmachines.entity.FighterJet.lastTouchdownDescent) + " (want under 0.35), speed " + String.format("%.2f", ethan.warmachines.entity.FighterJet.lastTouchdownSpeed)
                                + ", soft landings " + soft + ", hard " + hard + ", jet hp " + jHp0 + " -> " + hp + " (want no damage), braked to a stop with S in " + stopT + " ticks");
                    });
                    jetNext(mc);
                }
            }
            case 6 -> {   // T-J5b: dive into stone at speed 1.3: damage, not dead
                if (jT == 1) server.execute(() -> { jetAt(gp(mc), jR.getX() - 59.5, jR.getY() + 40, jR.getZ() + 0.5, true); jHard0 = ethan.warmachines.entity.FighterJet.hardLandings; jWall0 = ethan.warmachines.entity.FighterJet.wallHits; });
                var j = cj(mc);
                if (jT < 3) return;
                if (j == null) { if (jT > 60) { log("FAIL T-J5b: not in the jet"); jetNext(mc); } return; }
                if (!jFlag) {
                    // a busy server moves the pilot into the new jet 40 blocks up a few ticks late: until then he still sits in
                    // T-J5a's landed jet, whose old touchdown must not count as this dive's impact
                    if (j.getY() - jR.getY() < 30) { if (jT > 100) { log("FAIL T-J5b: never got into the jet 40 blocks up"); jetNext(mc); } return; }
                    jFlag = true; jLevel = -1; j.spd = 1.3; j.throttle = 0.3f; server.execute(() -> jHp0 = ((ethan.warmachines.entity.FighterJet) jv).getHealth());
                }
                mc.player.setYRot(-90f);
                mc.player.setXRot(jLevel < 0 ? 55f : 0f);
                if (jLevel < 0 && (j.onGround() || j.horizontalCollision)) { jLevel = jT; log("dbg T-J5b impact: descent " + String.format("%.3f", ethan.warmachines.entity.FighterJet.lastTouchdownDescent) + " speed " + String.format("%.2f", ethan.warmachines.entity.FighterJet.lastTouchdownSpeed) + " damage " + String.format("%.1f", ethan.warmachines.entity.FighterJet.lastImpactDamage)); }
                if (jT % 10 == 0 && jLevel < 0) log("dbg T-J5b t=" + jT + " speed " + String.format("%.2f", j.spd) + " height " + String.format("%.1f", j.getY() - jR.getY()) + " pitch " + String.format("%.1f", -j.getXRot()));
                if ((jLevel >= 0 && jT >= jLevel + 10) || jT >= 300) {
                    server.execute(() -> {
                        var sj = (ethan.warmachines.entity.FighterJet) jv;
                        float hp = sj.getHealth();
                        boolean ok = jLevel >= 0 && hp < jHp0 && sj.isAlive() && !sj.isRemoved();
                        log((ok ? "PASS" : "FAIL") + " T-J5b: a steep dive into stone (speed " + String.format("%.2f", ethan.warmachines.entity.FighterJet.lastTouchdownSpeed) + ", descent " + String.format("%.2f", ethan.warmachines.entity.FighterJet.lastTouchdownDescent)
                                + " a tick) hurt the jet " + jHp0 + " -> " + hp + " (want damaged, alive), crash damage " + String.format("%.1f", ethan.warmachines.entity.FighterJet.lastImpactDamage));
                    });
                    jetNext(mc);
                }
            }
            case 7 -> {   // T-J6: Shift in the air ejects with Slow Falling, no fall damage; the empty jet flies 3 s, dives, crashes harmlessly
                if (jT == 1) server.execute(() -> {
                    var np = gp(mc);
                    jetAt(np, jR.getX() - 79.5, jR.getY() + 8, jR.getZ() + 0.5, true);
                    np.removeEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING);   // left over from leaving earlier jets in the air
                    np.setPermanentlyInvulnerable(false);
                    np.setHealth(np.getMaxHealth());   // his full health (PlayerBalance.HP): at 20 of 60 he healed during the check
                    jEj0 = ethan.warmachines.entity.FighterJet.ejects; jCrash0 = ethan.warmachines.entity.FighterJet.unmannedCrashes;
                });
                if (jT < 3) return;
                var j = cj(mc);
                if (!jFlag && j != null) { jFlag = true; j.spd = 0.9; j.throttle = 0.3f; }
                if (j != null) { mc.player.setYRot(-90f); mc.player.setXRot(0f); }
                // phase 11B: Shift held until the server has the pilot out (at most 40 ticks): a 4-tick tap on a busy server
                // came in as press and release in the same server tick and never ejected (phase 11's full run)
                if (jT == 20) { mc.options.keyShift.setDown(true); jShiftUp = -1; }
                if (jT > 20 && jShiftUp < 0 && (jT >= 60 || jT >= 24 && gp(mc).getVehicle() == null)) { mc.options.keyShift.setDown(false); jShiftUp = jT; }
                if (jShiftUp > 0 && jT == jShiftUp + 4) server.execute(() -> {
                    var np = gp(mc);
                    boolean out = np.getVehicle() == null, slow = np.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING);
                    jFlag2 = out && slow && ethan.warmachines.entity.FighterJet.ejects == jEj0 + 1;
                    log("dbg T-J6 ejected=" + out + " slowFalling=" + slow + " ejects=" + (ethan.warmachines.entity.FighterJet.ejects - jEj0) + " player height " + String.format("%.1f", np.getY() - jR.getY()));
                });
                // keep the falling jet within the server's simulation distance once the pilot is down
                if (jT > 40 && jT % 10 == 0) server.execute(() -> {
                    var np = gp(mc);
                    if (jv != null && !jv.isRemoved() && np.onGround() && np.distanceTo(jv) > 40) np.teleportTo(jv.getX() - 20, jR.getY(), jR.getZ() + 0.5);
                });
                if (jT > 30 && jT % 20 == 0) server.execute(() -> log("dbg T-J6 t=" + jT + " jet " + (jv == null || jv.isRemoved() ? "gone" : String.format("x+%.1f height %.1f pitch %.1f ", jv.getX() - jR.getX(), jv.getY() - jR.getY(), -jv.getXRot()) + ((ethan.warmachines.entity.FighterJet) jv).debugState()) + " player hp " + gp(mc).getHealth()));
                if (jT >= 30 && jShiftUp > 0 && jT > jShiftUp + 8 && (jT >= 400 || (jv != null && jv.isRemoved() && gp(mc).onGround()))) {
                    final boolean ejectedOk = jFlag2;
                    server.execute(() -> {
                        var np = gp(mc);
                        boolean crashed = ethan.warmachines.entity.FighterJet.unmannedCrashes == jCrash0 + 1 && jv.isRemoved();
                        boolean ok = ejectedOk && np.getHealth() >= np.getMaxHealth() - 0.01f && crashed;
                        log((ok ? "PASS" : "FAIL") + " T-J6: Shift in the air ejected the pilot with Slow Falling (" + ejectedOk + "), he landed with hp " + np.getHealth() + " of " + np.getMaxHealth() + " (want no fall damage, invulnerability off), the empty jet flew on, dived and crashed harmlessly and is gone (" + crashed + ")");
                        np.setPermanentlyInvulnerable(true);
                        jv = null;
                    });
                    jetNext(mc);
                }
            }
            case 8 -> {   // T-J7: pictures: front, side, top, three-quarter rear with afterburner, gear down, pilot in the cockpit
                Vec3 d = jR == null ? null : new Vec3(jR.getX() + 40.5, jR.getY(), jR.getZ() + 0.5);
                if (jT == 1) server.execute(() -> {
                    var np = gp(mc);
                    np.removeAllEffects();   // no Slow Falling swirls from T-J6's eject in the pictures
                    if (np.getVehicle() != null) np.stopRiding();
                    np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    np.getAbilities().flying = true; np.onUpdateAbilities();
                    var j = jetAt(np, d.x, d.y, d.z, false);
                    j.displayPose(0f, 0f, true);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 5200");
                });
                if (jT < 4) return;
                mc.player.getAbilities().flying = true;
                String[] names = {"jet_front.png", "jet_side.png", "jet_top.png", "jet_rear_ab.png", "jet_gear.png", "jet_armed.png"};
                Vec3[] eye = {d.add(15, 1.2, 0), d.add(0, 1.0, -17), d.add(0.01, 25, 0), d.add(-14, 5.5, -10), d.add(4.2, 0.45, 5.6), d.add(7.0, 0.55, 6.0)};
                Vec3[] look = {d.add(0, 1.9, 0), d.add(0, 2.0, 0), d.add(0, 1.6, 0), d.add(0, 2.0, 0), d.add(1.2, 0.6, 0), d.add(-0.5, 1.05, 0)};
                int k = (jT - 4) / 40, r = (jT - 4) % 40;
                if (k < names.length) {
                    final int kk = k;
                    if (r == 0) server.execute(() -> {
                        var np = gp(mc);
                        np.teleportTo(eye[kk].x, eye[kk].y - 1.62, eye[kk].z);
                        ((ethan.warmachines.entity.FighterJet) jv).displayPose(kk == 3 ? 1f : 0f, 0f, true);
                    });
                    if (r >= 2 && r < 38) { aim(mc, look[k]); hideHud(mc, true); }
                    if (r == 34) shot(mc, names[k]);
                    if (r == 38) hideHud(mc, false);
                    return;
                }
                // the pilot in the cockpit, seen by the pilot's own third-person camera from in front and above
                if (r == 0 && k == names.length) server.execute(() -> {
                    var np = gp(mc);
                    jetAt(np, d.x, d.y, d.z, true);
                });
                if (k == names.length) {
                    if (r == 6) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                    if (r >= 2) { mc.player.setYRot(-90f); mc.player.setXRot(-28f); }
                    if (r == 34) shot(mc, "jet_cockpit.png");
                    return;
                }
                server.execute(() -> {
                    var np = gp(mc);
                    if (np.getVehicle() != null) np.stopRiding();
                    if (jv != null) jv.discard();
                    jv = null;
                    np.getAbilities().flying = false; np.onUpdateAbilities();
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                });
                log("PASS T-J7: pictures taken (jet_front, jet_side, jet_top, jet_rear_ab, jet_gear, jet_armed, jet_cockpit, jet_banking): the builder looks at each one");
                jetNext(mc);
            }
            case 9 -> {   // T-J9: a missile from the parked jet hits a husk 100 blocks out, 25 degrees right of the nose; then 4 missiles and the 300-tick reload
                if (jT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var jj = jetAt(np, jR.getX() - 60.5, jR.getY(), jR.getZ() + 0.5, true);
                    double a = Math.toRadians(25);
                    var l = np.level();
                    BlockPos base = BlockPos.containing(jj.getX() + Math.cos(a) * 100, jR.getY() - 1, jj.getZ() + Math.sin(a) * 100);   // heading east, +z is the right
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                        l.setBlock(base.offset(dx, 0, dz), STONE, 2);
                        for (int y = 1; y <= 4; y++) l.setBlock(base.offset(dx, y, dz), AIR, 2);
                    }
                    if (jHusk != null) jHusk.discard();
                    jHusk = net.minecraft.world.entity.EntityTypes.HUSK.create(l, EntitySpawnReason.COMMAND);
                    jHusk.snapTo(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5, 0f, 0f);
                    jHusk.setNoAi(true);
                    jHusk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
                    jHusk.setHealth(1000f);
                    l.addFreshEntity(jHusk);
                    jMsl0 = ethan.warmachines.entity.FighterJet.missilesFired; jMHits0 = ethan.warmachines.Projectiles.missileHits;
                    ethan.warmachines.Projectiles.missileMaxTurn = 0;
                    jLaunches.clear(); jHeldDuringReload = 0; jReloadHud = "";
                });
                if (jHusk == null || jT < 4) return;
                var j = cj(mc);
                if (j == null) { if (jT > 60) { log("FAIL T-J9: not in the jet"); jetNext(mc); } return; }
                aim(mc, new Vec3(jHusk.getX(), jHusk.getY() + 1.0, jHusk.getZ()));
                if (jT == 8) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                int fired = ethan.warmachines.entity.FighterJet.missilesFired - jMsl0;
                if (fired > jLaunches.size()) jLaunches.add(ethan.warmachines.entity.FighterJet.lastMissileTick);
                if (jT == 30) mc.options.keyAttack.setDown(true);    // a tap: one missile
                if (jT == 32) mc.options.keyAttack.setDown(false);
                if (fired >= 1 && jMslT < 0) jMslT = jT;
                if (jMslT > 0 && jT == jMslT + 9) shot(mc, "jet_missile.png");
                if (!jFlag && jMslT > 0 && (ethan.warmachines.Projectiles.missileHits > jMHits0 || jT > jMslT + 80)) {
                    jFlag = true;
                    jEval = jT;
                    final int hitsNow = ethan.warmachines.Projectiles.missileHits - jMHits0;
                    server.execute(() -> {
                        float hp1 = jHusk.getHealth();
                        Vec3 to = jHusk.getBoundingBox().getCenter().subtract(jv.position().add(0, 1.6, 0)).normalize();
                        Vec3 d0 = ethan.warmachines.entity.FighterJet.lastMissileDir0;
                        double off = d0 == null ? -1 : Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.dot(d0.normalize())))));
                        boolean locked = ethan.warmachines.entity.FighterJet.lastMissileTarget == jHusk;
                        boolean hit = hitsNow == 1 && ethan.warmachines.Projectiles.lastMissileVictim == jHusk;
                        double turn = ethan.warmachines.Projectiles.missileMaxTurn;
                        boolean ok = locked && hit && 1000f - hp1 >= 25f && off >= 20 && off <= 30 && turn > 1.0 && turn <= 5.0001;
                        log((ok ? "PASS" : "FAIL") + " T-J9a: F fired one missile along the nose, " + String.format("%.1f", off) + " deg away from the husk 100 blocks out (want about 25), locked on (" + locked
                                + "), turned at most " + String.format("%.2f", turn) + " deg a tick (want 5 or less), hit it (" + hit + ", " + (jMslT > 0 ? "" : "never launched ") + "after " + (jT - jMslT) + " ticks), husk 1000 -> " + hp1 + " (want 30 off, armour and the blast change it a little)");
                    });
                }
                // T-J9b: hold F: the other 3 go one every 40 ticks; then the rails are empty for 300 ticks (F does nothing) and all 4 come back
                if (jFlag && jT == jEval + 20) { mc.options.keyAttack.setDown(true); ethan.warmachines.entity.FighterJet.heldGapMax = 0; }
                if (jFlag && fired >= 4 && jReloadAt < 0) { jReloadAt = jT; mc.options.keyAttack.setDown(false); }
                if (jReloadAt > 0 && jT == jReloadAt + 60) { jReloadHud = ethan.warmachines.client.WarMachinesClient.jetHudText; jMslNow = fired; mc.options.keyAttack.setDown(true); }
                if (jReloadAt > 0 && jT == jReloadAt + 90) { mc.options.keyAttack.setDown(false); jHeldDuringReload = fired - jMslNow; }
                if (jReloadAt > 0 && jRelSeen < 0 && ethan.warmachines.entity.FighterJet.missileReloadDone > ethan.warmachines.entity.FighterJet.missileReloadStart && jT > jReloadAt + 95) jRelSeen = jT;
                if (jReloadAt > 0 && (jRelSeen > 0 && jT >= jRelSeen + (j.missilesShown() == 4 ? 5 : 40) || jT > jReloadAt + 400)) {   // phase 11E: the client may show the rails up to 40 ticks late in a busy full run (it read 0 at 5)
                    jRelSeen = -1;
                    long start = ethan.warmachines.entity.FighterJet.missileReloadStart, done = ethan.warmachines.entity.FighterJet.missileReloadDone;
                    StringBuilder gaps = new StringBuilder();
                    boolean gapsOk = jLaunches.size() >= 4;
                    for (int i = 1; i < Math.min(4, jLaunches.size()); i++) {
                        long g = jLaunches.get(i) - jLaunches.get(i - 1);
                        gaps.append(i == 1 ? "" : ", ").append(g);
                        if (g < 40 || (i >= 2 && g > 41)) gapsOk = false;
                    }
                    boolean ok = gapsOk && done - start == 300 && jHeldDuringReload == 0 && j.missilesShown() == 4 && jReloadHud.contains("MSL 0 RELOAD");
                    log((ok ? "PASS" : "FAIL") + " T-J9b: holding F fired the other 3 (gaps between launches " + gaps + " ticks, want 40 while held), then the rails reloaded in " + (done - start) + " ticks (want 300), " + jHeldDuringReload
                            + " missiles while reloading with F held (want 0), the HUD said \"" + jReloadHud + "\", " + j.missilesShown() + " missiles back on the rails; longest gap between the client's held-F messages "
                            + ethan.warmachines.entity.FighterJet.heldGapMax + " server ticks");
                    server.execute(() -> { if (jHusk != null) { jHusk.discard(); jHusk = null; } });
                    jMslT = -1; jReloadAt = -1; jEval = -1;
                    jetNext(mc);
                }
            }
            case 10 -> {   // T-J10: the bomb from 50 blocks up lands where its speed takes it, blasts as specified; T-J10b: 1500 ticks to the next, Space before that does nothing
                if (jT == 1) server.execute(() -> {
                    jetAt(gp(mc), jR.getX() - 95.5, jR.getY() + 50, jR.getZ() + 0.5, true);
                    jB0 = ethan.warmachines.entity.FighterJet.bombsDropped; jBx0 = ethan.warmachines.Projectiles.bombsExploded; jBr0 = ethan.warmachines.entity.FighterJet.bombRefused;
                    jHp0 = ((ethan.warmachines.entity.FighterJet) jv).getHealth();
                });
                if (jT < 3) return;
                var j = cj(mc);
                if (j == null) { if (jT > 60) { log("FAIL T-J10: not in the jet"); jetNext(mc); } return; }
                // only the NEW jet 50 up counts: a busy server can seat the pilot late, and the client then still flies T-J9's
                // parked jet (13 Oct run 3: the bomb left at 0.22 a tick from a jet that was never set to 1.0)
                if (!jFlag && j.getY() - jR.getY() < 45) { if (jT > 80) { log("FAIL T-J10: the pilot never sat in the new jet 50 up"); jetNext(mc); } return; }
                if (!jFlag) { jFlag = true; jFlagT = jT; j.spd = 1.0; j.throttle = 0.334f; jBT = -1; jBlastT = -1; mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); }
                if (jBlastT < 0) { mc.player.setYRot(-90f); mc.player.setXRot(0f); }
                else { mc.player.setYRot(j.getYRot() + 12f); mc.player.setXRot(0f); }   // circle over the runway while the bomb reloads
                if (jT == jFlagT + 27) mc.options.keyJump.setDown(true);
                if (jT == jFlagT + 29) mc.options.keyJump.setDown(false);
                if (jBT < 0 && ethan.warmachines.entity.FighterJet.bombsDropped > jB0) {
                    jBT = jT;
                    server.execute(() -> {
                        // a still camera 22 blocks from where the bomb will land (out of the blast's reach), for the blast picture
                        Vec3 p = ethan.warmachines.entity.FighterJet.lastBombRelease, vv = ethan.warmachines.entity.FighterJet.lastBombVel;
                        for (int i = 0; i < 400 && p.y > jR.getY(); i++) { vv = vv.add(0, -0.08, 0); p = p.add(vv); }
                        Vec3 cam = new Vec3(p.x - 8, jR.getY() + 10, p.z + 18), to = new Vec3(p.x, jR.getY() + 2, p.z).subtract(cam);
                        var st = net.minecraft.world.entity.EntityTypes.ARMOR_STAND.create(gp(mc).level(), EntitySpawnReason.COMMAND);
                        float camYaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90);
                        st.snapTo(cam.x, cam.y, cam.z, camYaw, (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
                        st.setYHeadRot(camYaw); st.setYBodyRot(camYaw);   // a living camera looks where its head points
                        st.setInvisible(true); st.setNoGravity(true);
                        gp(mc).level().addFreshEntity(st);
                        jCam = st;
                    });
                    log("dbg T-J10 bomb away: jet speed " + String.format("%.2f", j.spd) + " height " + String.format("%.1f", j.getY() - jR.getY()) + " bomb velocity " + ethan.warmachines.entity.FighterJet.lastBombVel);
                }
                if (jBT > 0 && jT == jBT + 6) hideHud(mc, true);   // the HUD and the dismount hint would cover the falling bomb
                if (jBT > 0 && jT == jBT + 8) shot(mc, "jet_bomb_falling.png");
                if (jBT > 0 && jT == jBT + 10) hideHud(mc, false);
                if (jBT > 0 && jBlastT < 0 && ethan.warmachines.Projectiles.bombsExploded > jBx0) {
                    jBlastT = jT;
                    server.execute(() -> {
                        Vec3 rel = ethan.warmachines.entity.FighterJet.lastBombRelease, v = ethan.warmachines.entity.FighterJet.lastBombVel, act = ethan.warmachines.Projectiles.lastBombBlast;
                        // where a ballistic fall from the release point at the release speed lands on the runway top
                        Vec3 p = rel, vv = v, prev = p;
                        for (int i = 0; i < 400 && p.y > jR.getY(); i++) { vv = vv.add(0, -0.08, 0); prev = p; p = p.add(vv); }
                        double f = (prev.y - jR.getY()) / Math.max(1e-6, prev.y - p.y);
                        Vec3 pred = prev.add(p.subtract(prev).scale(f));
                        double miss = Math.hypot(act.x - pred.x, act.z - pred.z), below = Math.hypot(act.x - rel.x, act.z - rel.z);
                        double extraFar = 0;
                        for (Vec3 e : ethan.warmachines.Projectiles.lastBombExtras) extraFar = Math.max(extraFar, Math.hypot(e.x - act.x, e.z - act.z));
                        var l = gp(mc).level();
                        int gone = 0;
                        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
                            BlockPos bp = BlockPos.containing(act.x + dx, jR.getY() - 1, act.z + dz);
                            if (bp.getZ() < jR.getZ() - 7 || bp.getZ() > jR.getZ() + 7 || bp.getX() < jR.getX() - 100 || bp.getX() > jR.getX() + 100) continue;
                            if (l.getBlockState(bp).isAir()) gone++;
                        }
                        float hp = ((ethan.warmachines.entity.FighterJet) jv).getHealth();
                        boolean speedOk = Math.abs(v.horizontalDistance() - 1.0) < 0.15;
                        boolean ok = miss <= 6 && speedOk && ethan.warmachines.Projectiles.lastBombExtras.size() == 3 && extraFar <= 8.01 && gone >= 15 && hp == jHp0 && gp(mc).getHealth() >= gp(mc).getMaxHealth() - 0.01f;
                        log((ok ? "PASS" : "FAIL") + " T-J10a: Space dropped the bomb from " + String.format("%.1f", rel.y - jR.getY()) + " blocks at " + String.format("%.2f", v.horizontalDistance()) + " blocks a tick (the jet's speed, want 1.0); it landed "
                                + String.format("%.1f", below) + " blocks on from the release and " + String.format("%.2f", miss) + " blocks from where its speed should take it (want 6 or less), blast of 8 plus " + ethan.warmachines.Projectiles.lastBombExtras.size()
                                + " blasts of 4 at most " + String.format("%.1f", extraFar) + " blocks out (want 3 within 8), " + gone + " runway blocks gone (want 15+), jet hp " + jHp0 + " -> " + hp + ", pilot hp " + gp(mc).getHealth());
                    });
                }
                if (jBlastT > 0 && jT == jBlastT && jCam != null) {
                    var ce = mc.level.getEntity(jCam.getId());
                    if (ce != null) { hideHud(mc, true); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mc.setCameraEntity(ce); }
                }
                if (jBlastT > 0 && jT == jBlastT + 3) shot(mc, "jet_bomb_blast.png");
                if (jBlastT > 0 && jT == jBlastT + 5) {
                    mc.setCameraEntity(mc.player);
                    mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                    hideHud(mc, false);
                    server.execute(() -> { if (jCam != null) { jCam.discard(); jCam = null; } });
                }
                if (jBT > 0 && jT == jBT + 100) mc.options.keyJump.setDown(true);
                if (jBT > 0 && jT == jBT + 102) mc.options.keyJump.setDown(false);
                if (jBT > 0 && jT == jBT + 110) {
                    String hud = ethan.warmachines.client.WarMachinesClient.jetHudText;
                    boolean ok = ethan.warmachines.entity.FighterJet.bombsDropped == jB0 + 1 && ethan.warmachines.entity.FighterJet.bombRefused > jBr0 && hud.matches(".*BOMB \\d+s.*");
                    log((ok ? "PASS" : "FAIL") + " T-J10b: Space again 5 s later dropped nothing (bombs " + (ethan.warmachines.entity.FighterJet.bombsDropped - jB0) + ", refused " + (ethan.warmachines.entity.FighterJet.bombRefused - jBr0) + "), the HUD shows the countdown: \"" + hud + "\"");
                    shot(mc, "jet_bomb_countdown.png");
                }
                if (jT % 200 == 0 && jBT > 0) log("dbg T-J10 t=" + jT + " height " + String.format("%.1f", j.getY() - jR.getY()) + " speed " + String.format("%.2f", j.spd) + " bomb back in " + j.bombReloadShown() + " ticks");
                if (jBT > 0 && jRelSeen < 0 && ethan.warmachines.entity.FighterJet.bombReloadedTick > ethan.warmachines.entity.FighterJet.lastBombTick) jRelSeen = jT;
                if (jBT > 0 && (jRelSeen > 0 && jT == jRelSeen + 5 || jT > jBT + 1700)) {
                    jRelSeen = -1;
                    long r = ethan.warmachines.entity.FighterJet.bombReloadedTick - ethan.warmachines.entity.FighterJet.lastBombTick;
                    String hud = ethan.warmachines.client.WarMachinesClient.jetHudText;
                    boolean ok = r == 1500 && hud.contains("BOMB READY");
                    log((ok ? "PASS" : "FAIL") + " T-J10c: the bomb came back after " + r + " server ticks (want exactly 1500 = 75 s); the HUD now says \"" + hud + "\"");
                    log("PASS T-J11: pictures taken (jet_armed, jet_missile, jet_bomb_falling, jet_bomb_blast, jet_bomb_countdown): the builder looks at each one");
                    jetNext(mc);
                }
            }
            case 11 -> {   // T-J12: the pilot gear: in the kit, worn by the player, by a mannequin and by the pilot seated in the jet (close-ups, read by the builder)
                Vec3 d = new Vec3(jR.getX() + 40.5, jR.getY(), jR.getZ() + 0.5), m = d.add(-14, 0, 0), pl = d.add(-24, 0, 0);
                if (jT == 1) server.execute(() -> {
                    var np = gp(mc);
                    if (np.getVehicle() != null) np.stopRiding();
                    var inv = np.getInventory();
                    // phase 14: the kit puts what does not fit in his bag in his ender chest, and gives nothing he has there
                    // already: the gear is cleared from both and counted in both
                    var ender = np.getEnderChestInventory();
                    for (var box : new net.minecraft.world.Container[]{inv, ender}) for (int i = 0; i < box.getContainerSize(); i++) {
                        var st = box.getItem(i);
                        if (st.is(ethan.warmachines.ModItems.PILOT_HELMET) || st.is(ethan.warmachines.ModItems.FLIGHT_SUIT) || st.is(ethan.warmachines.ModItems.FLIGHT_SUIT_LEGS) || st.is(ethan.warmachines.ModItems.FLIGHT_BOOTS))
                            box.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                    }
                    ethan.warmachines.WarMachines.giveKit(np);
                    jKitGear = 0;
                    for (var box : new net.minecraft.world.Container[]{inv, ender}) for (int i = 0; i < box.getContainerSize(); i++) {
                        var st = box.getItem(i);
                        if (st.is(ethan.warmachines.ModItems.PILOT_HELMET) || st.is(ethan.warmachines.ModItems.FLIGHT_SUIT) || st.is(ethan.warmachines.ModItems.FLIGHT_SUIT_LEGS) || st.is(ethan.warmachines.ModItems.FLIGHT_BOOTS)) jKitGear++;
                    }
                    np.removeAllEffects();
                    jArmour0 = np.getArmorValue();
                    wearPilotGear(np);
                    jWearAt = np.level().getGameTime(); jArmourRead = false;
                    np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    np.getAbilities().flying = true; np.onUpdateAbilities();
                    var j = jetAt(np, d.x, d.y, d.z, false);
                    j.displayPose(0f, 0f, true);
                    var l = np.level();
                    jPilot = pilotMannequin(l, d.x, d.y + 2, d.z, -90f);
                    jPilot.startRiding(j, true, false);
                    jMann = pilotMannequin(l, m.x, m.y, m.z, 180f);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 5200");
                    jDrawn0 = ethan.warmachines.client.PilotGearLayer.drawn;
                });
                // the worn armour counts from the game's next tick: read it 2 SERVER ticks after wearing (a busy server can run the
                // client's tick-1 and tick-3 jobs in the same tick)
                if (jT >= 3 && !jArmourRead) server.execute(() -> {
                    if (jArmourRead || jWearAt < 0 || server.overworld().getGameTime() < jWearAt + 2) return;
                    jArmour1 = gp(mc).getArmorValue(); jArmourRead = true;
                });
                if (jT < 4) return;
                String[] names = {"pilot_jet_front.png", "pilot_jet_side.png", "pilot_front.png", "pilot_side.png"};
                Vec3[] eye = {d.add(5.6, 3.05, 0.35), d.add(3.45, 3.05, 2.3), m.add(0.3, 1.75, -2.3), m.add(2.2, 2.05, -0.6)};
                Vec3[] look = {d.add(3.3, 2.55, 0), d.add(3.3, 2.55, 0), m.add(0, 1.45, 0), m.add(0, 1.62, -0.15)};
                int k = (jT - 4) / 40, r = (jT - 4) % 40;
                if (k < names.length) {
                    final int kk = k;
                    mc.player.getAbilities().flying = true;
                    if (r == 0) server.execute(() -> gp(mc).teleportTo(eye[kk].x, eye[kk].y - 1.62, eye[kk].z));
                    if (r >= 2 && r < 38) { aim(mc, look[k]); hideHud(mc, true); }
                    if (r == 34) shot(mc, names[k]);
                    if (r == 38) hideHud(mc, false);
                    return;
                }
                if (k == names.length) {   // the player himself in the full set, his own third-person camera from the front
                    if (r == 0) server.execute(() -> {
                        var np = gp(mc);
                        np.getAbilities().flying = false; np.onUpdateAbilities();
                        np.teleportTo(pl.x, pl.y, pl.z);
                    });
                    if (r == 4) { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); jDrawnP = ethan.warmachines.client.PilotGearLayer.drawn; }
                    if (r >= 2) { mc.player.setYRot(90f); mc.player.setXRot(8f); hideHud(mc, true); }
                    if (r == 34) shot(mc, "pilot_player.png");
                    return;
                }
                int drawnAll = ethan.warmachines.client.PilotGearLayer.drawn - jDrawn0, drawnPlayer = ethan.warmachines.client.PilotGearLayer.drawn - jDrawnP;
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                hideHud(mc, false);
                boolean hidden = jPilot != null && jPilot.getVehicle() instanceof ethan.warmachines.entity.FighterJet;
                boolean ok = jKitGear == 4 && jArmour1 - jArmour0 == 8 && drawnAll > 40 && drawnPlayer > 10 && hidden;
                log((ok ? "PASS" : "FAIL") + " T-J12: the kit gave the 4 pieces of pilot gear (" + jKitGear + " of 4), wearing them adds armour " + jArmour0 + " -> " + jArmour1
                        + " (want +8), the 3D visor, mask and hose were drawn " + drawnAll + " times (" + drawnPlayer + " on the player in third person), the AI pilot sits in the jet (" + hidden
                        + "); pictures pilot_jet_front, pilot_jet_side, pilot_front, pilot_side, pilot_player: the builder looks at each one");
                server.execute(() -> {
                    var np = gp(mc);
                    if (jPilot != null) jPilot.discard();
                    if (jMann != null) jMann.discard();
                    jPilot = jMann = null;
                    if (jv != null) jv.discard();
                    jv = null;
                    for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET})
                        np.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
                    np.getAbilities().flying = false; np.onUpdateAbilities();
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                });
                jetNext(mc);
            }
            case 12 -> {   // R33: the jet's tick cost
                if (jT == 1) server.execute(() -> {
                    var S = ethan.warmachines.PerfStats.SERVER;
                    log("perf jet (server tick): avg " + String.format("%.3f", S.avgMs("jet")) + " ms, max " + String.format("%.3f", S.maxMs("jet")) + " ms");
                    S.flush();
                });
                if (jT == 3) {
                    var C = ethan.warmachines.PerfStats.CLIENT;
                    double fa = C.avgMs("jet-flight"), fm = C.maxMs("jet-flight"), ra = C.avgMs("jet-render"), rm = C.maxMs("jet-render"), ta = C.avgMs("jet"), tm = C.maxMs("jet");
                    log("perf jet (pilot's game): tick avg " + String.format("%.3f", ta) + " max " + String.format("%.3f", tm) + ", flight avg " + String.format("%.3f", fa) + " max " + String.format("%.3f", fm) + ", drawing avg " + String.format("%.3f", ra) + " max " + String.format("%.3f", rm) + " ms");
                    boolean ok = ta >= 0 && ta < 1.0 && tm < 4.0 && ra >= 0 && ra < 1.0 && rm < 4.0;
                    log((ok ? "PASS" : "FAIL") + " T-J perf (R33): the jet costs under 1 ms a tick on average and under 4 ms at worst (tick " + String.format("%.3f/%.3f", ta, tm) + ", drawing " + String.format("%.3f/%.3f", ra, rm) + " ms)");
                    C.flush();
                    jetNext(mc);
                }
            }
            default -> nextStage(mc);
        }
    }
    private static int jWall0, jMsl0, jMHits0, jMslT = -1, jEval = -1, jReloadAt = -1, jMslNow, jHeldDuringReload, jB0, jBx0, jBr0, jBT = -1, jBlastT = -1;
    private static String jReloadHud = "";
    /** F1: hides the HUD and the hand for pictures from outside. */
    private static void hideHud(Minecraft mc, boolean hidden) { if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle(); }
    private static int jRelSeen = -1, jKitGear, jArmour0, jArmour1, jDrawn0, jDrawnP;
    private static net.minecraft.world.entity.Mob jPilot, jMann;
    private static net.minecraft.world.entity.Entity jCam;
    private static int jCool0;

    private static void wearPilotGear(net.minecraft.world.entity.LivingEntity e) {
        e.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(ethan.warmachines.ModItems.PILOT_HELMET));
        e.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(ethan.warmachines.ModItems.FLIGHT_SUIT));
        e.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(ethan.warmachines.ModItems.FLIGHT_SUIT_LEGS));
        e.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(ethan.warmachines.ModItems.FLIGHT_BOOTS));
    }

    /** A still zombie in the full pilot gear (stands in for an AI pilot until phase 5 makes the soldiers). */
    private static net.minecraft.world.entity.Mob pilotMannequin(net.minecraft.server.level.ServerLevel l, double x, double y, double z, float yaw) {
        var z0 = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(l, EntitySpawnReason.COMMAND);
        z0.snapTo(x, y, z, yaw, 0f);
        z0.setYHeadRot(yaw); z0.setYBodyRot(yaw);
        z0.setNoAi(true); z0.setSilent(true); z0.setPersistenceRequired();
        wearPilotGear(z0);
        l.addFreshEntity(z0);
        return z0;
    }
    private static final java.util.List<Long> jLaunches = new java.util.ArrayList<>();

    // ---------- war phase 4: the big tank (SPEC-04 T-B1..T-B6) ----------
    private static int bStage = 0, bT = 0, bTop = -1, bShots0, bSalvo0, bLaunch0, bFarRim, bDepth, bWidth, bMinRiders, bShotAt = -1, bShell0;
    private static ethan.warmachines.entity.BigTank bv;    // the server's big tank in the current check
    private static volatile long jWearAt = -1;
    private static int jFlagT;
    private static volatile boolean jArmourRead;
    /** Runs at the end of every server tick while set (a trigger held on the server itself, free of client lag). */
    private static volatile java.util.function.Consumer<net.minecraft.server.MinecraftServer> serverHold;
    private static boolean serverHoldRegistered;
    private static void holdOnServer(java.util.function.Consumer<net.minecraft.server.MinecraftServer> c) {
        if (!serverHoldRegistered) {
            serverHoldRegistered = true;
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(sv -> { var h = serverHold; if (h != null) h.accept(sv); });
        }
        serverHold = c;
    }
    private static net.minecraft.world.entity.Entity bCam;   // a still camera (invisible armour stand) for the firing picture
    private static final java.util.List<net.minecraft.world.entity.Mob> bCrew = new java.util.ArrayList<>();
    private static float bHp0, bPHp0, bMaxTilt;
    private static double bX0, bMinY;
    private static long bG0, bHeld = -1, bLast;
    private static boolean bShot, bFlag;
    private static String bNote = "";
    private static final java.util.List<Long> bTimes = new java.util.ArrayList<>();

    private static ethan.warmachines.entity.BigTank bigAt(ServerPlayer np, double x, double y, double z, boolean ride) {
        // test hygiene: no big tank from an earlier check may stand in the next one's way or its pictures (each one is logged)
        for (var old : np.level().getEntitiesOfClass(ethan.warmachines.entity.BigTank.class, new net.minecraft.world.phys.AABB(x - 150, y - 80, z - 150, x + 150, y + 80, z + 150), e -> true)) {
            log("dbg removed a big tank left from an earlier check at " + String.format("%.1f %.1f %.1f", old.getX() - va.getX(), old.getY() - va.getY(), old.getZ() - va.getZ())
                    + " (riders " + old.getPassengers().size() + ", tv " + (old == tv) + ")");
            old.ejectPassengers();
            old.discard();
        }
        var t = ethan.warmachines.ModEntities.BIG_TANK.create(np.level(), EntitySpawnReason.COMMAND);
        t.snapTo(x, y, z, -90f, 0f);   // facing +x (east): its right side faces +z
        np.level().addFreshEntity(t);
        if (ride) { np.teleportTo(x, y, z); np.startRiding(t); }
        bv = t;
        tv = t;
        return t;
    }

    /** A still husk (stands in for the phase 5 soldiers): no AI, silent, never despawns. */
    private static net.minecraft.world.entity.Mob crewman(net.minecraft.server.level.ServerLevel l, double x, double y, double z) {
        var h = net.minecraft.world.entity.EntityTypes.HUSK.create(l, EntitySpawnReason.COMMAND);
        h.snapTo(x, y, z, -90f, 0f);
        h.setNoAi(true); h.setSilent(true); h.setPersistenceRequired();
        l.addFreshEntity(h);
        bCrew.add(h);
        return h;
    }

    private static void clearCrew() { for (var m : bCrew) { m.stopRiding(); m.discard(); } bCrew.clear(); }

    private void bNext(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        hideHud(mc, false);
        bStage++; bT = 0;
    }

    private static ethan.warmachines.entity.BigTank clientBig(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof ethan.warmachines.entity.BigTank b ? b : null;
    }

    private void bigTankTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        bT++;
        switch (bStage) {
            case 0 -> {   // T-B1a: right-click boards the first free seat, the player becomes seat 0 and the driver; T-B1b: drive 30 blocks
                if (bT == 1) server.execute(() -> {
                    var np = gp(mc);
                    dropVehicle(np);
                    clearCrew();
                    // the saved world can leave the player in doom (extra hearts, green sparkles round him in every picture): off for these checks
                    if (ethan.warmachines.Doom.isDoom(np)) { ethan.warmachines.Doom.deactivate(np, false); log("dbg the player was in doom: turned off for the big tank checks"); }
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    np.setPermanentlyInvulnerable(true);
                    np.getInventory().clearContent();
                    lane(np.level(), 0);
                    var t = bigAt(np, va.getX() - 1.5, va.getY(), va.getZ() + 0.5, false);
                    // two crew already aboard (they take seats 1 and 2), then the player walks up and right-clicks
                    for (int i = 0; i < 2; i++) crewman(np.level(), t.getX(), t.getY(), t.getZ()).startRiding(t);
                    np.teleportTo(va.getX() - 1.5, va.getY(), va.getZ() + 5.5);
                });
                if (bT == 4) server.execute(() -> {
                    var np = gp(mc);
                    var r = np.interactOn(bv, InteractionHand.MAIN_HAND, Vec3.ZERO);
                    // war phase 8C (SPEC-04B): the right-click from outside puts him inside, walking; he then takes the driver's seat
                    boolean walkedIn = ethan.warmachines.Inside.serverTank(np) == bv;
                    bv.takeSeat(np, ethan.warmachines.entity.BigTank.DRIVER);
                    log((walkedIn ? "PASS" : "FAIL") + " T-B1a (8C): the right-click from outside put him inside the big tank, walking (" + walkedIn + ")");
                    var ps = bv.getPassengers();
                    int s1 = bCrew.size() > 0 ? bv.seatOf(bCrew.get(0)) : -1, s2 = bCrew.size() > 1 ? bv.seatOf(bCrew.get(1)) : -1;
                    boolean ok = ps.size() == 3 && ps.contains(np) && bv.seatOf(np) == 0 && bv.getControllingPassenger() == np && s1 >= 1 && s2 >= 1 && s1 != s2;
                    log((ok ? "PASS" : "FAIL") + " T-B1a: in the big tank (" + r + "), he sits down at the controls: the player is seat " + bv.seatOf(np) + " and the driver (" + (bv.getControllingPassenger() == np)
                            + "), the 2 crew already aboard sit in seats " + s1 + " and " + s2 + " (" + ps.size() + " aboard)");
                    double hp = bv.hp();
                    log((Math.abs(hp - 3000) < 0.5 && bv.maxClimb() == 9 ? "PASS" : "FAIL") + " T-B1 numbers: HP " + String.format("%.0f", hp) + " of " + String.format("%.0f", ethan.warmachines.entity.BigTank.MAX_HP)
                            + " (health " + bv.getHealth() + " x" + ethan.warmachines.entity.BigTank.HP_SCALE + "), climbs " + bv.maxClimb() + ", box " + bv.getBbWidth() + " x " + bv.getBbHeight());
                });
                if (bT == 10) {
                    var cb = clientBig(mc);
                    if (cb == null) { log("FAIL T-B1b: the client does not see the player in the big tank"); bNext(mc); return; }
                    bX0 = cb.getX();
                    mc.player.setYRot(-90f); mc.player.setXRot(10f);
                    mc.options.keyUp.setDown(true);
                }
                if (bT > 10) {
                    var cb = clientBig(mc);
                    int t = bT - 10;
                    double run = cb == null ? 0 : cb.getX() - bX0;
                    if (t % 20 == 0) log("dbg T-B1b t=" + t + " run=" + String.format("%.2f", run));
                    if (run >= 30 || t >= 400) {
                        mc.options.keyUp.setDown(false);
                        log((run >= 30 ? "PASS" : "FAIL") + " T-B1b: the player drove the big tank " + String.format("%.1f", run) + " blocks in " + t + " ticks (" + String.format("%.1f", t / 20.0) + " s; want 30)");
                        bNext(mc);
                    }
                }
            }
            case 1, 2 -> {   // T-B1c: it climbs a 9-block wall; T-B1d: it stops at a 10-block wall
                final int h = bStage == 1 ? 9 : 10;
                final boolean expectTop = h == 9;
                final String name = expectTop ? "T-B1c" : "T-B1d";
                if (bT == 1) {
                    server.execute(() -> {
                        var np = gp(mc);
                        dropVehicle(np);
                        clearCrew();
                        lane(np.level(), h);
                        bigAt(np, va.getX() + 1.5, va.getY(), va.getZ() + 0.5, true);
                    });
                    bTop = -1; bMaxTilt = 0; bShot = false;
                    return;
                }
                if (expectTop && bT == 3) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                if (expectTop && bT >= 8) { mc.player.setYRot(0f); mc.player.setXRot(14f); hideHud(mc, !bShot); }   // looks sideways: a side view of the climb, no HUD
                if (bT < 10) return;
                if (bT == 10) mc.options.keyUp.setDown(true);
                var cb = clientBig(mc);
                int t = bT - 10;
                if (cb == null) { if (t > 60) { log("FAIL " + name + ": not in the big tank"); bNext(mc); } return; }
                bMaxTilt = Math.max(bMaxTilt, cb.tilt);
                if (expectTop && !bShot && cb.tilt >= 25f) { bShot = true; shot(mc, "bigtank_climb.png"); }
                if (bTop < 0 && cb.getY() >= va.getY() + h - 0.05 && cb.getX() > va.getX() + 9 && cb.onGround()) { bTop = t; mc.options.keyUp.setDown(false); }
                if (t % 20 == 0) log("dbg " + name + " t=" + t + " pos=" + String.format("%.2f %.2f", cb.getX() - va.getX(), cb.getY() - va.getY()) + " tilt=" + String.format("%.1f", cb.tilt) + " obstacle=" + cb.lastObstacle);
                if ((expectTop && bTop >= 0 && t >= bTop + 4) || t >= 300) {
                    boolean ok = expectTop ? bTop >= 0 : bTop < 0 && cb.getY() < va.getY() + 1.2;
                    log((ok ? "PASS" : "FAIL") + " " + name + ": the big tank at a " + h + "-block wall: " + (bTop >= 0 ? "on top in " + bTop + " ticks (" + String.format("%.1f", bTop / 20.0) + " s)" : "not on top after 15 s, it stops")
                            + " (want " + (expectTop ? "on top" : "it stops") + "; x " + String.format("%.1f", cb.getX() - va.getX()) + ", height " + String.format("%.2f", cb.getY() - va.getY()) + ", most tilt " + String.format("%.1f", bMaxTilt) + " deg)"
                            + (expectTop ? (bShot ? ", picture bigtank_climb.png" : ", NO climb picture") : ""));
                    bNext(mc);
                }
            }
            case 3 -> {   // T-B2a crater 7 deep and 12 wide in dirt, rider and tank unhurt; firing picture; T-B2b cooldown 36; T-B2c 4-rocket salvos; T-B2d drive out of the crater
                if (bT == 1) {
                    server.execute(() -> {
                        var np = gp(mc);
                        var l = np.level();
                        dropVehicle(np);
                        clearCrew();
                        var DIRT = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
                        for (int x = -10; x <= 64; x++) for (int z = -16; z <= 16; z++) {
                            for (int y = -22; y <= -1; y++) l.setBlock(vb.offset(x, y, z), DIRT, 2);   // deeper than the big crater (14)
                            for (int y = 0; y <= 14; y++) l.setBlock(vb.offset(x, y, z), AIR, 2);
                            if (x % 6 == 0 && z % 6 == 0) l.setBlock(vb.offset(x, 7, z), net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState(), 2);
                        }
                        bigAt(np, vb.getX() + 1.5, vb.getY(), vb.getZ() + 0.5, true);
                        np.setPermanentlyInvulnerable(false);
                        np.setHealth(20f);
                        bShell0 = ethan.warmachines.Shooting.shellsFired;
                        bShots0 = ethan.warmachines.entity.Tank.shots;
                        // a still camera ahead and to the right of the tank, out of the blast's reach, for the firing picture
                        Vec3 cam = new Vec3(vb.getX() + 9.5, vb.getY() + 6.0, vb.getZ() + 17.5), to = new Vec3(vb.getX() + 6.0, vb.getY() + 4.2, vb.getZ() + 0.5).subtract(cam);
                        var st = net.minecraft.world.entity.EntityTypes.ARMOR_STAND.create(l, EntitySpawnReason.COMMAND);
                        float camYaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90);
                        st.snapTo(cam.x, cam.y, cam.z, camYaw, (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
                        st.setYHeadRot(camYaw); st.setYBodyRot(camYaw);   // a living camera looks where its head points
                        st.setInvisible(true); st.setNoGravity(true);
                        l.addFreshEntity(st);
                        bCam = st;
                    });
                    bShot = false; bShotAt = -1;
                    return;
                }
                // the timed shots (T-B2b, T-B2c) go behind the tank and 15 degrees up, away from the dirt, so the drive-out check
                // (T-B2d) meets only the first crater
                Vec3 aimAt = new Vec3(vb.getX() + 31.5, vb.getY(), vb.getZ() + 0.5), far = new Vec3(vb.getX() - 80, vb.getY() + 4.88 + 81.5 * Math.tan(Math.toRadians(15)), vb.getZ() + 0.5);
                if (bT >= 8 && bT <= 44) { aim(mc, aimAt); hideHud(mc, true); }
                if (bT == 8 && bCam != null) { var ce = mc.level.getEntity(bCam.getId()); if (ce != null) mc.setCameraEntity(ce); }
                if (bT == 28) server.execute(() -> {   // the still camera moves up and over the crater for the crater picture
                    if (bCam == null) return;
                    Vec3 cam = new Vec3(vb.getX() + 22.5, vb.getY() + 15.0, vb.getZ() + 21.5), to = new Vec3(vb.getX() + 31.0, vb.getY() - 6.0, vb.getZ() + 0.5).subtract(cam);
                    float camYaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90);
                    bCam.snapTo(cam.x, cam.y, cam.z, camYaw, (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
                    bCam.setYHeadRot(camYaw); bCam.setYBodyRot(camYaw);
                });
                if (bT == 40) shot(mc, "bigtank_crater.png");
                if (bT == 43) { mc.setCameraEntity(mc.player); server.execute(() -> { if (bCam != null) { bCam.discard(); bCam = null; } }); }
                if (bT == 9) server.execute(() -> { bHp0 = bv.getHealth(); bPHp0 = gp(mc).getHealth(); });
                if (bT == 12) mc.options.keyUse.setDown(true);
                if (bT == 14) mc.options.keyUse.setDown(false);
                var cb = clientBig(mc);
                if (bShotAt < 0 && cb != null && cb.recoil > 0.5f) bShotAt = bT;
                if (bShotAt > 0 && bT == bShotAt + 1 && bT < 28) { shot(mc, "bigtank_firing.png"); bShot = true; }
                if (bT == 45) {
                    mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                    hideHud(mc, false);
                    server.execute(() -> {
                        var np = gp(mc);
                        var l = np.level();
                        Vec3 imp = ethan.warmachines.Shooting.lastShellImpact;
                        int[][] d = new int[75][33];
                        bDepth = 0; bFarRim = 0;
                        for (int x = -10; x <= 64; x++) for (int z = -16; z <= 16; z++) {
                            int k = 0;
                            while (k < 22 && l.getBlockState(vb.offset(x, -1 - k, z)).isAir()) k++;
                            d[x + 10][z + 16] = k;
                            if (k > bDepth) bDepth = k;
                            if (k > 0 && Math.abs(z) <= 3 && x > bFarRim) bFarRim = x;
                        }
                        int ix = imp == null ? 31 : (int) Math.floor(imp.x) - vb.getX(), iz = imp == null ? 0 : (int) Math.floor(imp.z) - vb.getZ();
                        ix = Math.max(-10, Math.min(64, ix)); iz = Math.max(-16, Math.min(16, iz));
                        int x0 = ix, x1 = ix, z0 = iz, z1 = iz;
                        while (x0 > -10 && d[x0 - 1 + 10][iz + 16] > 0) x0--;
                        while (x1 < 64 && d[x1 + 1 + 10][iz + 16] > 0) x1++;
                        while (z0 > -16 && d[ix + 10][z0 - 1 + 16] > 0) z0--;
                        while (z1 < 16 && d[ix + 10][z1 + 1 + 16] > 0) z1++;
                        bWidth = Math.max(d[ix + 10][iz + 16] > 0 ? x1 - x0 + 1 : 0, d[ix + 10][iz + 16] > 0 ? z1 - z0 + 1 : 0);
                        float hp = bv.getHealth(), php = np.getHealth();
                        int shells = ethan.warmachines.Shooting.shellsFired - bShell0;
                        boolean ok = shells == 1 && bDepth >= 7 && bWidth >= 12 && hp == bHp0 && php >= bPHp0 && np.getVehicle() == bv;   // health may only go up (regeneration)
                        log((ok ? "PASS" : "FAIL") + " T-B2a: one big-tank shell 30 blocks ahead dug a crater " + bDepth + " deep and " + bWidth + " wide in dirt (x " + x0 + ".." + x1 + ", z " + z0 + ".." + z1
                                + "; want 7+ deep, 12+ wide), far rim x+" + bFarRim + "; tank health " + bHp0 + " -> " + hp + ", rider " + bPHp0 + " -> " + php + " (want no loss), impact "
                                + (imp == null ? "none" : String.format("x+%.1f y%+.1f", imp.x - vb.getX(), imp.y - vb.getY())) + ", shells " + shells
                                + ", " + ethan.warmachines.entity.Tank.lastSettled + " blocks settled (pockets under the rim caved in, walls slumped to steps of 3), settling took "
                                + String.format("%.2f", ethan.warmachines.PerfStats.SERVER.maxMs("bigtank-crater")) + " ms");
                        np.setPermanentlyInvulnerable(true);
                    });
                    log((bShot ? "PASS" : "FAIL") + " T-B2 picture: bigtank_firing.png taken from a still camera beside the tank one tick after the client saw the barrel recoil (muzzle flash on); bigtank_crater.png from above the crater");
                }
                // T-B2b: hold the use key 80 server ticks at a far point: 3 shots exactly 36 apart
                if (bT >= 50 && bT <= 400 && bHeld != -2) aim(mc, far);
                // The trigger is held on the server every server tick (the use key and F themselves are proven by T-B2a and the
                // quick runs; a key held on a busy client reaches the server a few ticks late and stretches the gaps).
                if (bT == 50) {
                    bTimes.clear(); bLast = ethan.warmachines.entity.Tank.lastShotAt; bShots0 = ethan.warmachines.entity.Tank.shots; bG0 = server.overworld().getGameTime(); bHeld = -1;
                    final long g0 = bG0; final ethan.warmachines.entity.BigTank tank = bv; final Vec3 farF = far;
                    holdOnServer(sv -> { var d = tank.getFirstPassenger(); if (sv.overworld().getGameTime() - g0 < 80 && d instanceof net.minecraft.world.entity.LivingEntity le) tank.fireCannonAt(le, farF); });
                }
                if (bT > 50 && bHeld != -2 && bStage == 3 && bFlag == false) {
                    long gt = server.overworld().getGameTime() - bG0;
                    if (ethan.warmachines.entity.Tank.lastShotAt != bLast) { bLast = ethan.warmachines.entity.Tank.lastShotAt; bTimes.add(bLast); }
                    if (bHeld < 0 && gt >= 80) { serverHold = null; bHeld = gt; }
                    if (gt >= 95 || bT > 300) {
                        int shots = ethan.warmachines.entity.Tank.shots - bShots0;
                        StringBuilder gaps = new StringBuilder();
                        boolean gapsOk = bTimes.size() >= 2;
                        for (int i = 1; i < bTimes.size(); i++) { long g = bTimes.get(i) - bTimes.get(i - 1); gaps.append(i > 1 ? "," : "").append(g); if (g != 36) gapsOk = false; }
                        log((shots == 3 && gapsOk ? "PASS" : "FAIL") + " T-B2b: the trigger held 80 server ticks (on the server) fired " + shots + " shells (want 3), " + gaps + " ticks apart (want 36)");
                        bFlag = true;
                        bTimes.clear(); bLast = ethan.warmachines.entity.Tank.lastSalvoAt; bSalvo0 = ethan.warmachines.entity.Tank.salvos; bLaunch0 = ethan.warmachines.Projectiles.launched;
                        bG0 = server.overworld().getGameTime(); bHeld = -1;
                        final long g1 = bG0; final ethan.warmachines.entity.BigTank tank = bv; final Vec3 farF = far;
                        holdOnServer(sv -> { var d = tank.getFirstPassenger(); if (sv.overworld().getGameTime() - g1 < 70 && d instanceof net.minecraft.world.entity.LivingEntity le) tank.fireRocketsAt(le, farF); });
                    }
                    return;
                }
                // T-B2c: hold F 70 server ticks: 2 salvos of 4 rockets, 60 apart
                if (bFlag && bHeld != -2) {
                    long gt = server.overworld().getGameTime() - bG0;
                    if (ethan.warmachines.entity.Tank.lastSalvoAt != bLast) { bLast = ethan.warmachines.entity.Tank.lastSalvoAt; bTimes.add(bLast); }
                    if (bHeld < 0 && gt >= 70) { serverHold = null; bHeld = gt; }
                    if (gt >= 90 || bT > 500) {
                        int salvos = ethan.warmachines.entity.Tank.salvos - bSalvo0, rockets = ethan.warmachines.Projectiles.launched - bLaunch0;
                        long gap = bTimes.size() >= 2 ? bTimes.get(1) - bTimes.get(0) : -1;
                        boolean ok = salvos == 2 && rockets == 8 && gap == 60;
                        log((ok ? "PASS" : "FAIL") + " T-B2c: the F trigger held 70 server ticks (on the server) fired " + salvos + " salvos, " + rockets + " rockets (want 2 salvos of 4 = 8), " + gap + " ticks between salvos (want 60)");
                        bHeld = -2; bFlag = false;
                        bX0 = bT; bMinY = 1e9; bTop = -1;
                        mc.player.setYRot(-90f); mc.player.setXRot(10f);
                        mc.options.keyUp.setDown(true);
                    }
                    return;
                }
                // T-B2d: drive into the first crater and out of the far side
                if (bHeld == -2) {
                    int t = bT - (int) bX0;
                    if (cb != null) {
                        bMinY = Math.min(bMinY, cb.getY());
                        if (t % 20 == 0) {
                            // the wall ahead: solid blocks upward from the tank's floor, columns 0..6 past its front edge, on its left, middle, right
                            StringBuilder prof = new StringBuilder();
                            int fy = net.minecraft.util.Mth.floor(cb.getY() + 0.02);
                            for (int dz : new int[]{-2, 0, 2}) {
                                prof.append(" z").append(dz).append(':');
                                for (int dx = 0; dx <= 6; dx++) {
                                    int h = 0;
                                    while (h < 15 && !mc.level.getBlockState(BlockPos.containing(cb.getX() + 3 + dx, fy + h, cb.getZ() + dz)).isAir()) h++;
                                    prof.append(h).append(dx < 6 ? "," : "");
                                }
                            }
                            log("dbg T-B2d t=" + t + " pos=" + String.format("%.2f %.2f", cb.getX() - vb.getX(), cb.getY() - vb.getY()) + " tilt=" + String.format("%.1f", cb.tilt) + " obstacle=" + cb.lastObstacle + " blocked=" + cb.climbBlocked + prof);
                        }
                        if (bTop < 0 && cb.getX() - 3 > vb.getX() + bFarRim + 0.5 && cb.getY() >= vb.getY() - 0.05 && cb.onGround()) bTop = t;
                    }
                    if (bTop >= 0 || t >= 600) {
                        double deep = vb.getY() - bMinY;
                        boolean ok = bTop >= 0 && deep >= 3;
                        log((ok ? "PASS" : "FAIL") + " T-B2d: the big tank drove down into its own crater (" + String.format("%.1f", deep) + " blocks below the ground) and out past the far rim "
                                + (bTop >= 0 ? "in " + bTop + " ticks (" + String.format("%.1f", bTop / 20.0) + " s)" : "NOT within 30 s"));
                        bHeld = -1;
                        bNext(mc);
                    }
                }
            }
            case 4 -> {   // T-B3: bullet-proof; arrows and blows do nothing; a power-4 blast hurts the tank, not the rider
                if (bT == 1) server.execute(() -> {
                    var np = gp(mc);
                    dropVehicle(np);
                    clearCrew();
                    lane(np.level(), 0);
                    bigAt(np, va.getX() + 10.5, va.getY(), va.getZ() + 0.5, true);
                    np.setPermanentlyInvulnerable(false);
                    np.setHealth(20f);
                });
                if (bT == 8) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    var shooter = crewman(l, va.getX() + 11.5, va.getY(), va.getZ() - 16.5);
                    var ak = ethan.warmachines.ModItems.AK;
                    float h0 = bv.getHealth(), p0 = np.getHealth();
                    int stopped0 = ethan.warmachines.entity.BigTank.bulletsStopped, sparks0 = ethan.warmachines.entity.BigTank.sparks, shielded0 = ethan.warmachines.WarMachines.shieldedInBigTank;
                    Vec3 win = bv.meshToWorld(new Vec3(-ethan.warmachines.entity.BigTank.GLASS_X, 5.2, -1.0));   // the left glass wall (8C)
                    int hits = 0;
                    Vec3 eye = shooter.getEyePosition();
                    for (int i = 0; i < 500; i++) {
                        Vec3 dd = win.subtract(eye).normalize();
                        if (ethan.warmachines.Shooting.shoot(shooter, eye, dd, ak.range, 0f, ak.damage, ak.blastPower, ak.sound, ak.pitch, 0.3f, 0) != null) hits++;
                    }
                    int stopped = ethan.warmachines.entity.BigTank.bulletsStopped - stopped0, sparks = ethan.warmachines.entity.BigTank.sparks - sparks0;
                    Vec3 sp = ethan.warmachines.entity.BigTank.lastSpark;
                    double off = sp == null ? -1 : sp.distanceTo(win);
                    boolean ok = hits == 500 && stopped == 500 && bv.getHealth() == h0 && np.getHealth() == p0 && sparks == 500 && off >= 0 && off < 1.2;
                    log((ok ? "PASS" : "FAIL") + " T-B3a: 500 AK bullets at the side window: " + hits + " hit, " + stopped + " stopped by the armour, tank health " + h0 + " -> " + bv.getHealth()
                            + ", rider " + p0 + " -> " + np.getHealth() + " (want no change), " + sparks + " sparks, the last " + String.format("%.2f", off) + " from the window centre");
                    // arrows, thrown things and blows from outside
                    var arrow = net.minecraft.world.entity.EntityTypes.ARROW.create(l, EntitySpawnReason.COMMAND);
                    arrow.snapTo(win.x, win.y, win.z - 0.3, 0f, 0f);
                    float a0 = bv.getHealth();
                    boolean t1 = bv.hurtServer(l, l.damageSources().arrow(arrow, shooter), 9f);
                    boolean t2 = bv.hurtServer(l, l.damageSources().thrown(arrow, shooter), 9f);
                    boolean r1 = np.hurtServer(l, l.damageSources().arrow(arrow, shooter), 9f);
                    boolean r2 = np.hurtServer(l, l.damageSources().mobAttack(shooter), 6f);
                    boolean ok2 = !t1 && !t2 && !r1 && !r2 && bv.getHealth() == a0 && np.getHealth() == p0;
                    log((ok2 ? "PASS" : "FAIL") + " T-B3b: an arrow and a thrown hit do nothing to the tank (" + a0 + " -> " + bv.getHealth() + "), an arrow and a zombie's blow do nothing to the rider ("
                            + p0 + " -> " + np.getHealth() + "), " + (ethan.warmachines.WarMachines.shieldedInBigTank - shielded0) + " hits kept off the rider");
                    // a power-4 blast one block off the tank's left side
                    bv.setInvulnerableTime(0);
                    float b0 = bv.getHealth();
                    l.explode(null, bv.getX() + 0.5, bv.getY() + 1.0, bv.getZ() - 7.5, 4f, net.minecraft.world.level.Level.ExplosionInteraction.NONE);   // 0.5 off the 8C hull's left side
                    float b1 = bv.getHealth();
                    boolean ok3 = b1 < b0 && b1 > 0 && np.getHealth() == p0 && np.getVehicle() == bv;
                    log((ok3 ? "PASS" : "FAIL") + " T-B3c: a power-4 blast beside it took " + String.format("%.2f", (b0 - b1) * ethan.warmachines.entity.BigTank.HP_SCALE) + " HP from the tank (x0.25; " + b0 + " -> " + b1
                            + " health), the rider " + p0 + " -> " + np.getHealth() + " (want no damage), still aboard " + (np.getVehicle() == bv));
                    shooter.discard();
                    bCrew.remove(shooter);
                    np.setPermanentlyInvulnerable(true);
                });
                if (bT == 12) bNext(mc);
            }
            case 5 -> {   // T-B4: the player and 4 crew stay seated 600 ticks; first-person pictures from the driver's seat
                if (bT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    dropVehicle(np);
                    clearCrew();
                    lane(l, 0);
                    // something to look at through the windscreen: a log wall with red targets 20 ahead
                    for (int z = -5; z <= 5; z++) for (int y = 0; y <= 3; y++)
                        l.setBlock(va.offset(26, y, z), (z + y) % 3 == 0 ? net.minecraft.world.level.block.Blocks.RED_SANDSTONE.defaultBlockState() : net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState(), 2);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 5200");
                    var t = bigAt(np, va.getX() + 1.5, va.getY(), va.getZ() + 0.5, true);
                    int took = 0;
                    for (int i = 0; i < 4; i++) if (crewman(l, t.getX(), t.getY(), t.getZ()).startRiding(t)) took++;
                    boolean refused = false;   // 8C: 12 seats, so no refusal to check
                    java.util.Set<Integer> seats = new java.util.TreeSet<>();
                    for (var p : t.getPassengers()) seats.add(t.seatOf(p));
                    bNote = "took " + took + " of 4 crew, a 6th refused=" + refused + ", seats " + seats;
                    bMinRiders = t.getPassengers().size();
                    bG0 = l.getGameTime();
                    ethan.warmachines.PerfStats.SERVER.flush();
                });
                if (bT == 2) ethan.warmachines.PerfStats.CLIENT.flush();
                if (bT % 20 == 0) server.execute(() -> { if (bv != null) bMinRiders = Math.min(bMinRiders, bv.getPassengers().size()); });
                // pictures from the driver's seat (first person, no HUD): ahead through the windscreen, the console, the cabin behind, out of the left window
                String[] names = {"bigtank_driver.png", "bigtank_console.png", "bigtank_cabin.png", "bigtank_window.png"};
                float[][] look = {{-90f, 6f}, {-75f, 40f}, {90f, 22f}, {-178f, 8f}};
                int k = (bT - 20) / 40, r = (bT - 20) % 40;
                if (bT >= 20 && k < names.length) {
                    hideHud(mc, true);
                    mc.player.setYRot(look[k][0]); mc.player.setXRot(look[k][1]);
                    if (r == 34) shot(mc, names[k]);
                } else if (bT >= 20) {
                    hideHud(mc, false);
                    mc.player.setYRot(-90f); mc.player.setXRot(0f);   // the turret back to the front for the outside pictures
                }
                long gt = server.overworld().getGameTime() - bG0;
                if (bT > 200 && (gt >= 600 || bT > 1200)) {
                    final long g = gt;
                    server.execute(() -> {
                        int now = bv.getPassengers().size();
                        bMinRiders = Math.min(bMinRiders, now);
                        boolean allIn = bMinRiders == 5 && now == 5 && bv.getControllingPassenger() == gp(mc);
                        log((allIn && bNote.contains("took 4 of 4") && bNote.contains("seats [0, ") && !bNote.contains("-1") ? "PASS" : "FAIL") + " T-B4: the player and 4 crew stayed seated " + g
                                + " server ticks (fewest aboard " + bMinRiders + ", want 5 all the time; " + bNote + ")");
                    });
                    log("PASS T-B5a: pictures from the driver's seat taken (bigtank_driver, bigtank_console, bigtank_cabin, bigtank_window): the builder looks at each one");
                    bNext(mc);
                }
            }
            case 6 -> {   // T-B5: outside pictures with the crew aboard (the builder reads every one)
                if (bT == 1) server.execute(() -> {
                    var np = gp(mc);
                    np.stopRiding();
                    np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    np.getAbilities().flying = true; np.onUpdateAbilities();
                });
                if (bT < 4 || bv == null) return;
                Vec3 T0 = bv.position();
                String[] names = {"bigtank_front34.png", "bigtank_side.png", "bigtank_top.png", "bigtank_rear34.png", "bigtank_glass.png", "bigtank_treads.png", "bigtank_front.png"};
                // the 8C hull is 28 long (x here) and 14 wide (z): the cameras stand well clear of it
                Vec3[] eye = {T0.add(30, 10, 20), T0.add(0, 6, 30), T0.add(0.05, 45, 0), T0.add(-30, 11, -20), T0.add(-8.3, 5.6, 10.6), T0.add(6, 1.8, 11), T0.add(36, 5, 4)};
                Vec3[] look = {T0.add(0, 4, 0), T0.add(-0.5, 4, 0), T0, T0.add(0, 4, 0), T0.add(-8.3, 4.4, 5.5), T0.add(6, 1.0, 6.5), T0.add(0, 4, 0)};
                int k = (bT - 4) / 40, r = (bT - 4) % 40;
                if (k < names.length) {
                    final int kk = k;
                    mc.player.getAbilities().flying = true;
                    if (r == 0) server.execute(() -> gp(mc).teleportTo(eye[kk].x, eye[kk].y - 1.62, eye[kk].z));
                    if (r >= 2 && r < 38) { aim(mc, look[k]); hideHud(mc, true); }
                    if (r == 34) shot(mc, names[k]);
                    if (r == 38) hideHud(mc, false);
                    return;
                }
                log("PASS T-B5b: outside pictures taken (bigtank_front34, bigtank_side, bigtank_top, bigtank_rear34, bigtank_glass, bigtank_treads, bigtank_front): the builder looks at each one");
                bNext(mc);
            }
            case 7 -> {   // R33: the big tank's cost
                if (bT == 1) server.execute(() -> {
                    var S = ethan.warmachines.PerfStats.SERVER;
                    double a = S.avgMs("bigtank"), m = S.maxMs("bigtank");
                    log("perf bigtank (server tick): avg " + String.format("%.3f", a) + " ms, max " + String.format("%.3f", m) + " ms");
                    log((a >= 0 && a < 1.0 && m < 4.0 ? "PASS" : "FAIL") + " T-B perf server (R33): the big tank costs the server under 1 ms a tick on average and under 4 ms at worst (" + String.format("%.3f/%.3f", a, m) + " ms)");
                    S.flush();
                });
                if (bT == 3) {
                    var C = ethan.warmachines.PerfStats.CLIENT;
                    double ta = C.avgMs("bigtank"), tm = C.maxMs("bigtank"), ra = C.avgMs("bigtank-render"), rm = C.maxMs("bigtank-render");
                    log("perf bigtank (client): tick avg " + String.format("%.3f", ta) + " max " + String.format("%.3f", tm) + ", drawing avg " + String.format("%.3f", ra) + " max " + String.format("%.3f", rm)
                            + " ms, " + ethan.warmachines.client.BigTankMesh.triangles() + " triangles");
                    boolean ok = ta >= 0 && ta < 1.0 && tm < 4.0 && ra >= 0 && ra < 1.0 && rm < 4.0;
                    log((ok ? "PASS" : "FAIL") + " T-B perf client (R33): the big tank costs under 1 ms a tick on average and under 4 ms at worst (tick " + String.format("%.3f/%.3f", ta, tm) + ", drawing " + String.format("%.3f/%.3f", ra, rm) + " ms)");
                    C.flush();
                }
                if (bT == 5) bNext(mc);
            }
            case 8 -> {   // T-B6: in the kit, a recipe, Shift+right-click packs the empty tank into the item
                if (bT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    np.getAbilities().flying = false; np.onUpdateAbilities();
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    np.getInventory().clearContent();
                    ethan.warmachines.WarMachines.giveKit(np);
                    int inKit = kitCount(np, ethan.warmachines.ModItems.BIG_TANK);   // phase 14: bag and ender chest
                    boolean recipe = server.getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
                            net.minecraft.resources.Identifier.fromNamespaceAndPath("warmachines", "big_tank"))).isPresent();
                    // Ethan, 16 Oct 2026: "give me everything except the big tank" (the kit lost it; the recipe stays)
                    log((inKit == 0 && recipe ? "PASS" : "FAIL") + " T-B6a: the kit has " + inKit + " big tank (want 0: Ethan wants everything except the big tank), its recipe is loaded (" + recipe + ")");
                    clearCrew();
                    np.getInventory().clearContent();
                    np.teleportTo(bv.getX(), bv.getY(), bv.getZ() + 4.5);
                    np.setShiftKeyDown(true);
                    var res = np.interactOn(bv, InteractionHand.MAIN_HAND, Vec3.ZERO);
                    np.setShiftKeyDown(false);
                    var items = l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bv.getBoundingBox().inflate(4),
                            e -> e.getItem().is(ethan.warmachines.ModItems.BIG_TANK));
                    // phase 8C: the packed tank goes into his inventory (on the ground only if it is full)
                    int inBag = count(np, ethan.warmachines.ModItems.BIG_TANK);
                    boolean packed = bv.isRemoved() && items.size() + inBag == 1;
                    log((packed ? "PASS" : "FAIL") + " T-B6b: Shift+right-click on the empty big tank packed it into the item (" + res + ", tank gone " + bv.isRemoved() + ", items on the ground " + items.size() + ", in his inventory " + inBag + ")");
                    items.forEach(net.minecraft.world.entity.Entity::discard);
                    bv = null; tv = null;
                });
                if (bT == 4) bNext(mc);
            }
            default -> nextStage(mc);
        }
    }

    // ---------- war phase 5: soldiers and sides (SPEC-05 T-S1..T-S6) ----------
    private static int sStage = 0, sT = 0, sPic = 0, sPicR = 0, sShotAt = -1;
    private static BlockPos sa;   // the soldier field: a flat grass strip 165 x 33 blocks
    private static final java.util.List<ethan.warmachines.entity.Soldier> sq = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static net.minecraft.world.entity.Mob sGolem, sVill, sZom, sSeatG1, sSeatG2;
    private static int sSeatT;
    private static long sSeatG0;
    private static ethan.warmachines.entity.BigTank sSeatTank;
    private static final java.util.List<ethan.warmachines.entity.Soldier> sCrew = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static ethan.warmachines.entity.Soldier sMarch;
    private static long sG0;
    private static int sShots0;
    private static float sGolemHp0, sVillHp0;
    private static volatile float sDamage;
    private static volatile double[] sPerf;
    private static volatile long sFirstFull = -1;
    private static volatile Vec3 sLook;
    private static float sSpinA, sSpinPA;
    private static boolean sTaken;
    private static final java.util.List<Object[]> sPics = new java.util.ArrayList<>();

    private static Vec3 sv(double x, double y, double z) { return new Vec3(sa.getX() + 0.5 + x, sa.getY() + y, sa.getZ() + 0.5 + z); }

    /** Removes the soldiers, golems, villagers, zombies, husks and pillagers on the field (test hygiene between scenes). */
    private static void sClear(net.minecraft.server.level.ServerLevel l) {
        var box = new net.minecraft.world.phys.AABB(sa).inflate(170, 40, 60);
        for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, box, e -> e instanceof ethan.warmachines.entity.Soldier
                || e instanceof net.minecraft.world.entity.animal.golem.IronGolem || e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager
                || e instanceof net.minecraft.world.entity.monster.zombie.Zombie || e instanceof net.minecraft.world.entity.monster.illager.AbstractIllager)) e.discard();
        for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box, e -> true)) e.discard();
        sq.clear(); sGolem = null; sVill = null; sZom = null;
    }

    private static void sArena(net.minecraft.server.level.ServerLevel l) {
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        var dirt = net.minecraft.world.level.block.Blocks.COARSE_DIRT.defaultBlockState();
        for (int x = -26; x <= 140; x++) for (int z = -16; z <= 16; z++) {
            l.setBlock(sa.offset(x, -1, z), Math.floorMod(x * 7 + z * 13, 11) == 0 ? dirt : grass, 2);
            for (int y = 0; y <= 9; y++) l.setBlock(sa.offset(x, y, z), AIR, 2);
            if (x % 6 == 0 && z % 6 == 0) l.setBlock(sa.offset(x, 8, z), net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState(), 2);
        }
    }

    private static ethan.warmachines.entity.Soldier sSoldier(net.minecraft.server.level.ServerLevel l, double x, double z,
                                                             ethan.warmachines.entity.Soldier.Kind k, int variant, int face, float yaw) {
        Vec3 p = sv(x, 0, z);
        var s = ethan.warmachines.entity.Soldier.spawn(l, p, k, BlockPos.containing(p), variant);
        s.setup(k, variant, face);
        s.snapTo(p.x, p.y, p.z, yaw, 0f); s.setYHeadRot(yaw); s.setYBodyRot(yaw);
        s.setHoldYaw(yaw);
        s.setMode(ethan.warmachines.entity.Soldier.Mode.HOLD);
        sq.add(s);
        return s;
    }

    private static <T extends net.minecraft.world.entity.Mob> T sMob(net.minecraft.server.level.ServerLevel l, net.minecraft.world.entity.EntityType<T> type, double x, double z, float yaw) {
        T m = type.create(l, EntitySpawnReason.COMMAND);
        Vec3 p = sv(x, 0, z);
        m.snapTo(p.x, p.y, p.z, yaw, 0f); m.setYHeadRot(yaw); m.setYBodyRot(yaw);
        m.setNoAi(true); m.setSilent(true); m.setPersistenceRequired();
        l.addFreshEntity(m);
        return m;
    }

    /** An iron golem made into the spec's city golem: 500 HP, armour 12. */
    private static net.minecraft.world.entity.Mob sBigGolem(net.minecraft.server.level.ServerLevel l, double x, double z) {
        var g = sMob(l, net.minecraft.world.entity.EntityTypes.IRON_GOLEM, x, z, 90f);
        g.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
        g.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(12);
        g.setHealth(500f);
        return g;
    }

    private static ethan.warmachines.entity.Soldier sClient(Minecraft mc, int i) {
        if (i >= sq.size() || mc.level == null) return null;
        return mc.level.getEntity(sq.get(i).getId()) instanceof ethan.warmachines.entity.Soldier s ? s : null;
    }

    /** T-S8: two soldiers seated in a big tank fire out of their own side windows (BigTank.crewFire) and never move. */
    private void seatTest(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        int t = sSeatT++;
        if (t == 1) server.execute(() -> {
            var np = gp(mc);
            var l = np.level();
            sClear(l);
            ethan.warmachines.War.setActive(false);
            Vec3 c = sv(40, 0, 0);
            sSeatTank = bigAt(np, c.x, c.y, c.z, false);   // facing +x: seat 1 looks out to -z, seat 2 to +z
            sCrew.clear();
            for (int i = 0; i < 2; i++) {
                var s0 = sSoldier(l, 40, 0, ethan.warmachines.entity.Soldier.Kind.GUNNER, 0, i, -90f);
                // 8C: the machine-gun seats at the glass, the left front one and the right front one
                boolean on = sSeatTank.takeSeat(s0, i == 0 ? ethan.warmachines.entity.BigTank.MG_FIRST : ethan.warmachines.entity.BigTank.MG_FIRST + 1);
                log("dbg T-S8 soldier " + i + " boarded " + on + " seat " + sSeatTank.getPassengers().indexOf(s0));
                sCrew.add(s0);
            }
            sSeatG1 = sBigGolem(l, 40, -22);
            sSeatG2 = sBigGolem(l, 40, 22);
            np.teleportTo(c.x - 14, c.y + 10, c.z + 0.5);
            for (var s0 : sCrew) { s0.shotCount = 0; }
            ethan.warmachines.War.setActive(true);
            sSeatG0 = l.getGameTime();
        });
        if (t < 5) return;
        long gt = server.overworld().getGameTime() - sSeatG0;
        if (gt >= 300 || t > 1200) {
            ethan.warmachines.War.setActive(false);
            int shots = 0; boolean seated = true;
            StringBuilder b = new StringBuilder();
            for (var s0 : sCrew) {
                shots += s0.shotCount;
                seated &= s0.getVehicle() == sSeatTank;
                b.append(" seat ").append(sSeatTank.getPassengers().indexOf(s0)).append(": ").append(s0.shotCount).append(" shots,");
            }
            float d1 = 500f - sSeatG1.getHealth(), d2 = 500f - sSeatG2.getHealth();
            boolean ok = sCrew.size() == 2 && seated && sCrew.get(0).shotCount > 0 && sCrew.get(1).shotCount > 0 && d1 > 0 && d2 > 0 && sSeatTank.getHealth() >= sSeatTank.getMaxHealth();
            log((ok ? "PASS" : "FAIL") + " T-S8: 2 soldiers seated in a big tank, war for " + gt + " ticks:" + b + " still seated " + seated
                    + "; the golem off the left side lost " + String.format("%.1f", d1) + " HP, the one off the right side " + String.format("%.1f", d2)
                    + " (each soldier fires out of its own window); the tank " + sSeatTank.getHealth() + "/" + sSeatTank.getMaxHealth() + " (want unhurt by its crew)");
            server.execute(() -> {
                sSeatTank.ejectPassengers();
                sSeatTank.discard();
                sClear(gp(mc).level());
            });
            sSeatT = 0;
            sNext(mc);
        }
    }

    private void sNext(Minecraft mc) {
        mc.options.keyUse.setDown(false);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        hideHud(mc, false);
        sStage++; sT = 0;
    }

    private void soldierTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        sT++;
        switch (sStage) {
            case 0 -> {   // T-S1a spawn the 3 kinds with the right guns; /warspawn; T-S3a peace: 600 ticks, no shot at a villager or golem 10 blocks away
                if (sT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    dropVehicle(np);
                    clearCrew();
                    if (ethan.warmachines.Doom.isDoom(np)) ethan.warmachines.Doom.deactivate(np, false);
                    ethan.warmachines.War.setActive(false);
                    sa = va.offset(0, 0, -60);
                    // the jet tests' runway (200 x 15 stone, 25 up) would hang in the soldiers' and the city's pictures as a grey bar
                    if (jR != null) for (int x = -100; x <= 100; x++) for (int z = -7; z <= 7; z++) l.setBlock(jR.offset(x, -1, z), AIR, 2);
                    sArena(l);
                    sClear(l);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 6000");
                    np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    np.getAbilities().flying = true; np.onUpdateAbilities();
                    np.getInventory().clearContent();
                    np.teleportTo(sa.getX() - 8, sa.getY() + 3, sa.getZ() + 12);
                    var S = ethan.warmachines.entity.Soldier.Kind.values();
                    for (int i = 0; i < 3; i++) sSoldier(l, 0, -2 + 2 * i, S[i], ethan.warmachines.entity.Soldier.CAMO, i, -90f).setMode(ethan.warmachines.entity.Soldier.Mode.GUARD);
                    var g = sq.get(0).getMainHandItem().getItem() == ethan.warmachines.ModItems.AK && sq.get(1).getMainHandItem().getItem() == ethan.warmachines.ModItems.MACHINE_GUN
                            && sq.get(2).getMainHandItem().getItem() == ethan.warmachines.ModItems.PISTOL;
                    log((g && sq.get(0).kind() == S[0] && sq.get(1).kind() == S[1] && sq.get(2).kind() == S[2] ? "PASS" : "FAIL") + " T-S1a: the 3 kinds spawn holding the right gun (rifleman "
                            + sq.get(0).getMainHandItem().getItem() + ", gunner " + sq.get(1).getMainHandItem().getItem() + ", officer " + sq.get(2).getMainHandItem().getItem()
                            + "), HP " + sq.get(0).getMaxHealth() + ", armour " + sq.get(0).getArmorValue() + ", side " + ethan.warmachines.Side.of(sq.get(0)));
                    int before = l.getEntitiesOfClass(ethan.warmachines.entity.Soldier.class, new net.minecraft.world.phys.AABB(sa).inflate(170, 40, 60), e -> true).size();
                    np.setYRot(90f);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput().withEntity(np).withPosition(np.position()), "warspawn soldier gunner 2");
                    int after = l.getEntitiesOfClass(ethan.warmachines.entity.Soldier.class, new net.minecraft.world.phys.AABB(sa).inflate(170, 40, 60), e -> true).size();
                    log((after - before == 2 ? "PASS" : "FAIL") + " T-S1b: /warspawn soldier gunner 2 made " + (after - before) + " soldiers (want 2)");
                    for (var e : l.getEntitiesOfClass(ethan.warmachines.entity.Soldier.class, new net.minecraft.world.phys.AABB(sa).inflate(170, 40, 60), e -> !sq.contains(e))) e.discard();
                    sGolem = sBigGolem(l, 10, 0);
                    sVill = sMob(l, net.minecraft.world.entity.EntityTypes.VILLAGER, 10, 4, 90f);
                    sGolemHp0 = sGolem.getHealth(); sVillHp0 = sVill.getHealth();
                    sShots0 = ethan.warmachines.entity.Soldier.totalShots;
                    sG0 = l.getGameTime();
                });
                if (sT > 5) {
                    long gt = server.overworld().getGameTime() - sG0;
                    if (sT > 20 && (gt >= 600 || sT > 1500)) {
                        int shots = ethan.warmachines.entity.Soldier.totalShots - sShots0;
                        boolean ok = shots == 0 && sGolem.getHealth() >= sGolemHp0 && sVill.getHealth() >= sVillHp0 && !ethan.warmachines.War.active();
                        log((ok ? "PASS" : "FAIL") + " T-S3a: peace: " + gt + " ticks with a villager and a golem 10 blocks from 3 soldiers: " + shots + " shots (want 0), golem "
                                + sGolem.getHealth() + "/" + sGolemHp0 + ", villager " + sVill.getHealth() + "/" + sVillHp0);
                        sNext(mc);
                    }
                }
            }
            case 1 -> {   // war: T-S3b they shoot the golem, not the villager; T-S1c fire and reload counts; T-S2b 10 soldiers against a 500 HP armour-12 golem for 60 s
                if (sT == 1) server.execute(() -> {
                    var l = gp(mc).level();
                    var S = ethan.warmachines.entity.Soldier.Kind.values();
                    // 7 more to make the 10: 3 riflemen, 2 gunners, 2 officers in a second row
                    ethan.warmachines.entity.Soldier.Kind[] more = {S[0], S[0], S[0], S[1], S[1], S[2], S[2]};
                    for (int i = 0; i < more.length; i++) sSoldier(l, -3, -6 + 2 * i, more[i], i % 2, i, -90f);
                    for (var s : sq) s.setMode(ethan.warmachines.entity.Soldier.Mode.HOLD);
                    sGolem.setPos(sv(20, 0, 0));
                    sVill.setPos(sv(20, 0, 7));
                    sGolem.setHealth(500f); sGolemHp0 = 500f; sVillHp0 = sVill.getHealth();
                    sDamage = 0; sFirstFull = -1;
                    // the golem is healed back to 500 at the end of every server tick and the damage added up: it stays a target for
                    // the whole minute (so every kind empties a magazine and reloads) and the sum is what a 500 HP golem would take
                    final var gg = sGolem;
                    final long g0 = l.getGameTime();
                    holdOnServer(sv -> {
                        if (gg.isRemoved()) return;
                        float h = gg.getHealth();
                        if (h < 500f) { sDamage += 500f - h; gg.setHealth(500f); }
                        if (sFirstFull < 0 && sDamage >= 500f) sFirstFull = sv.overworld().getGameTime() - g0;
                        // the server's cost book starts again after the war's first second (the first shots of a session load code once)
                        if (sv.overworld().getGameTime() - g0 == 20) ethan.warmachines.PerfStats.SERVER.flush();
                    });
                    gp(mc).teleportTo(sa.getX() + 6.5, sa.getY() + 2, sa.getZ() + 12.5);
                    sShots0 = ethan.warmachines.entity.Soldier.totalShots;
                    ethan.warmachines.entity.Soldier.maxRaysInATick = 0;
                    ethan.warmachines.entity.Soldier.worstNs = 0;
                    ethan.warmachines.entity.Soldier.worstFrom = l.getGameTime() + 20;
                    ethan.warmachines.entity.Soldier.shootNsSum = 0; ethan.warmachines.entity.Soldier.brassNsSum = 0; ethan.warmachines.entity.Soldier.shotsTimed = 0;
                    sPerf = null;
                    ethan.warmachines.PerfStats.SERVER.flush();
                    ethan.warmachines.War.setActive(true);
                    sG0 = l.getGameTime();
                });
                if (sT == 2) ethan.warmachines.PerfStats.CLIENT.flush();
                if (sT >= 4) aim(mc, sv(-1, 1.0, 0));   // the camera on the squad, so the client draws all 10 (drawing cost measured)
                if (sT < 5) return;
                long gt = server.overworld().getGameTime() - sG0;
                if (gt >= 1150 && sPerf == null) {
                    var C = ethan.warmachines.PerfStats.CLIENT;
                    sPerf = new double[]{C.avgMs("soldier"), C.maxMs("soldier"), C.avgMs("soldier-render"), C.maxMs("soldier-render"), 0, 0};
                    server.execute(() -> { var P = ethan.warmachines.PerfStats.SERVER; sPerf[4] = P.avgMs("soldier"); sPerf[5] = P.maxMs("soldier"); });
                }
                if (sT % 200 == 0) log("dbg T-S2b t=" + gt + " damage so far " + String.format("%.1f", sDamage) + " shots " + (ethan.warmachines.entity.Soldier.totalShots - sShots0));
                if (gt >= 1200 || sT > 2600) {
                    final long g = gt;
                    serverHold = null;
                    server.execute(() -> {
                        var s = sq;
                        StringBuilder b = new StringBuilder();
                        boolean all = true;
                        for (int i = 0; i < 3; i++) {
                            var x = s.get(i);
                            b.append(x.kind()).append(" shots ").append(x.shotCount).append(" reloads ").append(x.reloadCount).append("/").append(x.reloadDoneCount).append("; ");
                            all &= x.shotCount > 0 && x.reloadDoneCount >= 1;
                        }
                        log((all ? "PASS" : "FAIL") + " T-S1c: each kind fires and reloads in " + g + " ticks of war: " + b);
                        float lost = sDamage;
                        int shots = ethan.warmachines.entity.Soldier.totalShots - sShots0;
                        log((lost > 0 && sVill.getHealth() >= sVillHp0 ? "PASS" : "FAIL") + " T-S3b: war: the soldiers shot the golem (it took " + String.format("%.1f", lost)
                                + " HP), the villager beside it was left alone (" + sVill.getHealth() + "/" + sVillHp0 + ")");
                        log((lost < 500f ? "PASS" : "FAIL") + " T-S2b: 10 soldiers (4 riflemen, 3 gunners, 3 officers) fired " + shots + " rounds at a 500 HP armour-12 golem for "
                                + g + " ticks (" + String.format("%.0f", g / 20.0) + " s): " + String.format("%.1f", lost) + " damage (" + String.format("%.1f", lost / (g / 20.0))
                                + " HP a second; " + (sFirstFull < 0 ? "a 500 HP golem lives through the minute" : "a 500 HP golem would fall after " + sFirstFull + " ticks (" + String.format("%.1f", sFirstFull / 20.0) + " s)")
                                + "; spec: they kill nothing in 60 s)");
                        log((ethan.warmachines.entity.Soldier.maxRaysInATick <= 1 ? "PASS" : "FAIL") + " T-S perf rays: at most " + ethan.warmachines.entity.Soldier.maxRaysInATick + " ray a tick per soldier (want 1)");
                        double a = sPerf[4], m = sPerf[5];
                        log((a >= 0 && a < 1.0 && m < 4.0 ? "PASS" : "FAIL") + " T-S perf server (R33): 10 soldiers fighting cost the server avg " + String.format("%.3f", a) + " ms a tick, worst " + String.format("%.3f", m)
                                + " ms from the war's 2nd second to its 58th (want under 1 and 4; the soldiers' own work: targets, sight, orders, firing); slowest single soldier "
                                + String.format("%.3f", ethan.warmachines.entity.Soldier.worstNs / 1e6) + " ms (" + ethan.warmachines.entity.Soldier.worstWhat + "); war began at game tick " + sG0
                                + "; a shot costs " + String.format("%.3f", ethan.warmachines.entity.Soldier.shootNsSum / 1e6 / Math.max(1, ethan.warmachines.entity.Soldier.shotsTimed)) + " ms on average, its case "
                                + String.format("%.3f", ethan.warmachines.entity.Soldier.brassNsSum / 1e6 / Math.max(1, ethan.warmachines.entity.Soldier.shotsTimed)) + " ms");
                        ethan.warmachines.War.setActive(false);
                    });
                    double ta = sPerf[0], tm = sPerf[1], ra = sPerf[2], rm = sPerf[3];
                    log((ta >= 0 && ta < 1.0 && tm < 4.0 && ra >= 0 && ra < 1.0 && rm < 4.0 ? "PASS" : "FAIL") + " T-S perf client (R33): 10 soldiers on screen: their ticks avg " + String.format("%.4f", ta) + " max " + String.format("%.3f", tm)
                            + " ms, its pose and draw state avg " + String.format("%.4f", ra) + " max " + String.format("%.3f", rm) + " ms (want under 1 and 4)");
                    sNext(mc);
                }
            }
            case 2 -> {   // T-S2a: a rifleman's rounds kill a zombie in 4..8 hits; T-S4: the player's tank shell spares a soldier at 3 blocks, hurts a zombie
                if (sSeatT > 0) { seatTest(mc); return; }
                if (sT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    sClear(l);
                    var r = sSoldier(l, 0, 0, ethan.warmachines.entity.Soldier.Kind.RIFLEMAN, 0, 0, -90f);
                    var z = sMob(l, net.minecraft.world.entity.EntityTypes.ZOMBIE, 8, 0, 90f);
                    var ak = ethan.warmachines.ModItems.AK;
                    int hits = 0, shots = 0;
                    while (z.isAlive() && shots < 40) {
                        z.setInvulnerableTime(0);
                        float h0 = z.getHealth();
                        Vec3 from = r.getEyePosition();
                        Vec3 d = z.getBoundingBox().getCenter().subtract(from).normalize();
                        ethan.warmachines.Shooting.shoot(r, from, d, ak.range, 0f, ak.damage * ethan.warmachines.ModItems.SOLDIER_DAMAGE, ak.blastPower, ak.sound, ak.pitch, 0.2f, 0);
                        shots++;
                        if (z.getHealth() < h0 || !z.isAlive()) hits++;
                    }
                    log((!z.isAlive() && hits >= 4 && hits <= 8 ? "PASS" : "FAIL") + " T-S2a: a rifleman's rounds (" + (ak.damage * ethan.warmachines.ModItems.SOLDIER_DAMAGE)
                            + " each) killed a 20 HP zombie in " + hits + " hits of " + shots + " shots (want 4..8)");
                    z.discard();
                    // T-S4 at the far end of the field (the blast digs a crater)
                    var sol = sSoldier(l, 120, 3, ethan.warmachines.entity.Soldier.Kind.GUNNER, 0, 1, -90f);
                    var zz = sMob(l, net.minecraft.world.entity.EntityTypes.ZOMBIE, 120, -3, 90f);
                    zz.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
                    zz.setHealth(200f);
                    float sh0 = sol.getHealth(), zh0 = zz.getHealth();
                    np.teleportTo(sa.getX() + 100.5, sa.getY() + 2, sa.getZ() + 0.5);
                    Vec3 from = np.getEyePosition();
                    Vec3 at = sv(120, -0.5, 0);
                    var imp = ethan.warmachines.Shooting.shell(np, from, at.subtract(from).normalize(), 600, 0f, 60f, 12f, 2, 6f, 6.0);
                    log((sol.getHealth() >= sh0 && sol.isAlive() && zz.getHealth() < zh0 ? "PASS" : "FAIL") + " T-S4: the player's tank shell landed "
                            + (imp == null ? "nowhere" : String.format("%.1f blocks from the soldier", imp.distanceTo(sol.position())))
                            + ": the soldier at 3 blocks has " + sol.getHealth() + " of " + sh0 + " HP (want unhurt), the zombie at 3 blocks " + zh0 + " -> " + zz.getHealth() + " (want hurt)");
                    sClear(l);
                    // T-S5: march 120 blocks
                    sMarch = sSoldier(l, -20, 10, ethan.warmachines.entity.Soldier.Kind.RIFLEMAN, 1, 2, -90f);
                    sMarch.advance(sv(100, 0, 10));
                    sG0 = l.getGameTime();
                });
                if (sT < 5) return;
                long gt = server.overworld().getGameTime() - sG0;
                double left = sMarch == null ? 999 : sMarch.position().subtract(sv(100, 0, 10)).horizontalDistance();
                // the player walks along beside the soldier (entities only move near a player); a picture of the march at 20 s
                if (sT % 10 == 0 && sMarch != null) server.execute(() -> gp(mc).teleportTo(sMarch.getX() + 2.5, sMarch.getY() + 1.6, sMarch.getZ() + 7));
                if (sT >= 380 && sT <= 400 && sMarch != null) { hideHud(mc, true); aim(mc, sMarch.position().add(0, 1.0, 0)); if (sT == 400) { shot(mc, "soldier_march.png"); } }
                if (sT == 404) hideHud(mc, false);
                if (sT % 100 == 0) log("dbg T-S5 t=" + gt + " left " + String.format("%.1f", left) + (sMarch == null ? "" : " mode " + sMarch.mode() + " nav done " + sMarch.getNavigation().isDone() + " on ground " + sMarch.onGround()));
                if (left <= 3 || gt >= 1200 || sT > 2600) {
                    log((left <= 3 && gt <= 1200 ? "PASS" : "FAIL") + " T-S5: ADVANCE: a soldier walked 120 blocks over flat ground in " + gt + " ticks (" + String.format("%.1f", gt / 20.0)
                            + " s, want under 60), " + String.format("%.1f", left) + " blocks from the target");
                    sSeatT = 1;
                }
            }
            case 3 -> {   // T-S6: the pictures (the builder reads each one)
                if (sT == 1) { sPics.clear(); sPic = 0; sPicR = 0; sTaken = false; sShotAt = -1; sBuildPics(mc); }
                if (sPic >= sPics.size()) {
                    mc.options.keyUse.setDown(false);
                    StringBuilder b = new StringBuilder();
                    for (var p : sPics) b.append(p[0]).append(' ');
                    log("PASS T-S6: soldier pictures taken (" + b.toString().trim() + "): the builder reads each one");
                    log("dbg soldier render counts: soldiers drawn " + ethan.warmachines.client.SoldierRenderer.extracted + ", guns " + ethan.warmachines.client.SoldierGunLayer.drawn
                            + ", flashes " + ethan.warmachines.client.SoldierGunLayer.flashes + ", gear " + ethan.warmachines.client.CombatGearLayer.drawn
                            + ", first-person guns " + ethan.warmachines.client.GunItemRenderer.firstDrawn + ", third-person guns " + ethan.warmachines.client.GunItemRenderer.thirdDrawn);
                    server.execute(() -> {
                        var np = gp(mc);
                        sClear(np.level());
                        ethan.warmachines.War.setActive(false);
                        np.getInventory().clearContent();
                        np.getAbilities().flying = false; np.onUpdateAbilities();
                        np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    });
                    sNext(mc);
                    return;
                }
                Object[] p = sPics.get(sPic);
                String name = (String) p[0];
                int r = sPicR++;
                int camType = (Integer) p[4];
                int maxWait = (Integer) p[5];
                if (r == 0) {
                    sTaken = false; sShotAt = -1;
                    if (p[1] != null) server.execute((Runnable) p[1]);
                    mc.options.keyUse.setDown(false);
                }
                if (r == 6) {
                    @SuppressWarnings("unchecked") var cam = (java.util.function.Supplier<Vec3[]>) p[2];
                    server.execute(() -> {
                        Vec3[] c = cam.get();
                        var np = gp(mc);
                        np.teleportTo(c[0].x, c[0].y - 1.62, c[0].z);
                        sLook = c[1];
                    });
                }
                if (r >= 8) {
                    mc.player.getAbilities().flying = true;
                    mc.options.setCameraType(camType == 0 ? net.minecraft.client.CameraType.FIRST_PERSON : net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                    if (sLook != null) aim(mc, sLook);
                    // F1 hides the first-person hand and gun too: the player's own first-person pictures keep the HUD
                    hideHud(mc, !name.startsWith("player") || camType != 0);
                    if (Boolean.TRUE.equals(p[6])) mc.options.keyUse.setDown(true);
                }
                boolean ready = r >= 30 && ((java.util.function.BooleanSupplier) p[3]).getAsBoolean();
                if (!sTaken && (ready || r >= maxWait)) {
                    sTaken = true; sShotAt = r;
                    if (!ready) log("dbg picture " + name + " taken at the time limit, its moment never came");
                    shot(mc, name);
                    logNearCamera(mc, name);
                    if (name.endsWith("_a.png")) {
                        var g = sClient(mc, 1);
                        sSpinA = g == null ? -1 : g.spin; sSpinPA = ethan.warmachines.client.GunItemRenderer.spin;
                    }
                }
                if (sTaken && name.endsWith("_a.png") && r == sShotAt + 3) {
                    String nb = name.replace("_a.png", "_b.png");
                    shot(mc, nb);
                    var g = sClient(mc, 1);
                    boolean player = name.startsWith("player");
                    float a = player ? sSpinPA : sSpinA, bb = player ? ethan.warmachines.client.GunItemRenderer.spin : (g == null ? -1 : g.spin);
                    double d = Math.toDegrees(Math.abs(bb - a)) % 360;
                    log(((d > 5 && d < 355) ? "PASS" : "FAIL") + " T-S6 spin: " + name + " and " + nb + " 3 ticks apart: the barrels turned " + String.format("%.0f", Math.toDegrees(bb - a))
                            + " degrees (" + String.format("%.0f", d) + " mod 360; the brass-striped barrel moves, so the two frames differ)");
                }
                if (sTaken && r >= sShotAt + 8) { sPic++; sPicR = 0; }
            }
            default -> nextStage(mc);
        }
    }

    /** The picture list: {name, server setup or null, camera {eye, look}, ready, camera 0 first person / 1 third person front, the most ticks to wait, hold the use key}. */
    private void sBuildPics(Minecraft mc) {
        var R = ethan.warmachines.entity.Soldier.Kind.RIFLEMAN;
        var G = ethan.warmachines.entity.Soldier.Kind.GUNNER;
        var P = ethan.warmachines.entity.Soldier.Kind.PISTOLEER;
        java.util.function.BooleanSupplier now = () -> true;
        // scene A: two squads on parade (peace), camo left, black right, facing +x
        Runnable parade = () -> {
            var l = gp(mc).level();
            sClear(l);
            ethan.warmachines.War.setActive(false);
            gp(mc).getInventory().clearContent();
            ethan.warmachines.entity.Soldier.Kind[] ks = {R, G, P, R, R, G, P, R};
            for (int i = 0; i < 8; i++) sSoldier(l, 0, -5.25 + 1.5 * i, ks[i], i < 4 ? 0 : 1, i % 6, -90f);
        };
        add("soldier_squads.png", parade, () -> new Vec3[]{sv(7.5, 1.9, 0), sv(0, 1.0, 0)}, now, 0, 40, false);
        add("soldier_line20.png", null, () -> new Vec3[]{sv(20, 3, 0), sv(0, 1, 0)}, now, 0, 40, false);
        add("soldier_back.png", null, () -> new Vec3[]{sv(-6.5, 1.9, 0), sv(0, 1.0, 0)}, now, 0, 40, false);
        add("soldier_face.png", null, () -> new Vec3[]{sv(1.3, 1.75, -4.95), sv(0, 1.62, -5.25)}, now, 0, 40, false);
        add("soldier_face_black.png", null, () -> new Vec3[]{sv(1.3, 1.75, 1.05), sv(0, 1.62, 0.75)}, now, 0, 40, false);
        add("soldier_gunner_close.png", null, () -> new Vec3[]{sv(2.3, 1.7, -2.6), sv(0, 1.1, -3.75)}, now, 0, 40, false);
        add("soldier_officer_close.png", null, () -> new Vec3[]{sv(2.3, 1.7, -1.1), sv(0, 1.1, -2.25)}, now, 0, 40, false);
        add("soldier_rifleman_close.png", null, () -> new Vec3[]{sv(2.3, 1.7, 2.4), sv(0, 1.1, 3.75)}, now, 0, 40, false);
        // scene B: the same squads turned to face +z: their left sides
        add("soldier_side.png", () -> { for (var s : sq) s.setHoldYaw(0f); }, () -> new Vec3[]{sv(8, 1.6, 0), sv(0, 1.0, 0)}, now, 0, 40, false);
        add("soldier_side_close.png", null, () -> new Vec3[]{sv(2.6, 1.5, -4.5), sv(0, 1.0, -4.5)}, now, 0, 40, false);
        // scene C: the pilot, and a soldier beside a husk, a pillager and a villager for scale
        add("soldier_vs_mobs.png", () -> {
            var l = gp(mc).level();
            sClear(l);
            sSoldier(l, 0, -3, P, 0, 3, -90f).setup(ethan.warmachines.entity.Soldier.Kind.PILOT, 0, 3);
            sSoldier(l, 0, -1.5, R, 0, 0, -90f);
            sMob(l, net.minecraft.world.entity.EntityTypes.HUSK, 0, 0, -90f);
            sMob(l, net.minecraft.world.entity.EntityTypes.PILLAGER, 0, 1.5, -90f);
            sSoldier(l, 0, 3, G, 1, 4, -90f);
        }, () -> new Vec3[]{sv(6, 1.7, 0), sv(0, 1.0, 0)}, now, 0, 40, false);
        add("soldier_pilot.png", null, () -> new Vec3[]{sv(2.4, 1.7, -2.0), sv(0, 1.1, -3)}, now, 0, 40, false);
        // scene D: war, the three kinds aiming and firing at a golem 30 blocks east (it cannot die)
        add("soldier_ak_right.png", () -> {
            var l = gp(mc).level();
            sClear(l);
            sSoldier(l, 0, -4, R, 0, 1, -90f);
            sSoldier(l, 0, 0, G, 0, 4, -90f);
            sSoldier(l, 0, 4, P, 0, 5, -90f);
            sGolem = sBigGolem(l, 30, 0);
            sGolem.setPermanentlyInvulnerable(true);
            ethan.warmachines.War.setActive(true);
        }, () -> new Vec3[]{sv(0.3, 1.45, -1.4), sv(0.3, 1.3, -4)}, () -> { var s = sClient(mc, 0); return s != null && s.aimT > 0.99f && sPicR > 80; }, 0, 200, false);
        add("soldier_ak_left.png", null, () -> new Vec3[]{sv(0.3, 1.45, -6.6), sv(0.3, 1.3, -4)}, () -> { var s = sClient(mc, 0); return s != null && s.aimT > 0.99f; }, 0, 200, false);
        add("soldier_ak_front.png", null, () -> new Vec3[]{sv(3.2, 1.6, -5.6), sv(0, 1.3, -4)}, () -> { var s = sClient(mc, 0); return s != null && s.aimT > 0.99f; }, 0, 200, false);
        add("soldier_firing_flash.png", null, () -> new Vec3[]{sv(0.6, 1.45, -6.4), sv(0.6, 1.3, -4)}, () -> { var s = sClient(mc, 0); return s != null && s.recoil > 0.7f && s.aimT > 0.99f; }, 0, 300, false);
        add("soldier_mg_front.png", null, () -> new Vec3[]{sv(3.4, 1.5, 1.6), sv(0, 1.2, 0)}, () -> { var s = sClient(mc, 1); return s != null && s.firing() && s.spinSpeed > 1.0f; }, 0, 300, false);
        add("soldier_mg_side.png", null, () -> new Vec3[]{sv(0.3, 1.4, 2.7), sv(0.3, 1.2, 0)}, () -> { var s = sClient(mc, 1); return s != null && s.firing() && s.spinSpeed > 1.0f; }, 0, 300, false);
        add("soldier_mg_spin_a.png", null, () -> new Vec3[]{sv(0.4, 1.3, 1.7), sv(0.6, 1.15, 0)}, () -> { var s = sClient(mc, 1); return s != null && s.firing() && s.spinSpeed >= ethan.warmachines.entity.Soldier.SPIN_FULL; }, 0, 300, false);
        add("soldier_pistol.png", null, () -> new Vec3[]{sv(2.6, 1.6, 5.9), sv(0, 1.3, 4)}, () -> { var s = sClient(mc, 2); return s != null && s.aimT > 0.99f; }, 0, 200, false);
        add("soldier_reload.png", null, () -> new Vec3[]{sv(2.6, 1.6, 5.9), sv(0, 1.0, 4)}, () -> { var s = sClient(mc, 2); return s != null && s.reloadT > 0.99f; }, 0, 400, false);
        add("soldier_mg_reload.png", null, () -> new Vec3[]{sv(3.0, 1.6, 1.6), sv(0, 1.0, 0)}, () -> { var s = sClient(mc, 1); return s != null && s.reloadT > 0.99f; }, 0, 600, false);
        // scene E: the player's own guns (first person while firing, and the third-person hold)
        Runnable[] give = new Runnable[3];
        net.minecraft.world.item.Item[] guns = {ethan.warmachines.ModItems.MACHINE_GUN, ethan.warmachines.ModItems.AK, ethan.warmachines.ModItems.PISTOL};
        for (int i = 0; i < 3; i++) {
            final var it = guns[i];
            give[i] = () -> {
                var np = gp(mc);
                np.getInventory().clearContent();
                np.getInventory().setSelectedSlot(0);
                np.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(it));
                np.getInventory().add(new ItemStack(ethan.warmachines.ModItems.BULLET, 64));
                np.getInventory().add(new ItemStack(ethan.warmachines.ModItems.BULLET, 64));
            };
        }
        java.util.function.Supplier<Vec3[]> fp = () -> new Vec3[]{sv(-12, 1.7, -12), sv(20, 1.0, -12)};
        add("player_mg_fp_a.png", () -> { give[0].run(); ethan.warmachines.War.setActive(false); },
                fp, () -> ethan.warmachines.client.GunItemRenderer.spinSpeed >= ethan.warmachines.entity.Soldier.SPIN_FULL && sPicR > 40, 0, 120, true);
        add("player_ak_fp.png", give[1], fp, () -> sPicR > 45, 0, 120, true);
        add("player_pistol_fp.png", give[2], fp, () -> sPicR > 45, 0, 120, true);
        add("player_ak_idle_fp.png", give[1], fp, () -> sPicR > 40, 0, 120, false);
        add("player_ak_third.png", null, () -> new Vec3[]{sv(-12, 1.7, -12), sv(-6, 1.4, -12)}, () -> sPicR > 40, 1, 120, false);
        add("player_mg_third.png", give[0], () -> new Vec3[]{sv(-12, 1.7, -12), sv(-6, 1.4, -12)}, () -> sPicR > 40, 1, 120, false);
    }

    // ================================================================== PHASE 6: the city's side (war spec 06), T-C1..T-C8
    private static int cStage = 0, cT = 0;
    private static long cG0;
    private static BlockPos ca;   // the city field: a flat grass field 171 x 41 blocks, 6 deep (balls and boulders dig craters)
    private static ethan.warmachines.entity.VillageDefender cDef;
    private static ethan.warmachines.entity.VillageCannon cCannon;
    private static ethan.warmachines.entity.VillageCatapult cCat;
    private static net.minecraft.world.entity.Mob cGolem;
    private static ethan.warmachines.entity.Soldier cSol;
    private static net.minecraft.world.entity.Entity cTank;
    private static final java.util.List<Float> cHits = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<Long> cShotTicks = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<Vec3> cLand = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<net.minecraft.world.entity.Entity> cUnits = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static volatile float cDamage, cHp0;
    private static volatile double cDrift;
    private static final java.util.List<Double> cLandD = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static volatile int cLanded0, cSeen, cLastShot;
    private static volatile boolean cBusy;
    private static volatile double[] cPerf;
    private static volatile String cMsg;

    private static Vec3 cv(double x, double y, double z) { return new Vec3(ca.getX() + 0.5 + x, ca.getY() + y, ca.getZ() + 0.5 + z); }
    private static BlockPos cb(double x, double z) { return BlockPos.containing(cv(x, 0, z)); }

    private static void cField(net.minecraft.server.level.ServerLevel l) {
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        var dirt = net.minecraft.world.level.block.Blocks.COARSE_DIRT.defaultBlockState();
        var soil = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        for (int x = -30; x <= 140; x++) for (int z = -20; z <= 20; z++) {
            for (int y = -6; y <= -2; y++) l.setBlock(ca.offset(x, y, z), y == -6 ? STONE : soil, 2);
            l.setBlock(ca.offset(x, -1, z), Math.floorMod(x * 7 + z * 13, 11) == 0 ? dirt : grass, 2);
            for (int y = 0; y <= 12; y++) l.setBlock(ca.offset(x, y, z), AIR, 2);
            if (x % 6 == 0 && z % 6 == 0) l.setBlock(ca.offset(x, 10, z), net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState(), 2);
        }
    }

    /** Removes everything a city check made on the field. */
    private static void cClear(net.minecraft.server.level.ServerLevel l) {
        var box = new net.minecraft.world.phys.AABB(ca).inflate(175, 60, 70);
        for (var e : l.getEntities((net.minecraft.world.entity.Entity) null, box, e -> e instanceof ethan.warmachines.entity.VillageDefender
                || e instanceof ethan.warmachines.entity.SiegeEngine || e instanceof net.minecraft.world.entity.animal.golem.IronGolem
                || e instanceof ethan.warmachines.entity.Soldier || e instanceof ethan.warmachines.entity.Machine || e instanceof ethan.warmachines.entity.Ordnance
                || e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)) {
            if (e.getVehicle() != null) e.stopRiding();
            if (!(e instanceof net.minecraft.world.entity.player.Player)) e.discard();
        }
        cDef = null; cCannon = null; cCat = null; cGolem = null; cSol = null; cTank = null; cUnits.clear();
        if (tv != null && tv.isRemoved()) tv = null;
        if (jv != null && jv.isRemoved()) jv = null;
    }

    private static net.minecraft.world.entity.Mob cGolemAt(net.minecraft.server.level.ServerLevel l, double x, double z, float yaw) {
        var g = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(l, EntitySpawnReason.COMMAND);
        Vec3 p = cv(x, 0, z);
        g.snapTo(p.x, p.y, p.z, yaw, 0f); g.setYHeadRot(yaw); g.setYBodyRot(yaw);
        g.setPersistenceRequired();
        l.addFreshEntity(g);   // ENTITY_LOAD buffs it (Golems.buff)
        return g;
    }

    private static net.minecraft.world.entity.Entity cTankAt(ServerPlayer np, double x, double z) {
        Vec3 p = cv(x, 0, z);
        var t = ethan.warmachines.ModEntities.TANK.create(np.level(), EntitySpawnReason.COMMAND);
        t.snapTo(p.x, p.y, p.z, 90f, 0f);   // facing west, toward the city
        np.level().addFreshEntity(t);
        return t;
    }

    private static ethan.warmachines.entity.VillageDefender cDefAt(net.minecraft.server.level.ServerLevel l, double x, double z, boolean knight, float yaw) {
        var d = ethan.warmachines.entity.VillageDefender.spawn(l, cv(x, 0, z), knight ? ethan.warmachines.entity.VillageDefender.Rank.KNIGHT : ethan.warmachines.entity.VillageDefender.Rank.SWORDSMAN, cb(x, z), yaw);
        cUnits.add(d);
        return d;
    }

    /** The player watches from the air in creative (the city ignores him), or stands on the field in survival. */
    private static void cWatch(ServerPlayer np, Vec3 at, boolean survival) {
        np.setGameMode(survival ? net.minecraft.world.level.GameType.SURVIVAL : net.minecraft.world.level.GameType.CREATIVE);
        np.getAbilities().flying = !survival; np.onUpdateAbilities();
        np.teleportTo(at.x, at.y, at.z);
    }

    private void cNext(Minecraft mc) {
        serverHold = null;
        mc.options.keyUse.setDown(false);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        hideHud(mc, false);
        cStage++; cT = 0; cMsg = null; cBusy = false;
    }

    private void cityTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        cT++;
        long gt = cT > 2 ? server.overworld().getGameTime() - cG0 : 0;
        switch (cStage) {
            case 0 -> {   // the field; T-C5a the golem buff; T-C1 a swordsman, then a knight, against the player (survival, no armour, 20 HP) in war
                if (cT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    dropVehicle(np);
                    clearCrew();
                    if (ethan.warmachines.Doom.isDoom(np)) ethan.warmachines.Doom.deactivate(np, false);
                    ethan.warmachines.War.setActive(false);
                    ca = va.offset(0, 0, -140);
                    cField(l);
                    cClear(l);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 6000");
                    ethan.warmachines.War.setCity(cb(0, 0), cb(-12, 0));
                    np.getInventory().clearContent();
                    cWatch(np, cv(-8, 4, 10), false);
                    cGolem = cGolemAt(l, 6, -6, 90f);
                    cG0 = l.getGameTime();
                });
                if (cT == 4) server.execute(() -> {
                    var g = cGolem;
                    var A = net.minecraft.world.entity.ai.attributes.Attributes.class;
                    double hp = g.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH), atk = g.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE),
                            arm = g.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR), kb = g.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE),
                            spd = g.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED), fol = g.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
                    boolean tag = g.entityTags().contains(ethan.warmachines.Golems.TAG);
                    // buffed once: a second load must not heal or change it again
                    g.setHealth(300f);
                    boolean again = ethan.warmachines.Golems.buff((net.minecraft.world.entity.animal.golem.IronGolem) g);
                    boolean ok = hp == 500 && atk == 40 && arm == 12 && kb == 1.0 && Math.abs(spd - 0.33) < 1e-6 && fol == 64 && tag && !again && g.getHealth() == 300f;
                    log((ok ? "PASS" : "FAIL") + " T-C5a: a golem added to the world is buffed on load: HP " + hp + ", attack " + atk + ", armour " + arm + ", knockback resistance " + kb
                            + ", speed " + String.format("%.2f", spd) + ", follow range " + fol + ", tag " + ethan.warmachines.Golems.TAG + " " + tag + "; buffed again: " + again + " (want once only)");
                    g.discard();
                    cGolem = null;
                    // T-C1: the player stands at the city centre in survival, no armour, 20 HP; a swordsman 4 blocks away; war
                    var np = gp(mc);
                    np.setPermanentlyInvulnerable(false);
                    cWatch(np, cv(0, 0, 0), true);
                    np.setHealth(20f);
                    np.getFoodData().setFoodLevel(20);
                    cDef = cDefAt(np.level(), 4, 0, false, 90f);
                    cHits.clear();
                    holdOnServer(sv -> {
                        var p = gp(mc);
                        float h = p.getHealth();
                        if (h < 20f && h > 0f) { cHits.add(20f - h); p.setHealth(20f); }
                    });
                    ethan.warmachines.War.setActive(true);
                    cG0 = np.level().getGameTime();
                });
                if (cT >= 6 && cT < 600 && cMsg == null && (cHits.size() >= 3 || gt >= 300)) {
                    final boolean knight = cDef != null && cDef.knight();
                    var hits = new java.util.ArrayList<>(cHits);
                    float max = 0;
                    for (float h : hits) max = Math.max(max, h);
                    int toDie = max > 0 ? (int) Math.ceil(20f / max) : -1;
                    boolean ok = hits.size() >= 2 && (knight ? toDie >= 2 && toDie <= 3 : toDie >= 2 && toDie <= 4);
                    log((ok ? "PASS" : "FAIL") + " T-C1" + (knight ? "b" : "a") + ": in war a " + (knight ? "knight" : "swordsman") + " hit the player (survival, no armour, 20 HP) " + hits.size()
                            + " times in " + gt + " ticks, each blow " + hits + " HP (healed after each): the player dies in " + toDie + " hits (want " + (knight ? "2..3" : "2..4") + ")");
                    if (!knight) {
                        cMsg = "next";
                        server.execute(() -> {
                            cDef.discard();
                            gp(mc).teleportTo(cv(0, 0, 0).x, cv(0, 0, 0).y, cv(0, 0, 0).z);
                            gp(mc).setHealth(20f);
                            cHits.clear();
                            cDef = cDefAt(gp(mc).level(), 4, 0, true, 90f);
                            cG0 = gp(mc).level().getGameTime();
                            cMsg = null;
                        });
                    } else {
                        serverHold = null;
                        server.execute(() -> { ethan.warmachines.War.setActive(false); gp(mc).setHealth(20f); cClear(gp(mc).level()); });
                        cNext(mc);
                    }
                }
                if (cT >= 1500) { log("FAIL T-C1: timed out"); serverHold = null; cNext(mc); }
            }
            case 1 -> {   // T-C2: one swordsman against a tank (no driver) for 10 s of war
                if (cT == 1) server.execute(() -> {
                    var np = gp(mc);
                    cClear(np.level());
                    cWatch(np, cv(4, 5, 10), false);
                    cTank = cTankAt(np, 10, 0);
                    cDef = cDefAt(np.level(), 3, 0, false, -90f);
                    cBusy = false;
                    ethan.warmachines.War.setActive(true);
                    cG0 = np.level().getGameTime();
                });
                if (cT == 3) server.execute(() -> { cHp0 = ((ethan.warmachines.entity.Machine) cTank).getHealth(); ethan.warmachines.entity.VillageDefender.totalBlows = 0; cG0 = gp(mc).level().getGameTime(); });
                if (cT > 5 && (gt >= 200 || cT > 900) && !cBusy) {
                    cBusy = true;
                    server.execute(() -> {
                        float hp = ((ethan.warmachines.entity.Machine) cTank).getHealth(), lost = cHp0 - hp;
                        boolean ok = lost > 0 && lost <= 40;
                        log((ok ? "PASS" : "FAIL") + " T-C2: one swordsman against a tank for " + gt + " ticks of war: " + ethan.warmachines.entity.VillageDefender.totalBlows + " blows, the tank lost "
                                + String.format("%.1f", lost) + " HP (" + cHp0 + " -> " + hp + "; want some, at most 40 in 10 s)");
                        ethan.warmachines.War.setActive(false);
                        cClear(gp(mc).level());
                    });
                    cNext(mc);
                }
            }
            case 2 -> {   // T-C3: a cannon 80 blocks from a still tank, 5 shots; the reload gap
                if (cT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    cClear(l);
                    cWatch(np, cv(40, 12, 16), false);
                    cCannon = ethan.warmachines.entity.VillageCannon.spawn(l, cb(0, 0), -90f);
                    cTank = cTankAt(np, 80, 0);
                    cDamage = 0; cLand.clear(); cLandD.clear(); cShotTicks.clear();
                    cLanded0 = ethan.warmachines.Projectiles.cannonballsLanded;
                    final var c = cCannon; final var t = cTank;
                    final Vec3 home = t.position();
                    cDrift = 0;
                    holdOnServer(sv -> {
                        if (t.isRemoved() || c.isRemoved()) return;
                        var m = (ethan.warmachines.entity.Machine) t;
                        // a still target: blasts push a driverless tank about; put it back each tick (the push is logged)
                        cDrift = Math.max(cDrift, t.position().distanceTo(home));
                        if (t.position().distanceToSqr(home) > 1e-4) { t.setPos(home.x, home.y, home.z); t.setDeltaMovement(Vec3.ZERO); }
                        if (m.getHealth() < m.getMaxHealth()) { cDamage += m.getMaxHealth() - m.getHealth(); m.setHealth(m.getMaxHealth()); }
                        if (c.lastShotTick >= 0 && (cShotTicks.isEmpty() || cShotTicks.get(cShotTicks.size() - 1) != c.lastShotTick)) cShotTicks.add(c.lastShotTick);
                        int landed = ethan.warmachines.Projectiles.cannonballsLanded;
                        if (landed > cLanded0 + cLand.size() && ethan.warmachines.Projectiles.lastCannonballAt != null) {
                            Vec3 at = ethan.warmachines.Projectiles.lastCannonballAt;
                            cLand.add(at);
                            var bb = t.getBoundingBox();
                            cLandD.add(Math.hypot(Math.max(0, Math.max(bb.minX - at.x, at.x - bb.maxX)), Math.max(0, Math.max(bb.minZ - at.z, at.z - bb.maxZ))));
                            log(String.format("dbg %s landed at x%+.1f y%+.1f z%+.1f from the tank (tick %d)", "cCannon", at.x - home.x, at.y - home.y, at.z - home.z, sv.overworld().getGameTime() - cG0));
                        }
                    });
                    ethan.warmachines.War.setActive(true);
                    cG0 = l.getGameTime();
                });
                if (cT > 5 && (cLand.size() >= 5 || gt >= 1000 || cT > 2000) && !cBusy) {
                    cBusy = true;
                    serverHold = null;
                    server.execute(() -> {
                        StringBuilder b = new StringBuilder();
                        int near = 0;
                        for (double d : cLandD) {
                            if (d <= 3) near++;
                            b.append(String.format(" %.1f", d));
                        }
                        long gap = Long.MAX_VALUE;
                        for (int i = 1; i < cShotTicks.size(); i++) gap = Math.min(gap, cShotTicks.get(i) - cShotTicks.get(i - 1));
                        boolean ok = cLand.size() >= 1 && (near > 0 || cDamage > 0) && cShotTicks.size() >= 2 && gap >= ethan.warmachines.entity.VillageCannon.RELOAD;
                        log((ok ? "PASS" : "FAIL") + " T-C3: a cannon 80 blocks from a still tank fired " + cShotTicks.size() + " shots in " + gt + " ticks; " + cLand.size()
                                + " balls landed, distance from the tank's sides:" + b + " blocks (" + near + " within 3); the tank took " + String.format("%.1f", cDamage)
                                + " HP (healed each tick); shortest gap between shots " + (gap == Long.MAX_VALUE ? "-" : gap) + " ticks (want 80+); shots at ticks " + shotList(cShotTicks)
                                + "; blasts pushed the tank up to " + String.format("%.1f", cDrift) + " blocks (put back each tick)");
                        ethan.warmachines.War.setActive(false);
                        cClear(gp(mc).level());
                    });
                    cNext(mc);
                }
            }
            case 3 -> {   // T-C4: a catapult 100 blocks from a still tank, 3 throws; the crater
                if (cT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    cClear(l);
                    cWatch(np, cv(50, 14, 18), false);
                    cCat = ethan.warmachines.entity.VillageCatapult.spawn(l, cb(0, 0), -90f);
                    cTank = cTankAt(np, 100, 0);
                    cDamage = 0; cLand.clear(); cShotTicks.clear();
                    cLanded0 = ethan.warmachines.Projectiles.bouldersLanded;
                    final var c = cCat; final var t = cTank;
                    final Vec3 home = t.position();
                    cDrift = 0;
                    holdOnServer(sv -> {
                        if (t.isRemoved() || c.isRemoved()) return;
                        var m = (ethan.warmachines.entity.Machine) t;
                        // a still target: blasts push a driverless tank about; put it back each tick (the push is logged)
                        cDrift = Math.max(cDrift, t.position().distanceTo(home));
                        if (t.position().distanceToSqr(home) > 1e-4) { t.setPos(home.x, home.y, home.z); t.setDeltaMovement(Vec3.ZERO); }
                        if (m.getHealth() < m.getMaxHealth()) { cDamage += m.getMaxHealth() - m.getHealth(); m.setHealth(m.getMaxHealth()); }
                        if (c.lastShotTick >= 0 && (cShotTicks.isEmpty() || cShotTicks.get(cShotTicks.size() - 1) != c.lastShotTick)) cShotTicks.add(c.lastShotTick);
                        int landed = ethan.warmachines.Projectiles.bouldersLanded;
                        if (landed > cLanded0 + cLand.size() && ethan.warmachines.Projectiles.lastBoulderAt != null) {
                            Vec3 at = ethan.warmachines.Projectiles.lastBoulderAt;
                            cLand.add(at);
                            log(String.format("dbg %s landed at x%+.1f y%+.1f z%+.1f from the tank (tick %d)", "cCat", at.x - home.x, at.y - home.y, at.z - home.z, sv.overworld().getGameTime() - cG0));
                        }
                    });
                    ethan.warmachines.War.setActive(true);
                    cG0 = l.getGameTime();
                });
                if (cT > 5 && (cLand.size() >= 3 || gt >= 900 || cT > 2000) && !cBusy) {
                    cBusy = true;
                    serverHold = null;
                    server.execute(() -> {
                        var l = gp(mc).level();
                        Vec3 tp = cTank.position();
                        StringBuilder b = new StringBuilder();
                        double best = 1e9;
                        int deepest = 0;
                        for (Vec3 p : cLand) {
                            double d = Math.hypot(p.x - tp.x, p.z - tp.z);
                            best = Math.min(best, d);
                            // the crater: how far down the field is open within 2 blocks of where it struck
                            int deep = 0;
                            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                                int k = 0;
                                BlockPos top = BlockPos.containing(p.x + dx, ca.getY() - 1, p.z + dz);
                                while (k < 6 && l.getBlockState(top.below(k)).isAir()) k++;
                                deep = Math.max(deep, k);
                            }
                            deepest = Math.max(deepest, deep);
                            b.append(String.format(" %.1f (crater %d deep)", d, deep));
                        }
                        boolean ok = cLand.size() >= 1 && best <= 6 && deepest >= 1;
                        log((ok ? "PASS" : "FAIL") + " T-C4: a catapult 100 blocks from a still tank threw " + cShotTicks.size() + " boulders in " + gt + " ticks (throw speed "
                                + String.format("%.2f", cCat.lastSpeed) + "); " + cLand.size() + " landed at" + b + " blocks from the tank (want one within 6, a crater); the tank took "
                                + String.format("%.1f", cDamage) + " HP (healed each tick); throws at ticks " + shotList(cShotTicks) + "; blasts pushed the tank up to "
                                + String.format("%.1f", cDrift) + " blocks (put back each tick)");
                        ethan.warmachines.War.setActive(false);
                        cClear(l);
                    });
                    cNext(mc);
                }
            }
            case 4 -> {   // T-C5b: a buffed golem and a soldier 10 blocks apart: peace, nothing; war, the golem goes for the soldier
                if (cT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    cClear(l);
                    cWatch(np, cv(8, 5, 12), false);
                    cGolem = cGolemAt(l, 4, 0, -90f);
                    cSol = sSoldierAt(l, cv(14, 0, 0), 90f);
                    cHp0 = cSol.getHealth();
                    ethan.warmachines.War.setActive(false);
                    cMsg = null;
                    cG0 = l.getGameTime();
                });
                if (cT > 5 && gt >= 200 && cMsg == null) {
                    cMsg = "wait";
                    server.execute(() -> {
                        boolean ok = cGolem.getTarget() != cSol && cSol.getHealth() >= cHp0;
                        log((ok ? "PASS" : "FAIL") + " T-C5b: peace: a buffed golem 10 blocks from a soldier for " + gt + " ticks: target " + (cGolem.getTarget() == null ? "none" : cGolem.getTarget().getType().toShortString())
                                + ", soldier " + cSol.getHealth() + "/" + cHp0 + " (want left alone)");
                        cSol.setHealth(cSol.getMaxHealth());
                        cHp0 = cSol.getHealth();
                        ethan.warmachines.War.setActive(true);
                        cG0 = gp(mc).level().getGameTime();
                        cMsg = "war";
                    });
                }
                if ("war".equals(cMsg) && gt > 2 && (gt >= 300 || cSol.getHealth() < cHp0 || !cSol.isAlive()) && !cBusy) {
                    cBusy = true;
                    server.execute(() -> {
                        boolean hit = !cSol.isAlive() || cSol.getLastHurtByMob() == cGolem;
                        boolean ok = hit && (cGolem.getTarget() == cSol || !cSol.isAlive());
                        log((ok ? "PASS" : "FAIL") + " T-C5c: war: the golem went for the soldier: target " + (cGolem.getTarget() == null ? "none" : cGolem.getTarget().getType().toShortString())
                                + ", soldier " + cSol.getHealth() + "/" + cSol.getMaxHealth() + " hit by the golem " + hit + " after " + gt + " ticks; golem " + cGolem.getHealth() + "/" + cGolem.getMaxHealth()
                                + "; golems buffed so far " + ethan.warmachines.Golems.buffed + ", war targets given " + ethan.warmachines.Golems.warTargets);
                        ethan.warmachines.War.setActive(false);
                        cClear(gp(mc).level());
                    });
                    cNext(mc);
                }
            }
            case 5 -> {   // T-C6: flak at a jet circling 40 blocks up at 30 blocks from the cannon
                if (cT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    cClear(l);
                    cWatch(np, cv(-14, 8, 20), false);
                    cCannon = ethan.warmachines.entity.VillageCannon.spawn(l, cb(0, 0), -90f);
                    var j = jetAt(np, cv(30, 40, 0).x, cv(30, 40, 0).y, cv(30, 40, 0).z, false);
                    j.setNoGravity(true);
                    cDamage = 0;
                    final var c = cCannon;
                    final long g0 = l.getGameTime();
                    holdOnServer(sv -> {
                        if (j.isRemoved() || c.isRemoved()) return;
                        double a = (sv.overworld().getGameTime() - g0) * 0.04;
                        Vec3 p = cv(30 * Math.cos(a), 40, 30 * Math.sin(a));
                        j.setPos(p.x, p.y, p.z);
                        j.setDeltaMovement(-Math.sin(a) * 1.2, 0, Math.cos(a) * 1.2);
                        j.setYRot((float) Math.toDegrees(a));
                        if (j.getHealth() < j.getMaxHealth()) { cDamage += j.getMaxHealth() - j.getHealth(); j.setHealth(j.getMaxHealth()); }
                    });
                    ethan.warmachines.War.setActive(true);
                    cG0 = l.getGameTime();
                });
                if (cT > 5 && cCannon != null && (cCannon.flakShots >= 6 || gt >= 900 || cT > 2000) && !cBusy) {
                    cBusy = true;
                    serverHold = null;
                    server.execute(() -> {
                        int s = cCannon.flakShots, h = cCannon.flakHits;
                        boolean ok = h >= 1 && h <= (s + 2) / 3 && cCannon.shots == s;
                        log((ok ? "PASS" : "FAIL") + " T-C6: flak at a jet circling 40 blocks up, 30 out: " + s + " flak shots in " + gt + " ticks, " + h + " hits (" + String.format("%.1f", cDamage)
                                + " HP; want some, never more than 1 in 3), " + (cCannon.shots - s) + " cannonballs at it (want 0)");
                        ethan.warmachines.War.setActive(false);
                        cClear(gp(mc).level());
                        if (jv != null) { jv.discard(); jv = null; }
                    });
                    cNext(mc);
                }
            }
            case 6 -> {   // peace for 600 ticks: cannon, catapult, defenders and a golem beside a tank, a soldier and the player (survival): nothing happens
                if (cT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    cClear(l);
                    ethan.warmachines.War.setActive(false);
                    cCannon = ethan.warmachines.entity.VillageCannon.spawn(l, cb(0, -8), -90f);
                    cCat = ethan.warmachines.entity.VillageCatapult.spawn(l, cb(0, 8), -90f);
                    cDefAt(l, 4, -2, false, -90f); cDefAt(l, 4, 2, false, -90f); cDefAt(l, 2, 0, true, -90f);
                    cGolem = cGolemAt(l, 6, 4, -90f);
                    cTank = cTankAt(np, 40, 0);
                    cSol = sSoldierAt(l, cv(12, 0, -3), 90f);
                    cWatch(np, cv(8, 0, 3), true);
                    np.setHealth(20f);
                    cHp0 = cSol.getHealth();
                    cDamage = ((ethan.warmachines.entity.Machine) cTank).getHealth();
                    cG0 = l.getGameTime();
                });
                if (cT > 5 && (gt >= 600 || cT > 1500) && !cBusy) {
                    cBusy = true;
                    server.execute(() -> {
                        var np = gp(mc);
                        int shots = cCannon.shots + cCat.shots;
                        float th = ((ethan.warmachines.entity.Machine) cTank).getHealth();
                        boolean ok = shots == 0 && th >= cDamage && cSol.getHealth() >= cHp0 && np.getHealth() >= 20f && cGolem.getTarget() == null;
                        StringBuilder t = new StringBuilder();
                        for (var u : cUnits) if (u instanceof net.minecraft.world.entity.Mob m && m.getTarget() != null) t.append(' ').append(m.getTarget().getType().toShortString());
                        log((ok ? "PASS" : "FAIL") + " T-C3p: peace for " + gt + " ticks: cannon and catapult fired " + shots + " (want 0); tank " + th + "/" + cDamage + ", soldier " + cSol.getHealth() + "/" + cHp0
                                + ", player (survival) " + np.getHealth() + "/20, golem target " + (cGolem.getTarget() == null ? "none" : cGolem.getTarget().getType().toShortString())
                                + ", defenders' targets:" + (t.length() == 0 ? " none" : t) + " (want all left alone)");
                        cClear(np.level());
                    });
                    cNext(mc);
                }
            }
            case 7 -> {   // the defender line (a picture), then a battle: 8 swordsmen, 4 knights, 2 golems, cannon, catapult against 6 soldiers and a tank; the costs
                if (cT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    cClear(l);
                    ethan.warmachines.War.setActive(false);
                    for (int i = 0; i < 8; i++) cDefAt(l, 10, -7 + 2 * i, false, -90f);
                    for (int i = 0; i < 4; i++) cDefAt(l, 5, -4.5 + 3 * i, true, -90f);
                    cUnits.add(cGolemAt(l, 9, -11, -90f));
                    cUnits.add(cGolemAt(l, 9, 11, -90f));
                    cCannon = ethan.warmachines.entity.VillageCannon.spawn(l, cb(1, -14), -90f);
                    cCat = ethan.warmachines.entity.VillageCatapult.spawn(l, cb(-3, 13), -90f);
                    for (int i = 0; i < 6; i++) cUnits.add(sSoldierAt(l, cv(62, 0, -5 + 2 * i), 90f));
                    cTank = cTankAt(np, 72, 0);
                    for (var u : cUnits) if (u instanceof net.minecraft.world.entity.Mob m && !(u instanceof ethan.warmachines.entity.Soldier)) m.setNoAi(true);
                    cWatch(np, cv(19, 1.6, 9), false);
                    cPerf = null;
                    cG0 = l.getGameTime();
                });
                if (cT >= 8 && cT <= 40) { hideHud(mc, true); aim(mc, cv(8, 1.0, -1)); }
                if (cT == 40) shot(mc, "city_defender_line.png");
                if (cT == 41) logNearCamera(mc, "city_defender_line.png");
                if (cT == 44) {
                    hideHud(mc, false);
                    server.execute(() -> {
                        gp(mc).teleportTo(cv(30, 14, 26).x, cv(30, 14, 26).y, cv(30, 14, 26).z);
                        var l = gp(mc).level();
                        for (var u : cUnits) if (u instanceof net.minecraft.world.entity.Mob m) m.setNoAi(false);
                        holdOnServer(sv -> { if (sv.overworld().getGameTime() - cG0 == 20) { ethan.warmachines.PerfStats.SERVER.flush(); } });
                        ethan.warmachines.PerfStats.SERVER.flush();
                        ethan.warmachines.War.setActive(true);
                        cG0 = l.getGameTime();
                    });
                }
                if (cT == 47) ethan.warmachines.PerfStats.CLIENT.flush();
                if (cT > 47) aim(mc, cv(30, 0, 0));
                if (cT == 70) ethan.warmachines.PerfStats.CLIENT.flush();
                if (cT > 50 && gt >= 400 && cPerf == null) {
                    var C = ethan.warmachines.PerfStats.CLIENT;
                    double[] p = new double[20];
                    String[] cs = {"defender-render", "cannon-render", "catapult-render"};
                    for (int i = 0; i < 3; i++) { p[10 + i * 2] = C.avgMs(cs[i]); p[11 + i * 2] = C.maxMs(cs[i]); }
                    cPerf = p;
                    serverHold = null;
                    server.execute(() -> {
                        var P = ethan.warmachines.PerfStats.SERVER;
                        String[] ss = {"defender", "golems", "cannon", "catapult", "soldier"};
                        for (int i = 0; i < 5; i++) { p[i * 2] = P.avgMs(ss[i]); p[i * 2 + 1] = P.maxMs(ss[i]); }
                        // phase 12: the worst tick with no garbage-collection pause in it (the 11D golem spike was a GC pause)
                        for (int i = 0; i < 4; i++) p[16 + i] = P.cleanMaxMs(ss[i]);
                        int alive = 0, dead = 0;
                        for (var u : cUnits) if (u.isAlive()) alive++; else dead++;
                        boolean ok = true;
                        StringBuilder b = new StringBuilder();
                        for (int i = 0; i < 4; i++) {
                            ok &= p[i * 2] >= 0 && p[i * 2] < 1.0 && p[16 + i] < 4.0;
                            b.append(ss[i]).append(String.format(" avg %.3f max %.3f", p[i * 2], p[i * 2 + 1]))
                                    .append(p[16 + i] < p[i * 2 + 1] ? String.format(" (%.3f without a GC pause)", p[16 + i]) : "").append("; ");
                        }
                        b.append(String.format("(the soldiers: avg %.3f max %.3f)", p[8], p[9]));
                        log((ok ? "PASS" : "FAIL") + " T-C perf server (R33): a battle of 12 defenders, 2 golems, a cannon and a catapult against 6 soldiers and a tank, " + gt + " ticks: " + b
                                + "; " + ethan.warmachines.entity.VillageDefender.totalBlows + " sword blows so far, units alive " + alive + ", fallen " + dead + " (want each system under 1 ms avg, 4 ms worst in a tick with no GC pause)");
                        boolean okc = true;
                        StringBuilder c = new StringBuilder();
                        for (int i = 0; i < 3; i++) {
                            okc &= p[10 + i * 2] < 1.0 && p[11 + i * 2] < 4.0;
                            c.append(cs[i]).append(String.format(" avg %.4f max %.3f; ", p[10 + i * 2], p[11 + i * 2]));
                        }
                        log((okc ? "PASS" : "FAIL") + " T-C perf client (R33): drawing them: " + c + "defenders drawn " + ethan.warmachines.client.DefenderRenderer.extracted + ", gear "
                                + ethan.warmachines.client.DefenderGearLayer.drawn + ", engines " + ethan.warmachines.client.SiegeRenderer.drawn + " (want under 1 and 4)");
                        ethan.warmachines.War.setActive(false);
                        cClear(gp(mc).level());
                    });
                    cNext(mc);
                }
            }
            case 8 -> {   // T-C7: the pictures (the builder reads each one)
                if (cT == 1) { sPics.clear(); sPic = 0; sPicR = 0; sTaken = false; sShotAt = -1; cBuildPics(mc); }
                if (sPic >= sPics.size()) {
                    StringBuilder b = new StringBuilder();
                    for (var p : sPics) b.append(p[0]).append(' ');
                    log("PASS T-C7: city pictures taken (" + b.toString().trim() + "): the builder reads each one");
                    server.execute(() -> {
                        var np = gp(mc);
                        cClear(np.level());
                        ethan.warmachines.War.setActive(false);
                        ethan.warmachines.War.setCity(null, null);
                        np.getAbilities().flying = false; np.onUpdateAbilities();
                        np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                        np.setPermanentlyInvulnerable(true);
                    });
                    cNext(mc);
                    return;
                }
                picStep(mc);
            }
            default -> nextStage(mc);
        }
    }

    private static String shotList(java.util.List<Long> t) {
        StringBuilder b = new StringBuilder();
        for (long x : t) b.append(b.length() == 0 ? "" : ",").append(x - cG0);
        return b.toString();
    }

    private static ethan.warmachines.entity.Soldier sSoldierAt(net.minecraft.server.level.ServerLevel l, Vec3 p, float yaw) {
        var s = ethan.warmachines.entity.Soldier.spawn(l, p, ethan.warmachines.entity.Soldier.Kind.RIFLEMAN, BlockPos.containing(p), 0);
        s.snapTo(p.x, p.y, p.z, yaw, 0f); s.setYHeadRot(yaw); s.setYBodyRot(yaw);
        s.setHoldYaw(yaw);
        s.setMode(ethan.warmachines.entity.Soldier.Mode.HOLD);
        return s;
    }

    /** Logs what stands within 64 blocks of the camera (to explain anything odd in a picture). */
    private static void logNearCamera(Minecraft mc, String name) {
        if (mc.level == null || mc.player == null) return;
        Vec3 c = mc.player.getEyePosition();
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (var e : mc.level.entitiesForRendering()) {
            if (e == mc.player || e.distanceToSqr(c) > 64 * 64) continue;
            if (n++ < 40) b.append(' ').append(e.getType().toShortString()).append(String.format("@%+.0f,%+.0f,%+.0f", e.getX() - c.x, e.getY() - c.y, e.getZ() - c.z));
        }
        log("dbg near the camera for " + name + " (" + n + " entities):" + b);
    }

    /** One step of the picture loop (shared by the soldiers' and the city's pictures). */
    private static final java.util.Set<String> FREEZE_PICS = java.util.Set.of("city_cannon_firing.png", "city_catapult_throw.png", "city_boulder_flight.png",
            "more_humvee_spin.png", "more_trebuchet_throw.png", "more_howitzer_fire.png");
    private static int sFrozenAt = -1;

    private void picStep(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        Object[] p = sPics.get(sPic);
        String name = (String) p[0];
        int r = sPicR++;
        int camType = (Integer) p[4];
        int maxWait = (Integer) p[5];
        if (r == 0) {
            sTaken = false; sShotAt = -1;
            if (p[1] != null) server.execute((Runnable) p[1]);
            mc.options.keyUse.setDown(false);
        }
        if (r == 6) {
            @SuppressWarnings("unchecked") var cam = (java.util.function.Supplier<Vec3[]>) p[2];
            server.execute(() -> {
                Vec3[] c = cam.get();
                var np = gp(mc);
                np.teleportTo(c[0].x, c[0].y - 1.62, c[0].z);
                sLook = c[1];
            });
        }
        if (r >= 8) {
            mc.player.getAbilities().flying = true;
            mc.options.setCameraType(camType == 0 ? net.minecraft.client.CameraType.FIRST_PERSON : net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            if (sLook != null) aim(mc, sLook);
            hideHud(mc, true);
        }
        boolean ready = r >= 30 && ((java.util.function.BooleanSupplier) p[3]).getAsBoolean();
        // a moment that lasts a tick or two (the cannon's recoil, the catapult's snap): a grab copies the frame drawn BEFORE
        // this tick, and a busy client may draw none in between (the full runs caught the catapult still cocked). Freeze the
        // game's ticks at the moment, let 3 client ticks of frames draw it, grab, then unfreeze.
        if (FREEZE_PICS.contains(name) && !sTaken) {
            if (sFrozenAt < 0 && (ready || r >= maxWait)) {
                sFrozenAt = r;
                if (!ready) log("dbg picture " + name + " taken at the time limit, its moment never came");
                server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "tick freeze"));
            }
            if (sFrozenAt >= 0 && r >= sFrozenAt + 3) {
                sTaken = true; sShotAt = r;
                shot(mc, name);
                logNearCamera(mc, name);
            }
            return;
        }
        if (sTaken && sFrozenAt >= 0 && r == sShotAt + 2) {
            sFrozenAt = -1;
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "tick unfreeze"));
        }
        if (!sTaken && (ready || r >= maxWait)) {
            sTaken = true; sShotAt = r;
            if (!ready) log("dbg picture " + name + " taken at the time limit, its moment never came");
            shot(mc, name);
            logNearCamera(mc, name);
        }
        if (sTaken && r >= sShotAt + 8) { sPic++; sPicR = 0; }
    }

    private static net.minecraft.world.entity.Entity cClient(Minecraft mc, net.minecraft.world.entity.Entity server) {
        return server == null || mc.level == null ? null : mc.level.getEntity(server.getId());
    }

    /** The city's pictures: {name, server setup or null, camera {eye, look}, ready, camera 0 first person, the most ticks to wait, hold use}. */
    private void cBuildPics(Minecraft mc) {
        java.util.function.BooleanSupplier now = () -> true;
        // scene A (peace): a swordsman, a knight and a golem side by side facing +x; the cannon and the catapult behind them
        Runnable parade = () -> {
            var np = gp(mc);
            var l = np.level();
            cClear(l);
            ethan.warmachines.War.setActive(false);
            np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            cDef = cDefAt(l, 0, 0, false, -90f);
            cDefAt(l, 0, 3, true, -90f);
            cGolem = cGolemAt(l, 0, -4, -90f);
            cGolem.setNoAi(true);
            for (var u : cUnits) if (u instanceof net.minecraft.world.entity.Mob m) m.setNoAi(true);
            cCannon = ethan.warmachines.entity.VillageCannon.spawn(l, cb(-6, -8), -90f);
            cCat = ethan.warmachines.entity.VillageCatapult.spawn(l, cb(-7, 10), -90f);
        };
        add("city_swordsman.png", parade, () -> new Vec3[]{cv(2.4, 1.65, -0.9), cv(0, 1.15, 0)}, now, 0, 40, false);
        add("city_swordsman_side.png", null, () -> new Vec3[]{cv(0.3, 1.5, 2.0), cv(0.1, 1.05, 0)}, now, 0, 40, false);
        add("city_knight.png", null, () -> new Vec3[]{cv(2.5, 1.7, 2.1), cv(0, 1.2, 3)}, now, 0, 40, false);
        add("city_knight_shield.png", null, () -> new Vec3[]{cv(1.8, 1.5, 4.9), cv(0, 1.1, 3)}, now, 0, 40, false);
        add("city_golem.png", null, () -> new Vec3[]{cv(4.2, 2.3, -2.0), cv(0, 1.5, -4)}, now, 0, 40, false);
        add("city_cannon.png", null, () -> new Vec3[]{cv(-2.6, 1.6, -5.2), cv(-6, 0.8, -8)}, now, 0, 40, false);
        add("city_cannon_rear.png", null, () -> new Vec3[]{cv(-10.2, 2.2, -10.5), cv(-6, 0.8, -8)}, now, 0, 40, false);
        add("city_catapult.png", null, () -> new Vec3[]{cv(-1.8, 2.6, 6.0), cv(-7, 1.3, 10)}, now, 0, 40, false);
        add("city_parade.png", null, () -> new Vec3[]{cv(9, 3.0, 1), cv(-3, 0.8, 1)}, now, 0, 40, false);
        // scene B (war): the cannon firing at a tank 60 blocks east, the catapult throwing at one 80 blocks east
        Runnable battle = () -> {
            var np = gp(mc);
            var l = np.level();
            cClear(l);
            ethan.warmachines.War.setCity(null, null);
            cCannon = ethan.warmachines.entity.VillageCannon.spawn(l, cb(0, -12), -90f);
            cCat = ethan.warmachines.entity.VillageCatapult.spawn(l, cb(0, 12), -90f);
            var t1 = cTankAt(np, 60, -12);
            var t2 = cTankAt(np, 80, 12);
            ((net.minecraft.world.entity.Mob) t1).setPermanentlyInvulnerable(true);
            ((net.minecraft.world.entity.Mob) t2).setPermanentlyInvulnerable(true);
            ethan.warmachines.War.setActive(true);
        };
        add("city_cannon_firing.png", battle, () -> new Vec3[]{cv(3.2, 1.7, -7.2), cv(1.0, 1.2, -12)},
                () -> cClient(mc, cCannon) instanceof ethan.warmachines.entity.VillageCannon c && c.recoil > 0.7f && c.recoil < 0.9f && sPicR > 40, 0, 400, false);   // 1-2 ticks after the shot: the muzzle's particles arrive with it and join the scene on the next client tick
        add("city_cannon_fuse.png", null, () -> new Vec3[]{cv(-2.4, 1.8, -9.6), cv(0, 1.0, -12)},
                () -> cClient(mc, cCannon) instanceof ethan.warmachines.entity.VillageCannon c && c.fuseLit(), 0, 400, false);
        add("city_catapult_throw.png", null, () -> new Vec3[]{cv(0.5, 2.4, 19.5), cv(0, 2.0, 12)},
                () -> cClient(mc, cCat) instanceof ethan.warmachines.entity.VillageCatapult c && c.arm() == ethan.warmachines.entity.VillageCatapult.THROWN
                        && c.armT(0f) > 0.25f && c.armT(0f) < 0.8f, 0, 500, false);
        add("city_catapult_cocked.png", null, () -> new Vec3[]{cv(-3.5, 2.6, 18.0), cv(0, 1.6, 12)},
                () -> cClient(mc, cCat) instanceof ethan.warmachines.entity.VillageCatapult c && (c.arm() == ethan.warmachines.entity.VillageCatapult.READY
                        || (c.arm() == ethan.warmachines.entity.VillageCatapult.WINDING && c.armT(0f) < 0.06f)), 0, 500, false);
        add("city_boulder_flight.png", null, () -> new Vec3[]{cv(40, 17, 23), cv(40, 19, 12)},
                () -> mc.level != null && java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                        .anyMatch(e -> e instanceof ethan.warmachines.entity.Ordnance o && o.kind() == ethan.warmachines.entity.Ordnance.BOULDER && e.getX() > cv(34, 0, 0).x && e.getX() < cv(46, 0, 0).x), 0, 600, false);
    }

    private static void add(String name, Runnable setup, java.util.function.Supplier<Vec3[]> cam, java.util.function.BooleanSupplier ready, int camType, int maxWait, boolean use) {
        sPics.add(new Object[]{name, setup, cam, ready, camType, maxWait, use});
    }

    // ================================================================== PHASE 7: helicopters (war spec 07), T-H1..T-H9
    private static int hStage = 0, hT = 0, hPhase = 0, hMark = 0;
    private static volatile long hG0 = -1;
    private static ethan.warmachines.entity.Helicopter hCH;   // T-H1: the client's helicopter (still known after he gets out)
    private static BlockPos ha;   // the helicopter field: grass 181 x 111 blocks in the sky, and a strip 290 long to its west
    private static volatile ethan.warmachines.entity.Helicopter hH, hCap;
    private static final java.util.List<net.minecraft.world.entity.Entity> hUnits = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<ethan.warmachines.entity.Helicopter> hFleet = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<ethan.warmachines.entity.Soldier> hParas = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static int hRel0, hRelC0;
    private static volatile boolean akLight;
    private static int vWaitA;
    private static final java.util.List<Long> hTickNs = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static volatile double hY0, hX0, hZ0, hMinY, hMaxY, hMaxRoll, hTop;
    private static volatile int hTUp = -1, hFlightTicks, hLand0, hHard0, hViol, hChecks, hShots0, hSounds0, hSoundTicks;
    private static volatile boolean hBusy, hShiftHeld, hShiftOut, hFired, hShot1, hShot2;
    private static volatile String hMsg;
    private static volatile long hTArrive = -1, hTHover = -1, hTLanded = -1, hTBoard = -1;

    private static Vec3 hv(double x, double y, double z) { return new Vec3(ha.getX() + 0.5 + x, ha.getY() + y, ha.getZ() + 0.5 + z); }

    private static void hField(net.minecraft.server.level.ServerLevel l) {
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        var dirt = net.minecraft.world.level.block.Blocks.COARSE_DIRT.defaultBlockState();
        var soil = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        for (int x = -40; x <= 140; x++) for (int z = -40; z <= 70; z++) {
            l.setBlock(ha.offset(x, -4, z), STONE, 2);
            for (int y = -3; y <= -2; y++) l.setBlock(ha.offset(x, y, z), soil, 2);
            l.setBlock(ha.offset(x, -1, z), Math.floorMod(x * 7 + z * 13, 11) == 0 ? dirt : grass, 2);
            for (int y = 0; y <= 8; y++) if (!l.getBlockState(ha.offset(x, y, z)).isAir()) l.setBlock(ha.offset(x, y, z), AIR, 2);
        }
        // the Captain's way in (T-H7, 300 blocks): it follows the ground, so there must be ground under it
        for (int x = -330; x < -40; x++) for (int z = -7; z <= 7; z++) {
            l.setBlock(ha.offset(x, -2, z), soil, 2);
            l.setBlock(ha.offset(x, -1, z), grass, 2);
        }
    }

    /** Removes everything a helicopter check made (not the player). */
    private static void hClear(net.minecraft.server.level.ServerLevel l) {
        var box = new net.minecraft.world.phys.AABB(ha).inflate(400, 140, 120);
        for (var e : l.getEntities((net.minecraft.world.entity.Entity) null, box, e -> e instanceof ethan.warmachines.entity.Soldier
                || e instanceof ethan.warmachines.entity.Machine || e instanceof ethan.warmachines.entity.Parachute || e instanceof ethan.warmachines.entity.VillageDefender
                || e instanceof net.minecraft.world.entity.animal.golem.IronGolem || e instanceof ethan.warmachines.entity.Ordnance
                || e instanceof net.minecraft.world.entity.item.ItemEntity)) {
            for (var p : new java.util.ArrayList<>(e.getPassengers())) p.stopRiding();
            if (e.getVehicle() != null) e.stopRiding();
            e.discard();
        }
        hH = null; hCap = null; hUnits.clear(); hFleet.clear(); hParas.clear();
        if (tv != null && tv.isRemoved()) tv = null;
    }

    /** An empty helicopter (no crew) on the field. */
    private static ethan.warmachines.entity.Helicopter hHeliAt(net.minecraft.server.level.ServerLevel l, Vec3 p, float yaw) {
        var h = ethan.warmachines.ModEntities.HELICOPTER.create(l, EntitySpawnReason.COMMAND);
        h.snapTo(p.x, p.y, p.z, yaw, 0f);
        h.setYBodyRot(yaw); h.setYHeadRot(yaw);
        l.addFreshEntity(h);
        return h;
    }

    private static ethan.warmachines.entity.Soldier hSoldier(net.minecraft.server.level.ServerLevel l, Vec3 p, ethan.warmachines.entity.Soldier.Kind k, int variant) {
        return ethan.warmachines.entity.Soldier.spawn(l, p, k, BlockPos.containing(p), variant);
    }

    private static ethan.warmachines.entity.Helicopter hClient(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof ethan.warmachines.entity.Helicopter h ? h : null;
    }

    private void hNext(Minecraft mc) {
        serverHold = null;
        for (var k : new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight, mc.options.keyJump,
                mc.options.keySprint, mc.options.keyShift, mc.options.keyUse}) k.setDown(false);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        hideHud(mc, false);
        hStage++; hT = 0; hPhase = 0; hMark = 0; hMsg = null; hBusy = false; hShot1 = false; hShot2 = false; hG0 = -1; hMark2 = 0;
        var sv = mc.getSingleplayerServer();   // daylight for every check's pictures (the checks take about 10 minutes)
        sv.execute(() -> sv.getCommands().performPrefixedCommand(sv.createCommandSourceStack().withSuppressedOutput(), "time set 5000"));
    }

    private static String f1(double d) { return String.format(java.util.Locale.ROOT, "%.1f", d); }
    private static String f2(double d) { return String.format(java.util.Locale.ROOT, "%.2f", d); }

    private void heliTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        hT++;
        long gt = hT > 2 && hG0 >= 0 ? server.overworld().getGameTime() - hG0 : 0;
        switch (hStage) {
            case 0 -> {   // the field, daylight, the counters
                if (hT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    dropVehicle(np);
                    clearCrew();
                    if (ethan.warmachines.Doom.isDoom(np)) ethan.warmachines.Doom.deactivate(np, false);
                    ethan.warmachines.War.setActive(false);
                    ethan.warmachines.War.setCity(null, null);
                    ha = va.offset(0, 0, -300);
                    hField(l);
                    hClear(l);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 6000");
                    np.getInventory().clearContent();
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    np.getAbilities().flying = false; np.onUpdateAbilities();
                    np.setPermanentlyInvulnerable(true);
                    np.teleportTo(hv(-26, 0, 4).x, hv(-26, 0, 4).y, hv(-26, 0, 4).z);
                    ethan.warmachines.entity.Helicopter.resetCaptains();
                    log("helicopter field at " + ha + " (" + ethan.warmachines.client.HeliMesh.triangles() + " triangles in the helicopter meshes)");
                });
                if (hT == 12) hNext(mc);
            }
            case 1 -> {   // T-H1: the player flies it: take off to 30 in 6 s, hover 5 s, 100 forward and stop, turn, strafe, land softly
                if (hT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    hH = hHeliAt(l, hv(-20, 0, 0), -90f);
                    np.teleportTo(hv(-20, 0, 3).x, hv(-20, 0, 3).y, hv(-20, 0, 3).z);
                    boolean ok = hH.board(np, 0);
                    ethan.warmachines.entity.Helicopter.landings = 0; ethan.warmachines.entity.Helicopter.hardLandings = 0;
                    log("dbg T-H1 boarded " + ok + ": " + hH.seatsText());
                });
                var h = hClient(mc);
                if (h != null) hCH = h;
                if (hPhase < 6) {
                    if (h == null) { if (hT > 100) { log("FAIL T-H1: the player is not in the helicopter (phase " + hPhase + ")"); hNext(mc); } return; }
                    if (h.getControllingPassenger() != mc.player) return;
                } else h = hCH;
                if (hPhase > 0) { hFlightTicks++; mc.player.setYRot(hPhase >= 4 ? 0f : -90f); mc.player.setXRot(10f); }
                if (hPhase > 0 && hFlightTicks % 40 == 0) log("dbg T-H1 t=" + hFlightTicks + " phase " + hPhase + " " + h.debugState() + " maxStep " + f2(h.maxStep));
                switch (hPhase) {
                    case 0 -> {
                        if (hT < 20) return;
                        h.maxStep = 0; hFlightTicks = 0; hY0 = h.getY(); hMark = hT; hTUp = -1;
                        hSounds0 = ethan.warmachines.entity.Helicopter.sounds;
                        mc.player.setYRot(-90f);
                        mc.options.keyJump.setDown(true);
                        hPhase = 1;
                    }
                    case 1 -> {   // climbing
                        if (h.getY() - hY0 >= 30) { hTUp = hT - hMark; mc.options.keyJump.setDown(false); hPhase = 2; hMark = hT; }
                        else if (hT - hMark > 200) { mc.options.keyJump.setDown(false); hPhase = 2; hMark = hT; }
                    }
                    case 2 -> {   // hover: settle 30 ticks, then 5 s measured; Shift held for half a second in the middle must not let him out
                        int t = hT - hMark;
                        if (t == 30) { hMinY = 1e9; hMaxY = -1e9; }
                        if (t >= 30) { hMinY = Math.min(hMinY, h.getY()); hMaxY = Math.max(hMaxY, h.getY()); }
                        // phase 14: no Shift here any more: since 15 Oct Shift up high gets him off on a parachute (Ethan: he
                        // rides "ready to get off"); that is checked from a passenger seat after the landing (T-H1s)
                        if (t == 130) { hX0 = h.getX(); hZ0 = h.getZ(); hPhase = 3; hMark = hT; mc.options.keyUp.setDown(true); }
                    }
                    case 3 -> {   // forward: W until 85.5 blocks, then let it coast to a stop
                        if (mc.options.keyUp.isDown() && h.getX() - hX0 >= 85.5) mc.options.keyUp.setDown(false);
                        if (!mc.options.keyUp.isDown() && Math.hypot(h.vx, h.vz) < 0.02) { hTop = h.getX() - hX0; hPhase = 4; hMark = hT; }
                        if (hT - hMark > 400) { mc.options.keyUp.setDown(false); hTop = h.getX() - hX0; hPhase = 4; hMark = hT; }
                    }
                    case 4 -> {   // turn right 90 (the player looks south), then strafe left (A) for 2 s
                        int t = hT - hMark;
                        if (t == 70) { hX0 = h.getX(); hZ0 = h.getZ(); hMaxRoll = 0; mc.options.keyLeft.setDown(true); }
                        if (t > 70) hMaxRoll = Math.max(hMaxRoll, Math.abs(h.roll));
                        if (t == 110) mc.options.keyLeft.setDown(false);
                        if (t == 170) { hMsg = f1(Math.hypot(h.getX() - hX0, h.getZ() - hZ0)) + " blocks (" + f1(h.getX() - hX0) + " east)"; hLand0 = ethan.warmachines.entity.Helicopter.landings; hHard0 = ethan.warmachines.entity.Helicopter.hardLandings; hPhase = 5; hMark = hT; mc.options.keySprint.setDown(true); }
                    }
                    case 5 -> {   // down with left Ctrl until it sits on the grass
                        if (h.onGround() || hT - hMark > 500) {
                            mc.options.keySprint.setDown(false);
                            hPhase = 6; hMark = hT;
                        }
                    }
                    case 6 -> {
                        int t = hT - hMark;
                        if (t == 20) mc.options.keyShift.setDown(true);
                        if (t == 30) { mc.options.keyShift.setDown(false); }
                        if (t == 45) {
                            hShiftOut = hClient(mc) == null;
                            int soft = ethan.warmachines.entity.Helicopter.landings - hLand0, hard = ethan.warmachines.entity.Helicopter.hardLandings - hHard0;
                            double desc = ethan.warmachines.entity.Helicopter.lastTouchdownDescent;
                            boolean up = hTUp >= 0 && hTUp <= 120, hover = hMaxY - hMinY < 0.5, fwd = hTop >= 90 && hTop <= 115, steps = h.maxStep < 5f;
                            boolean strafe = hMaxRoll >= 8, land = soft >= 1 && hard == 0 && desc <= 0.5;
                            log(((up && hover && fwd && steps && strafe && land && hShiftOut && hFlightTicks >= 600) ? "PASS" : "FAIL")
                                    + " T-H1: Space took it to 30 blocks in " + hTUp + " ticks (want 120 or less); hover 5 s: height varied " + f2(hMaxY - hMinY)
                                    + " (want under 0.5); W then stop: " + f1(hTop) + " blocks (want about 100); strafe A: rolled " + f1(hMaxRoll) + " deg, moved " + hMsg
                                    + "; left Ctrl down: " + soft + " soft landing(s), " + hard + " hard, touchdown at " + f2(desc) + " blocks/tick (want 0.5 or less)"
                                    + "; the biggest change of yaw, pitch or roll in a tick " + f2(h.maxStep) + " deg over " + hFlightTicks + " ticks (want under 5, 600+ ticks)"
                                    + "; Shift on the ground let him out: " + hShiftOut);
                            String hud = ethan.warmachines.client.WarMachinesClient.heliHudText;
                            int snd = ethan.warmachines.entity.Helicopter.sounds - hSounds0;
                            boolean hudOk = hud.contains("SPD") && hud.contains("ALT") && hud.contains("HP");
                            log((hudOk && ethan.warmachines.client.WarMachinesClient.heliControlSent > 100 && snd > 0 && snd <= hFlightTicks / 3 + 2 ? "PASS" : "FAIL")
                                    + " T-H HUD and sound: the pilot sees \"" + hud + "\"; control messages " + ethan.warmachines.client.WarMachinesClient.heliControlSent
                                    + "; rotor sounds " + snd + " in " + hFlightTicks + " ticks (want some, at most one per 3 ticks)");
                        }
                        // T-H1s (complaint 1: he rides "ready to get off"): in a passenger seat 30 blocks up, Shift gets him off on a parachute
                        if (t == 50) server.execute(() -> {
                            var np = gp(mc);
                            dropVehicle(np);
                            var sh = hH;
                            sh.snapTo(sh.getX(), sh.getY() + 30, sh.getZ(), sh.getYRot(), 0f);
                            sh.displayPose(1f, 0f, 0f);   // held up there, no pilot needed
                            sh.setOnGround(false);        // it landed just before; a held helicopter does not move, so it would keep that
                            hShiftHeld = sh.board(np, 1);
                        });
                        if (t == 70) mc.options.keyShift.setDown(true);
                        if (t == 80) mc.options.keyShift.setDown(false);
                        if (t == 95) server.execute(() -> {
                            var np = gp(mc);
                            boolean off = np.getVehicle() == null || np.getVehicle() instanceof ethan.warmachines.entity.Parachute;
                            boolean chute = np.getVehicle() instanceof ethan.warmachines.entity.Parachute;
                            log((hShiftHeld && off && chute ? "PASS" : "FAIL") + " T-H1s: in a passenger seat 30 blocks up (boarded " + hShiftHeld + "), Shift got him off ("
                                    + off + ") on a parachute (" + chute + ", " + f1(hH.heightAboveGround()) + " up)");
                        });
                        if (t == 100) { server.execute(() -> { dropVehicle(gp(mc)); hClear(gp(mc).level()); }); hNext(mc); }
                    }
                }
            }
            case 2 -> {   // T-H2: the Captain with the player at the ramp gun; a 5th soldier refused; 3000 ticks of war: nothing moves him
                if (hT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    hClear(l);
                    ethan.warmachines.entity.Helicopter.resetCaptains();
                    ethan.warmachines.entity.Helicopter.refusedSeats = 0;
                    ethan.warmachines.entity.Helicopter.playerDoorShots = 0;
                    hCap = ethan.warmachines.entity.Helicopter.spawnGunship(l, hv(10, 0, 10), -90f, true, np.getUUID());
                    np.teleportTo(hv(10, 0, 14).x, hv(10, 0, 14).y, hv(10, 0, 14).z);
                    boolean in = hCap.board(np, 1);
                    var g5 = hSoldier(l, hv(12, 0, 16), ethan.warmachines.entity.Soldier.Kind.GUNNER, 0);
                    hUnits.add(g5);
                    boolean took = hCap.board(g5, 1);
                    StringBuilder door = new StringBuilder();
                    boolean gunners = true;
                    for (int s = 2; s <= 5; s++) {
                        var o = hCap.occupant(s);
                        gunners &= o instanceof ethan.warmachines.entity.Soldier so && so.kind() == ethan.warmachines.entity.Soldier.Kind.GUNNER;
                    }
                    hMsg = "player in seat 1: " + in + " (seat " + hCap.seatOf(np) + "); a 5th soldier into seat 1: " + (took ? "TAKEN" : "refused") + " (refusals counted "
                            + ethan.warmachines.entity.Helicopter.refusedSeats + "); 4 gunners at the door guns: " + gunners + "; seats " + hCap.seatsText();
                    hBusy = in && !took && gunners && ethan.warmachines.entity.Helicopter.refusedSeats >= 1;
                    // a few soldiers about, in war: they must not take his seat
                    for (int i = 0; i < 4; i++) hUnits.add(hSoldier(l, hv(4 + 3 * i, 0, 22), ethan.warmachines.entity.Soldier.Kind.RIFLEMAN, 0));
                    ethan.warmachines.War.setActive(true);
                    hCap.order(ethan.warmachines.entity.Helicopter.Order.FOLLOW_PLAYER);
                    hViol = 0; hChecks = 0;
                    final var cap = hCap;
                    holdOnServer(sv -> {
                        if (sv.overworld().getGameTime() % 10 != 0) return;
                        var p = sv.getPlayerList().getPlayers().get(0);
                        hChecks++;
                        if (p.getVehicle() != cap || cap.seatOf(p) != 1) hViol++;
                    });
                    hG0 = l.getGameTime();
                });
                // his gun: the use key fires the ramp gun, the ammo display says so, reload works
                if (hT == 100) { mc.player.setYRot(hClient(mc) != null ? hClient(mc).getYRot() + 180f : 0f); mc.player.setXRot(20f); mc.options.keyUse.setDown(true); }
                if (hT == 130) mc.options.keyUse.setDown(false);
                if (hT == 134) { hShot1 = ethan.warmachines.client.WarMachinesClient.hudText.contains("Captain's gun"); hMsg2 = ethan.warmachines.client.WarMachinesClient.hudText; hRel0 = ethan.warmachines.Weapons.reloadsStarted; hRelC0 = ethan.warmachines.Weapons.reloadsCancelled; net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(ethan.warmachines.ReloadPayload.INSTANCE); }
                if (hT > 134 && hT < 240 && !hShot2) hShot2 = ethan.warmachines.client.WarMachinesClient.hudText.contains("RELOADING");
                if (hT >= 3 && gt >= 3000) {
                    serverHold = null;
                    final boolean seatsOk = hBusy; final boolean gunSaid = hShot1, reloadSaid = hShot2;   // hNext resets the flags before the server runs the check
                    final String m1 = hMsg;
                    server.execute(() -> {
                        var np = gp(mc);
                        boolean still = np.getVehicle() == hCap && hCap.seatOf(np) == 1;
                        log((seatsOk && hViol == 0 && hChecks >= 290 && still ? "PASS" : "FAIL") + " T-H2: " + m1 + "; over " + gt + " ticks of war (mode " + hCap.mode() + ", "
                                + f1(hCap.heightAboveGround()) + " up): " + hViol + " checks of " + hChecks + " found him out of seat 1 (want 0), still in it at the end: " + still);
                        log((gunSaid && reloadSaid && ethan.warmachines.entity.Helicopter.playerDoorShots > 0 ? "PASS" : "FAIL") + " T-H2 his gun: the use key fired the ramp gun "
                                + ethan.warmachines.entity.Helicopter.playerDoorShots + " times; the display said \"" + hMsg2 + "\" then " + (reloadSaid ? "RELOADING" : "no reload") + " after V (server: reloads started +" + (ethan.warmachines.Weapons.reloadsStarted - hRel0) + ", cancelled +" + (ethan.warmachines.Weapons.reloadsCancelled - hRelC0) + "; display now \"" + ethan.warmachines.client.WarMachinesClient.hudText + "\")");
                        ethan.warmachines.War.setActive(false);
                        dropVehicle(np);
                        hClear(np.level());
                        np.teleportTo(hv(-26, 0, 4).x, hv(-26, 0, 4).y, hv(-26, 0, 4).z);
                    });
                    hNext(mc);
                }
            }
            case 3 -> {   // T-H3: door guns at 5 golems 60 blocks off the right side; the empty seat and the left gun stay quiet
                if (hT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    hClear(l);
                    hH = hHeliAt(l, hv(0, 0, 0), -90f);   // nose east: its right side faces south (+z)
                    hH.board(hSoldier(l, hv(0, 0, 0), ethan.warmachines.entity.Soldier.Kind.PILOT, 0), 0);
                    hH.board(withHelmet(hSoldier(l, hv(0, 0, 0), ethan.warmachines.entity.Soldier.Kind.GUNNER, 0)), 1);   // left front
                    hH.board(withHelmet(hSoldier(l, hv(0, 0, 0), ethan.warmachines.entity.Soldier.Kind.GUNNER, 0)), 3);   // right front
                    hH.board(withHelmet(hSoldier(l, hv(0, 0, 0), ethan.warmachines.entity.Soldier.Kind.GUNNER, 0)), 4);   // right rear (seat 2, left rear, stays empty)
                    for (int i = 0; i < 5; i++) {
                        var g = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(l, EntitySpawnReason.COMMAND);
                        Vec3 p = hv(-8 + 4 * i, 0, 60);
                        g.snapTo(p.x, p.y, p.z, 180f, 0f);
                        g.setPersistenceRequired();
                        g.setNoAi(true);
                        l.addFreshEntity(g);
                        hUnits.add(g);
                    }
                    java.util.Arrays.fill(ethan.warmachines.entity.Helicopter.seatShots, 0);
                    np.getAbilities().flying = true; np.onUpdateAbilities();
                    np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    np.teleportTo(hv(-8, 2.2, 9).x, hv(-8, 2.2, 9).y, hv(-8, 2.2, 9).z);
                    ethan.warmachines.War.setActive(true);
                    log("dbg T-H3 seats " + hH.seatsText());
                    hG0 = l.getGameTime();
                });
                if (hT > 8) { mc.player.getAbilities().flying = true; aim(mc, hv(0.5, 2.0, 1.2)); }
                if (hT == 120) { hideHud(mc, true); }
                if (hT == 124) shot(mc, "heli_door_guns_firing.png");
                if (hT == 126) hideHud(mc, false);
                if (hT >= 3 && gt >= 300) {
                    server.execute(() -> {
                        int[] s = ethan.warmachines.entity.Helicopter.seatShots;
                        boolean ok = s[3] > 0 && s[4] > 0 && s[1] == 0 && s[2] == 0;
                        int hurt = 0;
                        for (var u : hUnits) if (u instanceof net.minecraft.world.entity.LivingEntity le && le.getHealth() < le.getMaxHealth()) hurt++;
                        log((ok ? "PASS" : "FAIL") + " T-H3: in " + gt + " ticks the door guns fired: seat 1 (left front, gunner) " + s[1] + ", seat 2 (left rear, EMPTY) " + s[2]
                                + ", seat 3 (right front) " + s[3] + ", seat 4 (right rear) " + s[4] + " (want both right guns firing, the empty seat and the left gun 0 at targets on the right); golems hit "
                                + hurt + " of 5");
                        ethan.warmachines.War.setActive(false);
                        hClear(gp(mc).level());
                    });
                    hNext(mc);
                }
            }
            case 4 -> {   // T-H4: 10 AI helicopters SCRAMBLE then ORBIT: 20 ticks a second kept, none closer than 6 blocks; discs beyond 64
                if (hT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    hClear(l);
                    Vec3 c = hv(50, 0, 15);
                    for (int i = 0; i < 10; i++) {
                        var h = ethan.warmachines.entity.Helicopter.spawnGunship(l, hv(-30 + 18 * i, 0, -25), 0f, false, null);
                        h.orbit(c, 50, 35, Math.PI * 2 * i / 10);
                        h.scramble(ethan.warmachines.entity.Helicopter.Mode.ORBIT);
                        hFleet.add(h);
                    }
                    ethan.warmachines.entity.Helicopter.minSeparation = 1e9;
                    np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    np.getAbilities().flying = true; np.onUpdateAbilities();
                    np.teleportTo(hv(50, 45, 145).x, hv(50, 45, 145).y, hv(50, 45, 145).z);
                    hTickNs.clear();
                    holdOnServer(sv -> hTickNs.add(System.nanoTime()));
                    ethan.warmachines.PerfStats.SERVER.flush();
                    hG0 = l.getGameTime();
                });
                if (hT > 6) { mc.player.getAbilities().flying = true; aim(mc, hv(50, 38, 15)); }
                if (hT == 300) { ethan.warmachines.PerfStats.CLIENT.flush(); ethan.warmachines.client.HeliRenderer.drawn = 0; }
                if (hT == 330) {
                    // phase 14 full run 2: the last helicopter drawn was a near one (not of the fleet), so "the last frame's
                    // choice" said false; each of the 10 fleet helicopters is judged on its own now, and any near one is named
                    var cam = mc.gameRenderer.mainCamera().position();
                    java.util.Set<Integer> ids = new java.util.HashSet<>();
                    for (var h : hFleet) ids.add(h.getId());
                    int fleetFar = 0, fleetSeen = 0;
                    StringBuilder near = new StringBuilder();
                    for (var e : mc.level.entitiesForRendering()) if (e instanceof ethan.warmachines.entity.Helicopter h) {
                        double d = h.position().distanceTo(cam);
                        if (ids.contains(h.getId())) { fleetSeen++; if (d > ethan.warmachines.client.HeliRenderer.DISC_ONLY) fleetFar++; }
                        else near.append(" ").append(h.getId()).append(h.isCaptain() ? " captain" : "").append(" at ").append(f1(d));
                    }
                    log("dbg T-H perf client: fleet " + fleetFar + " of " + fleetSeen + " beyond " + ethan.warmachines.client.HeliRenderer.DISC_ONLY + "; other helicopters:" + near + "; last drawn far " + ethan.warmachines.client.HeliRenderer.lastFar);
                    hShot1 = fleetSeen == 10 && fleetFar == 10;
                }
                if (hT == 332) { hideHud(mc, true); }
                if (hT == 336) shot(mc, "heli_fleet_far.png");
                if (hT == 340) { hideHud(mc, false); server.execute(() -> gp(mc).teleportTo(hv(50, 42, 40).x, hv(50, 42, 40).y, hv(50, 42, 40).z)); }
                if (hT == 360) { hSounds0 = ethan.warmachines.entity.Helicopter.sounds; hSoundTicks = 0; }
                if (hT > 360 && hT <= 420) hSoundTicks++;
                if (hT == 420) {
                    int near = 0;
                    for (var e : mc.level.entitiesForRendering()) if (e instanceof ethan.warmachines.entity.Helicopter && e.distanceTo(mc.player) <= 80) near++;
                    hMark = near;
                    hSounds0 = ethan.warmachines.entity.Helicopter.sounds - hSounds0;   // from here: the count in those 60 ticks
                    hShot2 = ethan.warmachines.client.HeliRenderer.lastFar;
                }
                if (hT == 424) { hideHud(mc, true); }
                if (hT == 428) shot(mc, "heli_fleet_near.png");
                if (hT == 430) hideHud(mc, false);
                if (hT >= 3 && gt >= 700) {
                    serverHold = null;
                    var C = ethan.warmachines.PerfStats.CLIENT;
                    double ra = C.avgMs("heli-render"), rm = C.maxMs("heli-render");
                    int snd = hSounds0, nearN = hMark;
                    boolean farDisc = hShot1;
                    server.execute(() -> {
                        // the ticks: the worst 2-second stretch of the last 500 ticks (all 10 up and circling)
                        java.util.List<Long> ts = new java.util.ArrayList<>(hTickNs);
                        int from = Math.max(0, ts.size() - 500), worst = 99;
                        double behind = 0;
                        for (int i = from; i < ts.size(); i++) {
                            int j = i;
                            while (j < ts.size() && ts.get(j) - ts.get(i) < 2_000_000_000L) j++;
                            if (j < ts.size()) worst = Math.min(worst, j - i);
                        }
                        if (ts.size() > from + 1) behind = (ts.get(ts.size() - 1) - ts.get(from)) / 1e6 - (ts.size() - 1 - from) * 50.0;
                        // the spec's line is vanilla's "Can't keep up" (over 2 s behind): the most it ever fell behind, and the ticks a second overall
                        double maxBehind = 0;
                        for (int i = from + 1; i < ts.size(); i++) maxBehind = Math.max(maxBehind, (ts.get(i) - ts.get(from)) / 1e6 - (i - from) * 50.0);
                        double tps = ts.size() > from + 1 ? (ts.size() - 1 - from) / ((ts.get(ts.size() - 1) - ts.get(from)) / 1e9) : 0;
                        int orbiting = 0, alive = 0;
                        for (var h : hFleet) { if (h.isAlive()) alive++; if (h.mode() == ethan.warmachines.entity.Helicopter.Mode.ORBIT) orbiting++; }
                        var P = ethan.warmachines.PerfStats.SERVER;
                        double sep = ethan.warmachines.entity.Helicopter.minSeparation;
                        boolean ok = maxBehind < 2000 && tps >= 19.5 && sep >= 6 && orbiting == 10 && alive == 10;
                        log((ok ? "PASS" : "FAIL") + " T-H4: 10 helicopters scrambled, " + orbiting + " orbiting after " + gt + " ticks; the last 500 ticks ran at " + f2(tps) + " a second (want 19.5+), at most " + f1(maxBehind) + " ms behind (want under 2000, vanilla's Can't keep up), "
                                + f1(behind) + " ms behind at the end, the worst 2 s had " + worst + " ticks, avg tick " + f2(server.getAverageTickTimeNanos() / 1e6) + " ms; helicopter AI avg " + String.format(java.util.Locale.ROOT, "%.3f", P.avgMs("heli"))
                                + " ms max " + f2(P.maxMs("heli")) + "; closest two ever " + f1(sep) + " blocks (want 6+)");
                        log((farDisc && ra < 1.0 && snd <= hSoundTicks * nearN / 3 + nearN ? "PASS" : "FAIL") + " T-H perf client: drawing a helicopter avg " + String.format(java.util.Locale.ROOT, "%.3f", ra)
                                + " ms, worst " + f2(rm) + " ms (want under 1); from 120+ blocks only the rotor discs: " + farDisc + "; " + snd + " rotor sounds in " + hSoundTicks + " ticks from "
                                + nearN + " helicopters within 80 (want at most one per 3 ticks each)");
                        hClear(gp(mc).level());
                    });
                    hNext(mc);
                }
            }
            case 5 -> {   // T-H5 (phase 11C, Ethan's fast-rope): 20 paratroopers out of 5 helicopters down ropes: all down alive, no fall damage, the ropes out and in again, then they march
                if (hT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    hClear(l);
                    ethan.warmachines.War.setActive(false);
                    ethan.warmachines.entity.Soldier.paraHurt = 0;
                    ethan.warmachines.entity.Soldier.paraLanded = 0;
                    ethan.warmachines.entity.Soldier.ropeLanded = 0;
                    ethan.warmachines.entity.Soldier.ropeFallHurt = 0;
                    ethan.warmachines.entity.Soldier.ropeTopSpeed = 0;
                    ethan.warmachines.entity.Parachute.opened = 0;
                    ethan.warmachines.entity.Helicopter.drops = 0;
                    ethan.warmachines.entity.Helicopter.ropesOut = 0;
                    ethan.warmachines.entity.Helicopter.ropesIn = 0;
                    ethan.warmachines.entity.Helicopter.ropeSlides = 0;
                    var g = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(l, EntitySpawnReason.COMMAND);
                    Vec3 gp = hv(70, 0, -30);
                    g.snapTo(gp.x, gp.y, gp.z, 0f, 0f); g.setNoAi(true); g.setPersistenceRequired(); l.addFreshEntity(g); hUnits.add(g);
                    for (int i = 0; i < 5; i++) {
                        Vec3 at = hv(10 + 22 * i, 70, 20);
                        var h = ethan.warmachines.entity.Helicopter.spawnGunship(l, at, -90f, false, null);
                        for (int k = 0; k < 2; k++) {
                            var p = hSoldier(l, at, ethan.warmachines.entity.Soldier.Kind.PARATROOPER, 0);
                            h.board(p, 7 + k);
                        }
                        for (int s = h.firstCabinSeat(); s < h.firstCabinSeat() + 4; s++) if (h.occupant(s) instanceof ethan.warmachines.entity.Soldier so) hParas.add(so);
                        h.drop(hv(10 + 22 * i, 0, 20));
                        hFleet.add(h);
                    }
                    np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    np.getAbilities().flying = true; np.onUpdateAbilities();
                    np.teleportTo(hv(50, 22, 62).x, hv(50, 22, 62).y, hv(50, 22, 62).z);
                    log("dbg T-H5 " + hParas.size() + " paratroopers aboard 5 helicopters 70 up, to fast-rope down");
                    hG0 = l.getGameTime();
                    hMinY = 1e9; hMaxY = 0; hTop = 0;
                });
                if (hT > 6) { mc.player.getAbilities().flying = true; if (!hShot2) aim(mc, hv(50, 10, 20)); }
                // the most ropes out at once and the most men on them (what the camera sees), and whether every rope went in again
                if (hT > 20 && hT % 2 == 0) {
                    int out = 0, men = 0, mid = 0;
                    for (var e : mc.level.entitiesForRendering()) {
                        if (e instanceof ethan.warmachines.entity.Helicopter h && h.ropeShown > 0.99f) out++;
                        if (e instanceof ethan.warmachines.entity.Soldier so && so.onRope()) { men++; if (e.getY() > ha.getY() + 3 && e.getY() < ha.getY() + 10) mid++; }
                    }
                    hMaxY = Math.max(hMaxY, out);
                    hTop = Math.max(hTop, men);
                    if (hT % 10 == 0 && men > 0) {   // where the men on the ropes are, the client's and the server's (phase 11C)
                        StringBuilder sb = new StringBuilder();
                        int n = 0;
                        for (var e : mc.level.entitiesForRendering()) if (e instanceof ethan.warmachines.entity.Soldier so && so.onRope() && n++ < 3) {
                            var se = server.overworld().getEntity(e.getId());
                            sb.append(" | id ").append(e.getId()).append(" client y ").append(f1(e.getY() - ha.getY())).append(" passenger ").append(e.isPassenger())
                                    .append(" server y ").append(se == null ? "-" : f1(se.getY() - ha.getY())).append(" passenger ").append(se != null && se.isPassenger());
                        }
                        log("dbg T-H5 t" + hT + " ropes out " + out + ", men on ropes " + men + sb);
                    }
                    // the picture once 4 men are half way down (the first run took it as they left the doors: ropes, nobody on them)
                    if (!hShot1 && out >= 3 && mid >= 4) { hideHud(mc, true); hShot1 = true; hMark = hT; log("dbg T-H5 picture: " + out + " helicopters with ropes out, " + men + " men on ropes, " + mid + " half way down"); }
                }
                if (hShot1 && hMark > 0 && hT == hMark + 3) shot(mc, "heli_fastrope.png");
                if (hShot1 && hMark > 0 && hT == hMark + 5) {
                    // close to one man on a rope
                    var p = java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                            .filter(e -> e instanceof ethan.warmachines.entity.Soldier so && so.onRope() && e.getY() > ha.getY() + 4 && e.getY() < ha.getY() + 10).findFirst().orElse(null);
                    if (p != null) { hShot2 = true; hX0 = p.getX(); hY0 = p.getY(); hZ0 = p.getZ(); mc.player.setPos(p.getX() + 4.5, p.getY() + 1.0, p.getZ() + 5.5); }
                }
                if (hShot2 && hT > hMark + 5 && hT < hMark + 12) aim(mc, new Vec3(hX0, hY0 + 1.5, hZ0));
                if (hShot2 && hT == hMark + 8) shot(mc, "heli_fastrope_close.png");
                if (hT == hMark + 12 && hShot1) hideHud(mc, false);
                if (hT >= 3 && !hBusy && (gt >= 1200 || (ethan.warmachines.entity.Soldier.paraLanded >= 20 && gt >= 200))) {
                    hBusy = true;
                    hMark2 = hT;
                }
                if (hBusy && hT == hMark2 + 2) server.execute(() -> { hLandPos.clear(); for (var s : hParas) hLandPos.add(s.position()); });
                if (hBusy && hT == hMark2 + 122) {
                    final boolean picOk = hShot1;   // hNext resets the flag before the server runs the check
                    final double mostOut = hMaxY, mostMen = hTop;
                    server.execute(() -> {
                        int alive = 0, landed = 0, slow = 0, moved = 0, full = 0, ropesNow = 0;
                        long worst = 0;
                        for (int i = 0; i < hParas.size(); i++) {
                            var s = hParas.get(i);
                            if (s.isAlive()) alive++;
                            if (s.isAlive() && s.getHealth() >= s.getMaxHealth() - 0.01f) full++;
                            if (s.landedAt >= 0) { landed++; worst = Math.max(worst, s.landedAt - s.jumpedAt); if (s.landedAt - s.jumpedAt > 120) slow++; }
                            if (i < hLandPos.size() && s.position().distanceTo(hLandPos.get(i)) > 2.0) moved++;
                        }
                        for (var h : hFleet) if (h.isAlive() && h.ropesOut()) ropesNow++;
                        double speed = ethan.warmachines.entity.Soldier.ropeTopSpeed * 20;
                        boolean ok = hParas.size() == 20 && alive == 20 && full == 20 && landed == 20 && ethan.warmachines.entity.Soldier.ropeLanded == 20 && slow == 0
                                && ethan.warmachines.entity.Soldier.paraHurt == 0 && ethan.warmachines.entity.Parachute.opened == 0
                                && ethan.warmachines.entity.Helicopter.ropesOut == 5 && ethan.warmachines.entity.Helicopter.ropesIn == 5 && ropesNow == 0
                                && speed >= 6 && speed <= 8 && moved >= 18 && picOk;
                        log((ok ? "PASS" : "FAIL") + " T-H5: " + ethan.warmachines.entity.Helicopter.ropeSlides + " took a fast-rope (want 20), " + ethan.warmachines.entity.Soldier.ropeLanded
                                + " down a rope and " + landed + " of " + hParas.size() + " landed (the slowest " + f1(worst / 20.0) + " s from the door to the ground, want 6 or less), alive " + alive
                                + ", unhurt " + full + " (want 20; hurt on the way down " + ethan.warmachines.entity.Soldier.paraHurt + ", falls the rope took off " + ethan.warmachines.entity.Soldier.ropeFallHurt
                                + "), parachutes " + ethan.warmachines.entity.Parachute.opened + " (want 0); ropes out " + ethan.warmachines.entity.Helicopter.ropesOut + " and in again "
                                + ethan.warmachines.entity.Helicopter.ropesIn + " (want 5 and 5), still out now " + ropesNow + ", seen at once " + (int) mostOut + " helicopters with ropes and " + (int) mostMen
                                + " men on them; slide speed " + f1(speed) + " blocks a second (want 6 to 8); marching 6 s after: " + moved + " moved 2+ blocks (want 18+); the picture: " + picOk);
                        hClear(gp(mc).level());
                    });
                    hNext(mc);
                }
            }
            case 6 -> {   // T-H6: bullets only: x0.5 on the helicopter; the crew safe until it is below 25%; then the crash
                if (hT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    hClear(l);
                    ethan.warmachines.War.setActive(false);
                    hH = ethan.warmachines.entity.Helicopter.spawnGunship(l, hv(110, 16, 40), -90f, false, null);
                    hH.setMode(ethan.warmachines.entity.Helicopter.Mode.HOVER);
                    var d = ethan.warmachines.entity.VillageDefender.spawn(l, hv(130, 0, 40), ethan.warmachines.entity.VillageDefender.Rank.SWORDSMAN, BlockPos.containing(hv(130, 0, 40)), 90f);
                    d.setNoAi(true);
                    hUnits.add(d);
                    np.teleportTo(hv(86, 14, 64).x, hv(86, 14, 64).y, hv(86, 14, 64).z);
                    ethan.warmachines.entity.Helicopter.crashes = 0; ethan.warmachines.entity.Helicopter.ejected = 0;
                    hG0 = l.getGameTime();
                });
                if (hT > 4) { mc.player.getAbilities().flying = true; if (hH != null) aim(mc, hH.position().add(0, 2, 0)); }
                if (hT == 40) server.execute(() -> {
                    var l = gp(mc).level();
                    var h = hH;
                    var src = l.damageSources().mobAttack((net.minecraft.world.entity.LivingEntity) hUnits.get(0));
                    float raw = ethan.warmachines.ModItems.AK.damage * ethan.warmachines.ModItems.SOLDIER_DAMAGE;   // an AK round at the soldiers' factor
                    var pilot = h.aiPilot();
                    float hp0 = h.getHealth(), pilotHp0 = pilot.getHealth(), first = -1;
                    int hits = 0, crewHurtSafe = 0, pilotGoneSafe = 0, crewTriesSafe = 0;
                    boolean hurtBelow = false;
                    for (; hits < 1000 && h.isAlive(); hits++) {
                        h.damageCooldownTime = 0;
                        boolean safe = h.getHealth() >= h.getMaxHealth() * ethan.warmachines.entity.Helicopter.CREW_SAFE;
                        ethan.warmachines.Shooting.SHOOTING = true;
                        try { h.hurtServer(l, src, raw); } finally { ethan.warmachines.Shooting.SHOOTING = false; }
                        if (hits == 0) first = hp0 - h.getHealth();
                        if (safe && h.aiPilot() != pilot) pilotGoneSafe++;
                        // every 5th round goes at the pilot through the open door
                        if (hits % 5 == 0 && h.isAlive() && pilot.isAlive()) {
                            boolean safeNow = h.getHealth() >= h.getMaxHealth() * ethan.warmachines.entity.Helicopter.CREW_SAFE;
                            float before = pilot.getHealth();
                            pilot.damageCooldownTime = 0;
                            ethan.warmachines.Shooting.SHOOTING = true;
                            try { pilot.hurtServer(l, src, 1f); } finally { ethan.warmachines.Shooting.SHOOTING = false; }
                            if (safeNow) { crewTriesSafe++; if (pilot.getHealth() < before) crewHurtSafe++; }
                            else if (pilot.getHealth() < before) hurtBelow = true;
                        }
                    }
                    boolean slowFall = pilot.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING);
                    boolean ok = Math.abs(first - raw * 0.5f) < 0.01f && pilotGoneSafe == 0 && crewHurtSafe == 0 && crewTriesSafe > 5 && hurtBelow && !h.isAlive()
                            && ethan.warmachines.entity.Helicopter.ejected >= 7 && slowFall;
                    hMsg = (ok ? "PASS" : "FAIL") + " T-H6: an AK round (" + f2(raw) + " at the soldiers' x0.7) took " + f2(first) + " HP off the helicopter (want " + f2(raw * 0.5f) + ", x0.5); "
                            + "down after " + hits + " rounds (HP " + f1(hp0) + "); rounds at the pilot while it had 25%+: " + crewTriesSafe + ", hurt him " + crewHurtSafe + " (want 0), pilot lost from his seat "
                            + pilotGoneSafe + " times (want 0); below 25% a round hurt him: " + hurtBelow + "; at 0 HP " + ethan.warmachines.entity.Helicopter.ejected + " crew thrown out (want 7) with slow falling: " + slowFall;
                    hG0 = l.getGameTime();
                });
                if (hT == 52) { hideHud(mc, true); }
                if (hT == 56) shot(mc, "heli_crash_spin.png");
                if (hT == 58) hideHud(mc, false);
                if (hT > 60 && hMsg != null && !hBusy) {
                    boolean gone = hH == null || hH.isRemoved();
                    if (gone || gt > 420) {
                        hBusy = true;
                        final String m = hMsg;
                        server.execute(() -> {
                            var l = gp(mc).level();
                            int air = 0;
                            Vec3 c = hH != null ? hH.position() : hv(110, 0, 40);
                            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (l.getBlockState(BlockPos.containing(c.x + x, ha.getY() - 1, c.z + z)).isAir()) air++;
                            boolean crashed = gone && ethan.warmachines.entity.Helicopter.crashes >= 1;
                            log((m.startsWith("PASS") && crashed ? "PASS" : "FAIL") + m.substring(4) + "; it spun down and blew up on the ground after " + gt + " ticks: " + crashed + " (crater: " + air + " grass blocks gone)");
                            hClear(l);
                        });
                        hNext(mc);
                    }
                }
            }
            case 7 -> {   // T-H7: the Captain called from 300 blocks: here within 60 s, hovers, the player boards; FOLLOW, then ATTACK_CITY
                if (hT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    hClear(l);
                    ethan.warmachines.entity.Helicopter.resetCaptains();
                    ethan.warmachines.War.setActive(false);
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    np.getAbilities().flying = false; np.onUpdateAbilities();
                    np.teleportTo(hv(0, 0, 0).x, hv(0, 0, 0).y, hv(0, 0, 0).z);
                    var g = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(l, EntitySpawnReason.COMMAND);
                    Vec3 gp = hv(95, 0, 30);
                    g.snapTo(gp.x, gp.y, gp.z, 0f, 0f); g.setNoAi(true); g.setPersistenceRequired(); l.addFreshEntity(g); hUnits.add(g);
                    ethan.warmachines.entity.Helicopter.captainLog.clear();
                    hCap = ethan.warmachines.entity.Helicopter.callCaptainFrom(np, hv(-300, 40, 0));
                    hTArrive = hTHover = hTLanded = hTBoard = -1;
                    hG0 = l.getGameTime();
                    log("dbg T-H7 called: " + (hCap != null ? hCap.mode() + " at " + f1(hCap.getX() - hv(0, 0, 0).x) + " east, " + f1(hCap.getY() - ha.getY()) + " up" : "NOTHING"));
                });
                if (hT < 3) return;
                for (String s : ethan.warmachines.entity.Helicopter.captainLog) {
                    if (hTArrive < 0 && s.contains("arrived above the player")) hTArrive = gt;
                    if (hTHover < 0 && s.contains("hovering 3 above")) hTHover = gt;
                    if (hTLanded < 0 && s.contains("landed; waiting")) hTLanded = gt;
                }
                if (hCap != null && hPhase == 0) aim(mc, hCap.position().add(0, 2.5, 0));
                if (hPhase == 0 && hT % 100 == 0) server.execute(() -> { var c = hCap; log("dbg T-H7 t=" + hT + " " + (c == null ? "no captain" : c.debugState() + " alive " + c.isAlive() + " removed " + c.isRemoved() + " at " + f1(c.getX() - ha.getX()) + " east, " + f1(c.getZ() - ha.getZ()) + " south, held for ground " + ethan.warmachines.entity.Helicopter.waitsForGround)); });
                if (hPhase == 0 && hTHover >= 0 && !hShot1) { hShot1 = true; hMark = hT; hideHud(mc, true); }
                if (hPhase == 0 && hShot1 && hT == hMark + 3) shot(mc, "heli_captain_arrives.png");
                if (hPhase == 0 && hShot1 && hT == hMark + 5) hideHud(mc, false);
                if (hPhase == 0 && ((hTLanded >= 0 && gt >= hTLanded + 20) || (hTHover >= 0 && gt >= hTHover + 200) || gt >= 1300)) {
                    hPhase = 1; hMark = hT;
                    server.execute(() -> {
                        var np = gp(mc);
                        boolean in = hCap != null && hCap.board(np, 1);
                        hTBoard = gp(mc).level().getGameTime() - hG0;
                        log("dbg T-H7 boarded seat 1: " + in + " after " + hTBoard + " ticks");
                    });
                }
                if (hPhase == 1 && hT == hMark + 40) server.execute(() -> hCap.order(ethan.warmachines.entity.Helicopter.Order.FOLLOW_PLAYER));
                if (hPhase == 1 && hT == hMark + 240) server.execute(() -> {
                    hMsg = "FOLLOW: mode " + hCap.mode() + ", " + f1(hCap.heightAboveGround()) + " up";
                    // phase 11F: with him aboard, FOLLOW holds where it is in the air (it no longer circles him at 30; he is not
                    // the pilot); full run 2 of phase 14: 9.7 up. In the air is what counts (above the 4-block step-off height)
                    hBusy = hCap.mode() == ethan.warmachines.entity.Helicopter.Mode.FOLLOW && hCap.heightAboveGround() > ethan.warmachines.entity.Helicopter.LOW;
                    ethan.warmachines.War.setActive(true);
                    hShots0 = ethan.warmachines.entity.Helicopter.doorShots;
                    hCap.order(ethan.warmachines.entity.Helicopter.Order.ATTACK_CITY);
                });
                if (hPhase == 1 && hT == hMark + 640) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    var golem = hUnits.get(0);
                    double dg = Math.hypot(hCap.getX() - golem.getX(), hCap.getZ() - golem.getZ());
                    boolean centred = false;
                    for (String s : ethan.warmachines.entity.Helicopter.captainLog) if (s.contains("ATTACK_CITY centred on iron_golem")) centred = true;
                    int shots = ethan.warmachines.entity.Helicopter.doorShots - hShots0;
                    boolean attack = hCap.mode() == ethan.warmachines.entity.Helicopter.Mode.ATTACK && centred && dg < 95 && shots > 0;
                    var again = ethan.warmachines.entity.Helicopter.callCaptain(np);
                    boolean one = again == hCap;
                    boolean arrivedOk = hTArrive >= 0 && hTArrive <= 1200 && (hTHover >= 0 || hTLanded >= 0) && hTBoard >= 0 && np.getVehicle() == hCap;
                    // the cooldown: lost, then called again at once: refused
                    np.stopRiding();
                    hCap.kill(l);
                    var refused = ethan.warmachines.entity.Helicopter.callCaptainFrom(np, hv(-300, 40, 0));
                    ethan.warmachines.War.setActive(false);
                    log((arrivedOk && hBusy && attack && one && refused == null ? "PASS" : "FAIL") + " T-H7: called from 300 blocks, above the player after " + f1(hTArrive / 20.0)
                            + " s (want 60 or less), hovering 3 up at " + f1(hTHover / 20.0) + " s, landed at " + f1(hTLanded / 20.0) + " s, the player in seat 1 at " + f1(hTBoard / 20.0) + " s; "
                            + hMsg + "; ATTACK_CITY: mode " + hCap.mode() + ", centred on the golem " + centred + ", " + f1(dg) + " blocks from it, door gun shots " + shots
                            + "; called again while alive: the same one " + one + "; called right after it was lost: " + (refused == null ? "refused (120 s)" : "ANOTHER CAME"));
                    for (String s : ethan.warmachines.entity.Helicopter.captainLog) log("dbg " + s);
                });
                if (hPhase == 1 && hT == hMark + 760) { server.execute(() -> { hClear(gp(mc).level()); ethan.warmachines.entity.Helicopter.resetCaptains(); }); hNext(mc); }
            }
            case 8 -> {   // T-H8: the pictures (the builder reads each one)
                if (hT == 1) {
                    sPics.clear(); sPic = 0; sPicR = 0; sTaken = false; sShotAt = -1; hBuildPics(mc);
                    server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 5000"));
                }
                if (sPic >= sPics.size()) {
                    StringBuilder b = new StringBuilder();
                    for (var p : sPics) b.append(p[0]).append(' ');
                    log("PASS T-H8: helicopter pictures taken (" + b.toString().trim() + " + heli_door_guns_firing.png heli_fleet_far.png heli_fleet_near.png heli_fastrope.png heli_fastrope_close.png heli_crash_spin.png heli_captain_arrives.png): the builder reads each one");
                    log("dbg T-H perf: server heli avg " + String.format(java.util.Locale.ROOT, "%.3f", ethan.warmachines.PerfStats.SERVER.avgMs("heli")) + " ms, parachute avg "
                            + String.format(java.util.Locale.ROOT, "%.3f", ethan.warmachines.PerfStats.SERVER.avgMs("parachute")) + " ms; client heli-render avg "
                            + String.format(java.util.Locale.ROOT, "%.3f", ethan.warmachines.PerfStats.CLIENT.avgMs("heli-render")) + " ms, chute-render avg "
                            + String.format(java.util.Locale.ROOT, "%.3f", ethan.warmachines.PerfStats.CLIENT.avgMs("chute-render")) + " ms");
                    server.execute(() -> {
                        var np = gp(mc);
                        hClear(np.level());
                        ethan.warmachines.War.setActive(false);
                        np.getAbilities().flying = false; np.onUpdateAbilities();
                        np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                        np.setPermanentlyInvulnerable(true);
                    });
                    hNext(mc);
                    return;
                }
                hPicStep(mc);
            }
            default -> nextStage(mc);
        }
    }

    private static volatile int hMark2;
    private static volatile String hMsg2 = "";
    private static final java.util.List<Vec3> hLandPos = new java.util.concurrent.CopyOnWriteArrayList<>();

    private static ethan.warmachines.entity.Soldier withHelmet(ethan.warmachines.entity.Soldier s) { s.aircrewHelmet(); return s; }

    /** The helicopter pictures: {name, server setup or null, camera {eye, look}, ready, camera 0 first person, the most ticks to wait, hold use}. */
    private void hBuildPics(Minecraft mc) {
        java.util.function.BooleanSupplier now = () -> sPicR > 34;
        // scene A: a crewed gunship parked on the grass, rotor stopped, nose east
        Runnable parked = () -> {
            var np = gp(mc);
            var l = np.level();
            hClear(l);
            ethan.warmachines.War.setActive(false);
            np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            np.getAbilities().flying = true; np.onUpdateAbilities();
            hH = ethan.warmachines.entity.Helicopter.spawnGunship(l, hv(0, 0, 0), -90f, false, null);
            hH.displayPose(0f, 0f, 0f);
        };
        add("heli_side.png", parked, () -> new Vec3[]{hv(0.5, 2.6, 15.5), hv(0.5, 2.3, 0)}, now, 0, 60, false);
        add("heli_front.png", null, () -> new Vec3[]{hv(13, 2.6, 0), hv(0, 2.2, 0)}, now, 0, 60, false);
        add("heli_top.png", null, () -> new Vec3[]{hv(-2.5, 21, 0.5), hv(0, 0, 0)}, now, 0, 60, false);
        add("heli_rear_left.png", null, () -> new Vec3[]{hv(-10.5, 4.5, -9.5), hv(0, 2.2, 0)}, now, 0, 60, false);
        add("heli_cockpit.png", null, () -> new Vec3[]{hv(7.6, 2.9, 2.6), hv(3.7, 1.9, 0.4)}, now, 0, 60, false);
        // scene B: the same in the air, rotor at speed (blur discs), the gunners at the door guns
        Runnable hover = () -> {
            var l = gp(mc).level();
            hClear(l);
            hH = ethan.warmachines.entity.Helicopter.spawnGunship(l, hv(0, 8, 0), -90f, false, null);
            hH.displayPose(1f, 4f, 0f);
        };
        add("heli_three_quarter.png", hover, () -> new Vec3[]{hv(11, 15, 11.5), hv(0, 10, 0)}, now, 0, 60, false);
        add("heli_door_gunners.png", null, () -> new Vec3[]{hv(0.6, 10.6, 7.0), hv(0.6, 9.8, 1.3)}, now, 0, 60, false);
        add("heli_gunner_close.png", null, () -> new Vec3[]{hv(3.9, 10.3, 3.6), hv(1.9, 9.85, 1.4)}, now, 0, 60, false);
        add("heli_hover_below.png", null, () -> new Vec3[]{hv(-9, 2.0, 9), hv(0, 9, 0)}, now, 0, 60, false);
        // scene C: the Captain (black and gold, the white stripe, the tall antenna), parked
        Runnable captain = () -> {
            var np = gp(mc);
            var l = np.level();
            hClear(l);
            ethan.warmachines.entity.Helicopter.resetCaptains();
            hCap = ethan.warmachines.entity.Helicopter.spawnGunship(l, hv(0, 0, 0), -90f, true, null);
            hCap.displayPose(0f, 0f, 0f);
        };
        add("heli_captain.png", captain, () -> new Vec3[]{hv(10.5, 4.5, 11.5), hv(0, 2.4, 0)}, now, 0, 60, false);
        add("heli_captain_left.png", null, () -> new Vec3[]{hv(1.5, 3.2, -15), hv(1, 2.6, 0)}, now, 0, 60, false);
        add("heli_captain_ramp.png", null, () -> new Vec3[]{hv(-10, 3.0, 2.5), hv(-2.5, 1.6, 0)}, now, 0, 60, false);
        // scene D: the crew on foot, facing the camera: the pilot, the Captain's pilot (gold trim), a gunner, a paratrooper
        Runnable crew = () -> {
            var l = gp(mc).level();
            hClear(l);
            ethan.warmachines.entity.Soldier.Kind[] k = {ethan.warmachines.entity.Soldier.Kind.PILOT, ethan.warmachines.entity.Soldier.Kind.PILOT,
                    ethan.warmachines.entity.Soldier.Kind.GUNNER, ethan.warmachines.entity.Soldier.Kind.PARATROOPER};
            int[] v = {0, ethan.warmachines.entity.Soldier.GOLD, 0, 0};
            for (int i = 0; i < 4; i++) {
                Vec3 p = hv(0, 0, -2.4 + 1.6 * i);
                var s = hSoldier(l, p, k[i], v[i]);
                if (i == 2) s.aircrewHelmet();
                s.setNoAi(true);
                s.snapTo(p.x, p.y, p.z, -90f, 0f); s.setYHeadRot(-90f); s.setYBodyRot(-90f);
                hUnits.add(s);
            }
        };
        add("heli_crew.png", crew, () -> new Vec3[]{hv(4.6, 1.7, 0.0), hv(0, 1.1, 0)}, now, 0, 60, false);
        add("heli_crew_back.png", null, () -> new Vec3[]{hv(-4.2, 1.8, 1.0), hv(0, 1.1, 0.8)}, now, 0, 60, false);
    }

    /** One tick of the picture list (as the soldier pictures): set up, place the camera, wait for the moment, take it. */
    private void hPicStep(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        Object[] p = sPics.get(sPic);
        String name = (String) p[0];
        int r = sPicR++;
        int camType = (Integer) p[4];
        int maxWait = (Integer) p[5];
        if (r == 0) {
            sTaken = false; sShotAt = -1;
            if (p[1] != null) server.execute((Runnable) p[1]);
        }
        if (r == 6) {
            @SuppressWarnings("unchecked") var cam = (java.util.function.Supplier<Vec3[]>) p[2];
            server.execute(() -> {
                Vec3[] c = cam.get();
                var np = gp(mc);
                np.teleportTo(c[0].x, c[0].y - 1.62, c[0].z);
                sLook = c[1];
            });
        }
        if (r >= 8) {
            mc.player.getAbilities().flying = true;
            mc.options.setCameraType(camType == 0 ? net.minecraft.client.CameraType.FIRST_PERSON : net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            if (sLook != null) aim(mc, sLook);
            hideHud(mc, true);
        }
        boolean ready = r >= 30 && ((java.util.function.BooleanSupplier) p[3]).getAsBoolean();
        if (!sTaken && (ready || r >= maxWait)) {
            sTaken = true; sShotAt = r;
            shot(mc, name);
            logNearCamera(mc, name);
        }
        if (sTaken && r >= sShotAt + 4) { sPic++; sPicR = 0; }
    }

    // ================================================================== PHASE 8: more units (war spec 08), T-M1..T-M9
    private static int mStage = 0, mT = 0, mPhase = 0, mMark = 0, mSimWas = -1;
    private static volatile long mG0 = -1;
    private static BlockPos ma;   // the field: grass 301 x 81 blocks in the sky
    private static final java.util.List<net.minecraft.world.entity.Entity> mUnits = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static volatile net.minecraft.world.entity.LivingEntity mA, mB, mC;
    private static volatile String mMsg, mMsg2;
    /** T-M4b (phase 11B): the server tick the troops boarded on, and whether the benches were measured (-1 = not yet). */
    private static volatile long mBoardAt = -1;
    private static volatile boolean mBenched;
    private static volatile boolean mBusy, mFlag;
    private static volatile int mI0, mI1, mI2, mI3, mSectors;
    private static volatile float mF0, mF1, mF2, mF3;
    private static volatile long mL0 = -1, mL1 = -1, mL2 = -1, mL3 = -1;
    private static volatile double mD0, mD1;
    private static final java.util.List<Float> mHpA = new java.util.concurrent.CopyOnWriteArrayList<>(), mHpB = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<Long> mTicks = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<String> mHits = new java.util.concurrent.CopyOnWriteArrayList<>();

    private static Vec3 mv(double x, double y, double z) { return new Vec3(ma.getX() + 0.5 + x, ma.getY() + y, ma.getZ() + 0.5 + z); }
    private static BlockPos mb(double x, double z) { return BlockPos.containing(mv(x, 0, z)); }

    private static void mField(net.minecraft.server.level.ServerLevel l) {
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        var dirt = net.minecraft.world.level.block.Blocks.COARSE_DIRT.defaultBlockState();
        var soil = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        for (int x = -40; x <= 260; x++) for (int z = -40; z <= 40; z++) {
            l.setBlock(ma.offset(x, -4, z), STONE, 2);
            for (int y = -3; y <= -2; y++) l.setBlock(ma.offset(x, y, z), soil, 2);
            l.setBlock(ma.offset(x, -1, z), Math.floorMod(x * 7 + z * 13, 11) == 0 ? dirt : grass, 2);
            // open sky over the whole field, not just 10 up: in hills (the full run's field is at y 145) the hillside left over
            // the field caught every trebuchet boulder about 40 up and 20 short of the howitzer (phase 8 full runs 1 and 2)
            int top = Math.max(10, l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, ma.getX() + x, ma.getZ() + z) - ma.getY());
            for (int y = 0; y <= top; y++) if (!l.getBlockState(ma.offset(x, y, z)).isAir()) l.setBlock(ma.offset(x, y, z), AIR, 2);
        }
    }

    /** Mends the field's floor (shell holes) and clears anything standing on it. */
    private static void mMend(net.minecraft.server.level.ServerLevel l, int x0, int x1, int z0, int z1) {
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        var soil = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            l.setBlock(ma.offset(x, -4, z), STONE, 2);
            for (int y = -3; y <= -2; y++) l.setBlock(ma.offset(x, y, z), soil, 2);
            l.setBlock(ma.offset(x, -1, z), grass, 2);
            for (int y = 0; y <= 10; y++) if (!l.getBlockState(ma.offset(x, y, z)).isAir()) l.setBlock(ma.offset(x, y, z), AIR, 2);
        }
    }

    /** Removes everything a phase-8 check made (not the player). */
    private static void mClear(net.minecraft.server.level.ServerLevel l) {
        var box = new net.minecraft.world.phys.AABB(ma).inflate(320, 140, 90);
        for (var e : l.getEntities((net.minecraft.world.entity.Entity) null, box, e -> e instanceof ethan.warmachines.entity.Soldier
                || e instanceof ethan.warmachines.entity.Machine || e instanceof ethan.warmachines.entity.Parachute || e instanceof ethan.warmachines.entity.VillageDefender
                || e instanceof ethan.warmachines.entity.SiegeEngine || e instanceof ethan.warmachines.entity.VillageCleric
                || e instanceof net.minecraft.world.entity.animal.golem.IronGolem || e instanceof ethan.warmachines.entity.Ordnance
                || e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof Zombie
                || e instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow)) {
            for (var p : new java.util.ArrayList<>(e.getPassengers())) if (!(p instanceof net.minecraft.world.entity.player.Player)) p.stopRiding();
            if (e.getVehicle() != null) e.stopRiding();
            e.discard();
        }
        mA = null; mB = null; mC = null; mUnits.clear();
        if (tv != null && tv.isRemoved()) tv = null;
    }

    private static void mWatch(ServerPlayer np, Vec3 at, boolean survival) {
        np.setGameMode(survival ? net.minecraft.world.level.GameType.SURVIVAL : net.minecraft.world.level.GameType.CREATIVE);
        np.getAbilities().flying = !survival; np.onUpdateAbilities();
        np.teleportTo(at.x, at.y, at.z);
    }

    private static ethan.warmachines.entity.Soldier mSoldier(net.minecraft.server.level.ServerLevel l, Vec3 p, ethan.warmachines.entity.Soldier.Kind k, float yaw, boolean still) {
        var s = ethan.warmachines.entity.Soldier.spawn(l, p, k, BlockPos.containing(p), -1);
        s.snapTo(p.x, p.y, p.z, yaw, 0f); s.setYHeadRot(yaw); s.setYBodyRot(yaw);
        if (still) s.setNoAi(true);
        mUnits.add(s);
        return s;
    }

    private static ethan.warmachines.entity.VillageDefender mDef(net.minecraft.server.level.ServerLevel l, Vec3 p, ethan.warmachines.entity.VillageDefender.Rank r, float yaw, boolean still) {
        var d = ethan.warmachines.entity.VillageDefender.spawn(l, p, r, BlockPos.containing(p), yaw);
        d.snapTo(p.x, p.y, p.z, yaw, 0f); d.setYHeadRot(yaw); d.setYBodyRot(yaw);
        if (still) d.setNoAi(true);
        mUnits.add(d);
        return d;
    }

    private static <T extends net.minecraft.world.entity.Mob> T mMob(net.minecraft.world.entity.EntityType<T> type, net.minecraft.server.level.ServerLevel l, Vec3 p, float yaw) {
        T m = type.create(l, EntitySpawnReason.COMMAND);
        m.snapTo(p.x, p.y, p.z, yaw, 0f); m.setYHeadRot(yaw); m.setYBodyRot(yaw);
        m.setPersistenceRequired();
        l.addFreshEntity(m);
        mUnits.add(m);
        return m;
    }

    private void mNext(Minecraft mc) {
        serverHold = null;
        for (var k : new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight, mc.options.keyJump,
                mc.options.keySprint, mc.options.keyShift, mc.options.keyUse}) k.setDown(false);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        hideHud(mc, false);
        mStage++; mT = 0; mPhase = 0; mMark = 0; mMsg = null; mMsg2 = null; mBusy = false; mFlag = false;
        mI0 = mI1 = mI2 = mI3 = 0; mF0 = mF1 = mF2 = mF3 = 0f; mL0 = mL1 = mL2 = mL3 = -1; mD0 = mD1 = 0; mSectors = 0;
        mHpA.clear(); mHpB.clear(); mTicks.clear(); mHits.clear();
        var sv = mc.getSingleplayerServer();
        sv.execute(() -> sv.getCommands().performPrefixedCommand(sv.createCommandSourceStack().withSuppressedOutput(), "time set 5000"));
    }

    private static float maxGain(java.util.List<Float> hp, int window) {
        float best = 0f;
        for (int i = window; i < hp.size(); i++) best = Math.max(best, hp.get(i) - hp.get(i - window));
        return best;
    }

    /** Ticks a second over the recorded server ticks, and the most it fell behind 50 ms a tick (ms). */
    private static double[] mTps(java.util.List<Long> ticks, int last) {
        java.util.List<Long> ts = new java.util.ArrayList<>(ticks);
        int from = Math.max(0, ts.size() - last);
        if (ts.size() < from + 2) return new double[]{0, 0};
        double tps = (ts.size() - 1 - from) / ((ts.get(ts.size() - 1) - ts.get(from)) / 1e9);
        double behind = 0;
        for (int i = from + 1; i < ts.size(); i++) behind = Math.max(behind, (ts.get(i) - ts.get(from)) / 1e6 - (i - from) * 50.0);
        return new double[]{tps, behind};
    }

    private void moreTests(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        mT++;
        // a busy server may run a stage's setup a few client ticks late: until it has stored the stage's start tick, gt stays 0
        // (the third run's T-M4b climb and T-M6a judged the new stage against the last one's start and closed at once)
        if (mT == 1) mG0 = -1;
        long gt = mT > 2 && mG0 >= 0 ? server.overworld().getGameTime() - mG0 : 0;
        switch (mStage) {
            case 0 -> {   // the field (far units need the simulation distance: 12 chunks while these checks run)
                if (mT == 1) {
                    mSimWas = mc.options.simulationDistance().get();
                    mc.options.simulationDistance().set(12);
                    server.execute(() -> {
                        var np = gp(mc);
                        var l = np.level();
                        dropVehicle(np);
                        clearCrew();
                        if (ethan.warmachines.Doom.isDoom(np)) ethan.warmachines.Doom.deactivate(np, false);
                        ethan.warmachines.War.setActive(false);
                        ethan.warmachines.War.setCity(null, null);
                        ma = va.offset(0, 0, 420);
                        mField(l);
                        mClear(l);
                        np.getInventory().clearContent();
                        np.setPermanentlyInvulnerable(true);
                        mWatch(np, mv(0, 0, -8), true);
                        log("phase 8 field at " + ma + " (" + ethan.warmachines.client.MotorMesh.triangles() + " triangles in the Humvee, truck and howitzer meshes, "
                                + ethan.warmachines.client.EngineMesh.triangles() + " in the ballista, trebuchet, bow and staff, "
                                + ethan.warmachines.client.SpecialistMesh.triangles() + " in the medic, sniper and engineer gear)");
                    });
                }
                if (mT == 100) { log("dbg phase 8: simulation distance " + server.getPlayerList().getSimulationDistance() + " (was " + mSimWas + ")"); mNext(mc); }
            }
            case 1 -> {   // T-M1: the medic heals a hurt soldier and the player, within 5 s of reaching each; at most 6 every 20 ticks
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(12, 0, 4), true);
                    np.setHealth(8f);
                    np.getFoodData().setFoodLevel(17);   // no natural healing (18+), no starving
                    // phase 11E: the mod now keeps the hunger bar full every tick (Ethan), so food 17 no longer stops natural healing:
                    // the game rule does (set back after the check)
                    mc.getSingleplayerServer().getCommands().performPrefixedCommand(mc.getSingleplayerServer().createCommandSourceStack(), "gamerule natural_health_regeneration false");
                    var hurt = mSoldier(l, mv(12, 0, -4), ethan.warmachines.entity.Soldier.Kind.RIFLEMAN, 90f, true);
                    hurt.setHealth(6f);
                    var medic = mSoldier(l, mv(-6, 0, 0), ethan.warmachines.entity.Soldier.Kind.MEDIC, -90f, false);
                    mA = medic; mB = hurt;
                    // looked up by UUID each tick: in runs 2-4 the new field's chunk unloaded both on their first tick
                    // (removed UNLOADED_TO_CHUNK) and loaded them again as new objects, which the old references never saw
                    final java.util.UUID medicId = medic.getUUID(), hurtId = hurt.getUUID();
                    holdOnServer(sv -> {
                        var p = sv.getPlayerList().getPlayers().get(0);
                        long now = sv.overworld().getGameTime() - mG0;
                        if (!(sv.overworld().getEntity(medicId) instanceof ethan.warmachines.entity.Soldier me) || !(sv.overworld().getEntity(hurtId) instanceof ethan.warmachines.entity.Soldier hu)) {
                            if (mI3 == 0) { mI3 = 1; log("dbg T-M1 at t" + now + " the medic or the soldier is not in the world (" + medic.getRemovalReason() + ", " + medicId + ")"); }
                            return;
                        }
                        if (me != medic && mI2 == 0) { mI2 = 1; log("dbg T-M1 at t" + now + " the medic is back in the world (loaded again with his chunk)"); }
                        mHpA.add(hu.getHealth()); mHpB.add(p.getHealth());
                        if (mL0 < 0 && me.distanceTo(hu) <= ethan.warmachines.entity.Soldier.MEDIC_REACH + 0.3) mL0 = now;
                        if (mL1 < 0 && me.distanceTo(p) <= ethan.warmachines.entity.Soldier.MEDIC_REACH + 0.3) mL1 = now;
                        int n = mHpA.size();
                        if (mL2 < 0 && n > 1 && mHpA.get(n - 1) > mHpA.get(n - 2)) mL2 = now;
                        if (mL3 < 0 && n > 1 && mHpB.get(n - 1) > mHpB.get(n - 2)) mL3 = now;
                        if (now % 80 == 0 && now <= 320)
                            log("dbg T-M1 t" + now + " medic at " + f1(me.getX() - ma.getX()) + "," + f1(me.getY() - ma.getY()) + "," + f1(me.getZ() - ma.getZ())
                                    + " alive " + me.isAlive() + " noAi " + me.isNoAi() + " to soldier " + f1(me.distanceTo(hu)) + " to player " + f1(me.distanceTo(p))
                                    + " player at " + f1(p.getX() - ma.getX()) + "," + f1(p.getY() - ma.getY()) + "," + f1(p.getZ() - ma.getZ()) + " creative " + p.isCreative()
                                    + " reachedAt " + me.reachedAt + " firstHeal " + me.firstHealAt + " gave " + f1(me.healGiven) + " soldier hp " + f1(hu.getHealth()) + "/" + f1(hu.getMaxHealth())
                                    + " nav done " + me.getNavigation().isDone());
                    });
                    mG0 = l.getGameTime();
                });
                if (mT >= 3 && (gt >= 600 || (mHpA.size() > 0 && mHpA.get(mHpA.size() - 1) >= 20f && mHpB.get(mHpB.size() - 1) >= 20f && gt > 60))) {
                    serverHold = null;
                    float gA = maxGain(mHpA, 20), gB = maxGain(mHpB, 20);
                    long dA = mL2 - mL0, dB = mL3 - mL1;
                    float endA = mHpA.isEmpty() ? 0 : mHpA.get(mHpA.size() - 1), endB = mHpB.isEmpty() ? 0 : mHpB.get(mHpB.size() - 1);
                    boolean ok = mL0 >= 0 && mL1 >= 0 && mL2 >= 0 && mL3 >= 0 && dA <= 100 && dB <= 100 && gA <= 6.01f && gB <= 6.01f && endA >= 20f && endB >= 20f;
                    log((ok ? "PASS" : "FAIL") + " T-M1: the medic reached the hurt soldier (6 HP) at tick " + mL0 + " and healed him at " + mL2 + " (" + f1(dA / 20.0)
                            + " s, want 5 or less), the player (8 HP) at " + mL1 + " and healed him at " + mL3 + " (" + f1(dB / 20.0) + " s); the most either got in 20 ticks: "
                            + f1(gA) + " and " + f1(gB) + " (want 6 or less); they ended at " + f1(endA) + " and " + f1(endB) + " HP (want 20) after " + gt + " ticks");
                    server.execute(() -> { mc.getSingleplayerServer().getCommands().performPrefixedCommand(mc.getSingleplayerServer().createCommandSourceStack(), "gamerule natural_health_regeneration true"); gp(mc).getFoodData().setFoodLevel(20); gp(mc).setHealth(20f); mClear(gp(mc).level()); });
                    mNext(mc);
                }
            }
            case 2 -> {   // T-M2: the sniper: a zombie at 180 dies within 5 shots; a knight at 100: each hit logged against 14 x his armour
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(90, 20, -12), false);
                    var z = mMob(net.minecraft.world.entity.EntityTypes.ZOMBIE, l, mv(180, 0, 0), 90f);
                    z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                    z.setNoAi(true);
                    var s = mSoldier(l, mv(0, 0, 0), ethan.warmachines.entity.Soldier.Kind.SNIPER, -90f, false);
                    s.orderTarget(z);
                    mA = s; mB = z;
                    mI0 = ethan.warmachines.entity.Soldier.sniperShots; mI1 = ethan.warmachines.entity.Soldier.sniperHits;
                    mF0 = z.getHealth();
                    mG0 = l.getGameTime();
                    // the field's first ticks can unload both with their chunk and load them again as new objects (phase 8's
                    // fifth debug run: the old zombie read "not alive" with 20 HP): follow them by UUID and keep the order on
                    final java.util.UUID zid = z.getUUID(), sid = s.getUUID();
                    holdOnServer(sv -> {
                        if (mPhase != 0) return;
                        var lv = sv.overworld();
                        if (lv.getEntity(zid) instanceof net.minecraft.world.entity.LivingEntity zz && zz != mB) {
                            log("dbg T-M2a the zombie is back in the world (loaded again with his chunk)");
                            mB = zz;
                        }
                        if (lv.getEntity(sid) instanceof ethan.warmachines.entity.Soldier ss && ss != mA) {
                            log("dbg T-M2a the sniper is back in the world (loaded again with his chunk)");
                            mA = ss;
                        }
                        if (mA instanceof ethan.warmachines.entity.Soldier ss && mB != null && !mB.isRemoved() && ss.target() != mB) ss.orderTarget(mB);
                    });
                });
                if (mT < 3) return;
                if (mPhase == 0) {
                    var z = mB;
                    if (z == null) return;
                    // killed = dying or removed as KILLED; removed any other way (unloaded) is not a kill
                    boolean dead = z.isDeadOrDying() || z.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.KILLED;
                    if (dead || gt >= 900) {
                        int shots = ethan.warmachines.entity.Soldier.sniperShots - mI0, hits = ethan.warmachines.entity.Soldier.sniperHits - mI1;
                        log((dead && shots <= 5 ? "PASS" : "FAIL") + " T-M2a: the sniper killed a zombie 180 blocks away: " + dead + " with " + shots + " shots (want 5 or fewer), "
                                + hits + " hits, the last for " + f1(ethan.warmachines.entity.Soldier.lastSniperHit) + " HP, after " + gt + " ticks");
                        mPhase = 1; mMark = mT;
                        final var zombie = mB;
                        mB = null;
                        server.execute(() -> {
                            var l = gp(mc).level();
                            if (zombie != null) zombie.discard();
                            // facing away: a knight facing the shot takes it on his shield (1.35 a hit in the second run); this is the armour alone
                            var k = mDef(l, mv(100, 0, 0), ethan.warmachines.entity.VillageDefender.Rank.KNIGHT, -90f, true);
                            mB = k;
                            ((ethan.warmachines.entity.Soldier) mA).orderTarget(k);
                            mF0 = k.getHealth();
                            mI0 = ethan.warmachines.entity.Soldier.sniperShots;
                            float armour = k.getArmorValue(), tough = (float) k.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS);
                            float dmg = ethan.warmachines.ModItems.SNIPER_RIFLE.damage * ethan.warmachines.ModItems.SOLDIER_DAMAGE;   // the AI does the profile damage x SOLDIER_DAMAGE
                            float f = net.minecraft.util.Mth.clamp(armour - dmg / (2f + tough / 4f), armour * 0.2f, 20f);
                            mF1 = dmg * (1f - f / 25f);
                            mMsg = "facing away, armour " + f1(armour) + ", toughness " + f1(tough);
                            final var kk = k;
                            holdOnServer(sv -> {
                                float h = kk.isAlive() ? kk.getHealth() : 0f;
                                if (h < mF0 - 0.01f) { mHits.add(f2(mF0 - h)); mF0 = h; }
                            });
                        });
                    }
                    return;
                }
                if (mPhase == 1) {
                    var k = mB;
                    if (k == null) return;
                    boolean dead = !k.isAlive();
                    if (dead || mT - mMark >= 700 || mHits.size() >= 3) {
                        serverHold = null;
                        boolean each = !mHits.isEmpty();
                        for (String h : mHits) if (Math.abs(Double.parseDouble(h) - mF1) > Math.max(0.6, mF1 * 0.15) && !(dead && h.equals(mHits.get(mHits.size() - 1)))) each = false;
                        int shots = ethan.warmachines.entity.Soldier.sniperShots - mI0;
                        log((each && mHits.size() >= 2 ? "PASS" : "FAIL") + " T-M2b: the sniper at a knight 100 blocks away (" + mMsg + "): " + shots + " shots, hits took " + mHits
                                + " HP each (" + f1(ethan.warmachines.ModItems.SNIPER_RIFLE.damage) + " x " + ethan.warmachines.ModItems.SOLDIER_DAMAGE + " for an AI sniper = " + f1(ethan.warmachines.ModItems.SNIPER_RIFLE.damage * ethan.warmachines.ModItems.SOLDIER_DAMAGE) + ", after his armour: want " + f2(mF1) + "; the killing hit may be less: what was left)");
                        server.execute(() -> mClear(gp(mc).level()));
                        mNext(mc);
                    }
                }
            }
            case 3 -> {   // T-M2c: the player's sniper rifle: R held fires the whole magazine (8 since 13 Oct) 40 ticks apart, reloads in 60, fires again
                var gun = ethan.warmachines.ModItems.SNIPER_RIFLE;
                mc.player.setYRot(-90f); mc.player.setXRot(-35f);
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    mClear(np.level());
                    mWatch(np, mv(0, 0, 0), true);
                    np.getInventory().clearContent();
                    np.getInventory().setItem(0, new ItemStack(gun));
                    np.getInventory().setSelectedSlot(0);
                    ethan.warmachines.Weapons.refill(np);
                });
                if (mT == 4) mc.player.getInventory().setSelectedSlot(0);
                if (mT == 10) {
                    mI0 = fired(); mI1 = ethan.warmachines.Weapons.reloadsStarted; mI2 = ethan.warmachines.Weapons.reloadsDone; mI3 = ethan.warmachines.Weapons.dryClicks;
                    mL0 = -1; mFlag = true;
                    mc.options.keyUse.setDown(true);
                    holdOnServer(sv -> { var pl = sv.getPlayerList().getPlayers(); if (!pl.isEmpty()) ethan.warmachines.Weapons.handleFire(pl.get(0)); });
                    mPhase = 1; mMark = mT;
                }
                if (mPhase == 0) return;
                int f = fired() - mI0;
                if (mPhase == 1) {
                    if (f >= 1 && mL0 < 0) mL0 = ethan.warmachines.Weapons.lastShotAt - (long) (f - 1) * gun.cooldownTicks;
                    if (ethan.warmachines.Weapons.reloadsStarted > mI1) { mF0 = f; mPhase = 2; mMark = mT; return; }
                    if (mT - mMark > gun.magazine * gun.cooldownTicks * 2 + 60) { log("FAIL T-M2c: the sniper rifle never ran empty (fired " + f + ")"); mNext(mc); }
                    return;
                }
                if (mPhase == 2) {
                    int t = mT - mMark;
                    if (t < 57 && f != (int) mF0 && ethan.warmachines.Weapons.reloadsDone == mI2) mFlag = false;
                    if (t == 75) {
                        var np = gp(mc);
                        var a = ethan.warmachines.Weapons.ammo(np, gun);
                        boolean reloaded = ethan.warmachines.Weapons.reloadsDone > mI2;
                        long took = ethan.warmachines.Weapons.lastReloadTicks;
                        int again = f - (int) mF0;
                        long serverTicks = a.reloadStartedAt - mL0;
                        boolean ok = Math.abs(serverTicks - (long) (gun.magazine - 1) * gun.cooldownTicks) <= 2 && (int) mF0 == gun.magazine && mFlag && reloaded && Math.abs(took - 60) <= 1 && again > 0;
                        log((ok ? "PASS" : "FAIL") + " T-M2c: the player's sniper rifle (damage " + f1(gun.damage) + ", every " + gun.cooldownTicks + " ticks) with R held fired " + (int) mF0
                                + " of " + gun.magazine + " in " + serverTicks + " server ticks first to last (want " + (gun.magazine - 1) * gun.cooldownTicks + "), nothing while reloading: " + mFlag
                                + ", reloaded in " + took + " ticks (want 60), then fired " + again + " more (magazine " + a.inMag + "/" + gun.magazine + ")");
                        mNext(mc);
                    }
                }
            }
            case 4 -> {   // T-M3: the engineer mends a tank 100 HP in 10 s; builds a sandbag wall that stops a bullet's line; walls come down
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    np.getInventory().clearContent();
                    mWatch(np, mv(-4, 12, 14), false);
                    var t = ethan.warmachines.ModEntities.TANK.create(l, EntitySpawnReason.COMMAND);
                    Vec3 p = mv(0, 0, 0);
                    t.snapTo(p.x, p.y, p.z, -90f, 0f);
                    l.addFreshEntity(t);
                    t.setHealth(t.getMaxHealth() - 160f);
                    mA = t;
                    mB = mSoldier(l, mv(-16, 0, 5), ethan.warmachines.entity.Soldier.Kind.ENGINEER, -90f, false);
                    final var tank = t;
                    holdOnServer(sv -> mHpA.add(tank.getHealth()));
                    mF0 = ethan.warmachines.entity.Soldier.totalRepairGiven;
                    mG0 = l.getGameTime();
                });
                if (mT < 3) return;
                if (mPhase == 0) {
                    int first = -1;
                    for (int i = 1; i < mHpA.size(); i++) if (mHpA.get(i) > mHpA.get(i - 1)) { first = i; break; }
                    if ((first >= 0 && mHpA.size() >= first + 201) || gt >= 900) {
                        serverHold = null;
                        float gain = first >= 0 ? mHpA.get(Math.min(mHpA.size() - 1, first + 199)) - mHpA.get(first - 1) : 0f;
                        log((gain >= 100f ? "PASS" : "FAIL") + " T-M3a: the engineer walked 16 blocks to a tank 160 HP down and mended " + f1(gain)
                                + " HP in the 10 s from his first weld (want 100+; first weld at tick " + first + ")");
                        mPhase = 1; mMark = mT;
                        server.execute(() -> {
                            var l = gp(mc).level();
                            if (mA != null) mA.discard();
                            ethan.warmachines.Sandbags.reset();
                            var e = (ethan.warmachines.entity.Soldier) mB;
                            e.teleportTo(mv(-16, 0, 5).x, mv(-16, 0, 5).y, mv(-16, 0, 5).z);
                            ethan.warmachines.War.setActive(true);
                            e.advance(mv(14, 0, 5));
                            mI0 = ethan.warmachines.entity.Soldier.walls;
                        });
                    }
                    return;
                }
                if (mPhase == 1) {
                    if (ethan.warmachines.Sandbags.built > 0 && !mBusy) {
                        mBusy = true;
                        server.execute(() -> {
                            var l = gp(mc).level();
                            ethan.warmachines.War.setActive(false);
                            if (mB != null) mB.discard();
                            var blocks = new java.util.ArrayList<>(ethan.warmachines.Sandbags.LAST);
                            double cx = 0, cz = 0, cy = 1e9;
                            for (var b : blocks) { cx += b.getX() + 0.5; cz += b.getZ() + 0.5; cy = Math.min(cy, b.getY()); }
                            cx /= blocks.size(); cz /= blocks.size();
                            // a bullet's line at chest height across the wall (along +x, the way he advanced)
                            Vec3 a = new Vec3(cx - 5, cy + 1.3, cz), b = new Vec3(cx + 5, cy + 1.3, cz);
                            var hit = l.clip(new net.minecraft.world.level.ClipContext(a, b, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, gp(mc)));
                            boolean stops = hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && blocks.contains(hit.getBlockPos());
                            mI1 = blocks.size();
                            mMsg = blocks.size() + " blocks (" + l.getBlockState(blocks.get(0)).getBlock().getName().getString() + " under " + l.getBlockState(blocks.get(blocks.size() - 1)).getBlock().getName().getString()
                                    + ") at " + f1(cx - mv(0, 0, 0).x) + " east, " + f1(cz - mv(0, 0, 0).z) + " south; a line at chest height across it stops on it: " + stops;
                            mFlag = stops;
                            ethan.warmachines.Sandbags.lifeTicks = 60;
                            mL0 = l.getGameTime();
                            mI2 = ethan.warmachines.Sandbags.decayed;
                        });
                        mMark = mT;
                    }
                    if (mBusy && mT - mMark == 30) { hideHud(mc, true); server.execute(() -> { var np = gp(mc); np.teleportTo(mv(-4, 3.5, 8).x, mv(-4, 3.5, 8).y - 1.62, mv(-4, 3.5, 8).z); }); }
                    if (mBusy && mT - mMark > 32 && mT - mMark < 40 && !ethan.warmachines.Sandbags.LAST.isEmpty()) { var b = ethan.warmachines.Sandbags.LAST.get(0); aim(mc, new Vec3(b.getX() + 0.5, b.getY() + 0.6, b.getZ() + 2.5)); }
                    if (mBusy && mT - mMark == 40) { shot(mc, "more_sandbags.png"); hideHud(mc, false); }
                    if (mBusy && (ethan.warmachines.Sandbags.alive() == 0 || mT - mMark > 500)) {
                        int dec = ethan.warmachines.Sandbags.decayed - mI2;
                        boolean built = ethan.warmachines.entity.Soldier.walls - mI0 >= 1;
                        log((built && mFlag && dec == mI1 && ethan.warmachines.Sandbags.alive() == 0 ? "PASS" : "FAIL") + " T-M3b: the engineer advancing in war built a sandbag wall: " + mMsg
                                + "; with its life cut to 3 s it came down a block a second: " + dec + " of " + mI1 + " gone after " + (mT - mMark) + " ticks (picture more_sandbags.png)");
                        ethan.warmachines.Sandbags.lifeTicks = 6000;
                        server.execute(() -> mClear(gp(mc).level()));
                        mNext(mc);
                    } else if (!mBusy && mT - mMark > 900) {
                        log("FAIL T-M3b: no sandbag wall in 45 s of advancing in war");
                        ethan.warmachines.War.setActive(false);
                        server.execute(() -> mClear(gp(mc).level()));
                        mNext(mc);
                    }
                }
            }
            case 5 -> {   // T-M4a: the player at the gun Humvee's gun: turns all the way round, tilts -10..+60, fires; the barrels spin
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(0, 0, 4), true);
                    var h = ethan.warmachines.entity.Humvee.spawn(l, mv(0, 0, 0), -90f, true, ethan.warmachines.entity.Humvee.TAN, false, 0);
                    mA = h;
                    boolean in = h.board(np, ethan.warmachines.entity.Humvee.GUNNER);
                    log("dbg T-M4a boarded the gun: " + in + " seat " + h.seatOf(np));
                    mF0 = 999f; mF1 = -999f;
                    mI0 = ethan.warmachines.entity.Humvee.playerShots;
                    final var hv = h;
                    holdOnServer(sv -> {
                        if (hv.gunner() == null) return;
                        float y = hv.gunYawRel();
                        mSectors |= 1 << (int) Math.floor(Math.floorMod((int) Math.floor(y + 22.5f), 360) / 45f);
                        mF0 = Math.min(mF0, hv.gunPitch()); mF1 = Math.max(mF1, hv.gunPitch());
                    });
                });
                if (mT < 20) return;
                int t = mT - 20;
                float yaw0 = -90f;
                if (t <= 80) { mc.player.setYRot(yaw0 + t * 4.5f); mc.player.setXRot(0f); }
                if (t > 80 && t <= 100) { mc.player.setYRot(yaw0); mc.player.setXRot(-80f); }   // past the top stop: held at 60 up
                if (t > 100 && t <= 120) mc.player.setXRot(30f);                                   // past the bottom stop: held at 10 down
                if (t == 121) { mc.player.setXRot(-8f); mc.player.setYRot(yaw0 + 30f); mc.options.keyUse.setDown(true); }
                // phase 11B: the drawn angle 4 ticks apart, or (a busy server shows the firing late; a slow client runs
                // several ticks in one frame) the first different one drawn up to 14 ticks later, the use key still held
                if (t == 135) mF2 = ethan.warmachines.client.TransportRenderer.lastSpin;
                if (t >= 139 && t <= 149 && (t == 139 || Math.abs(mF2 - mF3) <= 0.05f)) mF3 = ethan.warmachines.client.TransportRenderer.lastSpin;
                if (t == 137) { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); }
                if (t == 142) shot(mc, "more_humvee_player_gun.png");
                if (t == 150) {
                    mc.options.keyUse.setDown(false);
                    mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                    int shots = ethan.warmachines.entity.Humvee.playerShots - mI0;
                    boolean all = mSectors == 0xFF;
                    boolean tilt = Math.abs(mF0 + 60f) < 0.6f && Math.abs(mF1 - 10f) < 0.6f;
                    boolean spun = Math.abs(mF2 - mF3) > 0.05f;
                    log((all && tilt && shots > 0 && spun ? "PASS" : "FAIL") + " T-M4a: the player at the gun Humvee's gun: it turned through all 8 compass sectors: " + all
                            + " (" + Integer.toBinaryString(mSectors) + "); tilt held between " + f1(-mF0) + " up and " + f1(mF1) + " down (want 60 and 10); the use key fired "
                            + shots + " rounds; the barrels' drawn angle " + f2(mF2) + " then " + f2(mF3) + " 4 to 14 ticks later (want different: spinning)");
                    server.execute(() -> { dropVehicle(gp(mc)); mClear(gp(mc).level()); });
                    mNext(mc);
                }
            }
            case 6 -> {   // T-M4a: a soldier gunner kills a target 60 blocks off
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(-12, 14, 26), false);
                    var h = ethan.warmachines.entity.Humvee.spawn(l, mv(0, 0, 0), -90f, true, ethan.warmachines.entity.Humvee.OLIVE, true, 0);
                    mA = h;
                    mB = mDef(l, mv(0, 0, 60), ethan.warmachines.entity.VillageDefender.Rank.SWORDSMAN, 180f, true);
                    mI0 = ethan.warmachines.entity.Humvee.aiShots;
                    ethan.warmachines.War.setActive(true);
                    mG0 = l.getGameTime();
                });
                if (mT < 3) return;
                if (mT > 6) aim(mc, mv(0, 2, 20));
                boolean dead = mB != null && !mB.isAlive();
                if (dead || gt >= 800) {
                    int shots = ethan.warmachines.entity.Humvee.aiShots - mI0;
                    log((dead ? "PASS" : "FAIL") + " T-M4a: the soldier at the gun killed a swordsman 60 blocks off: " + dead + " after " + gt + " ticks and " + shots + " rounds"
                            + (dead ? "" : " (he still has " + f1(mB == null ? -1 : mB.getHealth()) + " of " + f1(mB == null ? -1 : mB.getMaxHealth()) + ")"));
                    ethan.warmachines.War.setActive(false);
                    server.execute(() -> mClear(gp(mc).level()));
                    mNext(mc);
                }
            }
            case 7 -> {   // T-M4b: the troop Humvee: in from the open back, 6 aboard (2 + 2 on the benches), 100 blocks driven, unloaded
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mMend(l, -40, 120, -6, 6);
                    var h = ethan.warmachines.entity.Humvee.spawn(l, mv(-30, 0, 0), -90f, false, ethan.warmachines.entity.Humvee.TAN, false, 0);
                    mA = h;
                    mWatch(np, mv(-33.7, 0, 0), true);
                    np.setYRot(-90f);
                });
                if (mT < 3) return;
                if (mPhase == 0) {
                    if (mT >= 10 && mT < 16) aim(mc, mv(-31.6, 1.2, 0));
                    if (mT == 14) mc.options.keyUse.setDown(true);
                    if (mT == 16) mc.options.keyUse.setDown(false);
                    if (mT == 26) { mBoardAt = -1; mBenched = false; mMsg = null; server.execute(() -> {
                        var np = gp(mc);
                        var h = (ethan.warmachines.entity.Humvee) mA;
                        int s = h.seatOf(np);
                        mI0 = s;
                        np.stopRiding();
                        h.board(np, 0);
                        java.util.List<ethan.warmachines.entity.Soldier> troops = new java.util.ArrayList<>();
                        for (int i = 0; i < 5; i++) troops.add(mSoldier(np.level(), mv(-34, 0, 3), ethan.warmachines.entity.Soldier.Kind.RIFLEMAN, -90f, false));
                        mI1 = h.load(troops);
                        mBoardAt = np.level().getGameTime();
                    }); }
                    // the benches measured 4 server ticks after boarding: on the boarding tick they still stand where they were made
                    // (phase 11B: this was "4 client frames later", and under load both ran in the same server tick: all four
                    // benches read x 2.50, the very spot the riflemen were made at)
                    if (mT >= 30 && !mBenched && mBoardAt >= 0 && server.overworld().getGameTime() >= mBoardAt + 4) { mBenched = true; server.execute(() -> {
                        var np = gp(mc);
                        var h = (ethan.warmachines.entity.Humvee) mA;
                        int s = mI0, n = mI1;
                        int left = 0, right = 0;
                        boolean walls = true;
                        StringBuilder sb = new StringBuilder();
                        for (int k = 2; k <= 5; k++) {
                            var o = h.occupant(k);
                            if (o == null) continue;
                            double[] m = h.worldToMesh(o.position());
                            if (m[0] < 0) left++; else right++;
                            walls &= Math.abs(m[0]) > 0.7;
                            sb.append(" seat ").append(k).append(" x ").append(f2(m[0])).append(" facing ").append(f1(net.minecraft.util.Mth.wrapDegrees(o.getYRot() - h.getYRot())));
                        }
                        mI2 = h.getPassengers().size();
                        mFlag = left == 2 && right == 2 && walls && h.occupant(1) != null && h.getControllingPassenger() == np;
                        mMsg = "use from behind put the player in seat " + s + " (want a bench seat 2..5: in from the open back); then 5 riflemen loaded " + n + ", "
                                + mI2 + " aboard with the player driving; benches: " + left + " left, " + right + " right (want 2 + 2, against the walls):" + sb;
                        mD0 = h.getX();
                    }); }
                    if (!mBenched || mMsg == null) { if (mT > 300) { mMsg = "the benches were never measured (boarded at " + mBoardAt + ")"; mFlag = false; mBenched = true; } else return; }
                    if (mMark < 0 || mMark < 26) mMark = mT;   // the picture and the drive follow the measurement
                    int bt = mT - mMark;
                    if (bt == 2) {
                        hideHud(mc, true);
                        mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                        mc.player.setYRot(90f); mc.player.setXRot(18f);
                    }
                    if (bt == 8) shot(mc, "more_humvee_troop_loaded.png");
                    if (bt == 10) { hideHud(mc, false); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mPhase = 1; mMark = mT; mc.player.setYRot(-90f); mc.player.setXRot(10f); mc.options.keyUp.setDown(true); }
                    return;
                }
                if (mPhase == 1) {
                    mc.player.setYRot(-90f);
                    var v = mc.player.getVehicle();
                    double went = v == null ? 0 : v.getX() - mD0;
                    if (went >= 100 || mT - mMark > 400) {
                        mc.options.keyUp.setDown(false);
                        mD1 = went;
                        mPhase = 2; mMark = mT;
                    }
                    return;
                }
                if (mPhase == 2 && mT - mMark == 30) server.execute(() -> {
                    var h = (ethan.warmachines.entity.Humvee) mA;
                    int aboard = h.soldiersAboard().size();
                    int out = h.unload(null);
                    int standing = 0;
                    for (var u : mUnits) if (u instanceof ethan.warmachines.entity.Soldier so && so.getVehicle() == null && so.isAlive()) standing++;
                    boolean ok = mI0 >= 2 && mI0 <= 5 && mI1 == 5 && mI2 == 6 && mFlag && mD1 >= 100 && aboard == 5 && out == 5 && standing == 5;
                    log((ok ? "PASS" : "FAIL") + " T-M4b: troop Humvee: " + mMsg + "; drove " + f1(mD1) + " blocks with " + aboard + " soldiers still aboard (want 100+, 5); unloaded "
                            + out + ", " + standing + " standing on the ground (want 5; picture more_humvee_troop_loaded.png)");
                    dropVehicle(gp(mc));
                    mClear(gp(mc).level());
                });
                if (mPhase == 2 && mT - mMark == 40) mNext(mc);
            }
            case 8 -> {   // T-M4b: both Humvees climb a 3-block step by themselves (AI driving)
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mMend(l, -10, 60, -8, 8);
                    for (int x = 14; x <= 40; x++) for (int z = -8; z <= 8; z++) for (int y = 0; y <= 2; y++) l.setBlock(ma.offset(x, y, z), STONE, 2);
                    mWatch(np, mv(6, 6, 14), false);
                    mA = ethan.warmachines.entity.Humvee.spawn(l, mv(2, 0, 0), -90f, mPhase == 0, -1, false, 0);
                    mL0 = -1;
                    mG0 = l.getGameTime();
                });
                if (mT == 1) mL0 = -1;
                if (mT < 6 || mA == null || mG0 < 0) return;
                aim(mc, mv(14, 2, 0));
                var h = mA;
                if (h != null) server.execute(() -> { if (mA instanceof ethan.warmachines.entity.Machine m && m.isAlive()) m.autopilot(-90f, 1f); });
                if (h != null && mL0 < 0 && h.getY() >= mv(0, 3, 0).y - 0.05 && h.getX() > mv(16, 0, 0).x && h.onGround()) mL0 = gt;
                if (mL0 >= 0 || gt >= 160) {
                    String which = mPhase == 0 ? "gun Humvee" : "troop Humvee";
                    log((mL0 >= 0 && mL0 <= 140 ? "PASS" : "FAIL") + " T-M4b climb: the " + which + " (AI driving) on top of a 3-block step: " + (mL0 >= 0 ? "after " + mL0 + " ticks" : "NOT after " + gt + " ticks")
                            + " (height " + f2(h == null ? -1 : h.getY() - mv(0, 0, 0).y) + ")");
                    server.execute(() -> { if (mA instanceof ethan.warmachines.entity.Machine m) m.autopilotStop(); });
                    if (mPhase == 0) {
                        mPhase = 1; mT = 0;   // again for the troop Humvee (mT 1 builds it)
                    } else {
                        server.execute(() -> { var l = gp(mc).level(); mClear(l); mMend(l, -10, 60, -8, 8); });
                        mNext(mc);
                    }
                }
            }
            case 9 -> {   // T-M4b: the truck carries 8 soldiers 100 blocks by itself and lets them out; all three pack into the inventory
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mMend(l, -40, 120, -6, 6);
                    mWatch(np, mv(20, 18, 16), false);
                    var t = ethan.warmachines.entity.TroopTruck.spawn(l, mv(-30, 0, 0), -90f, 8);
                    mA = t;
                    mI0 = t.soldiersAboard().size();
                    mI1 = ethan.warmachines.entity.Transport.unloaded;
                    mD0 = t.getX();
                    t.deliver(mv(75, 0, 0), mv(95, 0, 0));
                    mG0 = l.getGameTime();
                });
                if (mT < 3) return;
                if (mPhase == 0) {
                    if (mA != null) aim(mc, mA.position());
                    var t = mA instanceof ethan.warmachines.entity.TroopTruck tt0 ? tt0 : null;
                    if (t != null && !t.delivering() && gt > 20 || gt >= 900) {
                        mPhase = 1; mMark = mT;
                        server.execute(() -> {
                            var tt = (ethan.warmachines.entity.TroopTruck) mA;
                            int out = ethan.warmachines.entity.Transport.unloaded - mI1;
                            int standing = 0;
                            for (var e : gp(mc).level().getEntitiesOfClass(ethan.warmachines.entity.Soldier.class, tt.getBoundingBox().inflate(30)))
                                if (e.getVehicle() == null && e.isAlive()) standing++;
                            log((mI0 == 8 && tt.drove >= 100 && out == 8 && standing == 8 && !tt.delivering() ? "PASS" : "FAIL") + " T-M4b truck: 8 soldiers aboard: " + mI0 + "; it drove itself "
                                    + f1(tt.drove) + " blocks (want 100+) in " + gt + " ticks, stopped and let out " + out + " (" + standing + " on their feet nearby, want 8)");
                        });
                    }
                    return;
                }
                if (mPhase == 1 && mT - mMark == 10) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(0, 0, 6), true);
                    np.getInventory().clearContent();
                    var g = ethan.warmachines.entity.Humvee.spawn(l, mv(-8, 0, 0), -90f, true, 0, false, 0);
                    var tr = ethan.warmachines.entity.Humvee.spawn(l, mv(0, 0, 0), -90f, false, 1, false, 0);
                    var tk = ethan.warmachines.entity.TroopTruck.spawn(l, mv(10, 0, 0), -90f, 0);
                    StringBuilder sb = new StringBuilder();
                    boolean all = true;
                    for (var m : new net.minecraft.world.entity.LivingEntity[]{g, tr, tk}) {
                        m.hurtServer(l, np.damageSources().playerAttack(np), 1f);
                        m.hurtServer(l, np.damageSources().playerAttack(np), 1f);
                        all &= m.isRemoved();
                        sb.append(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getPath()).append(m.isRemoved() ? " packed, " : " NOT packed, ");
                    }
                    var inv = np.getInventory();
                    boolean items = inv.contains(new ItemStack(ethan.warmachines.ModItems.HUMVEE_GUN)) && inv.contains(new ItemStack(ethan.warmachines.ModItems.HUMVEE_TROOP))
                            && inv.contains(new ItemStack(ethan.warmachines.ModItems.TROOP_TRUCK));
                    log((all && items ? "PASS" : "FAIL") + " T-M4b packing: two punches each: " + sb + "the three items in the inventory: " + items);
                    np.getInventory().clearContent();
                });
                if (mPhase == 1 && mT - mMark == 20) mNext(mc);
            }
            case 10 -> {   // T-M5: the howitzer: not in peace; 4 shells within 12 of the point; a stone-brick wall there mostly stands
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(100, 30, -24), false);
                    ethan.warmachines.War.setActive(false);
                    var h = ethan.warmachines.entity.Howitzer.spawn(l, mv(0, 0, 0), -90f);
                    mA = h;
                    var brick = net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState();
                    mI2 = 0;
                    // a piece of the city's outer wall (SPEC-10: stone bricks, 4 thick): 9 wide, 6 high, 4 thick, 3 behind the point
                    for (int x = 200; x <= 203; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y <= 5; y++) { l.setBlock(ma.offset(x, y, z), brick, 2); mI2++; }
                    mI0 = ethan.warmachines.entity.Howitzer.fired;
                    h.salvo(mv(197, 0, 0));
                    mG0 = l.getGameTime();
                });
                if (mT < 3) return;
                if (mPhase == 0 && gt >= 300) {
                    mI1 = ethan.warmachines.entity.Howitzer.fired - mI0;
                    mPhase = 1; mMark = mT;
                    server.execute(() -> {
                        synchronized (ethan.warmachines.Projectiles.SHELL_LANDINGS) { ethan.warmachines.Projectiles.SHELL_LANDINGS.clear(); }
                        ethan.warmachines.War.setActive(true);
                        mI0 = ethan.warmachines.entity.Howitzer.fired;
                        mI3 = 0;
                        ((ethan.warmachines.entity.Howitzer) mA).salvo(mv(197, 0, 0));
                    });
                }
                if (mPhase == 1) {
                    aim(mc, mv(197, 0, 0));
                    // one order a round: the next as soon as the last is away
                    int shots = ethan.warmachines.entity.Howitzer.fired - mI0;
                    if (shots > mI3 && shots < 4) { mI3 = shots; server.execute(() -> ((ethan.warmachines.entity.Howitzer) mA).salvo(mv(197, 0, 0))); }
                    int landed;
                    synchronized (ethan.warmachines.Projectiles.SHELL_LANDINGS) { landed = ethan.warmachines.Projectiles.SHELL_LANDINGS.size(); }
                    if (landed >= 4 || mT - mMark > 1500) {
                        mPhase = 2;
                        server.execute(() -> {
                            var l = gp(mc).level();
                            ethan.warmachines.War.setActive(false);
                            Vec3 p = mv(197, 0, 0);
                            StringBuilder sb = new StringBuilder();
                            int near = 0, n = 0;
                            synchronized (ethan.warmachines.Projectiles.SHELL_LANDINGS) {
                                for (Vec3 s : ethan.warmachines.Projectiles.SHELL_LANDINGS) {
                                    if (n++ >= 4) break;
                                    double d = Math.hypot(s.x - p.x, s.z - p.z);
                                    if (d <= 12) near++;
                                    sb.append(f1(d)).append(Math.abs(s.y - p.y) > 3 ? "(dy " + f1(s.y - p.y) + ")" : "").append(' ');
                                }
                            }
                            int left = 0, holes = 0;
                            for (int z = -4; z <= 4; z++) for (int y = 0; y <= 5; y++) {
                                int layers = 0;
                                for (int x = 200; x <= 203; x++) if (l.getBlockState(ma.offset(x, y, z)).is(net.minecraft.world.level.block.Blocks.STONE_BRICKS)) { left++; layers++; }
                                if (layers == 0) holes++;
                            }
                            // the spec: "no shell kills a wall (stone brick survives power 5 mostly)": 80 % standing. Holes are logged, not
                            // judged: a power 5 shell landing ON the wall punches through its 4 layers (phase 8 runs: 0, 1 and 4 one-block holes)
                            boolean ok = mI1 == 0 && n >= 4 && near == 4 && left >= mI2 * 0.8;
                            log((ok ? "PASS" : "FAIL") + " T-M5: the howitzer fired " + mI1 + " rounds in 15 s of peace with an order (want 0); in war 4 rounds at a point 197 blocks off landed "
                                    + sb + "blocks from it (want all within 12); the stone-brick wall 3 behind the point (4 thick like the city's): " + left + " of " + mI2 + " blocks stand (want 80 % or more), "
                                    + holes + " one-block holes right through (logged; a shell landing on the wall makes them)");
                            mClear(l);
                            mMend(l, 180, 220, -16, 16);
                        });
                    }
                }
                if (mPhase == 2) { mPhase = 3; mMark = mT; }
                if (mPhase == 3 && mT - mMark == 10) mNext(mc);
            }
            case 11 -> {   // T-M6: archers: a Humvee 60 blocks off, then a paratrooper under his canopy
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(30, 22, -22), false);
                    mB = mDef(l, mv(0, 0, 0), ethan.warmachines.entity.VillageDefender.Rank.ARCHER, -90f, false);
                    mA = ethan.warmachines.entity.Humvee.spawn(l, mv(60, 0, 0), 0f, false, 1, false, 0);
                    mF0 = mA.getHealth();
                    final var hv = mA;
                    holdOnServer(sv -> { float h = hv.isAlive() ? hv.getHealth() : 0f; if (h < mF0 - 0.01f) { mHits.add(f1(mF0 - h)); mF0 = h; } });
                    mI0 = ethan.warmachines.entity.VillageDefender.totalArrows;
                    ethan.warmachines.War.setActive(true);
                    mG0 = l.getGameTime();
                });
                if (mT < 3) return;
                if (mPhase == 0) {
                    aim(mc, mv(30, 1, 0));
                    if (mT == 120) { hideHud(mc, true); }
                    if (mT == 122) shot(mc, "more_archer_shooting.png");
                    if (mT == 124) hideHud(mc, false);
                    if (mHits.size() >= 2 || gt >= 600) {
                        serverHold = null;
                        int arrows = ethan.warmachines.entity.VillageDefender.totalArrows - mI0;
                        mMsg = (mHits.size() >= 1 ? "PASS" : "FAIL") + " T-M6a: an archer at a Humvee 60 blocks off: " + arrows + " arrows, " + mHits.size() + " hits " + mHits + " in " + gt + " ticks";
                        mHits.clear();
                        mPhase = 1; mMark = mT; mG0 = -1;
                        final var humvee = mA;
                        mA = null;
                        server.execute(() -> {
                            var l = gp(mc).level();
                            if (humvee != null) humvee.discard();
                            var p = mSoldier(l, mv(40, 50, 10), ethan.warmachines.entity.Soldier.Kind.PARATROOPER, -90f, false);
                            var chute = ethan.warmachines.entity.Parachute.open(l, p, mv(40, 0, 10));
                            mA = p;
                            mF0 = p.getHealth();
                            mFlag = chute != null;
                            mI0 = ethan.warmachines.entity.VillageDefender.totalArrows;
                            holdOnServer(sv -> {
                                float h = p.isAlive() ? p.getHealth() : 0f;
                                if (h < mF0 - 0.01f) { mHits.add(f1(mF0 - h) + (p.getVehicle() instanceof ethan.warmachines.entity.Parachute ? " in the air " + f1(p.getY() - ma.getY()) + " up" : " on the ground")); mF0 = h; }
                            });
                            mG0 = l.getGameTime();
                        });
                    }
                    return;
                }
                if (mPhase == 1 && mT - mMark > 3) {
                    if (mA == null) return;
                    aim(mc, mA.position());
                    boolean air = false;
                    for (String s : mHits) if (s.contains("in the air")) air = true;
                    boolean down = mA != null && (!mA.isAlive() || mA.onGround());
                    if (air || down || gt >= 500) {
                        serverHold = null;
                        int arrows = ethan.warmachines.entity.VillageDefender.totalArrows - mI0;
                        log(mMsg);
                        log((air && mFlag ? "PASS" : "FAIL") + " T-M6b: the archer at a paratrooper coming down under his canopy 40 blocks off (opened: " + mFlag + "): " + arrows + " arrows, hits " + mHits + " after " + gt + " ticks");
                        ethan.warmachines.War.setActive(false);
                        server.execute(() -> mClear(gp(mc).level()));
                        mNext(mc);
                    }
                }
            }
            case 12 -> {   // T-M6: the ballista: a helicopter hovering 50 off (within 4 bolts), a jet circling at 70 (within 10)
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(-14, 10, -18), false);
                    var b = ethan.warmachines.entity.VillageBallista.spawn(l, mb(0, 0), -90f);
                    mUnits.add(b);
                    mC = b;
                    var h = ethan.warmachines.ModEntities.HELICOPTER.create(l, EntitySpawnReason.COMMAND);
                    Vec3 hp = mv(50, 18, 0);
                    h.snapTo(hp.x, hp.y, hp.z, 90f, 0f);
                    h.setNoGravity(true);
                    l.addFreshEntity(h);
                    h.displayPose(1f, 0f, 0f);
                    mA = h;
                    mF0 = h.getHealth();
                    mI0 = b.boltsShot; mI1 = -1;
                    holdOnServer(sv -> {
                        if (!h.isAlive()) return;
                        h.setPos(hp.x, hp.y + Math.sin(sv.overworld().getGameTime() * 0.05) * 0.3, hp.z);
                        h.setDeltaMovement(Vec3.ZERO);
                        float hh = h.getHealth();
                        if (hh < mF0 - 0.01f) { mHits.add(f1(mF0 - hh) + "@" + (b.boltsShot - mI0)); if (mI1 < 0) mI1 = b.boltsShot - mI0; mF0 = hh; }
                    });
                    ethan.warmachines.War.setActive(true);
                    mG0 = l.getGameTime();
                });
                if (mT < 3) return;
                var b = (ethan.warmachines.entity.VillageBallista) mC;
                if (mPhase == 0) {
                    aim(mc, mv(25, 8, 0));
                    int shots = b == null ? 0 : b.boltsShot - mI0;
                    if ((mI1 >= 0 && mT > 40) || shots >= 4 && gt > 400 || gt >= 700) {
                        serverHold = null;
                        mMsg = (mI1 >= 1 && mI1 <= 4 ? "PASS" : "FAIL") + " T-M6c: the ballista at a helicopter hovering 50 blocks off, 18 up: first hit with bolt " + mI1 + " (want 4 or sooner); "
                                + shots + " bolts, hits (damage@bolt) " + mHits + " in " + gt + " ticks";
                        mHits.clear();
                        mPhase = 1; mMark = mT; mG0 = -1;
                        final var heli = mA;
                        mA = null;
                        server.execute(() -> {
                            var l = gp(mc).level();
                            if (heli != null) heli.discard();
                            var j = ethan.warmachines.ModEntities.FIGHTER_JET.create(l, EntitySpawnReason.COMMAND);
                            Vec3 c = mv(0, 0, 0);
                            j.snapTo(c.x + 70, c.y + 26, c.z, 0f, 0f);
                            j.setNoGravity(true);
                            l.addFreshEntity(j);
                            mA = j;
                            mF0 = j.getHealth();
                            mI0 = b.boltsShot; mI1 = -1; mI2 = 0;
                            long g0 = l.getGameTime();
                            holdOnServer(sv -> {
                                if (!j.isAlive()) return;
                                double w = 1.4 / 70.0, a = (sv.overworld().getGameTime() - g0) * w;
                                Vec3 p = c.add(Math.cos(a) * 70, 26, Math.sin(a) * 70);
                                Vec3 v = new Vec3(-Math.sin(a) * 1.4, 0, Math.cos(a) * 1.4);
                                j.setPos(p.x, p.y, p.z);
                                j.setDeltaMovement(v);
                                float yaw = (float) (Math.atan2(v.z, v.x) * 180 / Math.PI) - 90f;
                                j.setYRot(yaw); j.setYBodyRot(yaw); j.setYHeadRot(yaw);
                                float hh = j.getHealth();
                                if (hh < mF0 - 0.01f) { mHits.add(f1(mF0 - hh) + "@" + (b.boltsShot - mI0)); mI2++; if (mI1 < 0) mI1 = b.boltsShot - mI0; mF0 = hh; }
                            });
                            mG0 = l.getGameTime();
                        });
                    }
                    return;
                }
                if (mPhase == 1 && mT - mMark > 3) {
                    if (mA == null) return;
                    aim(mc, mA.position());
                    if ((mT - mMark) % 20 == 0 && b != null) { var tg = b.target(); log("dbg T-M6d t" + (mT - mMark) + " ballista target " + (tg == null ? "none" : tg.getType().toShortString() + " " + f1(tg.distanceTo(b)) + " off")
                            + ", jet at " + f1(mA.getX() - b.getX()) + "," + f1(mA.getY() - b.getY()) + "," + f1(mA.getZ() - b.getZ()) + " hp " + f1(((net.minecraft.world.entity.LivingEntity) mA).getHealth())
                            + ", bolts " + (b.boltsShot - mI0) + ", bolt hits in all " + ethan.warmachines.Projectiles.boltHits + ", the last bolt victim " + (ethan.warmachines.Projectiles.lastBoltVictim == null ? "none" : ethan.warmachines.Projectiles.lastBoltVictim.getType().toShortString())); }
                    int shots = b == null ? 0 : b.boltsShot - mI0;
                    if (shots >= 10 && gt > 60 || gt >= 900 || (mA != null && !mA.isAlive())) {
                        serverHold = null;
                        log(mMsg);
                        log((mI1 >= 1 && mI1 <= 10 ? "PASS" : "FAIL") + " T-M6d: the ballista at a jet circling it 70 blocks out, 26 up, at 1.4 blocks a tick: " + shots + " bolts, "
                                + mI2 + " hits (damage@bolt) " + mHits + ", the first with bolt " + mI1 + " (want 10 or sooner; a threat, not a certain kill)");
                        ethan.warmachines.War.setActive(false);
                        server.execute(() -> mClear(gp(mc).level()));
                        mNext(mc);
                    }
                }
            }
            case 13 -> {   // T-M7: the trebuchet hits a howitzer 220 blocks off within 6 throws
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(110, 30, -30), false);
                    var t = ethan.warmachines.entity.VillageTrebuchet.spawn(l, mb(0, 0), -90f);
                    t.setPermanentlyInvulnerable(true);   // the howitzer fires back: this check is about the trebuchet's aim
                    mUnits.add(t);
                    mC = t;
                    var h = ethan.warmachines.entity.Howitzer.spawn(l, mv(220, 0, 0), 90f);
                    mA = h;
                    mF0 = h.getHealth(); mF1 = mF0;
                    mI0 = t.shotsSynced(); mI1 = -1;
                    // followed by UUID: the field's chunks can unload a unit and load it again as a new object (T-M1, T-M2a);
                    // each boulder's landing is logged against where the howitzer is (full run 1 of phase 8: 11 throws, no damage)
                    final java.util.UUID hid = h.getUUID();
                    final long[] seen = {ethan.warmachines.Projectiles.lastBoulderTick};
                    final net.minecraft.world.entity.LivingEntity[] cur = {h};
                    mMsg = "";
                    holdOnServer(sv -> {
                        var lv = sv.overworld();
                        var e = lv.getEntity(hid);
                        if (e instanceof net.minecraft.world.entity.LivingEntity le && le != cur[0]) {
                            log("dbg T-M7 the howitzer is back in the world as a new object (the old one: " + cur[0].getRemovalReason() + ", hp " + f1(cur[0].getHealth()) + ", the new one hp " + f1(le.getHealth()) + ")");
                            cur[0] = le;
                            mF0 = le.getHealth();
                        }
                        var hz = cur[0];
                        if (e == null && mI3 == 0 && mT > 5) {   // (on the first tick it is not in the lookup yet)
                             mI3 = 1; log("dbg T-M7 the howitzer is not in the world (" + hz.getRemovalReason() + ")"); }
                        if (ethan.warmachines.Projectiles.lastBoulderTick != seen[0] && ethan.warmachines.Projectiles.lastBoulderAt != null) {
                            seen[0] = ethan.warmachines.Projectiles.lastBoulderTick;
                            var at = ethan.warmachines.Projectiles.lastBoulderAt;
                            mMsg += " " + f1(Math.sqrt((at.x - hz.getX()) * (at.x - hz.getX()) + (at.z - hz.getZ()) * (at.z - hz.getZ()))) + "(dy " + f1(at.y - hz.getY()) + ")";
                        }
                        float hh = hz.isAlive() ? hz.getHealth() : 0f;
                        if (hh < mF0 - 0.01f) { mHits.add(f1(mF0 - hh) + "@" + (t.shotsSynced() - mI0)); if (mI1 < 0) mI1 = t.shotsSynced() - mI0; mF0 = hh; }
                    });
                    ethan.warmachines.War.setActive(true);
                    mG0 = l.getGameTime();
                });
                if (mT < 3) return;
                aim(mc, mv(110, 0, 0));
                var t = (ethan.warmachines.entity.SiegeEngine) mC;
                int shots = t == null ? 0 : t.shotsSynced() - mI0;
                if (mI1 >= 0 && mT > 60 && gt > 0 || shots >= 6 && gt > 2400 || gt >= 2600) {
                    serverHold = null;
                    log((mI1 >= 1 && mI1 <= 6 ? "PASS" : "FAIL") + " T-M7: the trebuchet at a howitzer 220 blocks off: the first damage with throw " + mI1 + " (want 6 or sooner); "
                            + shots + " throws, hits (damage@throw) " + mHits + " in " + gt + " ticks; trebuchet boulders landed " + ethan.warmachines.Projectiles.trebuchetLanded + ", blocks from the howitzer:" + mMsg);
                    ethan.warmachines.War.setActive(false);
                    server.execute(() -> { var l = gp(mc).level(); mClear(l); mMend(l, 200, 240, -16, 16); mMend(l, -16, 16, -16, 16); });
                    mNext(mc);
                }
            }
            case 14 -> {   // T-M8: the cleric heals; the militia's waves on the clock, the cap, war end; ticks with 60 more fighters
                if (mT == 1) server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    mClear(l);
                    mWatch(np, mv(-4, 9, -22), false);
                    ethan.warmachines.War.setCity(mb(0, 0), mb(14, 0));
                    var c = ethan.warmachines.entity.VillageCleric.spawn(l, mv(2, 0, 4), mb(2, 4), -90f);
                    mUnits.add(c);
                    var d = mDef(l, mv(5, 0, 4), ethan.warmachines.entity.VillageDefender.Rank.SWORDSMAN, -90f, true);
                    d.setHealth(5f);
                    mA = d; mC = c;
                    mF0 = ethan.warmachines.entity.VillageCleric.totalHealed;
                    mG0 = l.getGameTime();
                });
                if (mT < 3) return;
                if (mPhase == 0 && gt >= 100) {
                    float got = mA == null ? 0 : mA.getHealth() - 5f;
                    mMsg = (got >= 8f ? "PASS" : "FAIL") + " T-M8a: a cleric beside a swordsman at 5 HP: he has " + f1(5f + got) + " after 5 s (the clerics healed " + f1(ethan.warmachines.entity.VillageCleric.totalHealed - mF0) + "; want 8+ a cast)";
                    log(mMsg);
                    mPhase = 1; mMark = mT; mG0 = -1;
                    server.execute(() -> {
                        mClear(gp(mc).level());
                        ethan.warmachines.Militia.reset();
                        ethan.warmachines.Militia.period = 100;
                        ethan.warmachines.Militia.setBarracks(mb(-12, 6));
                        ethan.warmachines.War.setActive(true);
                        mTicks.clear();
                        holdOnServer(sv -> mTicks.add(System.nanoTime()));
                        mG0 = gp(mc).level().getGameTime();
                    });
                    return;
                }
                if (mPhase == 1) {
                    aim(mc, mv(0, 1, 0));
                    int w = ethan.warmachines.Militia.waves;
                    // the HUD gets the wave a packet later than the server counts it: give it up to 20 ticks to show wave 2
                    if (w >= 2 && mL2 < 0) mL2 = mT;
                    if (mL2 >= 0 && !mFlag) {
                        String h = ethan.warmachines.client.WarMachinesClient.militiaHudText;
                        if ((h != null && h.endsWith("wave 2")) || mT - mL2 >= 20 || w >= 3) { mFlag = true; mMsg2 = h; mL1 = mT; }
                    }
                    if (mFlag && mT == mL1 + 2) shot(mc, "more_hud_militia.png");
                    if (w >= 6 && mL0 < 0) { mL0 = gt; mTicks.clear(); }
                    if ((mL0 >= 0 && gt >= mL0 + 350) || gt >= 1400) {   // (+350: the HUD has the last wave before the look)
                        double[] tps = mTps(mTicks, 280);
                        java.util.List<Long> times = new java.util.ArrayList<>(ethan.warmachines.Militia.WAVE_TIMES);
                        StringBuilder gaps = new StringBuilder();
                        // (the militia was made stronger on 15 Oct 2026: MAX_WAVES, CAP and the wave's size from Militia, no longer 6 / 60 / 10)
                        int per = ethan.warmachines.Militia.SWORDS + ethan.warmachines.Militia.ARCHERS + ethan.warmachines.Militia.KNIGHTS, cap = ethan.warmachines.Militia.CAP;
                        // (16 Oct 2026 evening, the city's guard: with him in the war each wave is CityGuard.WAVE_TIMES as big, capped at CityGuard.CAP)
                        if (ethan.warmachines.CityGuard.withHim(mc.getSingleplayerServer())) { per *= ethan.warmachines.CityGuard.WAVE_TIMES; cap = ethan.warmachines.CityGuard.CAP; }
                        int nw = times.size(), wantMade = Math.min(nw * per, cap), wantCapped = Math.max(0, nw * per - cap);
                        boolean clock = nw * per > cap && nw <= ethan.warmachines.Militia.MAX_WAVES;
                        for (int i = 1; i < times.size(); i++) { long g = times.get(i) - times.get(i - 1); gaps.append(g).append(' '); if (Math.abs(g - 100) > 1) clock = false; }
                        int alive = ethan.warmachines.Militia.alive();
                        String hud = ethan.warmachines.client.WarMachinesClient.militiaHudText;
                        boolean ok = clock && ethan.warmachines.Militia.spawned == wantMade && ethan.warmachines.Militia.capped == wantCapped && alive == cap && tps[0] >= 19.5 && tps[1] < 2000
                                && ("City militia: wave " + nw).equals(hud) && "City militia: wave 2".equals(mMsg2);
                        log((ok ? "PASS" : "FAIL") + " T-M8b: militia waves (every 100 ticks in this check, " + ethan.warmachines.Militia.PERIOD + " in play): " + nw + " waves of " + per + ", gaps " + gaps + "(want enough to pass the cap, 100 apart); "
                                + ethan.warmachines.Militia.spawned + " fighters made, " + ethan.warmachines.Militia.capped + " held back by the cap of " + cap + ", " + alive + " alive (want " + wantMade + ", " + wantCapped + ", " + cap + "); "
                                + "with them all up the last 280 ticks ran at " + f2(tps[0]) + " a second, at most " + f1(tps[1]) + " ms behind (want 19.5+, under 2000); the HUD said \""
                                + mMsg2 + "\" at wave 2 and \"" + hud + "\" at the last (want wave " + nw + "; picture more_hud_militia.png)");
                        log("dbg T-M8 perf: server militia avg " + String.format(java.util.Locale.ROOT, "%.3f", ethan.warmachines.PerfStats.SERVER.avgMs("militia")) + " ms, defender avg "
                                + String.format(java.util.Locale.ROOT, "%.3f", ethan.warmachines.PerfStats.SERVER.avgMs("defender")) + " ms");
                        ethan.warmachines.War.setActive(false);
                        mPhase = 2; mMark = mT; mI0 = ethan.warmachines.Militia.waves;
                        mG0 = server.overworld().getGameTime();
                    }
                    return;
                }
                if (mPhase == 2 && mT - mMark == 260) {
                    serverHold = null;
                    boolean stopped = ethan.warmachines.Militia.waves == mI0 && ethan.warmachines.Militia.wave() == 0;
                    String hud = ethan.warmachines.client.WarMachinesClient.militiaHudText;
                    log((stopped && hud.isEmpty() && ethan.warmachines.client.WarMachinesClient.militiaWave == 0 ? "PASS" : "FAIL") + " T-M8c: war over: no wave in the next 13 s (waves "
                            + mI0 + " then " + ethan.warmachines.Militia.waves + "), the wave count reset (" + ethan.warmachines.Militia.wave() + "), the HUD line gone (\"" + hud + "\")");
                    server.execute(() -> {
                        mClear(gp(mc).level());
                        ethan.warmachines.Militia.reset();
                        ethan.warmachines.Militia.period = ethan.warmachines.Militia.PERIOD;
                        ethan.warmachines.Militia.setBarracks(null);
                        ethan.warmachines.War.setCity(null, null);
                    });
                    mNext(mc);
                }
            }
            case 15 -> {   // T-M9: the pictures (the builder reads each one)
                if (mT == 1) {
                    sPics.clear(); sPic = 0; sPicR = 0; sTaken = false; sShotAt = -1; sFrozenAt = -1; mBuildPics(mc);
                    ethan.warmachines.PerfStats.CLIENT.flush();
                }
                if (sPic >= sPics.size()) {
                    StringBuilder b = new StringBuilder();
                    for (var p : sPics) b.append(p[0]).append(' ');
                    log("PASS T-M9: phase 8 pictures taken (" + b.toString().trim() + " + more_sandbags.png more_humvee_player_gun.png more_humvee_troop_loaded.png more_archer_shooting.png more_hud_militia.png): the builder reads each one");
                    var C = ethan.warmachines.PerfStats.CLIENT;
                    var S = ethan.warmachines.PerfStats.SERVER;
                    StringBuilder perf = new StringBuilder();
                    for (String k : new String[]{"humvee-render", "truck-render", "howitzer-render", "ballista-render", "trebuchet-render", "cleric-render"})
                        perf.append(k).append(' ').append(String.format(java.util.Locale.ROOT, "%.3f/%.3f", C.avgMs(k), C.maxMs(k))).append(", ");
                    for (String k : new String[]{"transport", "howitzer", "ballista", "trebuchet", "cleric", "militia", "sandbags"})
                        perf.append(k).append(' ').append(String.format(java.util.Locale.ROOT, "%.3f/%.3f", S.avgMs(k), S.maxMs(k))).append(", ");
                    log("dbg T-M perf (avg/max ms): " + perf);
                    server.execute(() -> {
                        var np = gp(mc);
                        mClear(np.level());
                        ethan.warmachines.War.setActive(false);
                        np.getAbilities().flying = false; np.onUpdateAbilities();
                        np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                        np.setPermanentlyInvulnerable(true);
                    });
                    mNext(mc);
                    return;
                }
                picStep(mc);
            }
            default -> {
                if (mSimWas > 0) mc.options.simulationDistance().set(mSimWas);
                nextStage(mc);
            }
        }
    }

    /** The phase 8 pictures: {name, server setup or null, camera {eye, look}, ready, camera 0 first person, the most ticks to wait, hold use}. */
    private void mBuildPics(Minecraft mc) {
        java.util.function.BooleanSupplier now = () -> sPicR > 34;
        // scene A: the tan gun Humvee with its gunner, nose east (+x), parked
        Runnable tan = () -> {
            var np = gp(mc);
            var l = np.level();
            mClear(l);
            ethan.warmachines.War.setActive(false);
            np.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            np.getAbilities().flying = true; np.onUpdateAbilities();
            mA = ethan.warmachines.entity.Humvee.spawn(l, mv(0, 0, 0), -90f, true, ethan.warmachines.entity.Humvee.TAN, true, 0);
            for (var p : mA.getPassengers()) if (p instanceof ethan.warmachines.entity.Soldier s) { s.setNoAi(true); s.setYRot(-90f); s.setXRot(0f); }
        };
        add("more_humvee_tan.png", tan, () -> new Vec3[]{mv(7.5, 2.4, 5.6), mv(0, 1.3, 0)}, now, 0, 60, false);
        add("more_humvee_gun_side.png", null, () -> new Vec3[]{mv(0.4, 2.8, 8.6), mv(0.2, 1.9, 0)}, now, 0, 60, false);
        add("more_humvee_gun_rear.png", null, () -> new Vec3[]{mv(-6.4, 4.4, 1.6), mv(-0.6, 2.8, 0)}, now, 0, 60, false);
        add("more_humvee_gunner_close.png", null, () -> new Vec3[]{mv(-2.6, 4.3, 2.4), mv(-0.1, 3.0, 0)}, now, 0, 60, false);
        add("more_humvee_front.png", null, () -> new Vec3[]{mv(8.5, 1.6, 0.2), mv(0, 1.2, 0)}, now, 0, 60, false);
        // scene B: the olive troop Humvee with four riflemen on the benches
        Runnable olive = () -> {
            var l = gp(mc).level();
            mClear(l);
            mA = ethan.warmachines.entity.Humvee.spawn(l, mv(0, 0, 0), -90f, false, ethan.warmachines.entity.Humvee.OLIVE, false, 4);
            for (var p : mA.getPassengers()) if (p instanceof ethan.warmachines.entity.Soldier s) s.setNoAi(true);
        };
        add("more_humvee_olive.png", olive, () -> new Vec3[]{mv(7.5, 2.4, -5.6), mv(0, 1.3, 0)}, now, 0, 60, false);
        add("more_humvee_troop_back.png", null, () -> new Vec3[]{mv(-7.0, 2.0, 0.6), mv(-1.6, 1.3, 0)}, now, 0, 60, false);
        add("more_humvee_troop_side.png", null, () -> new Vec3[]{mv(-1.0, 3.2, -8.0), mv(-0.6, 1.4, 0)}, now, 0, 60, false);
        // scene C: the gun Humvee firing at a swordsman 40 blocks to its right (war), the barrels spinning
        Runnable firing = () -> {
            var l = gp(mc).level();
            mClear(l);
            mA = ethan.warmachines.entity.Humvee.spawn(l, mv(0, 0, 0), -90f, true, ethan.warmachines.entity.Humvee.TAN, true, 0);
            var d = mDef(l, mv(6, 0, 40), ethan.warmachines.entity.VillageDefender.Rank.SWORDSMAN, 180f, true);
            d.setPermanentlyInvulnerable(true);
            ethan.warmachines.War.setActive(true);
        };
        add("more_humvee_spin.png", firing, () -> new Vec3[]{mv(-4.2, 4.2, -3.2), mv(0.2, 3.0, 1.6)},
                () -> cClient(mc, mA) instanceof ethan.warmachines.entity.Humvee h && h.spinSpeed > ethan.warmachines.entity.Soldier.SPIN_FULL * 0.8f && h.firingShown() != 0 && sPicR > 40, 0, 400, false);
        // scene D: a convoy on the move east: tan gun Humvee, olive troop Humvee, the truck, olive gun Humvee
        Runnable convoy = () -> {
            var l = gp(mc).level();
            ethan.warmachines.War.setActive(false);
            mClear(l);
            ethan.warmachines.entity.Humvee.spawn(l, mv(14, 0, 0), -90f, true, ethan.warmachines.entity.Humvee.TAN, true, 0);
            ethan.warmachines.entity.Humvee.spawn(l, mv(5, 0, 0), -90f, false, ethan.warmachines.entity.Humvee.OLIVE, false, 4);
            ethan.warmachines.entity.TroopTruck.spawn(l, mv(-6, 0, 0), -90f, 8);
            ethan.warmachines.entity.Humvee.spawn(l, mv(-17, 0, 0), -90f, true, ethan.warmachines.entity.Humvee.OLIVE, true, 0);
        };
        add("more_convoy.png", convoy, () -> new Vec3[]{mv(26, 6.5, 13), mv(-2, 1.2, 0)}, now, 0, 60, false);
        // scene E: the truck with eight aboard
        Runnable truck = () -> {
            var l = gp(mc).level();
            mClear(l);
            mA = ethan.warmachines.entity.TroopTruck.spawn(l, mv(0, 0, 0), -90f, 8);
            for (var p : mA.getPassengers()) if (p instanceof ethan.warmachines.entity.Soldier s) s.setNoAi(true);
        };
        add("more_truck.png", truck, () -> new Vec3[]{mv(10.5, 3.2, 7.5), mv(0, 1.6, 0)}, now, 0, 60, false);
        add("more_truck_back.png", null, () -> new Vec3[]{mv(-10.0, 2.6, 0.8), mv(-2.5, 1.7, 0)}, now, 0, 60, false);
        // scene F: the howitzer
        Runnable how = () -> {
            var l = gp(mc).level();
            mClear(l);
            mA = ethan.warmachines.entity.Howitzer.spawn(l, mv(0, 0, 0), -90f);
        };
        add("more_howitzer.png", how, () -> new Vec3[]{mv(6.5, 2.4, 6.0), mv(0, 1.4, 0)}, now, 0, 60, false);
        add("more_howitzer_side.png", null, () -> new Vec3[]{mv(-0.5, 2.0, 8.5), mv(-0.5, 1.5, 0)}, now, 0, 60, false);
        // scene G: medic, sniper, engineer facing east; an archer drawing, an archer at rest, a cleric
        Runnable people = () -> {
            var l = gp(mc).level();
            mClear(l);
            mSoldier(l, mv(0, 0, -1.6), ethan.warmachines.entity.Soldier.Kind.MEDIC, -90f, true);
            mSoldier(l, mv(0, 0, 0), ethan.warmachines.entity.Soldier.Kind.SNIPER, -90f, true);
            mSoldier(l, mv(0, 0, 1.6), ethan.warmachines.entity.Soldier.Kind.ENGINEER, -90f, true);
            var a1 = mDef(l, mv(0, 0, 5.4), ethan.warmachines.entity.VillageDefender.Rank.ARCHER, -90f, true);
            a1.setAggressive(true);
            mDef(l, mv(0, 0, 7.0), ethan.warmachines.entity.VillageDefender.Rank.ARCHER, -90f, true);
            var c = ethan.warmachines.entity.VillageCleric.spawn(l, mv(0, 0, 8.6), mb(0, 8.6), -90f);
            c.setNoAi(true);
            c.snapTo(mv(0, 0, 8.6).x, mv(0, 0, 8.6).y, mv(0, 0, 8.6).z, -90f, 0f); c.setYHeadRot(-90f); c.setYBodyRot(-90f);
            mUnits.add(c);
        };
        add("more_specialists.png", people, () -> new Vec3[]{mv(4.6, 1.7, 0), mv(0, 1.1, 0)}, now, 0, 60, false);
        add("more_medic.png", null, () -> new Vec3[]{mv(1.9, 1.6, -1.9), mv(0, 1.2, -1.6)}, now, 0, 60, false);
        add("more_sniper.png", null, () -> new Vec3[]{mv(1.9, 1.6, -0.3), mv(0, 1.2, 0)}, now, 0, 60, false);
        add("more_engineer.png", null, () -> new Vec3[]{mv(1.9, 1.6, 1.3), mv(0, 1.2, 1.6)}, now, 0, 60, false);
        add("more_specialists_back.png", null, () -> new Vec3[]{mv(-4.2, 1.8, 0.8), mv(0, 1.1, 0)}, now, 0, 60, false);
        add("more_archers_cleric.png", null, () -> new Vec3[]{mv(4.4, 1.7, 7.0), mv(0, 1.1, 7.0)}, now, 0, 60, false);
        add("more_archer.png", null, () -> new Vec3[]{mv(1.9, 1.6, 5.0), mv(0, 1.2, 5.4)}, now, 0, 60, false);
        add("more_cleric.png", null, () -> new Vec3[]{mv(2.0, 1.6, 8.9), mv(0, 1.2, 8.6)}, now, 0, 60, false);
        add("more_archer_back.png", null, () -> new Vec3[]{mv(-2.4, 1.8, 6.2), mv(0, 1.2, 6.2)}, now, 0, 60, false);
        // scene H: the ballista (loaded) and the trebuchet (cocked), peace
        Runnable engines = () -> {
            var l = gp(mc).level();
            mClear(l);
            mUnits.add(ethan.warmachines.entity.VillageBallista.spawn(l, mb(0, 0), -90f));
            mUnits.add(ethan.warmachines.entity.VillageTrebuchet.spawn(l, mb(0, 22), -90f));
        };
        add("more_ballista.png", engines, () -> new Vec3[]{mv(5.2, 2.8, 4.4), mv(0, 1.4, 0)}, () -> sPicR > 60, 0, 90, false);
        add("more_ballista_rear.png", null, () -> new Vec3[]{mv(-4.6, 3.0, -3.0), mv(0, 1.4, 0)}, now, 0, 60, false);
        add("more_trebuchet.png", null, () -> new Vec3[]{mv(14, 6, 34), mv(0, 4, 22)}, now, 0, 60, false);
        add("more_trebuchet_side.png", null, () -> new Vec3[]{mv(-1, 4.5, 40), mv(-1, 4.5, 22)}, now, 0, 60, false);
        // scene I: the trebuchet throwing at a tank 150 blocks east (war)
        Runnable throwing = () -> {
            var np = gp(mc);
            var l = np.level();
            mClear(l);
            mC = ethan.warmachines.entity.VillageTrebuchet.spawn(l, mb(0, 0), -90f);
            mUnits.add(mC);
            var t = ethan.warmachines.ModEntities.TANK.create(l, EntitySpawnReason.COMMAND);
            Vec3 p = mv(150, 0, 0);
            t.snapTo(p.x, p.y, p.z, 90f, 0f);
            t.setPermanentlyInvulnerable(true);
            l.addFreshEntity(t);
            ethan.warmachines.War.setActive(true);
        };
        add("more_trebuchet_throw.png", throwing, () -> new Vec3[]{mv(3, 6, 22), mv(0, 6.5, 0)},
                () -> cClient(mc, mC) instanceof ethan.warmachines.entity.VillageTrebuchet t && t.arm() == ethan.warmachines.entity.VillageTrebuchet.THROWN
                        && t.armT(0f) > 0.3f && t.armT(0f) < 0.7f, 0, 700, false);
        add("more_howitzer_fire.png", () -> {
            var l = gp(mc).level();
            mClear(l);
            ethan.warmachines.War.setActive(true);
            var h = ethan.warmachines.entity.Howitzer.spawn(l, mv(0, 0, 0), -90f);
            mA = h;
            h.salvo(mv(200, 0, 0));
        }, () -> new Vec3[]{mv(-3.0, 2.6, 7.5), mv(1.5, 2.2, 0)},
                () -> cClient(mc, mA) instanceof ethan.warmachines.entity.Howitzer h && h.recoil > 0.6f && sPicR > 40, 0, 600, false);
    }
}
