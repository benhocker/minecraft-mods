package net.benhocker.mimic.mixin;

import net.benhocker.mimic.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mimic boots: no footsteps for the one wearing them (on both sides, so nobody hears them). */
@Mixin(Entity.class)
public abstract class EntityStepSoundMixin {
	@Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
	private void mimic$muffleStep(BlockPos pos, BlockState state, CallbackInfo ci) {
		if ((Object) this instanceof Player player && ModContent.wears(player, ModContent.MIMIC_BOOTS)) {
			ci.cancel();
		}
	}

	@Inject(method = "playMuffledStepSound", at = @At("HEAD"), cancellable = true)
	private void mimic$muffleMuffled(BlockState state, CallbackInfo ci) {
		if ((Object) this instanceof Player player && ModContent.wears(player, ModContent.MIMIC_BOOTS)) {
			ci.cancel();
		}
	}

	@Inject(method = "playCombinationStepSounds", at = @At("HEAD"), cancellable = true)
	private void mimic$muffleCombination(BlockState primary, BlockState secondary, CallbackInfo ci) {
		if ((Object) this instanceof Player player && ModContent.wears(player, ModContent.MIMIC_BOOTS)) {
			ci.cancel();
		}
	}
}
