package dev.unikon.axle;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.config.VisualConfig;
import dev.unikon.axle.movement.ServerSlideEvents;
import dev.unikon.axle.network.SlideNetwork;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(Axle.ID)
public final class Axle {
    public static final String ID = "axle";
    public Axle() {
        var context = ModLoadingContext.get();
        context.registerConfig(ModConfig.Type.SERVER, SlideConfig.SPEC, "axle-movement-server.toml");
        context.registerConfig(ModConfig.Type.CLIENT, VisualConfig.SPEC, "axle-visual-client.toml");
        dev.unikon.axle.movement.BootEquipment.REGISTRY.register(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus());
        SlideNetwork.register();
        MinecraftForge.EVENT_BUS.register(ServerSlideEvents.class);
    }
}
