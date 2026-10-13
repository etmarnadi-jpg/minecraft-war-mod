package ethan.warmachines.item;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;

/** A gun. All the firing is done by the server when the fire packet arrives (see Weapons). */
public class GunItem extends Item {
    public final float damage;
    public final int cooldownTicks;
    public final float spreadDeg;
    /** 0 = no block damage (bullets never explode), negative = breaks exactly the one block hit (pistol). */
    public final float blastPower;
    public final double range;
    public final int shotsPerBullet;
    public final float recoilDeg;
    public final SoundEvent sound;
    public final float pitch;
    /** 0 plain, 1 small muzzle flash, 2 movie-style fire. */
    public int flash;
    /** Rounds in a full magazine (spare ammo is infinite). 0 = no magazine. */
    public int magazine;
    /** Ticks a reload takes. */
    public int reloadTicks;

    public GunItem(Properties props, float damage, int cooldownTicks, float spreadDeg, float blastPower,
                   double range, int shotsPerBullet, float recoilDeg, SoundEvent sound, float pitch) {
        super(props);
        this.damage = damage;
        this.cooldownTicks = cooldownTicks;
        this.spreadDeg = spreadDeg;
        this.blastPower = blastPower;
        this.range = range;
        this.shotsPerBullet = shotsPerBullet;
        this.recoilDeg = recoilDeg;
        this.sound = sound;
        this.pitch = pitch;
    }

    public GunItem withFlash(int f) {
        this.flash = f;
        return this;
    }

    public GunItem withMagazine(int rounds, int reload) {
        this.magazine = rounds;
        this.reloadTicks = reload;
        return this;
    }
}
