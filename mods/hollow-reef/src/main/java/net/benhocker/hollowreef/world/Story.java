package net.benhocker.hollowreef.world;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.benhocker.hollowreef.HollowReef;
import net.benhocker.hollowreef.dialogue.Dialogue;
import net.benhocker.hollowreef.dialogue.Talker;
import net.benhocker.hollowreef.entity.HeadCookEntity;
import net.benhocker.hollowreef.entity.ModEntities;
import net.benhocker.hollowreef.item.HollowShellItem;
import net.benhocker.hollowreef.HollowSwitch;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;

/** First-join setup and the "serve enough burgers and the Head Cook shows up" trigger. */
public final class Story {
    private static final String STARTED = "hollowreef_started";
    /** Got the starter kit (a new world that began in the reef), so they get it back after dying. */
    private static final String KIT = "hollowreef_kit";
    private static final String BOSS_SPAWNED = "hollowreef_boss";
    public static final String WON = "hollowreef_won";
    private static final int BURGERS_TO_TRIGGER = 5;

    /** New players waiting to be moved into the reef, with the server tick to do it on. */
    private static final Map<UUID, Integer> PENDING = new HashMap<>();

    private Story() {}

    /** 0 early, 1 boss out, 2 boss out and spatula in inventory, 3 boss beaten. */
    public static int phase(Player player) {
        if (player.entityTags().contains(WON)) return 3;
        if (!player.entityTags().contains(BOSS_SPAWNED)) return 0;
        return player.getInventory().contains(stack -> stack.is(HollowReef.SPATULA)) ? 2 : 1;
    }

