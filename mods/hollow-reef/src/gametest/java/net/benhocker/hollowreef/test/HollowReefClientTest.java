package net.benhocker.hollowreef.test;

import java.util.List;

import net.benhocker.hollowreef.HollowReef;
import net.benhocker.hollowreef.HollowSwitch;
import net.benhocker.hollowreef.entity.DinerCustomerEntity;
import net.benhocker.hollowreef.entity.DrifterEntity;
import net.benhocker.hollowreef.entity.HeadCookEntity;
import net.benhocker.hollowreef.entity.ReefFolkEntity;
import net.benhocker.hollowreef.entity.TalkingFishEntity;
import net.benhocker.hollowreef.item.HollowShellItem;
import net.benhocker.hollowreef.item.SpatulaMapItem;
import net.benhocker.hollowreef.world.StructureBuilder;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * Plays through Hollow Reef in a real client: first join, house, diner and customers, aquarium,
 * the Head Cook and the spatula cave, then the Hollow Shell home. Screenshots go to
 * build/run/clientGameTest/screenshots.
 */
public class HollowReefClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        // Off until you turn it on: with nothing saved, a new world is an ordinary one.
        try {
            java.nio.file.Files.deleteIfExists(HollowSwitch.path());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        check(!HollowSwitch.enabled(), "Hollow Reef should be off by default");
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.waitTicks(60);
            String fresh = world.getServer().computeOnServer(s -> player(s).level().dimension().identifier() + " tags=" + player(s).entityTags());
            log("off by default: " + fresh);
            check(fresh.equals("minecraft:overworld tags=[]"), "with the mod off a new world should be left alone: " + fresh);
        }
        HollowSwitch.set(true);

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(100);

            String where = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                return p.level().dimension().identifier() + " tags=" + p.entityTags()
                        + " ironBlocks=" + p.getInventory().countItem(Items.IRON_BLOCK)
                        + " helmet=" + p.getItemBySlot(EquipmentSlot.HEAD).getItem()
                        + " map=" + p.getInventory().countItem(HollowReef.SPATULA_MAP)
                        + " carrots=" + p.getInventory().countItem(Items.GOLDEN_CARROT)
                        + " sword=" + p.getInventory().countItem(Items.IRON_SWORD)
                        + " hoe=" + p.getInventory().countItem(Items.IRON_HOE);
            });
            log("first join: " + where);
            check(where.startsWith("hollowreef:hollow_reef") && where.contains("hollowreef_started")
                    && where.contains("ironBlocks=32") && where.contains("map=1")
                    && where.contains("carrots=64 sword=0 hoe=0"), "first join should put you in the reef with the kit: " + where);

            server.runCommand("gamemode creative @a");
            server.runCommand("gamerule spawn_mobs false");
            context.waitTicks(40);
            context.takeScreenshot("house-inside");

            // Outside the pineapple house.
            server.runOnServer(s -> {
                ServerLevel reef = reef(s);
                int y = reef.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, 0, 22);
                player(s).teleportTo(reef, 0.5, y + 1, 22.5, java.util.Set.of(), 180f, 10f, true);
            });
            context.waitTicks(60);
            context.takeScreenshot("house-outside");

            // The Spatula Map from the kit: with no pieces found, it points at the nearest map site.
            String firstNeedle = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                var t = SpatulaMapItem.target(p);
                return t.getX() + "," + t.getZ();
            });
            log("map needle with no pieces: " + firstNeedle);
            check(java.util.Arrays.stream(SpatulaMapItem.SITES).anyMatch(site -> (site.x() + "," + site.z()).equals(firstNeedle)),
                    "the map should point at a map site first: " + firstNeedle);
            server.runCommand("item replace entity @a weapon.mainhand with hollowreef:spatula_map");
            context.waitTicks(30);
            context.takeScreenshot("spatula-map-start");

            // The diner: customers should come in while we stand nearby.
            int floor = server.computeOnServer(s -> StructureBuilder.dinerFloorY(reef(s)));
            check(floor != Integer.MIN_VALUE, "diner floor not found");
            server.runCommand("execute in hollowreef:hollow_reef run tp @a " + (StructureBuilder.DINER_X + 8) + " " + (floor + 1)
                    + " " + (StructureBuilder.DINER_Z + 7) + " 180 15");
            context.waitTicks(700);
            String diner = server.computeOnServer(s -> {
                ServerLevel reef = reef(s);
                AABB area = new AABB(StructureBuilder.DINER_X - 4, floor - 3, StructureBuilder.DINER_Z - 4,
                        StructureBuilder.DINER_X + 22, floor + 8, StructureBuilder.DINER_Z + 16);
                return "customers=" + reef.getEntitiesOfClass(DinerCustomerEntity.class, area).size()
                        + " locals=" + reef.getEntitiesOfClass(ReefFolkEntity.class, area).size();
            });
            log("diner: " + diner);
            check(!diner.startsWith("customers=0"), "no customers came to the diner: " + diner);
            server.runCommand("execute in hollowreef:hollow_reef run tp @a " + (StructureBuilder.DINER_X + 8) + " " + (floor + 1)
                    + " " + (StructureBuilder.DINER_Z + 3) + " 0 10");
            context.waitTicks(20);
            context.takeScreenshot("diner-customers");

            // Serve one: hold the dish, right-click.
            String served = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                List<DinerCustomerEntity> all = reef(s).getEntitiesOfClass(DinerCustomerEntity.class, p.getBoundingBox().inflate(30));
                for (DinerCustomerEntity c : all) {
                    String name = c.getCustomName() == null ? "" : c.getCustomName().getString();
                    if (!name.startsWith("Wants:")) continue;
                    ItemStack dish = new ItemStack(name.contains("Burger") ? HollowReef.REEF_BURGER : HollowReef.COOKED_PATTY);
                    p.setItemInHand(InteractionHand.MAIN_HAND, dish);
                    int before = p.getInventory().countItem(Items.EMERALD);
                    p.interactOn(c, InteractionHand.MAIN_HAND, c.position());
                    return name + " -> emeralds=" + (p.getInventory().countItem(Items.EMERALD) - before)
                            + " now=" + c.getCustomName().getString();
                }
                return "nobody seated yet (" + all.size() + " customers)";
            });
            log("serve: " + served);
            check(served.contains("emeralds=") && !served.contains("emeralds=0"), "serving should pay emeralds: " + served);

            // Aquarium with three talking fish.
            int fish = server.computeOnServer(s -> reef(s).getEntitiesOfClass(TalkingFishEntity.class,
                    new AABB(StructureBuilder.DINER_X - 2, -64, StructureBuilder.DINER_Z + 12,
                            StructureBuilder.DINER_X + 12, 320, StructureBuilder.DINER_Z + 24)).size());
            log("fish in the aquarium: " + fish);
            log("all fish: " + server.computeOnServer(s -> reef(s).getEntities(
                    net.minecraft.world.level.entity.EntityTypeTest.forClass(TalkingFishEntity.class), e -> true)
                    .stream().map(e -> e.getName().getString() + "@" + e.blockPosition().toShortString() + (e.isAlive() ? "" : " dead")).toList()));
            check(fish == 3, "expected 3 fish, found " + fish);
            server.runOnServer(s -> {
                TalkingFishEntity f = reef(s).getEntities(
                        net.minecraft.world.level.entity.EntityTypeTest.forClass(TalkingFishEntity.class), e -> true).getFirst();
                // Stand just south of the tank's glass, looking in.
                player(s).teleportTo(reef(s), StructureBuilder.DINER_X + 4.5, f.getY(), StructureBuilder.DINER_Z + 24.5,
                        java.util.Set.of(), 180f, 10f, true);
            });
            context.waitTicks(20);
            context.takeScreenshot("aquarium");

            // Chat to the fish.
            log("before chat: " + server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                return p.blockPosition().toShortString() + " talkers in reach: " + reef(s).getEntitiesOfClass(
                        net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(8.0),
                        e -> e instanceof net.benhocker.hollowreef.dialogue.Talker).stream().map(e -> e.getName().getString()).toList();
            }));
            context.runOnClient(c -> c.player.connection.sendChat("hello, where is the spatula?"));
            context.waitTicks(20);
            context.takeScreenshot("fish-chat");

            // Five burgers wake the Head Cook.
            server.runOnServer(s -> player(s).awardStat(Stats.ITEM_USED.get(HollowReef.REEF_BURGER), 5));
            context.waitTicks(60);
            String boss = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                List<HeadCookEntity> cooks = reef(s).getEntitiesOfClass(HeadCookEntity.class, p.getBoundingBox().inflate(40));
                if (cooks.isEmpty()) return "no boss";
                HeadCookEntity cook = cooks.getFirst();
                cook.setNoAi(true);
                float start = cook.getHealth();
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
                p.attack(cook);
                float afterSword = cook.getHealth();
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HollowReef.SPATULA));
                p.resetAttackStrengthTicker();
                p.attack(cook);
                float afterSpatula = cook.getHealth();
                return "start=" + start + " sword=" + afterSword + " spatula=" + afterSpatula;
            });
            log("boss: " + boss);
            check(boss.startsWith("start=300.0 sword=300.0") && !boss.endsWith("spatula=300.0"),
                    "only the spatula should hurt the Head Cook: " + boss);
            server.runOnServer(s -> {
                ServerPlayer p = player(s);
                HeadCookEntity cook = reef(s).getEntitiesOfClass(HeadCookEntity.class, p.getBoundingBox().inflate(40)).getFirst();
                p.teleportTo(cook.getX() - 6, cook.getY() + 1, cook.getZ());
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, cook.getEyePosition());
            });
            context.waitTicks(20);
            context.takeScreenshot("head-cook");
            server.runCommand("kill @e[type=hollowreef:head_cook]");

            // Portraits in the lit diner: Head Cook, Drifter, a local.
            int px = StructureBuilder.DINER_X + 8, pz = StructureBuilder.DINER_Z + 3;
            server.runCommand("kill @e[type=hollowreef:diner_customer]");
            server.runCommand("execute in hollowreef:hollow_reef run summon hollowreef:head_cook " + (px - 2) + " " + (floor + 1) + " " + pz + " {NoAI:1b,Rotation:[180f,0f]}");
            server.runCommand("execute in hollowreef:hollow_reef run summon hollowreef:drifter " + (px + 2) + " " + (floor + 1) + " " + pz + " {NoAI:1b,Rotation:[180f,0f]}");
            server.runCommand("execute in hollowreef:hollow_reef run tp @a " + (px + 0.5) + " " + (floor + 1.5) + " " + (pz + 5.5) + " 180 5");
            context.waitTicks(40);
            context.takeScreenshot("portraits");
            server.runCommand("kill @e[type=hollowreef:head_cook]");
            server.runCommand("kill @e[type=hollowreef:drifter,distance=..20]");

            // The spatula cave: chest at the bottom, two Drifters.
            String cave = server.computeOnServer(s -> {
                ServerLevel reef = reef(s);
                // Roomy: the guardians stroll, and one sometimes wanders up the tunnel.
                AABB area = new AABB(StructureBuilder.CAVE_X - 20, -64, StructureBuilder.CAVE_Z - 20,
                        StructureBuilder.CAVE_X + 30, 320, StructureBuilder.CAVE_Z + 20);
                List<DrifterEntity> drifters = reef.getEntitiesOfClass(DrifterEntity.class, area);
                String chest = "no chest";
                for (var pos : net.minecraft.core.BlockPos.betweenClosed(
                        StructureBuilder.CAVE_X + 9, -64, StructureBuilder.CAVE_Z - 1,
                        StructureBuilder.CAVE_X + 17, 200, StructureBuilder.CAVE_Z + 1)) {
                    if (reef.getBlockEntity(pos) instanceof ChestBlockEntity c) {
                        chest = "chest@" + pos.toShortString() + " holds " + c.getItem(0).getItem();
                        if (!drifters.isEmpty()) {
                            DrifterEntity d = drifters.getFirst();
                            player(s).teleportTo(reef, d.getX() - 4, d.getY() + 0.5, d.getZ(), java.util.Set.of(), -90f, 10f, true);
                        }
                        break;
                    }
                }
                return "drifters=" + drifters.size() + " " + chest;
            });
            log("cave: " + cave);
            log("all drifters: " + server.computeOnServer(s -> reef(s).getEntities(
                    net.minecraft.world.level.entity.EntityTypeTest.forClass(DrifterEntity.class), e -> true)
                    .stream().map(e -> e.blockPosition().toShortString()).toList()));
            check(cave.startsWith("drifters=2") && cave.contains("heirloom_spatula"), "cave should have 2 Drifters and the spatula: " + cave);
            context.waitTicks(20);
            context.takeScreenshot("cave-drifters");

            // Drifters are slow and stay on the seabed: one right under you can't swim up after you.
            server.runCommand("kill @e[type=hollowreef:drifter]");
            server.runCommand("gamemode survival @a");
            String drifter = server.computeOnServer(s -> {
                ServerLevel reef = reef(s);
                int y = reef.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, 12, 40);
                DrifterEntity d = net.benhocker.hollowreef.entity.ModEntities.DRIFTER.create(reef,
                        net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                d.snapTo(12.5, y, 40.5, 0f, 0f);
                reef.addFreshEntity(d);
                player(s).teleportTo(reef, 12.5, y + 6, 40.5, java.util.Set.of(), 0f, -90f, true);
                return y + " speed=" + d.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            });
            context.waitTicks(160);
            String rose = server.computeOnServer(s -> {
                DrifterEntity d = reef(s).getEntitiesOfClass(DrifterEntity.class, player(s).getBoundingBox().inflate(20)).getFirst();
                return "drifter y " + drifter + " -> " + String.format("%.1f", d.getY()) + " target=" + (d.getTarget() != null);
            });
            log(rose);
            double startY = Double.parseDouble(drifter.split(" ")[0]);
            double endY = Double.parseDouble(rose.split(" -> ")[1].split(" ")[0]);
            check(drifter.contains("speed=0.2") && endY < startY + 1.5, "the Drifter should be slow and stay on the seabed: " + rose);
            server.runCommand("kill @e[type=hollowreef:drifter]");
            server.runCommand("gamemode creative @a");

            // The three map sites each hold a piece and good loot. A piece in your inventory is pasted
            // into the Spatula Map; with all three it points at the cave mouth, then at the chest once
            // you're underground.
            String[] shots = {"map-site-shipwreck", "map-site-ruins", "map-site-lighthouse"};
            server.runCommand("clear @a");
            for (int i = 0; i < 3; i++) {
                final int site = i;
                String found = server.computeOnServer(s -> {
                    ServerLevel reef = reef(s);
                    int sx = SpatulaMapItem.SITES[site].x(), sz = SpatulaMapItem.SITES[site].z();
                    var t = SpatulaMapItem.target(player(s));
                    String pointed = "needle=" + t.getX() + "," + t.getZ();
                    for (var pos : net.minecraft.core.BlockPos.betweenClosed(sx - 4, -64, sz - 4, sx + 4, 320, sz + 4)) {
                        if (reef.getBlockEntity(pos) instanceof ChestBlockEntity c && c.getItem(0).is(HollowReef.MAP_PIECES[site])) {
                            ServerPlayer p = player(s);
                            p.getInventory().add(c.removeItem(0, 1));
                            int floorY = reef.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, sx, sz + 14);
                            p.teleportTo(reef, sx + 0.5, Math.max(floorY + 2, pos.getY() - 6), sz + 14.5, java.util.Set.of(), 180f, 15f, true);
                            int loot = 0;
                            for (int k = 0; k < c.getContainerSize(); k++) if (!c.getItem(k).isEmpty()) loot++;
                            return "piece " + (site + 1) + " at " + pos.toShortString() + " loot stacks=" + loot + " " + pointed;
                        }
                    }
                    return "no piece at site " + (site + 1);
                });
                log("map site: " + found);
                check(found.startsWith("piece") && !found.contains("loot stacks=0"), found);
                context.waitTicks(40);
                context.takeScreenshot(shots[i]);
            }
            String map = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                int pieces = 0;
                for (var piece : HollowReef.MAP_PIECES) pieces += p.getInventory().countItem(piece);
                return "pieces held=" + pieces + " found=" + SpatulaMapItem.pieces(p)
                        + " maps=" + p.getInventory().countItem(HollowReef.SPATULA_MAP);
            });
            log("pieces: " + map);
            check(map.equals("pieces held=0 found=3 maps=1"), "the three pieces should go into one Spatula Map: " + map);
            String needle = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                ServerLevel reef = reef(s);
                int y = reef.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, 0, 30);
                p.teleportTo(reef, 0.5, y + 1, 30.5, java.util.Set.of(), 90f, 10f, true);
                ItemStack m = ItemStack.EMPTY;
                for (int k = 0; k < p.getInventory().getContainerSize(); k++) {
                    if (p.getInventory().getItem(k).is(HollowReef.SPATULA_MAP)) m = p.getInventory().getItem(k);
                }
                m.inventoryTick(reef, p, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                var surface = m.get(net.minecraft.core.component.DataComponents.LODESTONE_TRACKER).target().get().pos();
                p.teleportTo(reef, StructureBuilder.SPATULA_X + 0.5, p.getY() - 60, StructureBuilder.SPATULA_Z + 0.5,
                        java.util.Set.of(), 0f, 0f, true);
                var below = SpatulaMapItem.target(p);
                p.teleportTo(reef, 0.5, y + 1, 30.5, java.util.Set.of(), 120f, 10f, true);
                return "seabed=" + surface.getX() + "," + surface.getZ() + " underground=" + below.getX() + "," + below.getZ();
            });
            log("spatula map needle: " + needle);
            check(needle.equals("seabed=" + StructureBuilder.CAVE_X + "," + StructureBuilder.CAVE_Z
                    + " underground=" + StructureBuilder.SPATULA_X + "," + StructureBuilder.SPATULA_Z),
                    "the whole Spatula Map should point at the cave mouth, then the chest: " + needle);
            server.runCommand("item replace entity @a weapon.mainhand with hollowreef:spatula_map");
            context.waitTicks(30);
            context.takeScreenshot("spatula-map");

            // The off switch: everyone in the reef goes up, and the shell stops working until it's back on.
            type(context, server, "hollowreef disable");
            context.waitTicks(20);
            String off = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                String dim = p.level().dimension().identifier().toString();
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HollowReef.HOLLOW_SHELL));
                HollowReef.HOLLOW_SHELL.use(p.level(), p, InteractionHand.MAIN_HAND);
                return dim + " after shell: " + p.level().dimension().identifier();
            });
            log("switched off: " + off);
            check(off.equals("minecraft:overworld after shell: minecraft:overworld"), "off should send you up and keep you up: " + off);
            type(context, server, "hollowreef enable");
            plainPauseScreen(context);
            server.runCommand("execute in hollowreef:hollow_reef run tp @a 0 100 30");
            context.waitTicks(20);

            // Dying gives the starter kit back, everything at full durability, and keeps the map pieces.
            server.runCommand("gamemode survival @a");
            server.runCommand("gamerule keep_inventory true");
            server.runOnServer(s -> {
                ServerPlayer p = player(s);
                p.getInventory().clearContent();
                ItemStack worn = new ItemStack(Items.IRON_HELMET);
                worn.setDamageValue(100);
                p.setItemSlot(EquipmentSlot.HEAD, worn);
                ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
                pick.setDamageValue(900);
                p.getInventory().add(pick);
            });
            server.runCommand("kill @a");
            context.waitTicks(20);
            context.runOnClient(c -> c.player.respawn());
            context.waitTicks(40);
            String respawn = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                ItemStack pick = ItemStack.EMPTY;
                for (int k = 0; k < p.getInventory().getContainerSize(); k++) {
                    if (p.getInventory().getItem(k).is(Items.DIAMOND_PICKAXE)) pick = p.getInventory().getItem(k);
                }
                return "helmetDamage=" + p.getItemBySlot(EquipmentSlot.HEAD).getDamageValue()
                        + " pickDamage=" + pick.getDamageValue()
                        + " chest=" + p.getItemBySlot(EquipmentSlot.CHEST).getItem()
                        + " carrots=" + p.getInventory().countItem(Items.GOLDEN_CARROT)
                        + " ironBlocks=" + p.getInventory().countItem(Items.IRON_BLOCK)
                        + " map=" + p.getInventory().countItem(HollowReef.SPATULA_MAP)
                        + " pieces=" + SpatulaMapItem.pieces(p);
            });
            log("after death: " + respawn);
            check(respawn.equals("helmetDamage=0 pickDamage=0 chest=minecraft:iron_chestplate carrots=64 ironBlocks=32 map=1 pieces=3"),
                    "dying should give the kit back, repaired: " + respawn);
            server.runCommand("gamerule keep_inventory false");
            server.runCommand("gamemode creative @a");

            // The Hollow Shell takes you back up.
            String surfaced = server.computeOnServer(s -> {
                ServerPlayer p = player(s);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HollowReef.HOLLOW_SHELL));
                HollowReef.HOLLOW_SHELL.use(p.level(), p, InteractionHand.MAIN_HAND);
                return p.level().dimension().identifier().toString();
            });
            log("hollow shell: " + surfaced);
            check(surfaced.equals("minecraft:overworld"), "the shell should surface you in the Overworld: " + surfaced);
            context.waitTicks(40);

            // With Hollow Reef on, the Overworld is generated underwater up to y=128.
            String flooded = server.computeOnServer(s -> {
                ServerLevel ow = s.overworld();
                ServerPlayer p = player(s);
                int wet = 0, total = 0;
                for (int dx = -64; dx <= 64; dx += 16) {
                    for (int dz = -64; dz <= 64; dz += 16) {
                        int x = p.getBlockX() + dx, z = p.getBlockZ() + dz;
                        ow.getChunk(x >> 4, z >> 4);
                        total++;
                        if (ow.getBlockState(new net.minecraft.core.BlockPos(x, 127, z)).is(net.minecraft.world.level.block.Blocks.WATER)) wet++;
                    }
                }
                return wet + "/" + total + " columns have water at y=127, you're at y=" + p.getBlockY();
            });
            log("overworld: " + flooded);
            check(Integer.parseInt(flooded.split("/")[0]) * 2 > Integer.parseInt(flooded.split("/")[1].split(" ")[0]),
                    "most of the Overworld should be underwater: " + flooded);
            server.runOnServer(s -> {
                ServerPlayer p = player(s);
                p.teleportTo(s.overworld(), p.getX(), 110, p.getZ(), java.util.Set.of(), 0f, 20f, true);
            });
            context.waitTicks(40);
            context.takeScreenshot("overworld-underwater");
        }
    }

    /** Types it as the world's owner with cheats off. */
    private static void type(ClientGameTestContext context, TestServerContext server, String command) {
        server.runOnServer(s -> s.getWorldData().setAllowCommands(false));
        context.runOnClient(c -> c.player.connection.sendCommand(command));
        context.waitTicks(10);
        server.runOnServer(s -> s.getWorldData().setAllowCommands(true));
    }

    /** The pause screen has Minecraft's own buttons and nothing else. Its own labels are all translatable; ours never were. */
    private static void plainPauseScreen(ClientGameTestContext context) {
        context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
        context.waitTicks(10);
        context.takeScreenshot("pause-screen");
        String extra = context.computeOnClient(c -> net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(c.gui.screen()).stream()
                .filter(w -> !(w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents))
                .map(w -> w.getMessage().getString()).toList().toString());
        if (!extra.equals("[]")) {
            throw new AssertionError("the pause screen should only have Minecraft's own buttons, but has " + extra);
        }
        context.setScreen(() -> null);
    }

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static ServerLevel reef(MinecraftServer s) {
        return s.getLevel(HollowShellItem.REEF);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void log(String line) {
        System.out.println("[hollowreef-test] " + line);
    }

    @SuppressWarnings("unused")
    private static boolean in(Entity e, net.minecraft.resources.ResourceKey<Level> dim) {
        return e.level().dimension().equals(dim);
    }
}
