package ethan.bedrockcontrols.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * War phase 14 (lag: the flight recorder put 14% of the server's time in war in the city fighters' and golems' melee goal
 * searching a new path to their target every 4 to 20 ticks, up to 96 blocks long). In a war, a fighter or golem chasing a
 * target over 16 blocks away keeps the path it has while that path still ends near the target, and searches again at most
 * once a second ({@link ethan.warmachines.PathThrottle}); close in it chases exactly as before.
 */
@Mixin(MeleeAttackGoal.class)
public abstract class MeleeThrottleMixin {
    @Shadow @Final protected PathfinderMob mob;

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;moveTo(Lnet/minecraft/world/entity/Entity;ID)Z"))
    private boolean warmachines$moveTo(PathNavigation nav, Entity target, int reach, double speed) {
        if (ethan.warmachines.PathThrottle.keepChasePath(mob, nav, target)) return true;
        return nav.moveTo(target, reach, speed);
    }
}
