package ethan.warmachines;

import ethan.warmachines.item.GunItem;
import ethan.warmachines.item.VehicleItem;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;

public final class ModItems {
    private ModItems() {}

    private static ResourceKey<Item> key(String name) {
        return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("warmachines", name));
    }

    private static <T extends Item> T reg(String name, T item) {
        return Registry.register(BuiltInRegistries.ITEM, key(name), item);
    }

    // damage (half-hearts, 2 = 1 heart), ticks between shots, spread deg, blast power (0 none, -1 = breaks one block),
    // range, shots per bullet, recoil deg; then magazine and reload ticks. Numbers: war/SPEC-00-MASTER.md "Numbers".
    public static final GunItem PISTOL = reg("pistol", new GunItem(new Item.Properties().setId(key("pistol")).stacksTo(1),
            8f, 6, 0.0f, -1f, 200, 1, 2.2f, SoundEvents.FIREWORK_ROCKET_BLAST, 1.9f).withFlash(1).withMagazine(17, 30));
    public static final GunItem AK = reg("ak", new GunItem(new Item.Properties().setId(key("ak")).stacksTo(1),
            8f, 3, 1.2f, 0f, 300, 1, 1.1f, SoundEvents.FIREWORK_ROCKET_BLAST, 1.35f).withFlash(2).withMagazine(45, 45));
    public static final GunItem MACHINE_GUN = reg("machine_gun", new GunItem(new Item.Properties().setId(key("machine_gun")).stacksTo(1),
            6f, 2, 2.4f, 0f, 300, 1, 0.7f, SoundEvents.FIREWORK_ROCKET_BLAST, 1.0f).withFlash(1).withMagazine(200, 70));
    /** War spec 08: the sniper rifle: 20 damage, 40 ticks between shots, no spread, 400 range, 8 rounds, reload 60; x2 in
     *  the top fifth of the target and a thin white tracer (Weapons), no zoom. The sniper soldier's gun too (x SOLDIER_DAMAGE). */
    public static final GunItem SNIPER_RIFLE = reg("sniper_rifle", new GunItem(new Item.Properties().setId(key("sniper_rifle")).stacksTo(1),
            20f, 40, 0.0f, 0f, 400, 1, 4.0f, SoundEvents.FIREWORK_ROCKET_BLAST, 0.75f).withFlash(1).withMagazine(8, 60));

    /** Soldiers (Phase 5) use the same guns with damage x SOLDIER_DAMAGE and spread +1.5 deg. 0.7 until 13 Oct 2026, then 0.45
     *  when Ethan raised the player's gun damage (AK 5 -> 8): a soldier's AK still does about 3.6 and his MG 2.7, as before. */
    public static final float SOLDIER_DAMAGE = 0.45f, SOLDIER_EXTRA_SPREAD = 1.5f;
    /** The pintle guns (helicopter doors, the Humvee's roof ring) fire the machine gun's profile; their damage stays at the
     *  machine gun's old 4 when Ethan raised the hand guns (13 Oct 2026): for the player in a gun seat, and for the Humvee's
     *  braced AI gunner (others in a door seat do 6 x SOLDIER_DAMAGE = 2.7, as before). */
    public static final float MOUNT_GUN_DAMAGE = 4f;
    /** A soldier's round on an iron golem does this much of its damage (war spec 05 T-S2; a balance lever, see PROGRESS.md). */
    public static final float SOLDIER_VS_GOLEM = 0.15f;

    /** No longer given to the player (removed 12 Oct 2026, war spec R3): hidden, no recipe, swept from bags on join and
     *  respawn. Stays registered so old worlds still load. Rockets now live only on tanks (Projectiles.Kind.ROCKET). */
    public static final ethan.warmachines.item.RocketLauncherItem ROCKET_LAUNCHER = reg("rocket_launcher",
            new ethan.warmachines.item.RocketLauncherItem(new Item.Properties().setId(key("rocket_launcher")).stacksTo(1)));

    public static final Item BULLET = reg("bullet", new Item(new Item.Properties().setId(key("bullet")).stacksTo(64)));
    public static final Item TANK_SHELL = reg("tank_shell", new Item(new Item.Properties().setId(key("tank_shell")).stacksTo(16)));

    public static final Item TANK = reg("tank", new VehicleItem(new Item.Properties().setId(key("tank")).stacksTo(1),
            () -> ModEntities.TANK));
    public static final Item BIG_TANK = reg("big_tank", new VehicleItem(new Item.Properties().setId(key("big_tank")).stacksTo(1),
            () -> ModEntities.BIG_TANK));
    public static final Item CAR = reg("car", new VehicleItem(new Item.Properties().setId(key("car")).stacksTo(1),
            () -> ModEntities.CAR));

    public static final Item FIGHTER_JET = reg("fighter_jet", new VehicleItem(new Item.Properties().setId(key("fighter_jet")).stacksTo(1),
            () -> ModEntities.FIGHTER_JET));
    public static final Item HELICOPTER = reg("helicopter", new VehicleItem(new Item.Properties().setId(key("helicopter")).stacksTo(1),
            () -> ModEntities.HELICOPTER));

    // ---- Mask of Doom and the armour it conjures ----
    private static final ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> DOOM_ASSET = ResourceKey.create(
            net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath("warmachines", "doom"));

    private static Item.Properties armour(String name, net.minecraft.world.entity.EquipmentSlot slot) {
        return new Item.Properties().setId(key(name)).stacksTo(1)
                .component(net.minecraft.core.component.DataComponents.EQUIPPABLE,
                        net.minecraft.world.item.equipment.Equippable.builder(slot).setAsset(DOOM_ASSET).setSwappable(false).build());
    }

    public static final Item MASK_OF_DOOM = reg("mask_of_doom", new ethan.warmachines.item.MaskOfDoomItem(
            new Item.Properties().setId(key("mask_of_doom")).stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final Item DOOM_HELMET = reg("doom_helmet", new Item(armour("doom_helmet", net.minecraft.world.entity.EquipmentSlot.HEAD)));
    public static final Item DOOM_CHESTPLATE = reg("doom_chestplate", new Item(armour("doom_chestplate", net.minecraft.world.entity.EquipmentSlot.CHEST)));
    public static final Item DOOM_LEGGINGS = reg("doom_leggings", new Item(armour("doom_leggings", net.minecraft.world.entity.EquipmentSlot.LEGS)));
    public static final Item DOOM_BOOTS = reg("doom_boots", new Item(armour("doom_boots", net.minecraft.world.entity.EquipmentSlot.FEET)));

    // ---- the fighter pilot's gear (war spec 03, added 12 Oct): flight helmet with visor, oxygen mask and hose, and the flight suit ----
    private static final ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> PILOT_ASSET = ResourceKey.create(
            net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath("warmachines", "pilot"));

    private static Item.Properties pilotGear(String name, net.minecraft.world.entity.EquipmentSlot slot, double armour) {
        var mods = net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,
                        new net.minecraft.world.entity.ai.attributes.AttributeModifier(Identifier.fromNamespaceAndPath("warmachines", "armor." + name), armour,
                                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                        net.minecraft.world.entity.EquipmentSlotGroup.bySlot(slot))
                .build();
        return new Item.Properties().setId(key(name)).stacksTo(1)
                .component(net.minecraft.core.component.DataComponents.EQUIPPABLE,
                        net.minecraft.world.item.equipment.Equippable.builder(slot).setAsset(PILOT_ASSET).build())
                .component(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, mods);
    }

    public static final Item PILOT_HELMET = reg("pilot_helmet", new Item(pilotGear("pilot_helmet", net.minecraft.world.entity.EquipmentSlot.HEAD, 2)));
    public static final Item FLIGHT_SUIT = reg("flight_suit", new Item(pilotGear("flight_suit", net.minecraft.world.entity.EquipmentSlot.CHEST, 3)));
    public static final Item FLIGHT_SUIT_LEGS = reg("flight_suit_legs", new Item(pilotGear("flight_suit_legs", net.minecraft.world.entity.EquipmentSlot.LEGS, 2)));
    public static final Item FLIGHT_BOOTS = reg("flight_boots", new Item(pilotGear("flight_boots", net.minecraft.world.entity.EquipmentSlot.FEET, 1)));

    // ---- my soldiers' combat gear (war spec 05 LOOK): combat helmet, tactical vest, cargo pants with knee pads, laced boots,
    //      in camouflage and in all black. The armour counts for the player (3/6/2/1); a soldier's own armour stays 6
    //      (the stacks a soldier wears carry no armour bonus, see Soldier.gear). The 3D parts are drawn by CombatGearLayer.
    static final ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> COMBAT_ASSET = ResourceKey.create(
            net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath("warmachines", "combat"));
    static final ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> COMBAT_BLACK_ASSET = ResourceKey.create(
            net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath("warmachines", "combat_black"));

    private static Item.Properties gear(String name, net.minecraft.world.entity.EquipmentSlot slot, double armour,
                                        ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> asset) {
        var mods = net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,
                        new net.minecraft.world.entity.ai.attributes.AttributeModifier(Identifier.fromNamespaceAndPath("warmachines", "armor." + name), armour,
                                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                        net.minecraft.world.entity.EquipmentSlotGroup.bySlot(slot))
                .build();
        return new Item.Properties().setId(key(name)).stacksTo(1)
                .component(net.minecraft.core.component.DataComponents.EQUIPPABLE,
                        net.minecraft.world.item.equipment.Equippable.builder(slot).setAsset(asset).build())
                .component(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, mods);
    }

    private static Item gearItem(String name, net.minecraft.world.entity.EquipmentSlot slot, double armour,
                                 ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> asset) {
        return reg(name, new Item(gear(name, slot, armour, asset)));
    }

    public static final Item COMBAT_HELMET = gearItem("combat_helmet", net.minecraft.world.entity.EquipmentSlot.HEAD, 3, COMBAT_ASSET);
    public static final Item TACTICAL_VEST = gearItem("tactical_vest", net.minecraft.world.entity.EquipmentSlot.CHEST, 6, COMBAT_ASSET);
    public static final Item COMBAT_PANTS = gearItem("combat_pants", net.minecraft.world.entity.EquipmentSlot.LEGS, 2, COMBAT_ASSET);
    public static final Item COMBAT_BOOTS = gearItem("combat_boots", net.minecraft.world.entity.EquipmentSlot.FEET, 1, COMBAT_ASSET);
    public static final Item BLACK_COMBAT_HELMET = gearItem("black_combat_helmet", net.minecraft.world.entity.EquipmentSlot.HEAD, 3, COMBAT_BLACK_ASSET);
    public static final Item BLACK_TACTICAL_VEST = gearItem("black_tactical_vest", net.minecraft.world.entity.EquipmentSlot.CHEST, 6, COMBAT_BLACK_ASSET);
    public static final Item BLACK_COMBAT_PANTS = gearItem("black_combat_pants", net.minecraft.world.entity.EquipmentSlot.LEGS, 2, COMBAT_BLACK_ASSET);
    public static final Item BLACK_COMBAT_BOOTS = gearItem("black_combat_boots", net.minecraft.world.entity.EquipmentSlot.FEET, 1, COMBAT_BLACK_ASSET);

    /** Camo or black combat gear (helmet, vest, pants, boots). */
    public static boolean isCombatGear(net.minecraft.world.item.ItemStack st) {
        return st.is(COMBAT_HELMET) || st.is(TACTICAL_VEST) || st.is(COMBAT_PANTS) || st.is(COMBAT_BOOTS) || isBlackGear(st);
    }

    public static boolean isBlackGear(net.minecraft.world.item.ItemStack st) {
        return st.is(BLACK_COMBAT_HELMET) || st.is(BLACK_TACTICAL_VEST) || st.is(BLACK_COMBAT_PANTS) || st.is(BLACK_COMBAT_BOOTS);
    }

    // ---- the city's old guns (war spec 06): placed from the item they are the player's own (MILITARY) ----
    public static final Item CANNON = reg("cannon", new ethan.warmachines.item.SiegeItem(new Item.Properties().setId(key("cannon")).stacksTo(1), false));
    public static final Item CATAPULT = reg("catapult", new ethan.warmachines.item.SiegeItem(new Item.Properties().setId(key("catapult")).stacksTo(1), true));

    // ---- war spec 08: more machines ----
    public static final Item HUMVEE_GUN = reg("humvee_gun", new VehicleItem(new Item.Properties().setId(key("humvee_gun")).stacksTo(1),
            () -> ModEntities.HUMVEE_GUN));
    public static final Item HUMVEE_TROOP = reg("humvee_troop", new VehicleItem(new Item.Properties().setId(key("humvee_troop")).stacksTo(1),
            () -> ModEntities.HUMVEE_TROOP));
    public static final Item TROOP_TRUCK = reg("troop_truck", new VehicleItem(new Item.Properties().setId(key("troop_truck")).stacksTo(1),
            () -> ModEntities.TROOP_TRUCK));
    public static final Item HOWITZER = reg("howitzer", new ethan.warmachines.item.SiegeItem(new Item.Properties().setId(key("howitzer")).stacksTo(1), ethan.warmachines.item.SiegeItem.HOWITZER));

    // ---- war spec 09: the Command Radio, smoke grenades (white, red), the flare gun ----
    public static final Item COMMAND_RADIO = reg("command_radio", new ethan.warmachines.item.RadioItem(new Item.Properties().setId(key("command_radio")).stacksTo(1)));
    public static final Item SMOKE_GRENADE = reg("smoke_grenade", new ethan.warmachines.item.SmokeGrenadeItem(new Item.Properties().setId(key("smoke_grenade")).stacksTo(16)));
    public static final Item RED_SMOKE_GRENADE = reg("red_smoke_grenade", new ethan.warmachines.item.SmokeGrenadeItem(new Item.Properties().setId(key("red_smoke_grenade")).stacksTo(16)));
    /** The flare gun: 3 flares in the magazine, reload 40 ticks (the guns' reload system); a flare goes straight up (Flares). */
    public static final GunItem FLARE_GUN = reg("flare_gun", new GunItem(new Item.Properties().setId(key("flare_gun")).stacksTo(1),
            0f, 12, 0f, 0f, 0, 1, 1.5f, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f).withMagazine(3, 40));

    /** Ethan, 16 Oct 2026 ("give me a jetpack"): worn in the chest slot (it counts as the vest's armour, 6), drawn in 3D on
     *  his back by JetpackLayer (no armour texture). Hold Space in the air to fly up, let go to hover, Shift to go down
     *  (Jetpack, client/JetpackClient). Some of his soldiers wear one too (Soldier.jetpack). */
    public static final Item JETPACK = reg("jetpack", new Item(jetpackProps()));

    private static Item.Properties jetpackProps() {
        var mods = net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,
                        new net.minecraft.world.entity.ai.attributes.AttributeModifier(Identifier.fromNamespaceAndPath("warmachines", "armor.jetpack"), 6,
                                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                        net.minecraft.world.entity.EquipmentSlotGroup.CHEST)
                .build();
        return new Item.Properties().setId(key("jetpack")).stacksTo(1)
                .component(net.minecraft.core.component.DataComponents.EQUIPPABLE,
                        net.minecraft.world.item.equipment.Equippable.builder(net.minecraft.world.entity.EquipmentSlot.CHEST).build())
                .component(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, mods);
    }

    public static void init() {}
}
