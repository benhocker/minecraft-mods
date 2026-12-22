package net.benhocker.dontwakeit;

import java.util.List;
import java.util.function.Function;

import net.benhocker.dontwakeit.block.FloorPropBlock;
import net.benhocker.dontwakeit.block.WallMarkBlock;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.benhocker.dontwakeit.item.KeepsakeItem;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Every block, item, creature and sound the mod adds. */
public final class Things {
    // ---- signs: anyone can wipe them away, and they leave nothing behind
    public static final Block PRINTS = block("coal_prints", p -> new FloorPropBlock(p, Block.box(0, 0, 0, 16, 0.5, 16), false), mark());
    public static final Block TALLY = block("tally_marks", WallMarkBlock::new, mark());
    public static final Block HAND = block("coal_hand", WallMarkBlock::new, mark());
    public static final Block COLD_LAMP = block("cold_lamp", p -> new FloorPropBlock(p, Block.box(4, 0, 4, 12, 12, 12), false), mark().sound(BlockSoundSets.LANTERN));
    // ---- bait
    public static final Block OLD_LAMP = block("old_lamp", p -> new FloorPropBlock(p, Block.box(4, 0, 4, 12, 12, 12), true),
            mark().sound(BlockSoundSets.LANTERN).lightLevel(s -> 8));
    public static final Block PARCEL = block("parcel", p -> new FloorPropBlock(p, Block.box(3, 0, 4, 13, 6, 12), true), mark().sound(BlockSoundSets.WOOL));

    // ---- his things
    public static final TagKey<Item> KEEPSAKES = TagKey.create(Registries.ITEM, DontWakeIt.id("keepsakes"));
    public static final Item LETTER = item("letter", KeepsakeItem::new, keepsake());
    public static final Item LUNCH_TIN = item("lunch_tin", KeepsakeItem::new, keepsake());
    public static final Item OLD_LAMP_ITEM = item("old_lamp", KeepsakeItem::new, keepsake());
    public static final Item BRASS_TALLY = item("brass_tally", KeepsakeItem::new, keepsake());
    public static final Item PHOTOGRAPH = item("photograph", KeepsakeItem::new, keepsake());
    public static final Item TIN_WHISTLE = item("tin_whistle", KeepsakeItem::new, keepsake());

    /** Taller to look at than this, but he has to fit through a door. */
    public static final EntityType<MinerEntity> MINER = entity("miner",
            EntityType.Builder.<MinerEntity>of(MinerEntity::new, MobCategory.MISC).sized(0.6f, 1.95f).eyeHeight(1.75f).clientTrackingRange(10).noSave().fireImmune());

    // ---- sounds
    public static final SoundEvent GROAN = sound("groan"), PICK = sound("pick"), HEARTBEAT = sound("heartbeat"), BREATH = sound("breath"),
            SOB = sound("sob"), CAUGHT = sound("caught"), STEP = sound("step"), DUST = sound("dust");
    /** One for every jump scare. */
    public static final List<SoundEvent> STINGS = List.of(sound("sting.face"));

    private Things() {}

    /** Loads the class, which registers everything in it. */
    static void register() {}

    private static BlockBehaviour.Properties mark() {
        return BlockBehaviour.Properties.of().instabreak().noOcclusion().noCollision().noLootTable().sound(BlockSoundSets.GRAVEL);
    }

    private static Item.Properties keepsake() {
        return new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON);
    }

    static Block block(String name, Function<BlockBehaviour.Properties, Block> make, BlockBehaviour.Properties properties) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DontWakeIt.id(name));
        return Registry.register(BuiltInRegistries.BLOCK, key, make.apply(properties.setId(key)));
    }

    static Item item(String name, Function<Item.Properties, Item> make, Item.Properties properties) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, DontWakeIt.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, make.apply(properties.setId(key)));
    }

    static <T extends Entity> EntityType<T> entity(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, DontWakeIt.id(name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    private static SoundEvent sound(String name) {
        return Registry.register(BuiltInRegistries.SOUND_EVENT, DontWakeIt.id(name), SoundEvent.createVariableRangeEvent(DontWakeIt.id(name)));
    }
}
