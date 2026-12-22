package net.benhocker.merrydeep.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.benhocker.merrydeep.Show;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Players in Merrydeep hop and land as if there were no water. Pressing jump again in mid-air, and holding it, swims up. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow
    protected boolean jumping;
    /** Jump hasn't been let go of since the ground, so it's still the hop. */
    @Unique
    private boolean merrydeep$hop;

    /** Ladders, and Gale's weather boots, work the way they always did. */
    @Unique
    private boolean merrydeep$dry() {
        return (Object) this instanceof Player p && Show.dryLand(p) && !p.onClimbable() && p.getAttributeValue(Attributes.GRAVITY) < 0.5;
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityFluidInteraction;getFluidsToJumpIn(D)Ljava/util/List;"))
    private List<Holder<Fluid>> merrydeep$jump(EntityFluidInteraction fluids, double threshold, Operation<List<Holder<Fluid>>> original) {
        if (!merrydeep$dry()) return original.call(fluids, threshold);
        if (((LivingEntity) (Object) this).onGround()) merrydeep$hop = true;
        return merrydeep$hop ? List.of() : original.call(fluids, threshold);
    }

    @ModifyReturnValue(method = "shouldTravelInFluid", at = @At("RETURN"))
    private boolean merrydeep$walk(boolean swims) {
        if (!jumping) merrydeep$hop = false;
        return swims && (!merrydeep$dry() || jumping && !merrydeep$hop);
    }
}
