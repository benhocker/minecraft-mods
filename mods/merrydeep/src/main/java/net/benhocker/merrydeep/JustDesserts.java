package net.benhocker.merrydeep;

import net.benhocker.merrydeep.entity.NanEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * Nan Dollop's round, "Just Desserts": carry six wobbling puddings, one at a time, to six doorsteps.
 * Sprinting, jumping or getting hurt drops the one you're carrying. All of her lines are here.
 */
public final class JustDesserts {
    private static final String[] INTRO = {
            "Ooh! A new mail carrier! The last one was ever so quiet. Towards the end.",
            "I'm Nan Dollop. I've got six puddings, six neighbors and fourteen spoons, and only the one of me.",
            "Pop each pudding on a doormat, there's a love. No running and no jumping. They're nervous.",
    };
    /** What she says handing over each pudding, by how many have been delivered. */
    private static final String[] HANDOVER = {
            "First one's for the Kettle house. Mind the wobble!",
            "One down! Did it smile at you? They do that. This one's for the Roller Skate.",
            "You're a natural, dear. Alarm Clock next. If there's one there already, just pop yours beside it.",
            "You're a natural, dear. Lampshade next. Nobody's been leaving their bowls out, have they?",
            "You're a natural, dear. You're a natural. They were hungry on Friday. It's still Friday. Pudding Molds next.",
            "Six puddings, six neighbors. Six puddings, six neighbors. I have made this one before. The Thimble, dear. Don't knock.",
    };
    private static final String[] BUSY = {
            "That one won't deliver itself, dear. They've tried.",
            "Hold it level. Think level thoughts.",
            "You've still got one, love. You've still got one. You've still got one.",
    };
    private static final String[] FINISHED = {
            "All six! Oh, well done. Here, I've been keeping this in the custard. It hums.",
            "And some puddings for you. Those ones are fresh. I'm nearly certain.",
            "That's everyone fed, then. That's everyone. Nobody's opened a door since the last episode, but they do love a pudding.",
    };
    private static final String[] AFTER = {
            "Ooh! A new mail carrier! ...No. No, we've done that bit.",
            "Did the sun always hang like that, dear?",
            "Fourteen spoons. Thirteen neighbors. No. Say it again, Nan.",
    };

