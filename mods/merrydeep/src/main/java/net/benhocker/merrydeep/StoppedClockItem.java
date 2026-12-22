package net.benhocker.merrydeep;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Mr. Thimble's reward: holds the Audience still for three seconds, then needs twenty to get over it. */
public class StoppedClockItem extends Item {
    public static final int HOLD = 60, COOLDOWN = 400;

    public StoppedClockItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.dimension().equals(Merrydeep.LEVEL)) return InteractionResult.PASS;
        if (level instanceof ServerLevel town && player instanceof ServerPlayer p) {
            Crowd.hold(town, p, HOLD);
            town.playSound(null, p.blockPosition(), Merrydeep.CLOCK_STOP, SoundSource.PLAYERS, 0.8f, 1.2f);
            p.getCooldowns().addCooldown(p.getItemInHand(hand), COOLDOWN);
        }
        return InteractionResult.SUCCESS;
    }
}
