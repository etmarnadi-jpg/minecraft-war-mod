package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client (SPEC-04B): you now walk inside big tank {@code tank} at mesh point (x, y, z); tank = -1: you are out. */
public record InsideTankPayload(int tank, float x, float y, float z) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<InsideTankPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "inside_tank"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InsideTankPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, InsideTankPayload::tank,
            ByteBufCodecs.FLOAT, InsideTankPayload::x,
            ByteBufCodecs.FLOAT, InsideTankPayload::y,
            ByteBufCodecs.FLOAT, InsideTankPayload::z,
            InsideTankPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
