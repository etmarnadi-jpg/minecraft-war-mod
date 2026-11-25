package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** War spec 07B: B inside a machine moves you to the next free seat. */
public record SeatSwapPayload() implements CustomPacketPayload {
    public static final SeatSwapPayload INSTANCE = new SeatSwapPayload();
    public static final CustomPacketPayload.Type<SeatSwapPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "seat_swap"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SeatSwapPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
