package net.benhocker.merrydeep.mixin;

import net.benhocker.merrydeep.Show;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sprinting along the seabed is running, not swimming. */
@Mixin(Player.class)
public class PlayerMixin {
    @Inject(method = "updateSwimming", at = @At("HEAD"), cancellable = true)
    private void merrydeep$run(CallbackInfo info) {
        Player self = (Player) (Object) this;
        if (!Show.dryLand(self)) return;
        self.setSwimming(false);
        info.cancel();
    }
}