    private JustDesserts() {}

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (!level.dimension().equals(Merrydeep.LEVEL)) return;
            for (ServerPlayer player : level.players()) {
                if (carrying(player)) carry(level, player);
            }
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (taken > 0 && entity instanceof ServerPlayer player && Show.inTown(player) && carrying(player)) drop(player);
        });
    }

    public static boolean carrying(ServerPlayer player) {
        return player.getInventory().contains(stack -> stack.is(Merrydeep.WOBBLING_PUDDING));
    }

    public static void takePudding(ServerPlayer player) {
        player.getInventory().clearOrCountMatchingItems(stack -> stack.is(Merrydeep.WOBBLING_PUDDING), false, -1, player.inventoryMenu.getCraftSlots());
    }

    /** Right-clicking Nan. */
    public static void talk(ServerPlayer player, NanEntity nan) {
        ServerLevel level = player.level();
        ShowState state = ShowState.get(level.getServer());
        level.playSound(null, nan.blockPosition(), SoundEvents.DOLPHIN_AMBIENT, SoundSource.NEUTRAL, 0.8f,
                state.delivered() < 3 ? 0.6f : 0.6f - 0.04f * state.delivered());
        Scares.joke(player);
        if (state.fuse()) {
            say(player, AFTER[nan.getRandom().nextInt(AFTER.length)]);
        } else if (state.delivered() >= Town.HOUSES.length) {
            finish(player, state);
        } else if (carrying(player)) {
            say(player, BUSY[Math.min(state.delivered() / 2, BUSY.length - 1)]);
        } else {
            if (!state.metNan()) {
                for (String line : INTRO) say(player, line);
                TitleCard.show(player, "JUST DESSERTS", "in which nothing is spilled");
                state.withDelivered(0).save(level.getServer());
            }
            say(player, HANDOVER[state.delivered()]);
            Show.give(player, new ItemStack(Merrydeep.WOBBLING_PUDDING));
        }
    }

    private static void finish(ServerPlayer player, ShowState state) {
        ServerLevel level = player.level();
        for (String line : FINISHED) say(player, line);
        Show.give(player, new ItemStack(Merrydeep.BROADCAST_FUSE));
        Show.give(player, new ItemStack(Merrydeep.NANS_PUDDING, 6));
        state.withFuse().save(level.getServer());
        Town.slipSun(level);
        level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.AMBIENT, 1.0f, 0.5f);
        player.sendSystemMessage(Component.literal("Something above the end of the street goes twang.")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    private static void carry(ServerLevel level, ServerPlayer player) {
        // A jolt is allowed to make you jump: it's never the reason you lose a pudding.
        if (!Scares.flinching(player) && (player.isSprinting() || player.getLastClientInput().jump())) {
            drop(player);
            return;
        }
        ShowState state = ShowState.get(level.getServer());
        if (state.delivered() >= Town.HOUSES.length) {
            takePudding(player);
            return;
        }
        Town.House house = Town.HOUSES[state.delivered()];
        BlockPos mat = house.mat();
        double distance = Math.hypot(player.getX() - mat.getX() - 0.5, player.getZ() - mat.getZ() - 0.5);
        if (distance < 1.6 && Math.abs(player.getY() - mat.getY() - 1) < 2) {
            deliver(level, player, state, house);
            return;
        }
        if (level.getGameTime() % 5 == 0) {
            // A column of bubbles of light over the right doormat, visible from down the street.
            for (int i = 0; i < 8; i++) {
                level.sendParticles(player, ParticleTypes.END_ROD, true, true,
                        mat.getX() + 0.5, mat.getY() + 1.5 + i * 0.7, mat.getZ() + 0.5, 1, 0.05, 0.1, 0.05, 0);
            }
            player.sendOverlayMessage(Component.literal("Pudding " + (state.delivered() + 1) + " of " + Town.HOUSES.length + ": the "
                    + house.name() + " house, " + Math.round(distance) + " blocks. Walk, don't run.").withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void deliver(ServerLevel level, ServerPlayer player, ShowState state, Town.House house) {
        takePudding(player);
        Town.servePudding(level, house);
        int count = state.delivered() + 1;
        state.withDelivered(count).save(level.getServer());
        level.playSound(null, house.mat(), SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 1f, 1.4f);
        level.playSound(null, house.mat(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 1f, count < 3 ? 1.5f : 1.5f - 0.15f * count);
        if (count < Town.HOUSES.length) Town.leaveOldPuddings(level, count);
        player.sendOverlayMessage(Component.literal(count < Town.HOUSES.length
                ? "Delivered! Back to Nan for the next one."
                : "That's all six. Go and tell Nan.").withStyle(ChatFormatting.GREEN));
        if (Town.OLD_PUDDINGS[count - 1] > 0) {
            player.sendSystemMessage(Component.literal(count == 3
                    ? "There were already puddings here. They're cold."
                    : "More old puddings. The spoons are still in them.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    }

    private static void drop(ServerPlayer player) {
        takePudding(player);
        ServerLevel level = player.level();
        level.playSound(null, player.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1f, 0.7f);
        level.sendParticles(ParticleTypes.ITEM_SLIME, player.getX(), player.getY() + 0.8, player.getZ(), 20, 0.3, 0.3, 0.3, 0.1);
        Scares.joke(player);
        player.sendOverlayMessage(Component.literal("Splat! The pudding got away. Nan has another.").withStyle(ChatFormatting.RED));
    }

    static void say(ServerPlayer player, String line) {
        Scares.heard(player, line);
        player.sendSystemMessage(Component.literal("Nan Dollop: ").withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.literal(line).withStyle(ChatFormatting.WHITE)));
    }
}
