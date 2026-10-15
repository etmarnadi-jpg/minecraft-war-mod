package ethan.warmachines.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

public class VehicleRenderState extends EntityRenderState {
    public float bodyYaw;
    public float turretYaw;   // degrees, world
    public float turretPitch; // degrees
    public float wheelRot;    // radians
    public float pitch;       // nose-up tilt, degrees (climbing)
    public float length;      // blocks, front to back
    /** Phase 11D self-test: not drawn (the "without" frame of the view check). */
    public boolean hidden;
}
