package ethan.warmachines.item;

import net.minecraft.sounds.SoundEvents;

/** Infinite-ammo rocket launcher: hold the use key. Fired by Weapons through Shooting.rocket. */
public class RocketLauncherItem extends GunItem {
    public RocketLauncherItem(Properties props) {
        super(props, 60f, 25, 0f, 0f, 250, 1, 0f, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.7f);
    }
}
