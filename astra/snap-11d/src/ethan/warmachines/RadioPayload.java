package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client (war spec 09): the radio's chosen order (0..3), whether the war is on, the artillery and reinforcement
 *  cooldowns in seconds, and the Captain's order shown on the radio line (-1 = no Captain). */
public record RadioPayload(int mode, boolean war, int artillery, int reinforce, int captain) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RadioPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "radio"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RadioPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RadioPayload::mode,
            ByteBufCodecs.BOOL, RadioPayload::war,
            ByteBufCodecs.VAR_INT, RadioPayload::artillery,
            ByteBufCodecs.VAR_INT, RadioPayload::reinforce,
            ByteBufCodecs.VAR_INT, RadioPayload::captain,
            RadioPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
}
