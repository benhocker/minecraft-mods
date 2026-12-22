package net.benhocker.merrydeep;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.Prediction;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;

/** Getting in and out of Merrydeep: the switch, the lobby, breathing, and waking up after a death. */
public final class Show {
    /** Where a player was when the show pulled them in. */
    public record ReturnPoint(ResourceKey<Level> dimension, double x, double y, double z, float yaw, float pitch) {
        static final Codec<ReturnPoint> CODEC = RecordCodecBuilder.create(i -> i.group(
                Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(ReturnPoint::dimension),
                Codec.DOUBLE.fieldOf("x").forGetter(ReturnPoint::x),
                Codec.DOUBLE.fieldOf("y").forGetter(ReturnPoint::y),
                Codec.DOUBLE.fieldOf("z").forGetter(ReturnPoint::z),
                Codec.FLOAT.fieldOf("yaw").forGetter(ReturnPoint::yaw),
                Codec.FLOAT.fieldOf("pitch").forGetter(ReturnPoint::pitch)).apply(i, ReturnPoint::new));
    }

    public static final AttachmentType<ReturnPoint> RETURN = AttachmentRegistry.create(Merrydeep.id("return"),
            b -> b.persistent(ReturnPoint.CODEC).copyOnDeath());
    private static final String GOT_LETTER = "merrydeep_letter";

    /** Players who just joined, with the server tick to put them on the right side of the screen. */
    private static final Map<UUID, Integer> JOINING = new HashMap<>();

    private Show() {}

    public static boolean inTown(ServerPlayer player) {
        return player.level().dimension().equals(Merrydeep.LEVEL);
    }

