package dev.unikon.axle;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.config.VisualConfig;
import dev.unikon.axle.movement.ServerSlideEvents;
import dev.unikon.axle.network.SlideNetwork;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(Axle.ID)
public final class Axle {
    public static final String ID = "axle";

    public Axle(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SlideConfig.SPEC, "axle-movement-server.toml");
        container.registerConfig(ModConfig.Type.CLIENT, VisualConfig.SPEC, "axle-visual-client.toml");
        modBus.addListener(SlideNetwork::register);
        NeoForge.EVENT_BUS.register(ServerSlideEvents.class);
    }
}
