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
    private static int n = -1, waiting = 0;
    private static Zombie z;
    private static ServerPlayer sp;
    private static float zStartHp;
    private static final InputConstants.Key F = InputConstants.getKey("key.keyboard.f");

    private static void log(String s) { System.out.println("[BCTEST] " + s); }

    @Inject(method = "tick", at = @At("TAIL"))
    private void bctest$tick(CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        try {
            if (n == -2 || mc.player == null || mc.getSingleplayerServer() == null || mc.gui.screen() != null) {
                if (mc.player != null && mc.player.isDeadOrDying() && waiting++ > 20) { mc.player.respawn(); waiting = 0; }
                return;
            }
            if (mc.player.isDeadOrDying()) return;
            n++;
            if (n == 0) {
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    sp = server.getPlayerList().getPlayers().get(0);
                    boolean kit = count(sp, ethan.warmachines.ModItems.AK) >= 1 && count(sp, ethan.warmachines.ModItems.PISTOL) >= 1 && count(sp, ethan.warmachines.ModItems.MACHINE_GUN) >= 1 && count(sp, ethan.warmachines.ModItems.TANK) >= 1 && count(sp, ethan.warmachines.ModItems.CAR) >= 1;
                    log((kit ? "PASS" : "FAIL") + " 0: starter kit given on joining the world (AK=" + count(sp, ethan.warmachines.ModItems.AK) + " tank=" + count(sp, ethan.warmachines.ModItems.TANK) + " car=" + count(sp, ethan.warmachines.ModItems.CAR) + ")");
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
            if (n < 60) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(z.getX(), z.getY() + 1.2, z.getZ()));
            if (n == 20) mc.options.keyShift.setDown(true);
            if (n == 30) log((mc.player.isUsingItem() ? "PASS" : "FAIL") + " 1: Shift raises shield (using=" + mc.player.isUsingItem() + ")");
            if (n == 39) log("dbg hit=" + mc.hitResult + " type=" + (mc.hitResult==null?null:mc.hitResult.getType()) + " player=" + mc.player.position() + " rot=" + mc.player.getXRot() + "/" + mc.player.getYRot() + " zombie=" + z.position() + " zHurt=" + z.hurtTime + " missTime=" + ((ethan.bctest.Acc) mc).bctest$miss() + " strength=" + mc.player.getAttackStrengthScale(0f) + " main=" + mc.player.getMainHandItem());
            if (n == 40) { KeyMapping.click(F); }
            if (n >= 40 && n <= 46) log("dbg n=" + n + " strength=" + mc.player.getAttackStrengthScale(0f) + " zRemoved=" + z.isRemoved() + " zHp=" + z.getHealth() + " hurt=" + z.hurtTime + " diff=" + mc.getSingleplayerServer().getWorldData().getDifficulty() + " zInv=" + z.isInvulnerable());
            if (n == 46) {
                log((z.getHealth() < zStartHp ? "PASS" : "FAIL") + " 2: F hit the zombie while Shift held (hp " + zStartHp + " -> " + z.getHealth() + ")");
                log((mc.player.isUsingItem() ? "PASS" : "FAIL") + " 3: shield still up after the hit (using=" + mc.player.isUsingItem() + ")");
            }
            if (n == 50) mc.options.keyShift.setDown(false);
            if (n == 60) log((!mc.player.isUsingItem() ? "PASS" : "FAIL") + " 4: releasing Shift lowers shield (using=" + mc.player.isUsingItem() + ")");
            if (n == 70) { zStartHp = z.getHealth(); mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(z.getX(), z.getY() + 1.2, z.getZ())); }
            if (n == 90) { KeyMapping.click(F); }
            if (n == 96) log((z.getHealth() < zStartHp ? "PASS" : "FAIL") + " 5: F alone still hits (hp " + zStartHp + " -> " + z.getHealth() + ")");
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
            log((c == 8 && rr == 0 ? "PASS" : "FAIL") + " 16 (adapted): all 8 crafting recipes loaded, none for the rocket launcher (" + c + ", rocket " + rr + ")"); }); }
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
                log((rockStart - left > 600 ? "PASS" : "FAIL") + " 23 (adapted): the rocket (kept for the tanks) blows a huge hole (" + (rockStart - left) + " of " + rockStart + " blocks gone)");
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
        if (n == 532) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                boolean light = false;
                var eye = np.blockPosition();
                for (int dx = -3; dx <= 3; dx++) for (int dy = -2; dy <= 3; dy++) for (int dz = -3; dz <= 3; dz++)
                    if (np.level().getBlockState(eye.offset(dx, dy, dz)).is(net.minecraft.world.level.block.Blocks.LIGHT)) light = true;
                log((light ? "PASS" : "FAIL") + " 39: the AK lights up the muzzle (light block at the barrel while firing)");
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
                        && np.getAbilities().mayfly && np.getMaxHealth() >= 199f;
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
                        && np.getMaxHealth() < 21f && !np.getAbilities().mayfly && count(np, ethan.warmachines.ModItems.MASK_OF_DOOM) >= 1;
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
                boolean ok = !ethan.warmachines.Doom.isDoom(np) && dropped == 0 && count(np, ethan.warmachines.ModItems.MASK_OF_DOOM) >= 1 && np.getMaxHealth() < 21f;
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
        if (t == 645) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                if (!golems.isEmpty()) golems.get(0).hurtServer(np.level(), np.level().damageSources().playerAttack(np), 1f);
            });
        }
        if (t == 655) {
            server.execute(() -> {
                var np = server.getPlayerList().getPlayers().get(0);
                int on = 0;
                for (var g : golems) if (g.isAlive() && g.getTarget() == np) on++;
                log((golems.size() >= 4 && on == golems.size() ? "PASS" : "FAIL") + " 42: hitting one iron golem makes all of them come after me (" + on + " of " + golems.size() + ")");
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
            {"T-G1", 0, ethan.warmachines.ModItems.AK, 30, 45},
            {"T-G2a", 1, ethan.warmachines.ModItems.MACHINE_GUN, 100, 70},
            {"T-G2b", 2, ethan.warmachines.ModItems.PISTOL, 12, 30}};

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
            log("DONE"); n = -2;
        }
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
                gStage = 1; gT = 0;
            }
            return;
        }
        int f = fired() - mShots0;
        if (gStage == 1) {
            if (f == 1 && mFirstShot < 0) mFirstShot = ethan.warmachines.Weapons.lastShotAt;
            if (slot == 0 && f == 7 && mHud1.isEmpty()) {
                mHud1 = ethan.warmachines.client.WarMachinesClient.hudText;
                mHudOk1 = mHud1.startsWith("AK ") && mHud1.endsWith("/30") && System.currentTimeMillis() - ethan.warmachines.client.WarMachinesClient.hudDrawnAt < 1000;
                shot(mc, "hud_ak.png");
            }
            if (ethan.warmachines.Weapons.reloadsStarted > mReload0) { mEmptyFired = f; mEmptyT = gT; gStage = 2; gT = 0; return; }
            if (gT > mag * gun.cooldownTicks * 2 + 60) { log("FAIL " + name + ": never ran empty (fired " + f + ")"); mc.options.keyUse.setDown(false); gTest++; gStage = 0; gT = 0; }
            return;
        }
        if (gStage == 2) {
            if (gT < reload - 3 && f != mEmptyFired) mNoExtra = false;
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
                        + "), reloaded by itself in " + took + " ticks (want " + reload + "), then fired " + again + " more with no new press (magazine " + a.inMag + "/" + mag + ")");
                mc.options.keyUse.setDown(false);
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
            boolean dmgOk = hits[0] >= 4 && hits[0] <= 6 && hits[1] >= 4 && hits[2] >= 4;
            log((dmgOk ? "PASS" : "FAIL") + " T-G3a: a 20 HP zombie takes " + hits[0] + " AK hits (want 4..6), " + hits[1] + " pistol hits (want 4+), " + hits[2] + " machine gun hits (want 4+)");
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
        }
        if (gStage == 2 && gT == 9) {
            var a = ethan.warmachines.Weapons.ammo(np, ak);
            boolean started = ethan.warmachines.Weapons.reloadsStarted == mReload0 + 1 && a.reloading();
            log((started ? "PASS" : "FAIL") + " T-G5a: V with " + mHalf + "/30 in the AK starts the reload (reloading=" + a.reloading() + ")");
            mc.player.getInventory().setSelectedSlot(1);   // swap to the machine gun
        }
        if (gStage == 2 && gT == 14) {
            var a = ethan.warmachines.Weapons.ammo(np, ak);
            boolean cancelled = ethan.warmachines.Weapons.reloadsCancelled == mDone0 + 1 && !a.reloading() && a.inMag == mHalf;
            log((cancelled ? "PASS" : "FAIL") + " T-G5b: swapping to another item cancels the reload (reloading=" + a.reloading() + ", AK still " + a.inMag + "/30)");
            mReload0 = ethan.warmachines.Weapons.reloadsStarted;
            KeyMapping.click(VKEY);   // machine gun magazine is full: nothing should happen
        }
        if (gStage == 2 && gT == 18) {
            var mg = ethan.warmachines.Weapons.ammo(np, ethan.warmachines.ModItems.MACHINE_GUN);
            boolean none = ethan.warmachines.Weapons.reloadsStarted == mReload0 && !mg.reloading();
            log((none ? "PASS" : "FAIL") + " T-G5c: V with a full magazine does nothing (machine gun " + mg.inMag + "/100, reloading=" + mg.reloading() + ")");
            mc.player.getInventory().setSelectedSlot(0);
        }
        if (gStage == 2 && gT == 70) {
            var a = ethan.warmachines.Weapons.ammo(np, ak);
            log((!a.reloading() && a.inMag == mHalf ? "PASS" : "FAIL") + " T-G5d: back on the AK the cancelled reload did not finish by itself (" + a.inMag + "/30)");
            gTest = 6; gStage = 0; gT = 0;
        }
    }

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
                log((np.isAlive() && rl == 0 && mag == 30 ? "PASS" : "FAIL") + " T-G6d: after dying and respawning (bag kept=" + kept + ") no rocket launcher (" + rl + ") and the AK magazine is full (" + mag + "/30)");
            });
        }
        if (gT == 64) { gTest = 7; gT = 0; }
    }
}
