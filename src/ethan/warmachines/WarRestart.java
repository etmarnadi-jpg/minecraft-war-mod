package ethan.warmachines;

import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/**
 * {@code /war restart}: the same as {@code ~/builds/minecraft-play/reset-war.sh}, from the chat. On a dedicated server (Java Play on the
 * Spark) it writes the marker {@code restart-war.request} in the server folder and stops the server after 5 seconds; the server's start
 * script sees the marker, puts the saved world from before the war back, sets {@code warbuild.once} (the city and the base are built when
 * he joins) and starts the server again. In a single-player game the world files are open, so it says to run reset-war.sh instead.
 */
final class WarRestart {
    private static final int COUNTDOWN_TICKS = 100;
    private static int countdown = -1;
    private static boolean hooked = false;

    private WarRestart() {}

    static int run(MinecraftServer server) {
        if (!server.isDedicatedServer()) {
            tell(server, "War restart: this game runs the world itself, so it cannot swap its own world. Close the game and run reset-war.sh.");
            return 0;
        }
        if (countdown >= 0) {
            tell(server, "War restart: already on its way.");
            return 1;
        }
        try {
            Path marker = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("restart-war.request");
            Files.writeString(marker, "restart\n");
        } catch (Exception e) {
            tell(server, "War restart: could not write the restart marker: " + e);
            System.out.println("[war] restart: marker failed: " + e);
            return 0;
        }
        if (!hooked) {
            hooked = true;
            ServerTickEvents.END_SERVER_TICK.register(WarRestart::tick);
        }
        countdown = COUNTDOWN_TICKS;
        tell(server, "WAR RESTART: the world goes back to before the war and the server restarts in 5 seconds. Rejoin in about 3 minutes.");
        System.out.println("[war] restart: marker written, stopping in 5 s");
        return 1;
    }

    private static void tick(MinecraftServer server) {
        if (countdown < 0) return;
        if (--countdown == 0) {
            countdown = -1;
            System.out.println("[war] restart: stopping the server now");
            server.halt(false);
        }
    }

    private static void tell(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }
}
