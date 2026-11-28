package com.craisinlord.heimlich.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@Mod("heimlich")
public final class HeimlichMod {
    public HeimlichMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, HeimlichConfig.SPEC);
        modBus.addListener(ModConfigEvent.Loading.class, event -> {
            if (event.getConfig().getSpec() == HeimlichConfig.SPEC) {
                HeimlichConfig.apply();
            }
        });
        modBus.addListener(ModConfigEvent.Reloading.class, event -> {
            if (event.getConfig().getSpec() == HeimlichConfig.SPEC) {
                HeimlichConfig.apply();
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class, event -> Heimlich.start());
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> Heimlich.stop());
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> HeimlichCommands.register(event.getDispatcher()));
    }
}
