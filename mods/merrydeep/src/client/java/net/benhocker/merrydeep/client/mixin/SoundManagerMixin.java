package net.benhocker.merrydeep.client.mixin;

import net.benhocker.merrydeep.client.ScareEffects;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** QUIET means it: while it lasts nothing makes a sound, except the Audience when they've heard you. */
@Mixin(SoundManager.class)
public class SoundManagerMixin {
    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void merrydeep$hush(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> info) {
        if (ScareEffects.hushed(sound)) info.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
    }
}
