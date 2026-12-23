package net.benhocker.dontwakeit;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.benhocker.dontwakeit.entity.PitEntity;
import net.benhocker.dontwakeit.entity.TownsfolkEntity;
import net.minecraft.resources.Identifier;

public class DontWakeIt implements ModInitializer {
    public static final String MOD_ID = "dontwakeit";

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        Things.register();
        // Everything a world saves has to be known before the first one opens, or it's thrown away as unknown.
        HauntState.register();
        Catch.register();
        MineState.register();
        LullState.register();
        HelpState.register();
        Mine.register();
        Nightmare.register();
        FabricDefaultAttributeRegistry.register(Things.MINER, MinerEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(Things.TOWNSFOLK, TownsfolkEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(Things.HELPER, HelperEntity.createAttributes());
        for (PitEntity.Kind kind : PitEntity.Kind.values()) FabricDefaultAttributeRegistry.register(Monsters.type(kind), PitEntity.createAttributes(kind));
        PayloadTypeRegistry.clientboundPlay().register(Cue.TYPE, Cue.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Reveal.TYPE, Reveal.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Busy.TYPE, Busy.CODEC);
        Config.load();
        Haunt.register();
        Helpers.register();
        Digs.register();
        Talk.register();
        Others.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> Orders.register(dispatcher));
    }
}
