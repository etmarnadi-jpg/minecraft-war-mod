package ethan.warmachines.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** War spec 09: a thrown smoke grenade. Flies in an arc, stops where it lands, bursts into a cloud 20 ticks after the throw. */
public class SmokeGrenade extends net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile {
    public static final int FUSE = 20;
    private boolean stopped;
    private int age;

    public SmokeGrenade(EntityType<? extends SmokeGrenade> type, Level level) { super(type, level); }

    public SmokeGrenade(Level level, LivingEntity owner, ItemStack stack) {
        super(ethan.warmachines.ModEntities.SMOKE_GRENADE, owner, level, stack);
    }

    @Override
    protected Item getDefaultItem() { return ethan.warmachines.ModItems.SMOKE_GRENADE; }

    public boolean red() { return getItem().is(ethan.warmachines.ModItems.RED_SMOKE_GRENADE); }

    @Override
    public void tick() {
        age++;
        if (stopped) {
            setDeltaMovement(Vec3.ZERO);
            baseTick();
        } else super.tick();
        if (!level().isClientSide() && age >= FUSE && isAlive()) {
            var sl = (net.minecraft.server.level.ServerLevel) level();
            // the cloud sits on the ground under the grenade
            int gy = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(getX()), (int) Math.floor(getZ()));
            double y = Math.min(getY(), gy);
            if (getY() - gy > 6) y = getY() - 2;   // still high in the air (over a cliff): the cloud forms where it is
            ethan.warmachines.Smoke.burst(sl, new Vec3(getX(), y, getZ()), red());
            discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        stopped = true;
        Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i());
        setPos(hit.getLocation().add(n.scale(0.15)));
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        stopped = true;
        setDeltaMovement(Vec3.ZERO);
    }

    @Override
    protected void onHit(net.minecraft.world.phys.HitResult hit) {
        // no discard on hitting something: it lies there smoking until the fuse is done
        if (hit instanceof BlockHitResult b) onHitBlock(b);
        else if (hit instanceof EntityHitResult e) onHitEntity(e);
    }
}
