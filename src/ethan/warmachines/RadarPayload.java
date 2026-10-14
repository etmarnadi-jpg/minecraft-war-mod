package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client (war spec 09): the radar's dots around the player, 3 bytes each: the class ({@link Radar}), x and z
 *  relative to the player, scaled so 127 = 200 blocks. At most 300 dots. */
public record RadarPayload(byte[] dots) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RadarPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "radar"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RadarPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE_ARRAY, RadarPayload::dots,
            RadarPayload::new);

    public int count() { return dots.length / 3; }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
}
