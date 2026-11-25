package ethan.warmachines.item;

import ethan.warmachines.Side;
import ethan.warmachines.entity.VillageCannon;
import ethan.warmachines.entity.VillageCatapult;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** Places a cannon or catapult where you click, facing where you face. Placed from the item it is the player's own
 *  (MILITARY): it fires at the city's units in war. The city builder's are CITY (VillageCannon.spawn / VillageCatapult.spawn). */
public class SiegeItem extends Item {
    public static final int CANNON = 0, CATAPULT = 1, HOWITZER = 2;
    private final int kind;

    public SiegeItem(Properties props, boolean catapult) { this(props, catapult ? CATAPULT : CANNON); }

    public SiegeItem(Properties props, int kind) {
        super(props);
        this.kind = kind;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        float yaw = ctx.getPlayer() == null ? 0f : ctx.getPlayer().getYRot();
        Vec3 at = Vec3.atBottomCenterOf(pos);
        net.minecraft.world.entity.Entity e = switch (kind) {
            case CATAPULT -> VillageCatapult.spawn(level, at, yaw, Side.Team.MILITARY);
            case HOWITZER -> ethan.warmachines.entity.Howitzer.spawn(level, at, yaw);
            default -> VillageCannon.spawn(level, at, yaw, Side.Team.MILITARY);
        };
        if (e == null) return InteractionResult.FAIL;
        if (ctx.getPlayer() == null || !ctx.getPlayer().hasInfiniteMaterials()) ctx.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }
}
