package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Sent every tick by the pilot's game while flying a helicopter (his game moves it): the bank, the rotor speed and any
 * crash damage his game measured (0 if none). The server keeps them so everyone else sees the same bank and rotor.
 */
public record HeliControlPayload(float roll, float rotor, float impact) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<HeliControlPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "heli_control"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HeliControlPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, HeliControlPayload::roll,
            ByteBufCodecs.FLOAT, HeliControlPayload::rotor,
            ByteBufCodecs.FLOAT, HeliControlPayload::impact,
            HeliControlPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
