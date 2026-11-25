package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sent every tick the fire key (use key) is held with a gun in hand or while driving the tank. */
public record FirePayload() implements CustomPacketPayload {
    public static final FirePayload INSTANCE = new FirePayload();
    public static final CustomPacketPayload.Type<FirePayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "fire"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FirePayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
