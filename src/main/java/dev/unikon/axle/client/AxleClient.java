package dev.unikon.axle.client;

import dev.unikon.axle.Axle;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Exposes the configuration screen only through NeoForge's standard Mods > Config entry. */
@Mod(value = Axle.ID, dist = Dist.CLIENT)
public final class AxleClient {
    public AxleClient(ModContainer container) {
        TraversalAnimationIntent.register();
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (IConfigScreenFactory) (mod, previous) -> new SlideConfigScreen(previous));
    }
}
