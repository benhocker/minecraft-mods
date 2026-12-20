package net.benhocker.mimic;

import java.util.Arrays;
import java.util.function.Function;
import net.benhocker.mimic.item.NamePageItem;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;

/** Every item the mod adds. */
public final class ModContent {
	private ModContent() {
	}

	/** One part of the mimic's name, torn from a victim's notebook. Four make the whole name. */
	public static final Item NAME_PAGE = item("name_page", NamePageItem::new, new Item.Properties().stacksTo(16));
	/** What's left of the double once it's banished. */
	public static final Item CRACKED_MIRROR = item("cracked_mirror", Item::new,
		new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)
			.component(DataComponents.LORE, lore("Its face is gone.", "Yours is still here.")));

	public static final CreativeModeTab TAB = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Mimic.id("mimic"),
		FabricCreativeModeTab.builder()
			.title(Component.translatable("itemGroup.mimic"))
			.icon(() -> new ItemStack(CRACKED_MIRROR))
			.displayItems((params, output) -> {
				for (int page = 1; page <= MimicName.PARTS; page++) {
					output.accept(NamePageItem.page(page));
				}
				output.accept(CRACKED_MIRROR);
			})
			.build());

	static ItemLore lore(String... lines) {
		return new ItemLore(Arrays.stream(lines)
			.map(line -> (Component) Component.literal(line).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)))
			.toList());
	}

	/** Touch the class so the static fields register. */
	public static void init() {
	}

	static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Mimic.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
