package ethan.warmachines.client;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** What a city defender's renderer needs for one frame. */
public class DefenderRenderState extends HumanoidRenderState {
    public boolean knight;
    /** War spec 08: an archer (hood, quiver, longbow), and whether he is drawing on a target. */
    public boolean archer, aiming;
    public int face;
    /** Ethan, 16 Oct 2026: the King (crowned helm, cape, greatsword). */
    public boolean king;
}
