package ethan.warmachines.item;

import ethan.warmachines.Doom;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Hold it and press the use key (R): doom on. Press again: doom off. */
public class MaskOfDoomItem extends Item {
    public MaskOfDoomItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        ItemStack st = player.getItemInHand(hand);
        player.getCooldowns().addCooldown(st, 30);
        Doom.toggle(sp);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
