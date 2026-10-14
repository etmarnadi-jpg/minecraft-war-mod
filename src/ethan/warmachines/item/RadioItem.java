package ethan.warmachines.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** War spec 09: the Command Radio. The use key sends the chosen order ({@link ethan.warmachines.Radio}); V (the reload key)
 *  picks the next order while the radio is in the hand. */
public class RadioItem extends Item {
    public RadioItem(Properties props) { super(props); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer sp) ethan.warmachines.Radio.use(sp);
        player.getCooldowns().addCooldown(player.getItemInHand(hand), 10);
        return InteractionResult.SUCCESS;
    }
}
