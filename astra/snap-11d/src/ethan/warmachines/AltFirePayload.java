package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sent every tick the attack key (F) is held while driving a tank: the tank's rockets (secondary fire). */
public record AltFirePayload() implements CustomPacketPayload {
    public static final AltFirePayload INSTANCE = new AltFirePayload();
    public static final CustomPacketPayload.Type<AltFirePayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "alt_fire"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AltFirePayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
