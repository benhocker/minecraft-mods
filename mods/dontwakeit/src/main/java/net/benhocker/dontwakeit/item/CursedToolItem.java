package net.benhocker.dontwakeit.item;

import net.benhocker.dontwakeit.Haunt;
import net.benhocker.dontwakeit.Reveal;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** The miner's own tools. Better than anything you can make, and the sleeper feels it every time you use one. */
public class CursedToolItem extends Item {
    /** How much it stirs for each look, and how many blocks can be broken for one more. */
    private static final int LOOK = 4, BLOCKS = 16;
    private final boolean pick;

    public CursedToolItem(Properties properties, boolean pick) {
        super(properties);
        this.pick = pick;
    }

    /** The pick feels for ore through the rock; the lamp shows what isn't what it looks like. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer user) {
            if (pick) Reveal.ores(user);
            else Reveal.fakes(user);
            Haunt.stir(user.level().getServer(), LOOK);
        }
        player.getCooldowns().addCooldown(player.getItemInHand(hand), 60);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity owner) {
        if (pick && level instanceof ServerLevel server && level.getRandom().nextInt(BLOCKS) == 0) Haunt.stir(server.getServer(), 1);
        return super.mineBlock(stack, level, state, pos, owner);
    }
}
