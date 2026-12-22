package net.benhocker.merrydeep;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.FeltArmEntity;
import net.benhocker.merrydeep.entity.NanEntity;
import net.benhocker.merrydeep.entity.SetPieceEntity;
import net.benhocker.merrydeep.entity.PuppetEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.VoxelShape;

public class Merrydeep implements ModInitializer {
    public static final String MOD_ID = "merrydeep";
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, id("merrydeep"));

    // The set: everything in town that isn't a vanilla block.
    public static final Block BUTTER_SAND = block("butter_sand");
    public static final Block SHELL_CREAM = block("shell_cream");
    public static final Block SHELL_TEAL = block("shell_teal");
    public static final Block POMPOM_PINK = block("pompom_pink");
    public static final Block POMPOM_TANGERINE = block("pompom_tangerine");
    public static final Block PLYWOOD = block("plywood");
    public static final Block DOORMAT = block("doormat");
    /** Painted wood and stitched felt, brighter than concrete and wool so the town looks sunlit from every side. */
    public static final Map<DyeColor, Block> PAINT = colors("paint_");
    public static final Map<DyeColor, Block> FELT = colors("felt_");
    public static final Block ROPE = prop("rope", Block.box(6, 0, 6, 10, 16, 10));
    public static final Block PUDDING = prop("pudding", Block.box(3, 0, 3, 13, 9, 13));
    public static final Block STALE_PUDDING = prop("stale_pudding", Block.box(3, 0, 3, 13, 8, 13));

    /** Taller than its block, like a fence. */
    public static final Block MAILBOX = prop("mailbox", Block.box(3, 0, 2, 13, 24, 14));

    public static final Block RED_LIGHT = glowing("red_light", 13);
    public static final Block STAGE_DOOR = block("stage_door");
    public static final Block FUSE_SOCKET = block("fuse_socket");
    // The Big Applause
    public static final Block FUSE_SOCKET_JAMMED = block("fuse_socket_jammed");
    public static final Block CLAM_SEAT = prop("clam_seat", Block.box(1, 0, 1, 15, 8, 15));
    public static final Block FLOOR_DRUM = block("floor_drum");
    public static final Block FLOOR_DRUM_LIT = glowing("floor_drum_lit", 15);
    /** About to go out. It dims once and stays dim, so it's the same with flashing off. */
    public static final Block FLOOR_DRUM_FADING = glowing("floor_drum_fading", 11);
    public static final Block PEARL = glowing("pearl", 15);
    public static final Block POWER_CABLE = prop("power_cable", Block.box(4, 0, 4, 12, 16, 12));
    /** What's left of it afterwards: yours to keep, and to put down anywhere. */
    public static final Block PEARL_LAMP = Registry.register(BuiltInRegistries.BLOCK, blockKey("pearl_lamp"),
            new PearlLampBlock(BlockBehaviour.Properties.of().strength(0.6f).lightLevel(state -> 15).noOcclusion().setId(blockKey("pearl_lamp"))));
    // Behind the set
    public static final Block LOST_LETTER = prop("lost_letter", Block.box(3, 0, 6, 13, 8, 10));
    public static final Block MAIL_GAP = block("mail_gap");
    public static final Block EMERGENCY_DOOR = block("emergency_door");
    public static final Block EXIT_SIGN = glowing("exit_sign", 12);
    /** Something on the sun that shouldn't be. */
    public static final Block SMUDGE = prop("smudge", Block.box(13, 1, 1, 16, 15, 15));
    /** Coco's wigs, in the order she wants them: the Lighthouse, the Spill, the Wedding Cake. */
    public static final List<Block> WIGS = List.of(prop("wig_lighthouse", Block.box(3, 0, 3, 13, 16, 13)),
            prop("wig_spill", Block.box(1, 0, 1, 15, 10, 15)), prop("wig_wedding_cake", Block.box(2, 0, 2, 14, 15, 14)));

    /** The delivery itself. Having one in your inventory means you're carrying it. */
    public static final Item WOBBLING_PUDDING = item("wobbling_pudding", new Item.Properties().stacksTo(1));
    public static final Item NANS_PUDDING = item("nans_pudding", new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(6).saturationModifier(0.8f).alwaysEdible().build(),
                    Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(
                            List.of(new MobEffectInstance(MobEffects.REGENERATION, 160, 1)))).build()));
    public static final Item BROADCAST_FUSE = item("broadcast_fuse", new Item.Properties().stacksTo(1).rarity(Rarity.RARE));

    public static final List<Item> WIG_ITEMS = List.of(item("wig_lighthouse", new Item.Properties().stacksTo(1)),
            item("wig_spill", new Item.Properties().stacksTo(1)), item("wig_wedding_cake", new Item.Properties().stacksTo(1)));
    public static final Item SET_SCISSORS = item("set_scissors", new ScissorsItem(named("set_scissors").stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final Item STOPPED_CLOCK = item("stopped_clock", new StoppedClockItem(named("stopped_clock").stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final Item SUN_LAMP = item("sun_lamp", new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

    public static final Item PEARL_LAMP_ITEM = item("pearl_lamp", new BlockItem(PEARL_LAMP, named("pearl_lamp").useBlockDescriptionPrefix().rarity(Rarity.EPIC)));

    public static final EntityType<PuppetEntity> COCO = puppet("coco_plume", 1.0f, 2.3f, true);
    public static final EntityType<PuppetEntity> THIMBLE = puppet("mr_thimble", 0.8f, 0.9f, true);
    public static final EntityType<PuppetEntity> GALE = puppet("gale_flatly", 1.4f, 1.9f, true);
    public static final EntityType<PuppetEntity> CUSTOMER = puppet("customer", 0.9f, 1.6f, true);
    public static final EntityType<PuppetEntity> RUNAWAY_CLOCK = puppet("runaway_clock", 0.9f, 1.1f, false);
    public static final EntityType<PuppetEntity> LAST_CARRIER = puppet("last_carrier", 0.7f, 2.1f, false);
    public static final EntityType<PuppetEntity> ROPE_THING = puppet("rope_thing", 1.0f, 2.4f, false);

    public static final EntityType<PuppetEntity> WICK = puppet("wick", 1.1f, 1.6f, false);

    public static final EntityType<NanEntity> NAN = entity("nan_dollop",
            EntityType.Builder.of(NanEntity::new, MobCategory.MISC).sized(1.2f, 2.5f).clientTrackingRange(10));
    public static final EntityType<AudienceEntity> AUDIENCE = entity("audience",
            EntityType.Builder.of(AudienceEntity::new, MobCategory.MISC).sized(0.7f, 1.6f).clientTrackingRange(10));

    // The scares. Never saved: a world that closes in the middle of one opens without it.
    public static final EntityType<AudienceEntity> AUDIENCE_FACE = entity("audience_face",
            EntityType.Builder.of(AudienceEntity::new, MobCategory.MISC).sized(0.7f, 1.6f).clientTrackingRange(10).noSave().noSummon());
    public static final EntityType<FeltArmEntity> FELT_ARM = entity("felt_arm",
            EntityType.Builder.<FeltArmEntity>of(FeltArmEntity::new, MobCategory.MISC).sized(0.8f, 1.7f).clientTrackingRange(10).noSave().noSummon());
    /** The Audience, when they turn out to be standing all round you. */
    public static final EntityType<AudienceEntity> AUDIENCE_RING = entity("audience_ring",
            EntityType.Builder.of(AudienceEntity::new, MobCategory.MISC).sized(0.7f, 1.6f).clientTrackingRange(10).updateInterval(1).noSave().noSummon());
    /** One of them in your skin and your cap. */
    public static final EntityType<AudienceEntity> UNDERSTUDY = entity("understudy",
            EntityType.Builder.of(AudienceEntity::new, MobCategory.MISC).sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(10).updateInterval(1).noSave().noSummon());
    /** The ones with seats at the Big Applause. */
    public static final EntityType<AudienceEntity> AUDIENCE_SEATED = entity("audience_seated",
            EntityType.Builder.of(AudienceEntity::new, MobCategory.MISC).sized(0.7f, 1.6f).clientTrackingRange(10).updateInterval(1).noSave().noSummon());
    public static final EntityType<SetPieceEntity> SPOTLIGHT = setPiece("spotlight");
    public static final EntityType<SetPieceEntity> WRONG_HOUSE = setPiece("wrong_house");
    public static final EntityType<SetPieceEntity> PUDDING_HAND = setPiece("pudding_hand");
    public static final EntityType<SetPieceEntity> FALLING_SUN = setPiece("falling_sun");
    public static final EntityType<SetPieceEntity> SANDBAG = setPiece("sandbag");
    public static final EntityType<SetPieceEntity> CUTOUT = setPiece("cutout");

    /** The town theme, by how many fuses are out: each one takes an instrument with it. */
    public static final List<SoundEvent> MUSIC = List.of(sound("music.main_street"), sound("music.main_street_missing"),
            sound("music.main_street_missing_2"), sound("music.main_street_missing_3"), sound("music.main_street_missing_4"));

    /** After the last episode: just the guitar and the bass. */
    public static final SoundEvent OFF_AIR_MUSIC = sound("music.off_air");
    public static final SoundEvent PEARL_THEME = sound("pearl.theme");

    public static final SoundEvent LAUGH = sound("laugh");
    public static final SoundEvent LAUGH_WRONG = sound("laugh_wrong");
    public static final SoundEvent ROPE_CREAK = sound("creepy.rope_creak");
    public static final SoundEvent FELT_DRAG = sound("creepy.felt_drag");
    public static final SoundEvent STUDIO_HUM = sound("creepy.studio_hum");
    public static final SoundEvent WHISPER = sound("creepy.whisper");
    public static final SoundEvent CLOCK_RING = sound("clock.ring");
    public static final SoundEvent CLOCK_STOP = sound("clock.stop");
    /** One for every big scare, in the same order as Scares.SCARES. */
    public static final List<SoundEvent> STINGS = Scares.SCARES.stream().map(scare -> sound("sting." + scare)).toList();

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private static ResourceKey<Block> blockKey(String name) {
        return ResourceKey.create(Registries.BLOCK, id(name));
    }

    private static Block block(String name) {
        ResourceKey<Block> key = blockKey(name);
        return Registry.register(BuiltInRegistries.BLOCK, key,
                new Block(BlockBehaviour.Properties.of().strength(1.5f).noLootTable().setId(key)));
    }

    private static Block glowing(String name, int light) {
        return Registry.register(BuiltInRegistries.BLOCK, blockKey(name),
                new Block(BlockBehaviour.Properties.of().strength(1.5f).lightLevel(state -> light).noLootTable().setId(blockKey(name))));
    }

    private static Map<DyeColor, Block> colors(String prefix) {
        Map<DyeColor, Block> blocks = new EnumMap<>(DyeColor.class);
        for (DyeColor color : DyeColor.values()) blocks.put(color, block(prefix + color.getSerializedName()));
        return blocks;
    }

    private static Block prop(String name, VoxelShape shape) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
        return Registry.register(BuiltInRegistries.BLOCK, key,
                new WetBlock(BlockBehaviour.Properties.of().strength(0.5f).noOcclusion().noLootTable().setId(key), shape));
    }

    private static Item item(String name, Item.Properties properties) {
        return item(name, new Item(properties.setId(ResourceKey.create(Registries.ITEM, id(name)))));
    }

    private static Item.Properties named(String name) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id(name)));
    }

    private static Item item(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, id(name), item);
    }

    /** @param stays saved with the world; the rest are put there by an errand each time they're needed */
    private static EntityType<PuppetEntity> puppet(String name, float width, float height, boolean stays) {
        EntityType.Builder<PuppetEntity> builder = EntityType.Builder.<PuppetEntity>of(PuppetEntity::new, MobCategory.MISC).sized(width, height).clientTrackingRange(10);
        return entity(name, stays ? builder : builder.noSave().noSummon());
    }

    private static <T extends Entity> EntityType<T> entity(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id(name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    private static EntityType<SetPieceEntity> setPiece(String name) {
        return entity(name, EntityType.Builder.<SetPieceEntity>of(SetPieceEntity::new, MobCategory.MISC).sized(1f, 2f).clientTrackingRange(10).noSave().noSummon());
    }

    private static SoundEvent sound(String name) {
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id(name), SoundEvent.createVariableRangeEvent(id(name)));
    }

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(NAN, Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40));
        FabricDefaultAttributeRegistry.register(AUDIENCE, Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20));
        for (EntityType<AudienceEntity> extra : List.of(AUDIENCE_FACE, AUDIENCE_RING, UNDERSTUDY, AUDIENCE_SEATED)) FabricDefaultAttributeRegistry.register(extra, Mob.createMobAttributes());
        PayloadTypeRegistry.clientboundPlay().register(Cue.TYPE, Cue.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Busy.TYPE, Busy.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(TitleCard.TYPE, TitleCard.CODEC);
        for (EntityType<PuppetEntity> puppet : List.of(COCO, THIMBLE, GALE, CUSTOMER, RUNAWAY_CLOCK, LAST_CARRIER, ROPE_THING, WICK)) {
            FabricDefaultAttributeRegistry.register(puppet, Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40));
        }
        ShowState.register();
        Show.register();
        Missions.register();
        JustDesserts.register();
        Config.load();
        Scares.register();

        // It's a set, not a quarry: only creative players can take it apart.
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
                !level.dimension().equals(LEVEL) || player.hasInfiniteMaterials() || state.is(PEARL_LAMP));

        // For trying them out: /merrydeep scare <name>, with cheats on.
        LiteralArgumentBuilder<CommandSourceStack> scare = Commands.literal("scare")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
        for (String name : Scares.NAMES) {
            scare.then(Commands.literal(name).executes(c -> scareCommand(c.getSource(), name)));
        }

        LiteralArgumentBuilder<CommandSourceStack> fuses = Commands.literal("fuses")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("count", IntegerArgument.integer(0, Mission.values().length)).executes(c -> errandCommand(c.getSource(),
                        player -> Missions.setFuses(player.level(), IntegerArgument.getInteger(c, "count")))));
        LiteralArgumentBuilder<CommandSourceStack> mission = Commands.literal("mission")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
        for (Mission m : Mission.values()) {
            mission.then(Commands.literal(m.id)
                    .then(Commands.literal("start").executes(c -> errandCommand(c.getSource(), player -> Missions.start(player.level(), m))))
                    .then(Commands.literal("finish").executes(c -> errandCommand(c.getSource(), player -> Missions.finish(player, m, false))))
                    .then(Commands.literal("reset").executes(c -> errandCommand(c.getSource(), player -> Missions.reset(player.level(), m)))));
        }

        LiteralArgumentBuilder<CommandSourceStack> finale = Commands.literal("finale")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
        for (String[] cue : new String[][] {{"start", "1"}, {"laugh", "1"}, {"clap", "2"}, {"quiet", "3"}}) {
            finale.then(Commands.literal(cue[0]).executes(c -> errandCommand(c.getSource(), player -> Finale.begin(player.level(), Integer.parseInt(cue[1])))));
        }
        finale.then(Commands.literal("finish").executes(c -> errandCommand(c.getSource(), Finale::finish)));

        LiteralArgumentBuilder<CommandSourceStack> letters = Commands.literal("letters")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("post").executes(c -> errandCommand(c.getSource(), player -> Wick.all(player.level(), true))))
                .then(Commands.literal("reset").executes(c -> errandCommand(c.getSource(), player -> Wick.all(player.level(), false))));

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(
                Commands.literal("merrydeep")
                        .then(scare).then(fuses).then(mission).then(finale).then(letters)
                        .then(Commands.literal("enable").executes(c -> switchCommand(c.getSource(), true)))
                        .then(Commands.literal("disable").executes(c -> switchCommand(c.getSource(), false)))
                        .then(Commands.literal("status").executes(c -> {
                            boolean on = ShowState.get(c.getSource().getServer()).enabled();
                            c.getSource().sendSuccess(() -> Component.literal("Merrydeep is " + (on ? "on" : "off")
                                    + " in this world. Switch with /merrydeep enable or /merrydeep disable, or the button in the pause menu."), false);
                            return 1;
                        }))));
    }

    /** Works without cheats in your own single-player world, or for ops. */
    private static boolean canSwitch(CommandSourceStack source) {
        if (Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)) return true;
        ServerPlayer player = source.getPlayer();
        return player != null && source.getServer().isSingleplayerOwner(player.nameAndId());
    }

    private static int scareCommand(CommandSourceStack source, String name) {
        ServerPlayer player = source.getPlayer();
        if (player == null || !Show.inTown(player)) {
            source.sendFailure(Component.literal("Scares only happen to a player in Merrydeep."));
            return 0;
        }
        Scares.request(player, name);
        source.sendSuccess(() -> Component.literal("Coming up: " + name + Scares.where(player, name)), false);
        return 1;
    }

    /** For trying out the errands. Says where things stand afterwards. */
    private static int errandCommand(CommandSourceStack source, Consumer<ServerPlayer> change) {
        ServerPlayer player = source.getPlayer();
        if (player == null || !Show.inTown(player)) {
            source.sendFailure(Component.literal("Errands only happen to a player in Merrydeep."));
            return 0;
        }
        change.accept(player);
        Progress p = Missions.progress(player.level());
        source.sendSuccess(() -> Component.literal("Fuses: " + p.fuses() + ". Done: " + (p.done().isEmpty() ? "none" : String.join(", ", p.done().stream().map(m -> m.id).toList()))
                + ". Doing: " + p.active().map(m -> m.id + ", step " + p.step(m) + " of " + m.size).orElse("nothing") + "."), false);
        return 1;
    }

    private static int switchCommand(CommandSourceStack source, boolean on) {
        if (!canSwitch(source)) {
            source.sendFailure(Component.literal("Only the world's owner or an op can switch Merrydeep on or off."));
            return 0;
        }
        Show.setEnabled(source.getServer(), on);
        source.sendSuccess(() -> Component.literal(on ? "Merrydeep is on the air." : "Merrydeep is off the air."), true);
        return 1;
    }
}
