package ethan.warmachines.client;

import net.minecraft.world.entity.player.Player;

/**
 * The local player for entity code that runs on both sides (16 Oct 2026, the Spark's dedicated server): a direct
 * {@code Minecraft.getInstance().player} in an entity class made the verifier load LocalPlayer on a server and it crashed.
 * Only ever called on the client.
 */
public final class LocalView {
    private LocalView() {}

    public static Player player() { return net.minecraft.client.Minecraft.getInstance().player; }
}
