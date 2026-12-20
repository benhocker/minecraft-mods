package net.benhocker.mimic.mixin;

import net.benhocker.mimic.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Players have their own step sound (swimming and so on); mimic boots silence that too. */
@Mixin(Player.class)
public abstract class PlayerStepSoundMixin {
	@Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
	private void mimic$muffleStep(BlockPos pos, BlockState state, CallbackInfo ci) {
		if (ModContent.wears((Player) (Object) this, ModContent.MIMIC_BOOTS)) {
			ci.cancel();
		}
	}
}
