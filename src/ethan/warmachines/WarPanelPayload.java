package ethan.warmachines;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client, once a second (phase 14, Ethan: "the UI is ass, I can't do anything"): what the war panel shows: war or
 * peace, the fight on or waiting for him, the war's clock, the army's and the city's strength, how much of the flag is
 * taken, and the one thing he should do now.
 */
public record WarPanelPayload(boolean war, boolean fighting, int secs, int army, int city, int flagPct, String todo) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<WarPanelPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("warmachines", "warpanel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WarPanelPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, WarPanelPayload::war,
            ByteBufCodecs.BOOL, WarPanelPayload::fighting,
            ByteBufCodecs.VAR_INT, WarPanelPayload::secs,
            ByteBufCodecs.VAR_INT, WarPanelPayload::army,
            ByteBufCodecs.VAR_INT, WarPanelPayload::city,
            ByteBufCodecs.VAR_INT, WarPanelPayload::flagPct,
            ByteBufCodecs.STRING_UTF8, WarPanelPayload::todo,
            WarPanelPayload::new);
    public static final WarPanelPayload NONE = new WarPanelPayload(false, false, 0, 0, 0, 0, "");

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
}
