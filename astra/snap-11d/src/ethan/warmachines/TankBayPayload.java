package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client to server (SPEC-04B), about the big tank {@code tank}: action 0 = I walked in up the ramp, 1 = I walked out,
 * 2 = I drive my docked small tank out, 3 = B inside: the driver drives where I look (again: stop).
 */
public record TankBayPayload(int action, int tank) implements CustomPacketPayload {
    public static final int ENTER = 0, LEAVE = 1, UNDOCK = 2, DRIVE_ORDER = 3;
    public static final CustomPacketPayload.Type<TankBayPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "tank_bay"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TankBayPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TankBayPayload::action,
            ByteBufCodecs.VAR_INT, TankBayPayload::tank,
            TankBayPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
