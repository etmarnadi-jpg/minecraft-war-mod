package ethan.warmachines;

import ethan.warmachines.entity.Car;
import ethan.warmachines.entity.Tank;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;

public class WarMachines implements ModInitializer {
    /** Self-test: hits the big tank's armour kept off someone inside. */
    /** Hits on one's own side kept off (friendly fire is off). */
    public static volatile int friendlyBlocked;
    public static int shieldedInBigTank;
    private static boolean has(net.minecraft.server.level.ServerPlayer p, net.minecraft.world.item.Item it) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(it)) return true;
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) if (p.getItemBySlot(slot).is(it)) return true;   // worn gear counts
        var ender = p.getEnderChestInventory();
        for (int i = 0; i < ender.getContainerSize(); i++) if (ender.getItem(i).is(it)) return true;   // the kit's overflow waits there
        return false;
    }

    /** Gives the guns, tank and car (spare ammo is infinite, magazines need reloading). Only what the player does not
     *  already have. The rocket launcher is no longer part of it (rockets are only on tanks). */
    public static void giveKit(net.minecraft.server.level.ServerPlayer p) {
        sweepRocketLaunchers(p);
        // Ethan, 16 Oct 2026 ("give me a jetpack"): first, and worn at once (what was on his chest goes into his bag, or the
        // ender chest when the bag is full), so it works the moment he has it
        if (!has(p, ModItems.JETPACK)) {
            var chest = net.minecraft.world.entity.EquipmentSlot.CHEST;
            var old = p.getItemBySlot(chest).copy();
            p.setItemSlot(chest, new net.minecraft.world.item.ItemStack(ModItems.JETPACK));
            if (!old.isEmpty() && !p.getInventory().add(old) && !old.isEmpty()) {
                var rest = p.getEnderChestInventory().addItem(old);
                if (!rest.isEmpty()) p.spawnAtLocation(p.level(), rest);   // bag and ender chest full: it drops at his feet, never lost
            }
        }
        for (net.minecraft.world.item.Item it : new net.minecraft.world.item.Item[]{
                ModItems.PISTOL, ModItems.AK, ModItems.MACHINE_GUN, ModItems.MASK_OF_DOOM, ModItems.TANK, ModItems.CAR, ModItems.FIGHTER_JET,
                ModItems.PILOT_HELMET, ModItems.FLIGHT_SUIT, ModItems.FLIGHT_SUIT_LEGS, ModItems.FLIGHT_BOOTS,
                // Ethan, 16 Oct 2026: "give me everything ... except the big tank": the big tank is no longer part of the kit
                ModItems.COMBAT_HELMET, ModItems.TACTICAL_VEST, ModItems.COMBAT_PANTS, ModItems.COMBAT_BOOTS,
                ModItems.HELICOPTER,   // phase 7
                ModItems.SNIPER_RIFLE, ModItems.HUMVEE_GUN, ModItems.HUMVEE_TROOP, ModItems.TROOP_TRUCK, ModItems.HOWITZER,   // phase 8   // phase 5: the soldiers' gear, so he can wear it too
                ModItems.COMMAND_RADIO, ModItems.FLARE_GUN, ModItems.SMOKE_GRENADE,   // phase 9 (8 smoke grenades)
                // Ethan, 15 Oct 2026: "give me all of the weapons and the vehicles and the military stuff in the inventory"
                ModItems.CANNON, ModItems.CATAPULT, ModItems.RED_SMOKE_GRENADE,
                ModItems.BLACK_COMBAT_HELMET, ModItems.BLACK_TACTICAL_VEST, ModItems.BLACK_COMBAT_PANTS, ModItems.BLACK_COMBAT_BOOTS,
                ModItems.BULLET, ModItems.TANK_SHELL}) {
            boolean h = has(p, it);
            if (h) continue;
            int n = it == ModItems.SMOKE_GRENADE || it == ModItems.RED_SMOKE_GRENADE ? 8 : it == ModItems.BULLET ? 64 : it == ModItems.TANK_SHELL ? 16 : 1;
            var st = new net.minecraft.world.item.ItemStack(it, n);
            // a full bag: the rest waits in his ender chest; only what the ender chest cannot take drops at his feet (full run 2,
            // 16 Oct evening: the ender chest's copy was not taken off what dropped, so a full bag gave him every item twice)
            if (!p.getInventory().add(st) && !st.isEmpty()) st = p.getEnderChestInventory().addItem(st);
            if (!st.isEmpty()) p.spawnAtLocation(p.level(), st);
        }
    }

    /** Takes every rocket launcher out of the player's bag, hands, armour slots and ender chest. Returns how many. */
    public static int sweepRocketLaunchers(net.minecraft.server.level.ServerPlayer p) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (inv.getItem(i).is(ModItems.ROCKET_LAUNCHER)) { inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY); n++; }
        for (var hand : net.minecraft.world.InteractionHand.values())
            if (p.getItemInHand(hand).is(ModItems.ROCKET_LAUNCHER)) { p.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY); n++; }
        if (p.containerMenu.getCarried().is(ModItems.ROCKET_LAUNCHER)) { p.containerMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY); n++; }
        var ender = p.getEnderChestInventory();
        for (int i = 0; i < ender.getContainerSize(); i++)
            if (ender.getItem(i).is(ModItems.ROCKET_LAUNCHER)) { ender.setItem(i, net.minecraft.world.item.ItemStack.EMPTY); n++; }
        if (n > 0) System.out.println("[war] took " + n + " rocket launcher(s) from " + p.getName().getString() + " (rockets are only on tanks now)");
        return n;
    }

    private static boolean keep(net.minecraft.world.item.ItemStack st) {
        if (st.isEmpty()) return true;
        if (st.is(ModItems.ROCKET_LAUNCHER)) return false;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem());
        return id.getNamespace().equals("warmachines") && !st.is(ModItems.MASK_OF_DOOM)
                || st.has(net.minecraft.core.component.DataComponents.FOOD)
                || st.is(net.minecraft.tags.ItemTags.SWORDS) || st.is(net.minecraft.tags.ItemTags.AXES)
                || st.is(net.minecraft.world.item.Items.BOW) || st.is(net.minecraft.world.item.Items.CROSSBOW)
                || st.is(net.minecraft.world.item.Items.TRIDENT) || st.is(net.minecraft.world.item.Items.MACE)
                || st.is(net.minecraft.world.item.Items.SHIELD) || st.is(net.minecraft.world.item.Items.ARROW);
    }

    /** Clears the bag down to food, weapons and vehicles, gives the full kit and puts the Mask of Doom in the hand. */
    public static void cleanKit(net.minecraft.server.level.ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < 36; i++) if (!keep(inv.getItem(i))) inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
        giveKit(p);
        int sel = inv.getSelectedSlot();
        // the mask goes into the selected hotbar slot; whatever was there moves to a free slot
        for (int i = 0; i < 36; i++) if (inv.getItem(i).is(ModItems.MASK_OF_DOOM)) inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
        var old = inv.getItem(sel);
        inv.setItem(sel, new net.minecraft.world.item.ItemStack(ModItems.MASK_OF_DOOM));
        if (!old.isEmpty() && !inv.add(old)) p.spawnAtLocation(p.level(), old);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 36; i++) if (!inv.getItem(i).isEmpty()) sb.append(i == sel ? "[HAND]" : "").append(inv.getItem(i).getCount()).append('x').append(inv.getItem(i).getItem()).append(' ');
        System.out.println("[warclean] bag now: " + sb);
    }

    /** /warspawn soldier: n soldiers of a kind in a row 3 blocks in front of the player, facing where he faces. */
    private static int spawnSoldiers(net.minecraft.commands.CommandSourceStack src, String kindName, int n) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = src.getPlayerOrException();
        ethan.warmachines.entity.Soldier.Kind kind;
        try { kind = ethan.warmachines.entity.Soldier.Kind.valueOf(kindName.toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException e) { src.sendFailure(net.minecraft.network.chat.Component.literal("kinds: rifleman, gunner, pistoleer, pilot, paratrooper, medic, sniper, engineer")); return 0; }
        var l = p.level();
        float yaw = p.getYRot();
        net.minecraft.world.phys.Vec3 fwd = net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw), side = new net.minecraft.world.phys.Vec3(-fwd.z, 0, fwd.x);
        for (int i = 0; i < n; i++) {
            var at = p.position().add(fwd.scale(3)).add(side.scale((i - (n - 1) / 2.0) * 1.2));
            var s = ethan.warmachines.entity.Soldier.spawn(l, at, kind, net.minecraft.core.BlockPos.containing(at));
            if (s != null) { s.setHoldYaw(yaw); s.setYRot(yaw); s.setYHeadRot(yaw); s.setYBodyRot(yaw); }
        }
        src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(n + " " + kindName + (n > 1 ? "s" : "")), false);
        return n;
    }

    /** /warspawn defender|cannon|catapult|golem: the city's units in a row in front of the player, facing him (CITY side;
     *  the cannon and catapult from this command are the city's, not his). */
    private static int spawnCity(net.minecraft.commands.CommandSourceStack src, String what, String rankName, int n) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = src.getPlayerOrException();
        var l = p.level();
        float yaw = p.getYRot();
        net.minecraft.world.phys.Vec3 fwd = net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw), side = new net.minecraft.world.phys.Vec3(-fwd.z, 0, fwd.x);
        float face = yaw + 180f;
        ethan.warmachines.entity.VillageDefender.Rank rank = null;
        if (what.equals("defender")) {
            try { rank = ethan.warmachines.entity.VillageDefender.Rank.valueOf(rankName.toUpperCase(java.util.Locale.ROOT)); }
            catch (IllegalArgumentException e) { src.sendFailure(net.minecraft.network.chat.Component.literal("ranks: swordsman, knight, archer")); return 0; }
        }
        boolean small = what.equals("defender") || what.equals("cleric");
        double gap = what.equals("golem") ? 2.0 : small ? 1.2 : what.equals("trebuchet") ? 8.0 : 4.0, ahead = small ? 4 : what.equals("trebuchet") ? 10 : 6;
        for (int i = 0; i < n; i++) {
            var at = p.position().add(fwd.scale(ahead)).add(side.scale((i - (n - 1) / 2.0) * gap));
            switch (what) {
                case "defender" -> ethan.warmachines.entity.VillageDefender.spawn(l, at, rank, net.minecraft.core.BlockPos.containing(at), face);
                case "cannon" -> ethan.warmachines.entity.VillageCannon.spawn(l, at, face, Side.Team.CITY);
                case "catapult" -> ethan.warmachines.entity.VillageCatapult.spawn(l, at, face, Side.Team.CITY);
                case "ballista" -> ethan.warmachines.entity.VillageBallista.spawn(l, at, face, Side.Team.CITY);
                case "trebuchet" -> ethan.warmachines.entity.VillageTrebuchet.spawn(l, at, face, Side.Team.CITY);
                case "cleric" -> ethan.warmachines.entity.VillageCleric.spawn(l, at, net.minecraft.core.BlockPos.containing(at), face);
                default -> {
                    var g = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(l, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                    if (g != null) {
                        g.snapTo(at.x, at.y, at.z, face, 0f);
                        g.setPersistenceRequired();
                        l.addFreshEntity(g);   // the buff comes as it loads (Golems)
                    }
                }
            }
        }
        String name = what.equals("defender") ? rankName : what;
        src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(n + " " + name + (n > 1 ? "s" : "")), false);
        return n;
    }

    /** /warspawn humvee_gun|humvee_troop|troop_truck|howitzer: 8 blocks in front of the player, facing where he faces. The gun
     *  Humvee comes with a gunner at the gun, the truck with 8 soldiers in the back; the troop Humvee and the howitzer empty. */
    private static int spawnMachine(net.minecraft.commands.CommandSourceStack src, String what) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = src.getPlayerOrException();
        var l = p.level();
        float yaw = p.getYRot();
        var at = p.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw).scale(8));
        Object made = switch (what) {
            case "humvee_gun" -> ethan.warmachines.entity.Humvee.spawn(l, at, yaw, true, -1, true, 0);
            case "humvee_troop" -> ethan.warmachines.entity.Humvee.spawn(l, at, yaw, false, -1, false, 0);
            case "troop_truck" -> ethan.warmachines.entity.TroopTruck.spawn(l, at, yaw, 8);
            default -> ethan.warmachines.entity.Howitzer.spawn(l, at, yaw);
        };
        if (made == null) return 0;
        src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(what.replace('_', ' ')), false);
        return 1;
    }

    private static int captainOrder(net.minecraft.server.level.ServerPlayer p, ethan.warmachines.entity.Helicopter.Order o) {
        var h = ethan.warmachines.entity.Helicopter.captainOf(p);
        if (h == null) { p.sendSystemMessage(net.minecraft.network.chat.Component.literal("No Captain's helicopter: /warcaptain calls it"), true); return 0; }
        h.order(o);
        return 1;
    }

    @Override
    public void onInitialize() {
        ModItems.init();
        ModEntities.init();
        FabricDefaultAttributeRegistry.register(ModEntities.TANK, Tank.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.BIG_TANK, ethan.warmachines.entity.BigTank.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.CAR, Car.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.FIGHTER_JET, ethan.warmachines.entity.FighterJet.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.HELICOPTER, ethan.warmachines.entity.Helicopter.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.SOLDIER, ethan.warmachines.entity.Soldier.createAttributes());
        // war phase 6: the city's defenders, cannon and catapult; the golem buff
        FabricDefaultAttributeRegistry.register(ModEntities.DEFENDER, ethan.warmachines.entity.VillageDefender.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.VILLAGE_CANNON, ethan.warmachines.entity.VillageCannon.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.VILLAGE_CATAPULT, ethan.warmachines.entity.VillageCatapult.createAttributes());
        // war phase 8
        FabricDefaultAttributeRegistry.register(ModEntities.HUMVEE_GUN, ethan.warmachines.entity.Humvee.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.HUMVEE_TROOP, ethan.warmachines.entity.Humvee.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.TROOP_TRUCK, ethan.warmachines.entity.TroopTruck.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.HOWITZER, ethan.warmachines.entity.Howitzer.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.VILLAGE_BALLISTA, ethan.warmachines.entity.VillageBallista.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.VILLAGE_TREBUCHET, ethan.warmachines.entity.VillageTrebuchet.createAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.VILLAGE_CLERIC, ethan.warmachines.entity.VillageCleric.createAttributes());
        Golems.init();
        // the jet pilot's game reports throttle, speed, bank, gear and crash damage every tick
        PayloadTypeRegistry.serverboundPlay().register(JetControlPayload.TYPE, JetControlPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(JetControlPayload.TYPE, (payload, context) -> {
            var p = context.player();
            if (p.getVehicle() instanceof ethan.warmachines.entity.FighterJet jet)
                jet.control(p, payload.throttle(), payload.speed(), payload.roll(), payload.gearDown(), payload.trigger(), payload.impact());
        });
        // war phase 7: the helicopter pilot's game reports bank, rotor and crash damage every tick
        PayloadTypeRegistry.serverboundPlay().register(HeliControlPayload.TYPE, HeliControlPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HeliControlPayload.TYPE, (payload, context) -> {
            var p = context.player();
            if (p.getVehicle() instanceof ethan.warmachines.entity.Helicopter h) h.control(p, payload.roll(), payload.rotor(), payload.impact());
        });
        // R33: every system's tick cost, printed once a minute
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> PerfStats.SERVER.endTick());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(server -> Tactics.tickStart());   // phase 11D: the slow-call check
        // phase 12: the helper threads' finished jobs go onto the world here, on the server thread
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(server -> WarWorkers.applyResults());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> WarWorkers.clear());

        PayloadTypeRegistry.serverboundPlay().register(FirePayload.TYPE, FirePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ExitPayload.TYPE, ExitPayload.CODEC);
        // war spec 07B: B moves a rider to the next free seat of his machine
        PayloadTypeRegistry.serverboundPlay().register(SeatSwapPayload.TYPE, SeatSwapPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SeatSwapPayload.TYPE, (payload, context) -> {
            var p = context.player();
            if (p.getVehicle() instanceof ethan.warmachines.entity.Machine m) {
                int s = m.swapSeat(p);
                if (s >= 0) p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("msg.warmachines.seat", s + 1));
            }
        });
        PayloadTypeRegistry.serverboundPlay().register(ReloadPayload.TYPE, ReloadPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AmmoPayload.TYPE, AmmoPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReloadPayload.TYPE, (payload, context) -> Weapons.handleReload(context.player()));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Weapons::tick);
        // war phase 8: the city's militia waves and the engineers' sandbag walls
        PayloadTypeRegistry.clientboundPlay().register(MilitiaPayload.TYPE, MilitiaPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(WarPanelPayload.TYPE, WarPanelPayload.CODEC);   // phase 14: the war panel
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Militia::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(CityGuard::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Sandbags::tick);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Weapons.forget(handler.getPlayer().getUUID()));
        ServerPlayNetworking.registerGlobalReceiver(ExitPayload.TYPE, (payload, context) -> {
            var v = context.player().getVehicle();
            // the helicopter lets you out only on the ground or low (Shift+Space up high is the parachute jump)
            if (v instanceof ethan.warmachines.entity.Helicopter h) { if (h.lowOrLanded()) context.player().stopRiding(); }
            else if (v instanceof ethan.warmachines.entity.Machine) context.player().stopRiding();
        });
        // war spec 04B: walking inside the big tank (who is inside, carried; the bay, the ramp, orders to the driver)
        PayloadTypeRegistry.clientboundPlay().register(InsideTankPayload.TYPE, InsideTankPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(TankBayPayload.TYPE, TankBayPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TankBayPayload.TYPE, (payload, context) -> Inside.handle(context.player(), payload));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Inside::tick);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Inside.forget(handler.getPlayer().getUUID()));
        PayloadTypeRegistry.serverboundPlay().register(DoomPayload.TYPE, DoomPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DoomPayload.TYPE, (payload, context) -> Doom.handle(context.player(), payload.action()));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Doom::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Village::tick);
        // dying ends the doom power so its armour is not dropped
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof net.minecraft.server.level.ServerPlayer sp && closeCall(sp, source)) return false;
            if (entity instanceof net.minecraft.server.level.ServerPlayer sp) Doom.onDeath(sp);
            return true;
        });
        ServerPlayNetworking.registerGlobalReceiver(FirePayload.TYPE,
                (payload, context) -> Weapons.handleFire(context.player()));
        // F while driving a tank: the rocket salvo (the tank keeps its own cooldown)
        PayloadTypeRegistry.serverboundPlay().register(AltFirePayload.TYPE, AltFirePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AltFirePayload.TYPE, (payload, context) -> {
            var p = context.player();
            if (p.isAlive() && !p.isSpectator() && p.getVehicle() instanceof Tank t && t.getControllingPassenger() == p) t.fireRockets(p);
            // F in the fighter jet: its missiles
            if (p.isAlive() && !p.isSpectator() && p.getVehicle() instanceof ethan.warmachines.entity.FighterJet j && j.getControllingPassenger() == p) j.missileHeld(p);
        });
        PayloadTypeRegistry.serverboundPlay().register(JetBombPayload.TYPE, JetBombPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(JetBombPayload.TYPE, (payload, context) -> {
            var p = context.player();
            if (p.isAlive() && !p.isSpectator() && p.getVehicle() instanceof ethan.warmachines.entity.FighterJet j) j.bombPressed(p);
        });

        // ---- war spec 09: the war feel (radio, artillery, radar, smoke, flares, sounds, the flag, medals and scoreboard) ----
        PayloadTypeRegistry.clientboundPlay().register(RadioPayload.TYPE, RadioPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RadarPayload.TYPE, RadarPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(RadarTogglePayload.TYPE, RadarTogglePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RadarTogglePayload.TYPE, (payload, context) -> Radar.toggle(context.player(), payload.on()));
        var tickEv = net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK;
        tickEv.register(Radio::tick);
        tickEv.register(Radar::tick);
        tickEv.register(Artillery::tick);
        tickEv.register(Smoke::tick);
        tickEv.register(Flares::tick);
        tickEv.register(WarSounds::tick);
        tickEv.register(Flag::tick);
        tickEv.register(Medals::tick);
        // Ethan, 15 Oct 2026 (phase 11E): hunger always full, in peace and in war (every tick, and on join and respawn; once a
        // second left the saturation at 18 between top-ups: the test reads it at any moment. Two number checks a player a tick.)
        tickEv.register(server -> { for (var p : server.getPlayerList().getPlayers()) { feed(p); toughen(p); } });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register(Medals::onDeath);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> { WarBuild.adoptOldSites(server); War.loadSites(); WarBuild.loadExtra(); WarBuild.regradeRoad(server); });
        // war phase 10: the builder of Stonehaven and Fort Iron, and the command centre's buttons
        tickEv.register(WarBuild::tick);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register(WarBuild::onUse);
        // war phase 11: the war manager (the army goes to war when the war is launched, and comes home after)
        tickEv.register(WarManager::tick);
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register(WarManager::onDeath);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register(WarManager::onLoad);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(server -> { War.serverReset(); WarBuild.setWorld(server); });   // phase 11E: each world starts clean, with its own places
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> War.serverReset());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> { Flares.stopAll(); Medals.save(); WarBuild.serverStopping(server); });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var id = handler.getPlayer().getUUID();
            Radar.forget(id); Radio.forget(id); Medals.forget(id);
        });

        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Weapons.refill(handler.getPlayer());   // every magazine full on joining
            feed(handler.getPlayer());             // and the hunger bar full (Ethan, 15 Oct)
            giveKit(handler.getPlayer());           // also sweeps out any rocket launcher
            BeamFx.sweep(server);
            // one-time clean-up the user asked for: a marker file in the game folder triggers it on the next join
            try {
                var marker = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("warclean.once");
                if (java.nio.file.Files.deleteIfExists(marker)) cleanKit(handler.getPlayer());
                if (java.nio.file.Files.deleteIfExists(marker.resolveSibling("warvillage.once"))) Village.start(handler.getPlayer());
            } catch (java.io.IOException ignored) {}
            Village.checkLater(handler.getPlayer());
            WarBuild.onJoin(handler.getPlayer());   // war phase 10: the marker warbuild.once builds the city and the base
            if (Doom.isDoom(handler.getPlayer())) Doom.activate(handler.getPlayer(), false);   // still in doom from last time
        });
        // always come back with the kit after dying
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            Weapons.refill(newPlayer);   // every magazine full after respawning
            feed(newPlayer);             // and the hunger bar full (Ethan, 15 Oct)
            giveKit(newPlayer);          // also sweeps out any rocket launcher
        });
        // no fall damage for players or the vehicles
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            // Ethan, 15 Oct 2026 22:55: friendly fire off, completely. Nothing hurts its own side: his guns, rockets and
            // the Captain's guns never hurt the army's soldiers, machines or him; the army's shells, bombs and blasts never
            // hurt the army; the city's arrows, boulders and cannon never hurt the city. (Only /kill and the void still do.)
            net.minecraft.world.entity.Entity atk = source.getEntity();
            if (atk != null && ethan.warmachines.Side.friendly(atk, entity) && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) { friendlyBlocked++; return false; }
            // Ethan, 15 Oct 2026: nothing of the war happens without him: while he is not at the front, no unit of one side
            // hurts the other (a shell or flak already in the air when the fight stopped included); he himself may
            if (War.active() && !War.fighting() && WarManager.heldHit(entity, source)) return false;
            if (entity instanceof net.minecraft.world.entity.animal.golem.IronGolem && source.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) Village.provoke(sp);
            // inside the big tank: armoured, nothing aimed at the tank (bullets, arrows, blasts, blows from outside) gets through
            if (entity.getRootVehicle() instanceof ethan.warmachines.entity.BigTank bt && bt != entity && bt.shields(entity, source)) { shieldedInBigTank++; return false; }
            // inside a troop truck or Humvee (not up at the roof gun): the machine takes the hits, not the men in it
            if (entity.getVehicle() instanceof ethan.warmachines.entity.Transport tr && tr.shelters(entity, source)) return false;
            // just put out of a wrecked big tank: its blast does not reach him
            if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) && Inside.sheltered(entity)) { Inside.damageBlocked++; return false; }
            // war spec 04B: walking inside the big tank: nothing hurts (bullets, arrows, blows, blasts, falls, fire)
            if (Inside.serverTank(entity) != null && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) { Inside.damageBlocked++; return false; }
            // in a helicopter: the crew and riders are safe until it is below 25% health
            if (entity.getVehicle() instanceof ethan.warmachines.entity.Helicopter h && h.shields(entity, source)) return false;
            if (entity.getVehicle() instanceof ethan.warmachines.entity.Parachute && source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) return false;
            return !(source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)
                  && (entity instanceof net.minecraft.server.level.ServerPlayer || entity instanceof ethan.warmachines.entity.Machine));
        });
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
            dispatcher.register(net.minecraft.commands.Commands.literal("warkit").executes(ctx -> {
                giveKit(ctx.getSource().getPlayerOrException());
                return 1;
            }));
            dispatcher.register(net.minecraft.commands.Commands.literal("villagecheck").executes(ctx -> {
                Village.check(ctx.getSource().getPlayerOrException());
                return 1;
            }));
            // /warspawn soldier <rifleman|gunner|pistoleer|pilot> [n]: soldiers in a row in front of the player, guarding there
            dispatcher.register(net.minecraft.commands.Commands.literal("warspawn")
                    .requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                    .then(net.minecraft.commands.Commands.literal("soldier")
                            .then(net.minecraft.commands.Commands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
                                    .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(new String[]{"rifleman", "gunner", "pistoleer", "pilot", "paratrooper", "medic", "sniper", "engineer"}, b))
                                    .executes(ctx -> spawnSoldiers(ctx.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "kind"), 1))
                                    .then(net.minecraft.commands.Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 32))
                                            .executes(ctx -> spawnSoldiers(ctx.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "kind"),
                                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "n")))))));
            // war phase 6: /warspawn defender <swordsman|knight> [n], /warspawn cannon, /warspawn catapult, /warspawn golem [n]
            dispatcher.register(net.minecraft.commands.Commands.literal("warspawn")
                    .requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                    .then(net.minecraft.commands.Commands.literal("defender")
                            .then(net.minecraft.commands.Commands.argument("rank", com.mojang.brigadier.arguments.StringArgumentType.word())
                                    .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(new String[]{"swordsman", "knight", "archer"}, b))
                                    .executes(ctx -> spawnCity(ctx.getSource(), "defender", com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "rank"), 1))
                                    .then(net.minecraft.commands.Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 32))
                                            .executes(ctx -> spawnCity(ctx.getSource(), "defender", com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "rank"),
                                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "n"))))))
                    .then(net.minecraft.commands.Commands.literal("cannon").executes(ctx -> spawnCity(ctx.getSource(), "cannon", "", 1)))
                    .then(net.minecraft.commands.Commands.literal("catapult").executes(ctx -> spawnCity(ctx.getSource(), "catapult", "", 1)))
                    // war phase 8: the city's counters
                    .then(net.minecraft.commands.Commands.literal("ballista").executes(ctx -> spawnCity(ctx.getSource(), "ballista", "", 1)))
                    .then(net.minecraft.commands.Commands.literal("trebuchet").executes(ctx -> spawnCity(ctx.getSource(), "trebuchet", "", 1)))
                    .then(net.minecraft.commands.Commands.literal("cleric").executes(ctx -> spawnCity(ctx.getSource(), "cleric", "", 1)))
                    .then(net.minecraft.commands.Commands.literal("archer").executes(ctx -> spawnCity(ctx.getSource(), "defender", "archer", 1))
                            .then(net.minecraft.commands.Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 32))
                                    .executes(ctx -> spawnCity(ctx.getSource(), "defender", "archer", com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "n")))))
                    .then(net.minecraft.commands.Commands.literal("golem").executes(ctx -> spawnCity(ctx.getSource(), "golem", "", 1))
                            .then(net.minecraft.commands.Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 16))
                                    .executes(ctx -> spawnCity(ctx.getSource(), "golem", "", com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "n"))))));
            // war phase 7: /warspawn helicopter (empty, to fly), /warspawn gunship (crewed, hovering), /warcaptain [follow|attack|return]
            dispatcher.register(net.minecraft.commands.Commands.literal("warspawn")
                    .requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                    .then(net.minecraft.commands.Commands.literal("helicopter").executes(ctx -> {
                        var p = ctx.getSource().getPlayerOrException();
                        var at = p.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, p.getYRot()).scale(10));
                        var h = ModEntities.HELICOPTER.create((net.minecraft.server.level.ServerLevel) p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                        if (h == null) return 0;
                        h.snapTo(at.x, p.getY(), at.z, p.getYRot(), 0f);
                        p.level().addFreshEntity(h);
                        return 1;
                    }))
                    // war phase 8: /warspawn humvee_gun (with a gunner) | humvee_troop | troop_truck (with 8 soldiers) | howitzer
                    .then(net.minecraft.commands.Commands.literal("humvee_gun").executes(ctx -> spawnMachine(ctx.getSource(), "humvee_gun")))
                    .then(net.minecraft.commands.Commands.literal("humvee_troop").executes(ctx -> spawnMachine(ctx.getSource(), "humvee_troop")))
                    .then(net.minecraft.commands.Commands.literal("troop_truck").executes(ctx -> spawnMachine(ctx.getSource(), "troop_truck")))
                    .then(net.minecraft.commands.Commands.literal("howitzer").executes(ctx -> spawnMachine(ctx.getSource(), "howitzer")))
                    .then(net.minecraft.commands.Commands.literal("gunship").executes(ctx -> {
                        var p = ctx.getSource().getPlayerOrException();
                        var at = p.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, p.getYRot()).scale(20)).add(0, 15, 0);
                        var h = ethan.warmachines.entity.Helicopter.spawnGunship((net.minecraft.server.level.ServerLevel) p.level(), at, p.getYRot(), false, null);
                        if (h == null) return 0;
                        h.setMode(ethan.warmachines.entity.Helicopter.Mode.HOVER);
                        return 1;
                    })));
            dispatcher.register(net.minecraft.commands.Commands.literal("warcaptain")
                    .requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                    .executes(ctx -> ethan.warmachines.entity.Helicopter.callCaptain(ctx.getSource().getPlayerOrException()) != null ? 1 : 0)
                    .then(net.minecraft.commands.Commands.literal("follow").executes(ctx -> captainOrder(ctx.getSource().getPlayerOrException(), ethan.warmachines.entity.Helicopter.Order.FOLLOW_PLAYER)))
                    .then(net.minecraft.commands.Commands.literal("attack").executes(ctx -> captainOrder(ctx.getSource().getPlayerOrException(), ethan.warmachines.entity.Helicopter.Order.ATTACK_CITY)))
                    .then(net.minecraft.commands.Commands.literal("return").executes(ctx -> captainOrder(ctx.getSource().getPlayerOrException(), ethan.warmachines.entity.Helicopter.Order.RETURN_BASE))));
            // war spec 09: /war launch|stop|status|artillery|captain|reinforce|score (the radio's orders, typed)
            dispatcher.register(net.minecraft.commands.Commands.literal("war")
                    .then(net.minecraft.commands.Commands.literal("launch").executes(ctx -> War.launch(ctx.getSource().getServer()) ? 1 : 0))
                    .then(net.minecraft.commands.Commands.literal("stop").executes(ctx -> War.callOff(ctx.getSource().getServer()) ? 1 : 0))
                    .then(net.minecraft.commands.Commands.literal("restart")
                            .requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                            .executes(ctx -> WarRestart.run(ctx.getSource().getServer())))
                    .then(net.minecraft.commands.Commands.literal("status").executes(ctx -> {
                        var src = ctx.getSource();
                        String st = War.active() ? "WAR, " + Medals.clock((src.getServer().overworld().getGameTime() - War.startedAt()) / 20)
                                + " (military " + Medals.lastMilitaryUnits + ", city " + Medals.lastCityFighters + ", flag " + Flag.progress * 100 / Flag.FULL + "%)"
                                : "PEACE" + (War.lastResult.isEmpty() ? "" : " (last war: " + War.lastResult + ")");
                        src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(st), false);
                        return 1;
                    }))
                    .then(net.minecraft.commands.Commands.literal("artillery").executes(ctx -> Artillery.call(ctx.getSource().getPlayerOrException()) != null ? 1 : 0))
                    .then(net.minecraft.commands.Commands.literal("captain").executes(ctx -> { Radio.captain(ctx.getSource().getPlayerOrException()); return 1; }))
                    .then(net.minecraft.commands.Commands.literal("reinforce").executes(ctx -> Radio.reinforce(ctx.getSource().getPlayerOrException()).size()))
                    .then(net.minecraft.commands.Commands.literal("score").executes(ctx -> {
                        var p = ctx.getSource().getPlayerOrException();
                        for (String line : Medals.scoreLines(p)) ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal(line), false);
                        return 1;
                    })));
            // war phase 10: /warbuild [city|base|both] builds Stonehaven and Fort Iron; /warcheck reports what is there
            dispatcher.register(net.minecraft.commands.Commands.literal("warbuild")
                    .requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                    .executes(ctx -> WarBuild.start(ctx.getSource().getServer(), ctx.getSource().getPlayer(), "both") ? 1 : 0)
                    .then(net.minecraft.commands.Commands.literal("city").executes(ctx -> WarBuild.start(ctx.getSource().getServer(), ctx.getSource().getPlayer(), "city") ? 1 : 0))
                    .then(net.minecraft.commands.Commands.literal("base").executes(ctx -> WarBuild.start(ctx.getSource().getServer(), ctx.getSource().getPlayer(), "base") ? 1 : 0))
                    .then(net.minecraft.commands.Commands.literal("both").executes(ctx -> WarBuild.start(ctx.getSource().getServer(), ctx.getSource().getPlayer(), "both") ? 1 : 0)));
            dispatcher.register(net.minecraft.commands.Commands.literal("warcheck")
                    .executes(ctx -> WarBuild.check(ctx.getSource().getServer(), ctx.getSource().getPlayer()) ? 1 : 0));
            dispatcher.register(net.minecraft.commands.Commands.literal("warclean").executes(ctx -> {
                cleanKit(ctx.getSource().getPlayerOrException());
                return 1;
            }));
        });

        ResourceKey<CreativeModeTab> combat = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                Identifier.withDefaultNamespace("combat"));
        CreativeModeTabEvents.modifyOutputEvent(combat).register(out -> {
            out.accept(ModItems.PISTOL);
            out.accept(ModItems.AK);
            out.accept(ModItems.MACHINE_GUN);
            out.accept(ModItems.MASK_OF_DOOM);
            out.accept(ModItems.BULLET);
            out.accept(ModItems.TANK_SHELL);
            out.accept(ModItems.TANK);
            out.accept(ModItems.BIG_TANK);
            out.accept(ModItems.CAR);
            out.accept(ModItems.FIGHTER_JET);
            out.accept(ModItems.HELICOPTER);
            out.accept(ModItems.PILOT_HELMET);
            out.accept(ModItems.FLIGHT_SUIT);
            out.accept(ModItems.FLIGHT_SUIT_LEGS);
            out.accept(ModItems.FLIGHT_BOOTS);
            out.accept(ModItems.JETPACK);
            out.accept(ModItems.COMBAT_HELMET);
            out.accept(ModItems.TACTICAL_VEST);
            out.accept(ModItems.COMBAT_PANTS);
            out.accept(ModItems.COMBAT_BOOTS);
            out.accept(ModItems.BLACK_COMBAT_HELMET);
            out.accept(ModItems.BLACK_TACTICAL_VEST);
            out.accept(ModItems.BLACK_COMBAT_PANTS);
            out.accept(ModItems.BLACK_COMBAT_BOOTS);
            out.accept(ModItems.CANNON);
            out.accept(ModItems.CATAPULT);
            out.accept(ModItems.SNIPER_RIFLE);
            out.accept(ModItems.HUMVEE_GUN);
            out.accept(ModItems.HUMVEE_TROOP);
            out.accept(ModItems.TROOP_TRUCK);
            out.accept(ModItems.HOWITZER);
            out.accept(ModItems.COMMAND_RADIO);
            out.accept(ModItems.SMOKE_GRENADE);
            out.accept(ModItems.RED_SMOKE_GRENADE);
            out.accept(ModItems.FLARE_GUN);
        });
    }

    /** Ethan, 15 Oct 2026 (phase 11E): the hunger bar is always full (food 20, saturation full), so no hunger and no starving. */
    public static int fed;
    public static void feed(net.minecraft.server.level.ServerPlayer p) {
        var f = p.getFoodData();
        if (f.getFoodLevel() < 20 || f.getSaturationLevel() < 20f) { f.setFoodLevel(20); f.setSaturation(20f); fed++; }
    }

    // ---- Ethan, 16 Oct 2026 ("give me some more hp ... I get one shotted close up, that's not fair"): 60 health (three rows of
    // hearts), and no single hit kills him while he is above half: he is left on a sliver with a moment to get away ----
    public static final double PLAYER_HP = PlayerBalance.HP;   // every lever for him: PlayerBalance
    private static final Identifier PLAYER_HP_ID = Identifier.fromNamespaceAndPath("warmachines", "player_health");
    private static final java.util.Map<java.util.UUID, Float> HEALTH_AT_TICK = new java.util.concurrent.ConcurrentHashMap<>();
    /** Self-test: hits that would have killed him from above half health and left him on a sliver instead. */
    public static int closeCalls;

    /** Every tick: his extra health (kept on through deaths, respawns and Doom) and his health before this tick's hits. */
    public static void toughen(net.minecraft.server.level.ServerPlayer p) {
        var hp = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (hp != null && !hp.hasModifier(PLAYER_HP_ID)) {
            boolean full = p.getHealth() >= p.getMaxHealth() - 0.01f;
            hp.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(PLAYER_HP_ID, PLAYER_HP - 20,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
            if (full) p.setHealth(p.getMaxHealth());   // he joined or came back full: full of the new health too
        }
        HEALTH_AT_TICK.put(p.getUUID(), p.getHealth());
    }

    /** ALLOW_DEATH for him: a hit that would kill him while he was above half health leaves him on 15% instead. */
    static boolean closeCall(net.minecraft.server.level.ServerPlayer p, net.minecraft.world.damagesource.DamageSource src) {
        if (src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) || p.isCreative() || p.isSpectator()) return false;
        Float before = HEALTH_AT_TICK.get(p.getUUID());
        if (before == null || before < 0.5f * p.getMaxHealth()) return false;
        p.setHealth(Math.max(1f, 0.15f * p.getMaxHealth()));
        p.setInvulnerableTime(30);
        HEALTH_AT_TICK.put(p.getUUID(), p.getHealth());   // a second deadly hit in the same tick finds him low: no second save
        closeCalls++;
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Close call! That hit nearly killed you: get to cover").withStyle(net.minecraft.ChatFormatting.GOLD), true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), net.minecraft.sounds.SoundEvents.TOTEM_USE, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.4f);
        return true;
    }
}
