package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client (war spec 08): the city's militia wave now under way (0 = none: the HUD line is hidden). */
public record MilitiaPayload(int wave) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MilitiaPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "militia"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MilitiaPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MilitiaPayload::wave,
            MilitiaPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
}
