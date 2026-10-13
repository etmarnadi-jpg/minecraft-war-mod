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

    /** The big tank (war phase 4): a 6 x 6 box 4.6 high (the model is 12 long); seats come from BigTank.SEATS. */
    public static final EntityType<ethan.warmachines.entity.BigTank> BIG_TANK = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("big_tank"),
            EntityType.Builder.<ethan.warmachines.entity.BigTank>of(ethan.warmachines.entity.BigTank::new, MobCategory.MISC)
                    .sized(6.0f, 4.6f).clientTrackingRange(12).fireImmune()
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

    /** The helicopter (war spec 07): 13 long, the 14-wide rotor drawn above; the box is the cabin and fuselage. */
    public static final EntityType<ethan.warmachines.entity.Helicopter> HELICOPTER = Registry.register(BuiltInRegistries.ENTITY_TYPE, key("helicopter"),
            EntityType.Builder.<ethan.warmachines.entity.Helicopter>of(ethan.warmachines.entity.Helicopter::new, MobCategory.MISC)
                    .sized(3.4f, 3.4f).clientTrackingRange(16).updateInterval(1).fireImmune()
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

    public static void init() {}
}
