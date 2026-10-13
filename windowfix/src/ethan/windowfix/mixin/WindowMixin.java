package ethan.windowfix.mixin;

import com.mojang.blaze3d.platform.Window;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Point;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.nio.IntBuffer;
import java.nio.FloatBuffer;

// Open the game window centred on the monitor under the mouse (where the launcher's
// Play button was just clicked) instead of wherever macOS first puts it.
@Mixin(Window.class)
public class WindowMixin {
    private static final int SDL_WINDOWPOS_CENTERED_MASK = 0x2FFF0000;

    @Redirect(method = "<init>(Lcom/mojang/blaze3d/platform/WindowEventHandler;Lcom/mojang/blaze3d/platform/DisplayData;Ljava/lang/String;ZLjava/lang/String;Lcom/mojang/blaze3d/platform/MonitorManager;Lcom/mojang/renderpearl/api/device/GpuBackend;I)V",
              at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_GetWindowPosition(JLjava/nio/IntBuffer;Ljava/nio/IntBuffer;)Z"))
    private boolean windowfix$centerOnMouseDisplay(long handle, IntBuffer x, IntBuffer y) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer mx = stack.mallocFloat(1);
            FloatBuffer my = stack.mallocFloat(1);
            SDLMouse.SDL_GetGlobalMouseState(mx, my);
            SDL_Point point = SDL_Point.malloc(stack).x((int) mx.get(0)).y((int) my.get(0));
            int display = SDLVideo.SDL_GetDisplayForPoint(point);
            if (display != 0) {
                int centered = SDL_WINDOWPOS_CENTERED_MASK | display;
                SDLVideo.SDL_SetWindowPosition(handle, centered, centered);
                SDLVideo.SDL_SyncWindow(handle);
            }
        } catch (Throwable ignored) {
        }
        return SDLVideo.SDL_GetWindowPosition(handle, x, y);
    }
}
