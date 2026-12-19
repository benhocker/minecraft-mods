package net.benhocker.tallman.client.mixin;

import net.benhocker.tallman.client.ShapeshiftClient;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Draws a shapeshifted player as the animal they've become. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
	@Inject(method = "extractEntity", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void tallman$drawBorrowedBody(E entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> cir) {
		if (entity instanceof Player player) {
			LivingEntity body = ShapeshiftClient.bodyFor(player);
			if (body != null) {
				cir.setReturnValue(((EntityRenderDispatcher) (Object) this).extractEntity(body, partialTicks));
			}
		}
	}
}
