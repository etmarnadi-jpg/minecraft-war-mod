package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sent when Jump is pressed while driving: gets you out of the car or tank. */
public record ExitPayload() implements CustomPacketPayload {
    public static final ExitPayload INSTANCE = new ExitPayload();
    public static final CustomPacketPayload.Type<ExitPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "exit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ExitPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