    public static void register() {
        // Typing in chat near a local or a fish gets you a reply.
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            String text = message.signedContent();
            ServerLevel level = sender.level();
            Mob nearest = null;
            double best = Double.MAX_VALUE;
            for (Mob m : level.getEntitiesOfClass(Mob.class, sender.getBoundingBox().inflate(8.0),
                    e -> e instanceof Talker)) {
                double d = m.distanceToSqr(sender);
                if (d < best) {
                    best = d;
                    nearest = m;
                }
            }
            if (nearest == null) return;
            Talker talker = (Talker) nearest;
            level.getServer().execute(() -> sender.sendSystemMessage(Dialogue.format(talker.persona(),
                    Dialogue.reply(talker.persona(), sender, text, talker.talkRandom()))));
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!alive) afterDeath(newPlayer);
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            // Only a brand-new player (a fresh world) is pulled into the reef on join. In a world
            // you've already played, the Hollow Shell takes you there instead (see visit()).
            if (HollowSwitch.enabled() && !player.entityTags().contains(STARTED) && isNewPlayer(player)) {
                // A few ticks later: moving a player to another dimension while they're still
                // joining leaves the chunk tracker out of step.
                PENDING.put(player.getUUID(), server.getTickCount() + 5);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!PENDING.isEmpty()) {
                PENDING.entrySet().removeIf(entry -> {
                    if (server.getTickCount() < entry.getValue()) return false;
                    ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                    if (player != null && !player.entityTags().contains(STARTED)) start(player, server);
                    return true;
                });
            }
            if (server.getTickCount() % 40 != 0 || !HollowSwitch.enabled()) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (!player.entityTags().contains(STARTED)) continue;
                // Reefs built before the map pieces existed get the three map sites now.
                if (player.level().dimension().equals(HollowShellItem.REEF)) StructureBuilder.buildMapSites(player.level());
                if (player.entityTags().contains(BOSS_SPAWNED)) continue;
                int eaten = player.getStats().getValue(Stats.ITEM_USED, HollowReef.REEF_BURGER);
                if (eaten >= BURGERS_TO_TRIGGER) summonBoss(player);
            }
        });
    }

    private static boolean isNewPlayer(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) < 20 * 60;
    }

    public static boolean started(Player player) {
        return player.entityTags().contains(STARTED);
    }

    /**
     * First trip down through a Hollow Shell in a world that didn't start in the reef: builds the
     * reef's houses if needed and puts you at the pineapple house, without the starter kit.
     */
    public static void visit(ServerPlayer player, ServerLevel reef) {
        BlockPos spawn = StructureBuilder.buildAll(reef);
        player.teleportTo(reef, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), 0f, 0f, true);
        player.addTag(STARTED);
        giveMap(player);
        player.sendSystemMessage(Component.literal("You sink into a hollow shell of a house. The water outside is very still."));
        player.sendSystemMessage(Component.literal("There's a diner nearby. Cook something. Someone will be hungry."));
        player.sendSystemMessage(Component.literal("Your Spatula Map is torn in three. Its needle points at the nearest missing piece; right-click it to see which you have."));
        player.sendSystemMessage(Component.literal("Locals and fish will talk if you right-click them, or just type in chat while you're near."));
    }

    private static void start(ServerPlayer player, MinecraftServer server) {
        ServerLevel reef = server.getLevel(HollowShellItem.REEF);
        if (reef == null) return;

        BlockPos spawn = StructureBuilder.buildAll(reef);

        giveKit(player);
        player.addTag(KIT);
        giveMap(player);

        player.teleportTo(reef, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), 0f, 0f, true);
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(
                LevelData.RespawnData.of(HollowShellItem.REEF, spawn, 0f, 0f), true), false);
        player.addTag(STARTED);

        player.sendSystemMessage(Component.literal("You wake in a hollow shell of a house. The water outside is very still."));
        player.sendSystemMessage(Component.literal("There's a diner nearby. Cook something. Someone will be hungry."));
        player.sendSystemMessage(Component.literal("Your Spatula Map is torn in three. Its needle points at the nearest missing piece; right-click it to see which you have."));
        player.sendSystemMessage(Component.literal("Locals and fish will talk if you right-click them, or just type in chat while you're near."));
    }

    /** The armor slots of the starter kit, and the rest of it. */
    private static final Object[][] KIT_ARMOR = {
            {EquipmentSlot.HEAD, Items.IRON_HELMET}, {EquipmentSlot.CHEST, Items.IRON_CHESTPLATE},
            {EquipmentSlot.LEGS, Items.IRON_LEGGINGS}, {EquipmentSlot.FEET, Items.IRON_BOOTS}};

    private static List<ItemStack> kitItems() {
        return List.of(
                new ItemStack(Items.IRON_PICKAXE),
                new ItemStack(Items.IRON_AXE),
                new ItemStack(Items.IRON_SHOVEL),
                new ItemStack(Items.IRON_BLOCK, 32),
                new ItemStack(Items.GOLDEN_CARROT, 64),
                new ItemStack(Items.OAK_PLANKS, 64));
    }

    /**
     * Gives whatever part of the starter kit the player is missing: armor goes on if the slot is
     * empty, and every other item is topped up to its kit amount. Plus the Spatula Map.
     */
    private static void giveKit(ServerPlayer player) {
        for (Object[] a : KIT_ARMOR) {
            EquipmentSlot slot = (EquipmentSlot) a[0];
            Item item = (Item) a[1];
            if (player.getItemBySlot(slot).isEmpty()) player.setItemSlot(slot, new ItemStack(item));
            else if (!player.getItemBySlot(slot).is(item) && player.getInventory().countItem(item) == 0) give(player, new ItemStack(item));
        }
        for (ItemStack stack : kitItems()) {
            int missing = stack.getCount() - player.getInventory().countItem(stack.getItem());
            if (missing > 0) give(player, stack.copyWithCount(missing));
        }
        giveMap(player);
    }

    /**
     * After a death: everything the player still has (with keepInventory) is fully repaired, and
     * the starter kit comes back, fresh. Shell visitors, who never got the kit, get the map back.
     */
    private static void afterDeath(ServerPlayer player) {
        if (!HollowSwitch.enabled() || !started(player)) return;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isDamaged()) stack.setDamageValue(0);
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isDamaged()) stack.setDamageValue(0);
        }
        if (player.entityTags().contains(KIT)) {
            giveKit(player);
            player.sendSystemMessage(Component.literal("You wake with your kit again, everything good as new.")
                    .withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
        } else {
            giveMap(player);
        }
    }

    private static void giveMap(ServerPlayer player) {
        if (player.getInventory().contains(stack -> stack.is(HollowReef.SPATULA_MAP))) return;
        give(player, new ItemStack(HollowReef.SPATULA_MAP));
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, Prediction.SERVER_ONLY);
        }
    }

    private static void summonBoss(ServerPlayer player) {
        ServerLevel level = player.level();
        HeadCookEntity boss = ModEntities.HEAD_COOK.create(level, EntitySpawnReason.EVENT);
        if (boss == null) return;

        double x = player.getX() + 10;
        double z = player.getZ();
        double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
        boss.snapTo(x, y, z, 0f, 0f);
        boss.setPersistenceRequired();
        level.addFreshEntity(boss);
        player.addTag(BOSS_SPAWNED);

        player.sendSystemMessage(Component.literal("Every burger you served fed it. The Head Cook wants his kitchen back."));
        player.sendSystemMessage(Component.literal("Steel won't touch him. Only the Heirloom Spatula can, and nobody"
                + " remembers where it's buried."));
        player.sendSystemMessage(Component.literal("An old map of the way was torn in three: one piece each at the Sunken Ship,"
                + " the Coral Ruins and the Broken Lighthouse. Your Spatula Map's needle points at the next one."));
    }
}
