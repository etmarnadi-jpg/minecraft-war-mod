package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sent once when Space is pressed while flying the fighter jet: drop the bomb. */
public record JetBombPayload() implements CustomPacketPayload {
    public static final JetBombPayload INSTANCE = new JetBombPayload();
    public static final CustomPacketPayload.Type<JetBombPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "jet_bomb"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JetBombPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
