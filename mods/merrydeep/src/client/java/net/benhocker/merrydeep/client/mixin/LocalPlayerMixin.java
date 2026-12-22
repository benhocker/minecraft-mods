package net.benhocker.merrydeep.client.mixin;

import java.util.List;
import java.util.stream.Stream;

import net.benhocker.merrydeep.client.ScareEffects;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the color slip, and the town's own fading, to whatever screen effects the player already has. */
@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
    @Inject(method = "getActivePostEffects", at = @At("RETURN"), cancellable = true)
    private void merrydeep$slip(CallbackInfoReturnable<List<Identifier>> info) {
        List<Identifier> looks = ScareEffects.looks();
        if (!looks.isEmpty()) info.setReturnValue(Stream.concat(info.getReturnValue().stream(), looks.stream()).toList());
    }
}