    public static void register() {
        // A few ticks after joining: moving a player to another dimension while they're still
        // joining leaves the chunk tracker out of step.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                JOINING.put(handler.getPlayer().getUUID(), server.getTickCount() + 5));
        ServerTickEvents.END_SERVER_TICK.register(server -> JOINING.entrySet().removeIf(entry -> {
            if (server.getTickCount() < entry.getValue()) return false;
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null) place(player, ShowState.get(server).enabled());
            return true;
        }));

        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (!level.dimension().equals(Merrydeep.LEVEL) || level.getGameTime() % 20 != 0) return;
            for (ServerPlayer player : level.players()) {
                gills(player, true);
                player.setAirSupply(player.getMaxAirSupply());
            }
        });

        // However you leave (the switch, a portal, /tp), the gills and the errands' things stay behind.
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> {
            if (!from.dimension().equals(Merrydeep.LEVEL)) return;
            gills(player, false);
            Missions.forget(player);
            Scares.forget(player);
        });

        // Nobody dies on air. Not dying at all is what keeps every item, whatever keepInventory says.
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player) || !inTown(player)) return true;
            if (Finale.rescue(player)) return false;
            JustDesserts.takePudding(player);
            player.stopRiding();
            player.removeAllEffects();
            player.clearFire();
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
            toLobby(player);
            TitleCard.show(player, "PLEASE STAND BY", "The mail carrier will be right back.");
            player.sendSystemMessage(Component.literal("You wake up in the post office. Someone has straightened your cap.")
                    .withStyle(ChatFormatting.AQUA));
            return false;
        });
    }

    /** Turn Merrydeep on or off in this world. Call on the server thread. */
    public static void setEnabled(MinecraftServer server, boolean on) {
        if (ShowState.level(server) == null) return;
        ShowState.get(server).withEnabled(on).save(server);
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) place(player, on);
    }

    private static void place(ServerPlayer player, boolean on) {
        if (on && inTown(player)) prepare(ShowState.level(player.level().getServer()));
        if (on && !inTown(player)) enter(player);
        if (!on && inTown(player)) leave(player);
    }

    private static void enter(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ServerLevel town = ShowState.level(server);
        if (town == null || !player.isAlive()) return;
        prepare(town);
        player.setAttached(RETURN, new ReturnPoint(player.level().dimension(), player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot()));
        player.stopRiding();
        toLobby(player);
        gills(player, true);
        TitleCard.show(player, "MERRYDEEP", "Episode 0: The New Mail Carrier");
        if (player.addTag(GOT_LETTER)) {
            give(player, letter());
            player.sendSystemMessage(Component.literal("There's a letter in your bag. It isn't addressed to you, but you're the only one here who can read.")
                    .withStyle(ChatFormatting.AQUA));
            player.sendSystemMessage(Component.literal("Outside, down the shell path, somebody is ringing a pudding bell.")
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    /** Builds the town, or adds whatever has been added to it since it was built. */
    private static void prepare(ServerLevel town) {
        MinecraftServer server = town.getServer();
        ShowState state = ShowState.get(server);
        if (state.built() == 0) Town.build(town);
        else if (state.built() < ShowState.CURRENT_TOWN) Town.upgrade(town);
        if (state.built() < ShowState.CURRENT_TOWN) state.withBuilt(ShowState.CURRENT_TOWN).save(server);
        Town.addMailboxes(town);
        Decay.update(town);
        Wick.place(town);
    }

    private static void leave(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ReturnPoint back = player.removeAttached(RETURN);
        ServerLevel level = back == null ? null : server.getLevel(back.dimension());
        player.stopRiding();
        if (level != null) {
            player.teleportTo(level, back.x(), back.y(), back.z(), Set.of(), back.yaw(), back.pitch(), true);
            return;
        }
        // No saved place (someone used /tp to get in): the world spawn.
        BlockPos spawn = server.getRespawnData().pos();
        ServerLevel overworld = server.overworld();
        overworld.getChunk(spawn);
        int y = overworld.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
        player.teleportTo(overworld, spawn.getX() + 0.5, y, spawn.getZ() + 0.5, Set.of(), 0f, 0f, true);
    }

    private static void toLobby(ServerPlayer player) {
        player.teleportTo(ShowState.level(player.level().getServer()), Town.LOBBY.x, Town.LOBBY.y, Town.LOBBY.z, Set.of(), -90f, -16f, true);
    }

    /** Breathing and walking normally underwater, as attributes so your own potions are left alone. */
    private static void gills(ServerPlayer player, boolean on) {
        modifier(player, Attributes.OXYGEN_BONUS, "gills", 1024, on);
        modifier(player, Attributes.WATER_MOVEMENT_EFFICIENCY, "gills", 1, on);
    }

    /**
     * Whether a player moves as if on dry land. Not in the dark after Gale's sun goes out: then you sink slowly, so
     * what's on the ropes has time to come down after you. Both sides ask this, and it needs no tidying up.
     */
    public static boolean dryLand(Player player) {
        return player.level().dimension().equals(Merrydeep.LEVEL) && !player.hasEffect(MobEffects.DARKNESS);
    }

    static void modifier(ServerPlayer player, Holder<Attribute> attribute, String name, double amount, boolean on) {
        var instance = player.getAttribute(attribute);
        if (instance == null) return;
        if (!on) instance.removeModifier(Merrydeep.id(name));
        else if (!instance.hasModifier(Merrydeep.id(name))) {
            instance.addTransientModifier(new AttributeModifier(Merrydeep.id(name), amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    public static void give(ServerPlayer player, ItemStack stack) {
        player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
    }

    private static ItemStack letter() {
        return book("Notice of Cancellation", "Channel 9, Programming",
                        "CHANNEL 9\nProgramming Dept.\n\nTo the cast and crew of MERRYDEEP,\n\nWe regret to inform you that your program has been cancelled, effective Friday.\n\nPlease return all spoons.",
                        "The reasons given were:\n\n- low ratings\n- the smell\n- episode 41\n\nThe sun is rented. Kindly take it down with care and do not look behind it.",
                        "Our engineers switched off the transmitter at 6:00 on Friday.\n\nAt 6:01 the program was still on.\n\nWe have since removed the transmitter.",
                        "If you are reading this, you are not on our payroll, and we have no record of a mail carrier.\n\nPlease stop waving at the camera.\n\nThere is no camera.");
    }

    /** Something to read, in an envelope. */
    static ItemStack book(String title, String author, String... pages) {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title), author, 0, Stream.of(pages).map(Show::page).toList(), true));
        stack.set(DataComponents.ITEM_MODEL, Merrydeep.id("letter"));
        return stack;
    }

    private static Filterable<Component> page(String text) {
        return Filterable.passThrough(Component.literal(text));
    }
}
