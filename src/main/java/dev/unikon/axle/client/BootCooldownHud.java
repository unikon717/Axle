package dev.unikon.axle.client;

import dev.unikon.axle.movement.BootMotion;
import dev.unikon.axle.physics.BootMomentum;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** One centered strip. Equipped slots keep their position until the entire strip fades. */
final class BootCooldownHud {
    private static final int EMPTY = 0x6A070A10;
    private static final int BLUE = 0x99258FFA;
    private static final int FLASH = 0xAE7CEAFF;
    private static final int[] restored = new int[3];
    private static BootMotion owner;
    private static int layout, previous, lastTick, lastBusy;

    private BootCooldownHud() {}

    static void draw(GuiGraphics g, BootMotion boots) {
        int dash = boots.dashLevel();
        boolean jump = boots.hasDoubleJump();
        int count = dash + (jump ? 1 : 0);
        if (count == 0) {
            owner = null;
            return;
        }

        var b = boots.cooldowns();
        int ready = b.available(dash);
        int mask = (1 << ready) - 1;
        if (jump && b.jumpRemaining() == 0) mask |= 1 << dash;
        int now = Minecraft.getInstance().player.tickCount;
        int equipped = dash | (jump ? 4 : 0);
        if (boots != owner || equipped != layout || now < lastTick || now - lastTick > 8) {
            owner = boots;
            layout = equipped;
            previous = mask;
            lastBusy = now - 10;
            java.util.Arrays.fill(restored, lastBusy);
        }
        lastTick = now;
        int gained = mask & ~previous;
        previous = mask;
        if (mask != (1 << count) - 1) lastBusy = now;
        int age = now - lastBusy;
        if (age >= 9) return;
        float opacity = Math.min(1f, (9 - age) / 5f);

        int height = Math.max(2, Math.round(g.guiHeight() * .0085f));
        int skew = height - 1;
        int gap = Math.max(2, Math.round(g.guiHeight() * .0075f));
        int width = Math.round(g.guiHeight() * .049f);
        int shortWidth = Math.round(width * .8f);
        int jumpOffset = jump && dash > 0 ? Math.max(1, Math.round(gap * .6f)) : 0;
        int span = dash * width + (jump ? shortWidth : 0) + (count - 1) * gap + skew + jumpOffset;
        int x = (g.guiWidth() - span) / 2;
        int y = Math.round(g.guiHeight() * .595f) - height / 2;
        for (int i = 0; i < count; i++) {
            int bit = 1 << i;
            if ((gained & bit) != 0) restored[i] = now;
            boolean full = (mask & bit) != 0;
            float fill = full ? 1f : 0f;
            if (!full && i == dash && !b.jumpPending()) {
                fill = 1f - (float)b.jumpRemaining() / BootMomentum.DOUBLE_RECOVERY;
            } else if (!full && i == ready && i < dash && !b.waitingForLanding()) {
                fill = 1f - (float)b.remaining() / Math.max(1, b.dashDuration());
            }
            if (i == dash) x += jumpOffset;
            int w = i == dash ? shortWidth : width;
            int color = full && now - restored[i] < 3 ? FLASH : BLUE;
            slot(g, x, y, w, height, fill, fade(color, opacity), fade(EMPTY, opacity));
            x += w + gap;
        }
    }

    private static int fade(int color, float opacity) {
        return (color & 0xFFFFFF) | (Math.round((color >>> 24) * opacity) << 24);
    }

    private static void slot(GuiGraphics g, int x, int y, int w, int h, float fill, int blue, int empty) {
        // Disjoint runs keep the background visible through both colors.
        int pixels = fill >= 1 ? w : Math.min(w - 1, Math.round(fill * w));
        for (int row = 0; row < h; row++) {
            int left = x + h - 1 - row;
            int top = y + row;
            if (pixels > 0) g.fill(left, top, left + pixels, top + 1, blue);
            if (pixels < w) g.fill(left + pixels, top, left + w, top + 1, empty);
        }
    }
}
