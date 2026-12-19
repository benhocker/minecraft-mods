package net.benhocker.tallman.client.mixin;

import net.benhocker.tallman.client.ShapeshiftClient;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The first-person hands and overlays still need the real player, so no swapping while those are read. */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
	@Inject(method = "extractPlayerState", at = @At("HEAD"))
	private void tallman$pauseSwap(CallbackInfo ci) {
		ShapeshiftClient.extractingOwnPlayer = true;
	}

	@Inject(method = "extractPlayerState", at = @At("RETURN"))
	private void tallman$resumeSwap(CallbackInfo ci) {
		ShapeshiftClient.extractingOwnPlayer = false;
	}
}
