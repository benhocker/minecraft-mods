package net.benhocker.mimic;

import java.util.Arrays;
import java.util.function.Function;
import net.benhocker.mimic.item.NamePageItem;
import net.benhocker.mimic.item.ShrineMapItem;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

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

	// ---------------------------------------------------------------- the shrine map

	public static final Item MAP_PIECE_NW = mapPiece("map_piece_nw");
	public static final Item MAP_PIECE_NE = mapPiece("map_piece_ne");
	public static final Item MAP_PIECE_SW = mapPiece("map_piece_sw");
	public static final Item MAP_PIECE_SE = mapPiece("map_piece_se");
	/** The four pieces put together (2x2 in a crafting grid): points to the nearest mirror shrine. */
	public static final Item SHRINE_MAP = item("shrine_map", ShrineMapItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)
		.component(DataComponents.LORE, lore("Points to the nearest mirror shrine.", "Right-click: which way, how far.")));

	// ---------------------------------------------------------------- mimic armor

	public static final TagKey<Item> REPAIRS_MIMIC_ARMOR = TagKey.create(Registries.ITEM, Mimic.id("repairs_mimic_armor"));
	public static final ResourceKey<EquipmentAsset> MIMIC_ASSET = ResourceKey.create(EquipmentAssets.ROOT_ID, Mimic.id("mimic"));
	/** About as strong as iron, a little tougher, very easy to enchant. Repaired with amethyst. */
	public static final ArmorMaterial MIMIC_MATERIAL = new ArmorMaterial(20, ArmorMaterials.makeDefense(2, 5, 6, 2, 5), 20,
		SoundEvents.ARMOR_EQUIP_CHAIN, 1.0F, 0.0F, REPAIRS_MIMIC_ARMOR, MIMIC_ASSET);

	public static final Item MIMIC_HELMET = armor("mimic_helmet", ArmorType.HELMET, "Wear it: chat lines it fakes", "in your name are marked.");
	public static final Item MIMIC_CHESTPLATE = armor("mimic_chestplate", ArmorType.CHESTPLATE, "Wear it: what it built", "behind your back glows.");
	public static final Item MIMIC_LEGGINGS = armor("mimic_leggings", ArmorType.LEGGINGS, "Wear it: its fake sounds", "show where they come from.");
	public static final Item MIMIC_BOOTS = armor("mimic_boots", ArmorType.BOOTS, "Wear them: your footsteps", "make no sound to copy.");

	public static final CreativeModeTab TAB = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Mimic.id("mimic"),
		FabricCreativeModeTab.builder()
			.title(Component.translatable("itemGroup.mimic"))
			.icon(() -> new ItemStack(CRACKED_MIRROR))
			.displayItems((params, output) -> {
				for (int page = 1; page <= MimicName.PARTS; page++) {
					output.accept(NamePageItem.page(page));
				}
				output.accept(CRACKED_MIRROR);
				output.accept(MAP_PIECE_NW);
				output.accept(MAP_PIECE_NE);
				output.accept(MAP_PIECE_SW);
				output.accept(MAP_PIECE_SE);
				output.accept(SHRINE_MAP);
				output.accept(MIMIC_HELMET);
				output.accept(MIMIC_CHESTPLATE);
				output.accept(MIMIC_LEGGINGS);
				output.accept(MIMIC_BOOTS);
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

	private static Item mapPiece(String name) {
		return item(name, Item::new, new Item.Properties().stacksTo(16)
			.component(DataComponents.LORE, lore("A corner of a map to the mirror shrine.", "Put all four corners together in a crafting grid.")));
	}

	private static Item armor(String name, ArmorType type, String... lore) {
		return item(name, Item::new, new Item.Properties().humanoidArmor(MIMIC_MATERIAL, type).rarity(Rarity.RARE)
			.component(DataComponents.LORE, lore(lore)));
	}

	/** Is this player wearing that piece of mimic armor? */
	public static boolean wears(Player player, Item piece) {
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			if (player.getItemBySlot(slot).is(piece)) {
				return true;
			}
		}
		return false;
	}

	static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Mimic.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
