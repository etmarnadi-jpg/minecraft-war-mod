package ethan.warmachines;

import ethan.warmachines.entity.Car;
import ethan.warmachines.entity.Tank;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;

public final class ModEntities {
    private ModEntities() {}

    private static <T extends net.minecraft.world.entity.Entity> ResourceKey<EntityType<?>> key(String n) {
        return ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("warmachines", n));
    }

    public static final EntityType<Tank> TANK = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("tank"),
            EntityType.Builder.<Tank>of(Tank::new, MobCategory.MISC)
                    .sized(3.0f, 1.9f).passengerAttachments(1.35f).clientTrackingRange(10).fireImmune()
                    .build(key("tank")));

    /** The big tank (war phase 4, walk-in since phase 8C): a 12 x 12 box 8 high (the model is 14 wide and 28.6 long). */
    public static final EntityType<ethan.warmachines.entity.BigTank> BIG_TANK = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("big_tank"),
            EntityType.Builder.<ethan.warmachines.entity.BigTank>of(ethan.warmachines.entity.BigTank::new, MobCategory.MISC)
                    .sized(12.0f, 8.0f).clientTrackingRange(12).updateInterval(1).fireImmune()
                    .build(key("big_tank")));

    public static final EntityType<Car> CAR = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("car"),
            EntityType.Builder.<Car>of(Car::new, MobCategory.MISC)
                    .sized(2.0f, 1.3f)
                    .passengerAttachments(new Vec3(-0.45, 0.45, 0.25), new Vec3(0.45, 0.45, 0.25))
                    .clientTrackingRange(12)
                    .build(key("car")));

    public static final EntityType<ethan.warmachines.entity.FighterJet> FIGHTER_JET = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("fighter_jet"),
            EntityType.Builder.<ethan.warmachines.entity.FighterJet>of(ethan.warmachines.entity.FighterJet::new, MobCategory.MISC)
                    .sized(2.4f, 1.6f).clientTrackingRange(16).updateInterval(1).fireImmune()
                    .build(key("fighter_jet")));

    /** The helicopter (war spec 07, grown by 07B): 16.5 long, the 16.8-wide rotor drawn above; the box is the cabin and fuselage. */
    public static final EntityType<ethan.warmachines.entity.Helicopter> HELICOPTER = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("helicopter"),
            EntityType.Builder.<ethan.warmachines.entity.Helicopter>of(ethan.warmachines.entity.Helicopter::new, MobCategory.MISC)
                    .sized(4.2f, 4.1f).clientTrackingRange(16).updateInterval(1).fireImmune()
                    .build(key("helicopter")));

    /** A paratrooper's (or a bailing player's) parachute: the rider hangs at its position. Never saved (Parachute.shouldBeSaved);
     *  the type must stay serializable, or vanilla startRiding refuses it as a vehicle on the server. */
    public static final EntityType<ethan.warmachines.entity.Parachute> PARACHUTE = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("parachute"),
            EntityType.Builder.<ethan.warmachines.entity.Parachute>of(ethan.warmachines.entity.Parachute::new, MobCategory.MISC)
                    .sized(0.6f, 0.6f).clientTrackingRange(10).updateInterval(1).fireImmune()
                    .build(key("parachute")));

    /** A jet missile or bomb in flight (the model only; Projectiles flies it). */
    public static final EntityType<ethan.warmachines.entity.Ordnance> ORDNANCE = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("ordnance"),
            EntityType.Builder.<ethan.warmachines.entity.Ordnance>of(ethan.warmachines.entity.Ordnance::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f).clientTrackingRange(16).updateInterval(1).noSave().fireImmune()
                    .build(key("ordnance")));

    /** War spec 09: a thrown smoke grenade. */
    public static final EntityType<ethan.warmachines.entity.SmokeGrenade> SMOKE_GRENADE = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("smoke_grenade"),
            EntityType.Builder.<ethan.warmachines.entity.SmokeGrenade>of(ethan.warmachines.entity.SmokeGrenade::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f).clientTrackingRange(6).updateInterval(5).noSave()
                    .build(key("smoke_grenade")));

    /** My soldiers (war spec 05): player-sized. */
    public static final EntityType<ethan.warmachines.entity.Soldier> SOLDIER = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("soldier"),
            EntityType.Builder.<ethan.warmachines.entity.Soldier>of(ethan.warmachines.entity.Soldier::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(10)
                    .build(key("soldier")));

    /** The city's swordsmen and knights (war spec 06): player-sized. */
    public static final EntityType<ethan.warmachines.entity.VillageDefender> DEFENDER = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("defender"),
            EntityType.Builder.<ethan.warmachines.entity.VillageDefender>of(ethan.warmachines.entity.VillageDefender::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f).eyeHeight(1.7f).clientTrackingRange(10)
                    .build(key("defender")));

    /** The city's cannon: barrel 3 long on a two-wheeled carriage (the box is the carriage and the breech). */
    public static final EntityType<ethan.warmachines.entity.VillageCannon> VILLAGE_CANNON = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("village_cannon"),
            EntityType.Builder.<ethan.warmachines.entity.VillageCannon>of(ethan.warmachines.entity.VillageCannon::new, MobCategory.MISC)
                    .sized(1.6f, 1.3f).eyeHeight(1.0f).clientTrackingRange(10).fireImmune()
                    .build(key("village_cannon")));

    /** The city's catapult: a frame on four wheels with a throwing arm. */
    public static final EntityType<ethan.warmachines.entity.VillageCatapult> VILLAGE_CATAPULT = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("village_catapult"),
            EntityType.Builder.<ethan.warmachines.entity.VillageCatapult>of(ethan.warmachines.entity.VillageCatapult::new, MobCategory.MISC)
                    .sized(2.4f, 2.6f).eyeHeight(2.0f).clientTrackingRange(10)
                    .build(key("village_catapult")));

    // ---- war spec 08: more military units and the city's fair counters ----
    /** The gun Humvee and the troop Humvee: 5.6 long; the box is the middle of the body (as the car's). */
    public static final EntityType<ethan.warmachines.entity.Humvee> HUMVEE_GUN = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("humvee_gun"),
            EntityType.Builder.<ethan.warmachines.entity.Humvee>of((t, l) -> new ethan.warmachines.entity.Humvee(t, l, true), MobCategory.MISC)
                    .sized(3.6f, 2.76f).clientTrackingRange(12).build(key("humvee_gun")));
    public static final EntityType<ethan.warmachines.entity.Humvee> HUMVEE_TROOP = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("humvee_troop"),
            EntityType.Builder.<ethan.warmachines.entity.Humvee>of((t, l) -> new ethan.warmachines.entity.Humvee(t, l, false), MobCategory.MISC)
                    .sized(3.6f, 2.76f).clientTrackingRange(12).build(key("humvee_troop")));
    public static final EntityType<ethan.warmachines.entity.TroopTruck> TROOP_TRUCK = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("troop_truck"),
            EntityType.Builder.<ethan.warmachines.entity.TroopTruck>of(ethan.warmachines.entity.TroopTruck::new, MobCategory.MISC)
                    .sized(3.6f, 3.5f).clientTrackingRange(12).build(key("troop_truck")));
    public static final EntityType<ethan.warmachines.entity.Howitzer> HOWITZER = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("howitzer"),
            EntityType.Builder.<ethan.warmachines.entity.Howitzer>of(ethan.warmachines.entity.Howitzer::new, MobCategory.MISC)
                    .sized(2.6f, 1.8f).eyeHeight(1.4f).clientTrackingRange(12).fireImmune().build(key("howitzer")));
    public static final EntityType<ethan.warmachines.entity.VillageBallista> VILLAGE_BALLISTA = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("village_ballista"),
            EntityType.Builder.<ethan.warmachines.entity.VillageBallista>of(ethan.warmachines.entity.VillageBallista::new, MobCategory.MISC)
                    .sized(1.8f, 2.0f).eyeHeight(1.6f).clientTrackingRange(10).build(key("village_ballista")));
    public static final EntityType<ethan.warmachines.entity.VillageTrebuchet> VILLAGE_TREBUCHET = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("village_trebuchet"),
            EntityType.Builder.<ethan.warmachines.entity.VillageTrebuchet>of(ethan.warmachines.entity.VillageTrebuchet::new, MobCategory.MISC)
                    .sized(3.6f, 6.0f).eyeHeight(4.0f).clientTrackingRange(12).build(key("village_trebuchet")));
    public static final EntityType<ethan.warmachines.entity.VillageCleric> VILLAGE_CLERIC = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("village_cleric"),
            EntityType.Builder.<ethan.warmachines.entity.VillageCleric>of(ethan.warmachines.entity.VillageCleric::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f).eyeHeight(1.7f).clientTrackingRange(10).build(key("village_cleric")));

    public static void init() {}
}
