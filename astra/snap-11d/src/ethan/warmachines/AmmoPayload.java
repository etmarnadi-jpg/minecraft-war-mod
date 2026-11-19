package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: the ammo display for the gun in hand. item = "" means no gun in hand (nothing shown). */
public record AmmoPayload(String item, int inMag, int magazine, boolean reloading) implements CustomPacketPayload {
    public static final AmmoPayload NONE = new AmmoPayload("", 0, 0, false);
    public static final CustomPacketPayload.Type<AmmoPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "ammo"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AmmoPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, AmmoPayload::item,
            ByteBufCodecs.VAR_INT, AmmoPayload::inMag,
            ByteBufCodecs.VAR_INT, AmmoPayload::magazine,
            ByteBufCodecs.BOOL, AmmoPayload::reloading,
            AmmoPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
