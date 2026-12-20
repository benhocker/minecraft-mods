package net.benhocker.hollowreef.client;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** A humanoid render state that also carries which skin to use. */
public class ReefHumanoidRenderState extends HumanoidRenderState {
    public int variant;
}
