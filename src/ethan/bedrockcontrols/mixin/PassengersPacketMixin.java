package ethan.bedrockcontrols.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * War phase 14 (complaint 15: his play log had about 100 "Received passengers for unknown entity" lines a war). When his
 * screen starts showing a soldier who sits in a machine, the game sends "who rides that machine" for the soldier first and
 * the machine itself a moment later; the first note names a machine his screen does not have yet, so it was dropped with
 * that warning. The machine's own arrival always carries its riders again, so nothing is lost: the early note is set aside
 * quietly. Riders on his screen match the server's (self-test T-WH8).
 */
@Mixin(ClientPacketListener.class)
public abstract class PassengersPacketMixin {
    @Shadow private ClientLevel level;

    @Inject(method = "handleSetEntityPassengersPacket", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER))
    private void warmachines$early(ClientboundSetPassengersPacket packet, CallbackInfo ci) {
        if (level != null && level.getEntity(packet.getVehicle()) == null) ci.cancel();
    }
}
