package ethan.warmachines.item;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** War spec 09: a smoke grenade (white or red), thrown with the use key in an arc; it bursts 1 s after the throw. */
public class SmokeGrenadeItem extends Item {
    public static int thrown;

    public SmokeGrenadeItem(Properties props) { super(props); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.6f, 0.6f);
        if (!level.isClientSide()) {
            var g = new ethan.warmachines.entity.SmokeGrenade(level, player, st.copyWithCount(1));
            g.shootFromRotation(player, player.getXRot(), player.getYRot(), 0f, 1.1f, 1.0f);
            level.addFreshEntity(g);
            thrown++;
        }
        player.getCooldowns().addCooldown(st, 20);
        if (!player.getAbilities().instabuild) st.shrink(1);
        return InteractionResult.SUCCESS;
    }
}
