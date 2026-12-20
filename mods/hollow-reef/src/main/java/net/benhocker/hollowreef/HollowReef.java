package net.benhocker.hollowreef;

import java.util.Set;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.benhocker.hollowreef.entity.DinerCustomerEntity;
import net.benhocker.hollowreef.entity.DrifterEntity;
import net.benhocker.hollowreef.entity.HeadCookEntity;
import net.benhocker.hollowreef.entity.ModEntities;
import net.benhocker.hollowreef.entity.ReefFolkEntity;
import net.benhocker.hollowreef.entity.TalkingFishEntity;
import net.benhocker.hollowreef.item.HollowShellItem;
import net.benhocker.hollowreef.item.MapPieceItem;
import net.benhocker.hollowreef.item.SpatulaMapItem;
import net.benhocker.hollowreef.world.DinerManager;
import net.benhocker.hollowreef.world.Story;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;

public class HollowReef implements ModInitializer {
    public static final String MOD_ID = "hollowreef";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final Item HOLLOW_SHELL = item("hollow_shell", HollowShellItem::new,
            new Item.Properties().stacksTo(1));

    public static final Item RAW_PATTY = item("raw_patty", Item::new, new Item.Properties());

    public static final Item COOKED_PATTY = item("cooked_patty", Item::new, new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(7).saturationModifier(0.8f).build()));

    public static final Item REEF_BURGER = item("reef_burger", Item::new, new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(10).saturationModifier(0.9f).build()));

    /** The only thing that can hurt the Head Cook. Found in the cave, never craftable. */
    public static final Item SPATULA = item("heirloom_spatula", Item::new, new Item.Properties()
            .sword(ToolMaterial.DIAMOND, 3, -2.2f).stacksTo(1).rarity(Rarity.EPIC));

    /** Three torn pieces, one at each map site. Picking one up adds it to your Spatula Map. */
    public static final Item[] MAP_PIECES = {
            item("spatula_map_piece_1", p -> new MapPieceItem(p, 0), new Item.Properties().stacksTo(1)),
            item("spatula_map_piece_2", p -> new MapPieceItem(p, 1), new Item.Properties().stacksTo(1)),
            item("spatula_map_piece_3", p -> new MapPieceItem(p, 2), new Item.Properties().stacksTo(1)),
    };

    /** A compass map: points at the next missing piece, then at the Heirloom Spatula. */
    public static final Item SPATULA_MAP = item("spatula_map", SpatulaMapItem::new,
            new Item.Properties().stacksTo(1).rarity(Rarity.RARE));

    public static final Item DRIFTER_SPAWN_EGG = item("drifter_spawn_egg", SpawnEggItem::new,
            new Item.Properties().spawns(ModEntities.DRIFTER));

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
    }

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(ModEntities.DRIFTER, DrifterEntity.createDrifterAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.HEAD_COOK, HeadCookEntity.createHeadCookAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.REEF_FOLK, ReefFolkEntity.createFolkAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.TALKING_FISH, TalkingFishEntity.createFishAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.DINER_CUSTOMER, DinerCustomerEntity.createCustomerAttributes());

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
            e.accept(HOLLOW_SHELL);
            for (Item piece : MAP_PIECES) e.accept(piece);
            e.accept(SPATULA_MAP);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(e -> e.accept(SPATULA));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(e -> {
            e.accept(RAW_PATTY);
            e.accept(COOKED_PATTY);
            e.accept(REEF_BURGER);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(e -> e.accept(DRIFTER_SPAWN_EGG));

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(
                Commands.literal("hollowreef")
                        .then(Commands.literal("enable").executes(c -> switchCommand(c.getSource(), true)))
                        .then(Commands.literal("disable").executes(c -> switchCommand(c.getSource(), false)))
                        .then(Commands.literal("status").executes(c -> {
                            c.getSource().sendSuccess(() -> Component.literal("Hollow Reef is " + (HollowSwitch.enabled() ? "on." : "off.")
                                    + " Switch with /hollowreef enable or /hollowreef disable, or the button in the pause menu."), false);
                            return 1;
                        }))));

        Story.register();
        DinerManager.register();

        // Ambient dread: every few seconds, sometimes play a muffled sound from somewhere nearby.
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (!level.dimension().equals(HollowShellItem.REEF)) return;
            if (level.getGameTime() % 100 != 0 || !HollowSwitch.enabled()) return;
            for (ServerPlayer player : level.players()) {
                if (level.getRandom().nextInt(6) != 0) continue;
                double angle = level.getRandom().nextDouble() * Math.PI * 2;
                level.playSound(null,
                        player.getX() + Math.cos(angle) * 12,
                        player.getY(),
                        player.getZ() + Math.sin(angle) * 12,
                        SoundEvents.AMBIENT_CAVE.value(),
                        SoundSource.AMBIENT,
                        1.5f,
                        0.6f + level.getRandom().nextFloat() * 0.3f);
            }
        });
    }

    /** Turn Hollow Reef on or off, now and on later launches. Call on the server thread. */
    public static void setEnabled(MinecraftServer server, boolean on) {
        HollowSwitch.set(on);
        if (on) return;
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        ServerLevel reef = server.getLevel(HollowShellItem.REEF);
        if (overworld != null && reef != null) {
            for (ServerPlayer p : java.util.List.copyOf(reef.players())) {
                int x = p.getBlockX(), z = p.getBlockZ();
                overworld.getChunk(x >> 4, z >> 4);
                int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                p.teleportTo(overworld, x + 0.5, y, z + 0.5, Set.of(), p.getYRot(), p.getXRot(), true);
                p.sendSystemMessage(Component.literal("The water lets go of you. Hollow Reef is off."));
            }
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().equals(HollowShellItem.REEF)) continue;
            level.getEntities(ModEntities.DRIFTER, e -> true).forEach(e -> e.discard());
        }
    }

    /** Works without cheats in your own single-player world, or for ops. */
    private static boolean canSwitch(CommandSourceStack source) {
        if (Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)) return true;
        ServerPlayer player = source.getPlayer();
        return player != null && source.getServer().isSingleplayerOwner(player.nameAndId());
    }

    private static int switchCommand(CommandSourceStack source, boolean on) {
        if (!canSwitch(source)) {
            source.sendFailure(Component.literal("Only the world's owner or an op can switch Hollow Reef on or off."));
            return 0;
        }
        setEnabled(source.getServer(), on);
        source.sendSuccess(() -> Component.literal(on ? "Hollow Reef is on." : "Hollow Reef is off: the shell is silent."), true);
        return 1;
    }
}
