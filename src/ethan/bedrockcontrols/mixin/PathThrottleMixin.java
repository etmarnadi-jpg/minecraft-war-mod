package ethan.bedrockcontrols.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * War phase 14 (lag: the flight recorder put 12% of the server's time in war in path re-searches after blocks changed:
 * every blast that breaks blocks near a mob's path makes it search its whole path again, at most once a second). In a
 * war the city's fighters, golems, villagers and the army's soldiers re-search at most once every 3 s
 * ({@link ethan.warmachines.PathThrottle}); they keep walking the path they have meanwhile.
 */
@Mixin(PathNavigation.class)
public abstract class PathThrottleMixin {
    @Shadow @Final protected Mob mob;
    @Shadow @Final protected Level level;
    @Shadow protected boolean hasDelayedRecomputation;
    @Shadow protected long timeLastRecompute;

    @Inject(method = "recomputePath", at = @At("HEAD"), cancellable = true)
    private void warmachines$recompute(CallbackInfo ci) {
        if (ethan.warmachines.PathThrottle.slowRecompute(mob, level.getGameTime() - timeLastRecompute)) { hasDelayedRecomputation = true; ci.cancel(); }
    }
}
