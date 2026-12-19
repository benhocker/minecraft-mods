package net.benhocker.tallman;

import java.util.Arrays;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
import net.benhocker.tallman.block.BloodySignBlock;
import net.benhocker.tallman.block.CorpseBlock;
import net.benhocker.tallman.block.FloorDecalBlock;
import net.benhocker.tallman.block.HollowBookshelfBlock;
import net.benhocker.tallman.block.WallDecalBlock;
import net.benhocker.tallman.item.DiaryPageItem;
import net.benhocker.tallman.item.MansionMapItem;
import net.benhocker.tallman.item.PocketWatchItem;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Every block and item the mod adds. */
public final class ModContent {
	private ModContent() {
	}

	// ---------------------------------------------------------------- props

	public static final Block BLOOD = block("blood", FloorDecalBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_RED).noCollision().noOcclusion().instabreak().sound(BlockSoundSets.SLIME_BLOCK).pushReaction(PushReaction.POPPED));
	public static final Block WALL_BLOOD = block("wall_blood", WallDecalBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_RED).noCollision().noOcclusion().instabreak().sound(BlockSoundSets.SLIME_BLOCK).pushReaction(PushReaction.POPPED));
	public static final Block CORPSE = block("corpse", CorpseBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_RED).noOcclusion().strength(0.5F).sound(BlockSoundSets.WOOL).pushReaction(PushReaction.POPPED));
	public static final Block BLOODY_SIGN = block("bloody_sign", p -> new BloodySignBlock(p, false), BlockBehaviour.Properties.of()
		.mapColor(MapColor.WOOD).noCollision().noOcclusion().strength(1.0F).sound(BlockSoundSets.WOOD).ignitedByLava());
	public static final Block BLOODY_WALL_SIGN = block("bloody_wall_sign", p -> new BloodySignBlock(p, true), BlockBehaviour.Properties.of()
		.mapColor(MapColor.WOOD).noCollision().noOcclusion().strength(1.0F).sound(BlockSoundSets.WOOD).ignitedByLava());
	public static final Block HOLLOW_BOOKSHELF = block("hollow_bookshelf", HollowBookshelfBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.WOOD).noCollision().strength(1.5F).sound(BlockSoundSets.WOOD).ignitedByLava()
		.isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, box) -> false));

	/** Slams into a doorway when he catches you in the mansion; gone again when he leaves. */
	public static final Block LOCKED_DOOR = block("locked_door", Block::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_BROWN).strength(-1.0F, 3600000.0F).noLootTable().sound(BlockSoundSets.WOOD).pushReaction(PushReaction.IMMOVEABLE));

	// ---------------------------------------------------------------- items

	public static final Item TOP_HAT = item("top_hat", Item::new,
		new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).equippable(EquipmentSlot.HEAD)
			.component(DataComponents.LORE, lore("Wear it: in his house he takes you for himself.", "Press H to borrow one of his shapes.")));
	public static final Item POCKET_WATCH = item("pocket_watch", PocketWatchItem::new,
		new Item.Properties().stacksTo(1).rarity(Rarity.RARE)
			.component(DataComponents.LORE, lore("Hold it in either hand to hear it tick.", "The closer he is, the faster it ticks.")));
	public static final Item DIARY_PAGE = item("diary_page", DiaryPageItem::new,
		new Item.Properties().stacksTo(16));
	public static final Item MANSION_MAP = item("mansion_map", MansionMapItem::new,
		new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

	public static final CreativeModeTab TAB = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Tallman.id("tallman"),
		FabricCreativeModeTab.builder()
			.title(Component.translatable("itemGroup.tallman"))
			.icon(() -> new ItemStack(TOP_HAT))
			.displayItems((params, output) -> {
				output.accept(BLOOD);
				output.accept(WALL_BLOOD);
				output.accept(CORPSE);
				output.accept(BLOODY_SIGN);
				output.accept(BLOODY_WALL_SIGN);
				output.accept(HOLLOW_BOOKSHELF);
				output.accept(TOP_HAT);
				output.accept(POCKET_WATCH);
				output.accept(DIARY_PAGE);
				output.accept(MANSION_MAP);
			})
			.build());

	private static ItemLore lore(String... lines) {
		return new ItemLore(Arrays.stream(lines)
			.map(line -> (Component) Component.literal(line).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)))
			.toList());
	}

	/** Touch the class so the static fields register. */
	public static void init() {
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Tallman.id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Tallman.id(name));
		Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
		return block;
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Tallman.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
