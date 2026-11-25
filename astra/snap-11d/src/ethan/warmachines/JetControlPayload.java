package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Sent every tick by the pilot's game while flying a fighter jet (the pilot's game moves the jet, like every vehicle a
 * player drives): throttle, airspeed, roll, gear, the cannon trigger, and crash damage the pilot's game measured (0 if none). The server
 * keeps them so other players see the bank and the afterburner, and so the jet flies on if the pilot ejects.
 */
public record JetControlPayload(float throttle, float speed, float roll, boolean gearDown, boolean trigger, float impact) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<JetControlPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "jet_control"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JetControlPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, JetControlPayload::throttle,
            ByteBufCodecs.FLOAT, JetControlPayload::speed,
            ByteBufCodecs.FLOAT, JetControlPayload::roll,
            ByteBufCodecs.BOOL, JetControlPayload::gearDown,
            ByteBufCodecs.BOOL, JetControlPayload::trigger,
            ByteBufCodecs.FLOAT, JetControlPayload::impact,
            JetControlPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
