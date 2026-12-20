package net.benhocker.mimic.mixin;

import java.util.List;
import net.benhocker.mimic.Banishing;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** When a player finishes writing a sign, see whether it names the mimic. */
@Mixin(SignBlockEntity.class)
public abstract class SignBlockEntityMixin {
	@Inject(method = "updateSignText", at = @At("TAIL"))
	private void mimic$signWritten(Player player, SignTextSlot slot, List<FilteredText> lines, CallbackInfo ci) {
		SignBlockEntity sign = (SignBlockEntity) (Object) this;
		if (player instanceof ServerPlayer serverPlayer && sign.getLevel() instanceof ServerLevel level) {
			Banishing.onSignWritten(level, sign, serverPlayer, slot);
		}
	}
}
