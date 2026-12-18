package dev.unikon.axle.client;

import dev.unikon.axle.Axle;
import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.movement.SlideState;
import dev.unikon.axle.movement.WallTraversal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

@EventBusSubscriber(modid = Axle.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MantleBoostHud {
    private MantleBoostHud() {}

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Axle.ID, "mantle_boost"),
                (graphics, partialTick) -> render(graphics));
    }

    private static void render(GuiGraphics graphics) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.getCameraEntity() != player || mc.screen != null || mc.options.hideGui) return;
        var state = SlideController.state(player);
        if (!player.isSpectator() && player.isAlive() && SlideConfig.ENABLED.get())
            BootCooldownHud.draw(graphics, state.boots);
        if (state.phase != SlideState.Phase.MANTLING || state.mantleFromHang || !SlideConfig.boostEnabled()) return;

        if (!mc.options.getCameraType().isFirstPerson()) return;
        int center = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() / 2 - 13;
        int width = 16;
        int progress = (int) Math.clamp(width * state.mantleTicks / (double) SlideConfig.mantleTicks(), 0, width);
        int color = state.mantleBoostRequested ? 0xFF70DBFF
                : WallTraversal.mantleBoostReady(state) ? 0xFF66F28E : 0xFFE3E3E3;
        graphics.fill(center - 8, y, center + 8, y + 4, 0xB0101010);
        int start = width*Math.max(0,SlideConfig.mantleTicks()-SlideConfig.MANTLE_BOOST_WINDOW)/SlideConfig.mantleTicks();
        graphics.fill(center - 8 + start, y + 1, center + 8, y + 3, 0xA0297247);
        if (state.mantleBoostRequested) progress=width;
        graphics.fill(center - 8, y + 1, center - 8 + progress, y + 3, color);
    }
}
