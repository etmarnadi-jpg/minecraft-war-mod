package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server (war spec 09): the K key turned the radar on or off. */
public record RadarTogglePayload(boolean on) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RadarTogglePayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "radar_toggle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RadarTogglePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, RadarTogglePayload::on,
            RadarTogglePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
}
