package ethan.warmachines.item;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

import java.util.function.Supplier;

/** Places a vehicle (tank or car) where you click. */
public class VehicleItem extends Item {
    private final Supplier<EntityType<?>> type;

    public VehicleItem(Properties props, Supplier<EntityType<?>> type) {
        super(props);
        this.type = type;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        Entity e = type.get().create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        if (e == null) return InteractionResult.FAIL;
        float yaw = ctx.getPlayer() == null ? 0f : ctx.getPlayer().getYRot();
        e.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0f);
        level.addFreshEntity(e);
        if (ctx.getPlayer() == null || !ctx.getPlayer().hasInfiniteMaterials()) ctx.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }
}
