package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the player did with the doom powers: a tap of F, a double tap, holding F (every tick), or landing from a dive. */
public record DoomPayload(int action) implements CustomPacketPayload {
    public static final int SINGLE = 0, DOUBLE = 1, BEAM = 2, SLAM = 3;
    public static final CustomPacketPayload.Type<DoomPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "doom"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DoomPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, DoomPayload::action, DoomPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
