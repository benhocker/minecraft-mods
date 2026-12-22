package net.benhocker.dontwakeit.item;

import java.util.List;
import java.util.Map;

import net.benhocker.dontwakeit.Lull;
import net.benhocker.dontwakeit.Mine;
import net.benhocker.dontwakeit.Things;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/** Something from the miner's old life. Right-click to look at it closely; drop it and he stops for it. */
public class KeepsakeItem extends Item {
    /** He wrote these to his daughter. They were never posted. */
    public static final List<String> LETTERS = List.of(
            "Pip, my love. The new seam is warm to the touch. Hobb says that is luck. I say rock is not meant to be warm. Home by Friday. Mind your mother.",
            "Pip. We have stopped using the bell at shift change. The old hands take their boots off below the third landing. Nobody will tell me why, so I asked the vicar, and he shut the door.",
            "Pip. They keep a list in the chapel. I saw it when I took the lamp oil up. It is the names of everyone in Lull, and some have a line of chalk beside them. The lines are in order.",
            "Pip. The roof came in behind me at noon. I am not hurt. I can hear them on the other side, plain as anything. They are not digging. They are singing.",
            "Pip. Two days, or three. I have my tin, my tally and your whistle. The floor goes up and down very slowly. I have been counting it. It is slower than a man's breath and I think it is asleep.",
            "Pip. I shouted for them all morning. I am sorry. I think I have woken it a little. It has been so kind. It asked me what I was called, and now I cannot");

    private static final Map<String, String> LOOK = Map.of(
            "lunch_tin", "S. MARROW is scratched in the lid. Inside is a crust, wrapped in a page of a child's sums. All of them are right.",
            "old_lamp", "It has no oil in it and no wick. It is warm. The flame leans, very slightly, toward the ground.",
            "brass_tally", "Number 41. You hand it in when you come up, so they know who's still below. Nobody ever came to ask for this one. (Sneak and use it deep in a cave to go down the mine.)",
            "photograph", "A man, a woman and a small girl outside a chapel. Everybody behind them is looking at him.",
            "tin_whistle", "A child's whistle. If you hold it to your ear you can hear somebody humming, a long way down.");

    public KeepsakeItem(Properties properties) {
        super(properties);
    }

    public static ItemStack letter(int page) {
        ItemStack stack = new ItemStack(Things.LETTER);
        CompoundTag tag = new CompoundTag();
        tag.putInt("Page", page);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /** A letter about half the time; otherwise one of his things. */
    public static ItemStack random(RandomSource random) {
        List<Item> things = List.of(Things.LUNCH_TIN, Things.BRASS_TALLY, Things.PHOTOGRAPH, Things.TIN_WHISTLE);
        return random.nextBoolean() ? letter(random.nextInt(LETTERS.size())) : new ItemStack(things.get(random.nextInt(things.size())));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer reader) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.is(Things.BRASS_TALLY) && player.isShiftKeyDown() && Mine.handIn(reader, stack)) return InteractionResult.SUCCESS;
            String name = stack.getItem().builtInRegistryHolder().key().identifier().getPath();
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            String text = LOOK.getOrDefault(name, LETTERS.get(data == null ? 0 : Math.floorMod(data.copyTag().getIntOr("Page", 0), LETTERS.size())));
            reader.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            if (stack.is(Things.LETTER)) Lull.bearing(reader).ifPresent(way -> reader.sendSystemMessage(Component.literal(way).withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC)));
        }
        return InteractionResult.SUCCESS;
    }
}
