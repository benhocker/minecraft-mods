package net.benhocker.dontwakeit;

import java.util.List;
import java.util.function.Function;

import net.benhocker.dontwakeit.block.FloorPropBlock;
import net.benhocker.dontwakeit.block.MineLampBlock;
import net.benhocker.dontwakeit.block.UsableBlock;
import net.benhocker.dontwakeit.block.WallMarkBlock;
import net.benhocker.dontwakeit.entity.EyeEntity;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.benhocker.dontwakeit.entity.PitEntity;
import net.benhocker.dontwakeit.entity.TownsfolkEntity;
import net.benhocker.dontwakeit.item.ChalkItem;
import net.benhocker.dontwakeit.item.CursedToolItem;
import net.benhocker.dontwakeit.item.KeepsakeItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Every block, item, creature and sound the mod adds. */
public final class Things {
    private static final VoxelShape POST = Block.box(5, 0, 5, 11, 16, 11);
    /** Harder than netherite and quicker than gold. It never wears out: something else pays for it. */
    private static final ToolMaterial MINERS = new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 4000, 13, 4, 18, ItemTags.NETHERITE_TOOL_MATERIALS);
    // ---- signs: anyone can wipe them away, and they leave nothing behind
    public static final Block PRINTS = block("coal_prints", p -> new FloorPropBlock(p, Block.box(0, 0, 0, 16, 0.5, 16), false), mark());
    public static final Block TALLY = block("tally_marks", WallMarkBlock::new, mark());
    public static final Block HAND = block("coal_hand", WallMarkBlock::new, mark());
    public static final Block COLD_LAMP = block("cold_lamp", p -> new FloorPropBlock(p, Block.box(4, 0, 4, 12, 12, 12), false), mark().sound(BlockSoundSets.LANTERN));
    // ---- bait
    public static final Block OLD_LAMP = block("old_lamp", p -> new FloorPropBlock(p, Block.box(4, 0, 4, 12, 12, 12), true),
            mark().sound(BlockSoundSets.LANTERN).lightLevel(s -> 8));
    public static final Block PARCEL = block("parcel", p -> new FloorPropBlock(p, Block.box(3, 0, 4, 13, 6, 12), true), mark().sound(BlockSoundSets.WOOL));

    // ---- the village
    public static final Block CHALK_LINE = block("chalk_line", WallMarkBlock::new, mark());
    public static final Block GIFT = block("gift", p -> new UsableBlock(p, Block.box(3, 0, 3, 13, 8, 13), (player, pos, held) -> Doors.gift(player, pos)), fixture().sound(BlockSoundSets.WOOL));
    public static final Item BLACK_CHALK = item("black_chalk", ChalkItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

    // ---- the mine
    public static final Block MINE_LAMP = block("mine_lamp", MineLampBlock::new, mark().sound(BlockSoundSets.LANTERN).lightLevel(s -> s.getValue(MineLampBlock.LIT) ? 11 : 0));
    public static final Block MINERS_BAG = block("miners_bag", p -> new FloorPropBlock(p, Block.box(4, 0, 4, 12, 9, 12), true), mark().sound(BlockSoundSets.WOOL));
    public static final Block LIFT_BELL = block("lift_bell", p -> new UsableBlock(p, POST, (player, pos, held) -> Mine.ring(player, pos, false)), fixture());
    public static final Block FALSE_BELL = block("false_bell", p -> new UsableBlock(p, POST, (player, pos, held) -> Mine.ring(player, pos, true)), fixture());
    public static final Block LOCKER = block("locker", p -> new UsableBlock(p, Shapes.block(), (player, pos, held) -> Mine.locker(player)), fixture());
    public static final Block TOOL_CHEST = block("tool_chest", p -> new UsableBlock(p, Block.box(1, 0, 1, 15, 11, 15), (player, pos, held) -> Mine.tools(player)), fixture());
    public static final Block CAIRN = block("cairn", p -> new UsableBlock(p, Block.box(1, 0, 1, 15, 9, 15), Things::cairn), fixture());
    /** What the miner's lamp shows up. */
    public static final TagKey<Block> FAKES = TagKey.create(Registries.BLOCK, DontWakeIt.id("fakes"));

    // ---- his things
    public static final TagKey<Item> KEEPSAKES = TagKey.create(Registries.ITEM, DontWakeIt.id("keepsakes"));
    public static final Item LETTER = item("letter", KeepsakeItem::new, keepsake());
    public static final Item LUNCH_TIN = item("lunch_tin", KeepsakeItem::new, keepsake());
    public static final Item OLD_LAMP_ITEM = item("old_lamp", KeepsakeItem::new, keepsake());
    public static final Item BRASS_TALLY = item("brass_tally", KeepsakeItem::new, keepsake());
    public static final Item PHOTOGRAPH = item("photograph", KeepsakeItem::new, keepsake());
    public static final Item TIN_WHISTLE = item("tin_whistle", KeepsakeItem::new, keepsake());

    /** Taller to look at than this, but he has to fit through a door. */
    public static final Item MINERS_PICK = item("miners_pick", p -> new CursedToolItem(p, true), tool().pickaxe(MINERS, 1, -2.6f));
    public static final Item MINERS_LAMP = item("miners_lamp", p -> new CursedToolItem(p, false), tool().stacksTo(1));

    public static final EntityType<MinerEntity> MINER = entity("miner",
            EntityType.Builder.<MinerEntity>of(MinerEntity::new, MobCategory.MISC).sized(0.6f, 1.95f).eyeHeight(1.75f).clientTrackingRange(10).noSave().fireImmune());

    public static final EntityType<EyeEntity> EYE = entity("eye", EntityType.Builder.<EyeEntity>of(EyeEntity::new, MobCategory.MISC).sized(3, 3).clientTrackingRange(6).noSave().fireImmune());

    /** Unlike the rest, these are saved: they live there. */
    public static final EntityType<TownsfolkEntity> TOWNSFOLK = entity("townsfolk",
            EntityType.Builder.<TownsfolkEntity>of(TownsfolkEntity::new, MobCategory.MISC).sized(0.6f, 1.95f).eyeHeight(1.62f).clientTrackingRange(10));

    /** Being hurt by somebody who shouldn't be able to: the game's own way does nothing to a player in a peaceful world. */
    private static final ResourceKey<DamageType> HURT = ResourceKey.create(Registries.DAMAGE_TYPE, DontWakeIt.id("hurt"));

    public static DamageSource hurt(Entity by) {
        return new DamageSource(by.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(HURT), by);
    }

    public static final EntityType<HelperEntity> HELPER = entity("helper",
            EntityType.Builder.<HelperEntity>of(HelperEntity::new, MobCategory.MISC).sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(10).noSave());

    /** The ones that can be killed. MISC, so no peaceful world sweeps them away. */
    public static final EntityType<PitEntity> GIVEN = pit("given", 0.6f, 1.95f, 1.62f), SNUFFER = pit("snuffer", 0.75f, 0.5f, 0.35f), FOREMAN = pit("foreman", 0.75f, 2.3f, 2f);

    private static EntityType<PitEntity> pit(String name, float wide, float high, float eyes) {
        return entity(name, EntityType.Builder.<PitEntity>of(PitEntity::new, MobCategory.MISC).sized(wide, high).eyeHeight(eyes).clientTrackingRange(8).noSave());
    }

    // ---- sounds
    public static final SoundEvent GROAN = sound("groan"), PICK = sound("pick"), HEARTBEAT = sound("heartbeat"), BREATH = sound("breath"),
            SOB = sound("sob"), CAUGHT = sound("caught"), STEP = sound("step"), DUST = sound("dust"),
            LAMP_POP = sound("lamp_pop"), ROCK_SHIFT = sound("rock_shift"), LIFT_BELL_RING = sound("lift_bell"), SLAP = sound("slap"), TOOL_HUM = sound("tool_hum"), SINGING = sound("singing"),
            DRAG = sound("drag"), CHITTER = sound("chitter"), WHISTLE = sound("whistle");
    public static final Holder<SoundEvent> SLEEPING = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound("sleeping"));
    static final SoundEvent STING_FACE = sound("sting.face"), STING_RUNS = sound("sting.runs"), STING_BEHIND = sound("sting.behind"), STING_CAVE_IN = sound("sting.cave_in"),
            STING_HANDS = sound("sting.hands"), STING_EYE = sound("sting.eye"), STING_CROWD = sound("sting.crowd");
    /** One for every jump scare. */
    public static final List<SoundEvent> STINGS = List.of(STING_FACE, STING_RUNS, STING_BEHIND, STING_CAVE_IN, STING_HANDS, STING_EYE, STING_CROWD);

    private Things() {}

    /** Loads the class, which registers everything in it. */
    static void register() {}

    private static BlockBehaviour.Properties mark() {
        return BlockBehaviour.Properties.of().instabreak().noOcclusion().noCollision().noLootTable().sound(BlockSoundSets.GRAVEL);
    }

    /** Too hard to break by accident, and nothing blows them up. */
    private static BlockBehaviour.Properties fixture() {
        return BlockBehaviour.Properties.of().strength(-1, 3600000).noOcclusion().noLootTable().sound(BlockSoundSets.LANTERN);
    }

    private static void cairn(ServerPlayer player, BlockPos pos, ItemStack held) {
        if (held.is(KEEPSAKES) && Mine.remember(player, held)) return;
        if (!held.is(KEEPSAKES)) Haunt.tell(player, "Stones, piled by somebody in a hurry. S. MARROW. There's room on top for something of his.");
    }

    private static Item.Properties tool() {
        return new Item.Properties().rarity(Rarity.EPIC).fireResistant();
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
