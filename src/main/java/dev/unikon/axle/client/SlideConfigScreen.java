package dev.unikon.axle.client;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.config.VisualConfig;
import dev.unikon.axle.physics.SlideCurvePreview;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.Consumer;

public final class SlideConfigScreen extends Screen {
    private static final int RED = 0xFFFF6660;
    private static final int BLUE = 0xFF6FB7FF;
    private static final int TEXT = 0xFFE1E7F1;
    private static final int SUBTLE = 0xFF9AA9BD;

    private final Screen previous;
    private boolean enabled;
    private boolean wallTraversal;
    private boolean stepUp;
    private boolean autoSprint, omniSprint, tilt, boost, advanced, advancedMovement;
    private double fov;
    private double sprintSpeed;
    private double peakMultiplier;
    private double climbSpeed;
    private double mantleBoostSpeed;
    private record Drag(double entry, double peak, double brake) {
        static Drag preset(int percent) {
            return new Drag(SlideConfig.ENTRY_FRICTION.getDefault() * percent / 100,
                    SlideConfig.PEAK_FRICTION.getDefault() * percent / 100,
                    SlideConfig.BRAKE_FRICTION.getDefault() * percent / 100);
        }

        boolean matches(Drag other) {
            return Math.abs(entry - other.entry) < 1e-9 && Math.abs(peak - other.peak) < 1e-9
                    && Math.abs(brake - other.brake) < 1e-9;
        }
    }
    private static final Integer[] DRAG_LEVELS = {50, 75, 100, 125, 150};
    private final Drag originalDrag;
    private Drag drag;
    private CycleButton<Boolean> stepButton, wallButton, boostButton;
    private int mantleTicks;
    private int dashSeconds, dashSpeed;
    private int left;
    private int contentWidth;
    private int chartHeight;
    private double[] cachedCurveSamples;

    public SlideConfigScreen(Screen previous) {
        super(Component.translatable("gui.axle.title"));
        this.previous = previous;
        enabled = SlideConfig.SPEC.isLoaded() ? SlideConfig.ENABLED.get() : SlideConfig.ENABLED.getDefault();
        wallTraversal = SlideConfig.SPEC.isLoaded() ? SlideConfig.WALL_ENABLED.get() : SlideConfig.WALL_ENABLED.getDefault();
        stepUp = SlideConfig.SPEC.isLoaded() ? SlideConfig.STEP_UP.get() : SlideConfig.STEP_UP.getDefault();
        autoSprint = VisualConfig.AUTO_SPRINT.get();
        advancedMovement = VisualConfig.ADVANCED_MOVEMENT.get();
        omniSprint = VisualConfig.omniSprintEnabled();
        tilt = VisualConfig.CAMERA_TILT.get();
        boost = SlideConfig.boostEnabled();
        fov = VisualConfig.SPEC.isLoaded() ? VisualConfig.SLIDE_FOV_EXTRA.get() : VisualConfig.SLIDE_FOV_EXTRA.getDefault();
        sprintSpeed = SlideConfig.value(SlideConfig.SPRINT_SPEED);
        peakMultiplier = SlideConfig.value(SlideConfig.PEAK_SPEED_MULTIPLIER);
        climbSpeed = SlideConfig.value(SlideConfig.CLIMB_UP_SPEED);
        mantleBoostSpeed = SlideConfig.value(SlideConfig.MANTLE_BOOST_SPEED);
        drag = originalDrag = new Drag(SlideConfig.value(SlideConfig.ENTRY_FRICTION),
                SlideConfig.value(SlideConfig.PEAK_FRICTION), SlideConfig.value(SlideConfig.BRAKE_FRICTION));
        mantleTicks = SlideConfig.mantleTicks();
        dashSeconds = SlideConfig.SPEC.isLoaded() ? SlideConfig.DASH_SECONDS.get() : SlideConfig.DASH_SECONDS.getDefault();
        dashSpeed = SlideConfig.SPEC.isLoaded() ? SlideConfig.DASH_SPEED.get() : SlideConfig.DASH_SPEED.getDefault();
    }

    @Override
    protected void init() {
        contentWidth = Math.min(width - 20, 540);
        left = (width - contentWidth) / 2;
        chartHeight = advanced && height >= 292 ? Math.min(125, height - 229) : 0;
        int controlWidth = Math.min(contentWidth / 2 - 4, 200);
        int start = width / 2 - controlWidth - 2;
        int right = start + controlWidth + 4;
        boolean local = minecraft.isLocalServer() && SlideConfig.SPEC.isLoaded();
        boolean visual = VisualConfig.SPEC.isLoaded();
        tab(start,controlWidth,false,"switches");
        tab(right,controlWidth,true,"tuning");
        if (!advanced) {
            toggle(start,64,controlWidth,"autoSprint",autoSprint,visual && !net.neoforged.fml.ModList.get().isLoaded("always_sprint"),v->autoSprint=v);
            var omniButton=toggle(right,64,controlWidth,"omniSprint",omniSprint,visual && VisualConfig.controlsOmniSprint(),v->omniSprint=v);
            toggle(start,87,controlWidth,"cameraTilt",tilt,visual,v->tilt=v);
            toggle(start,128,controlWidth,"enabled",enabled,local,v->{ enabled=v; updateRules(local); });
            stepButton=toggle(right,128,controlWidth,"stepUp",stepUp,local,v->stepUp=v);
            wallButton=toggle(start,151,controlWidth,"wallTraversal",wallTraversal,local,
                    v->{ wallTraversal=v; updateRules(local); });
            boostButton=toggle(right,151,controlWidth,"mantleBoost",boost,local,v->boost=v);
            updateRules(local);
            toggle(right,87,controlWidth,"advancedMovement",advancedMovement,visual,v->{
                advancedMovement = v;
                // Change the draft once. Manual overrides and cancelled edits must survive.
                if (v && omniButton.active && omniSprint) {
                    omniSprint = false;
                    omniButton.setValue(false);
                }
            });
        } else {
            tuning(start,right,controlWidth,local && enabled);
            addFov(start,chartHeight+164,controlWidth,visual);
        }
        var save = Button.builder(Component.translatable("gui.axle.save"), button -> {
            if (local) {
                SlideConfig.ENABLED.set(enabled);
                SlideConfig.WALL_ENABLED.set(wallTraversal);
                SlideConfig.STEP_UP.set(stepUp);
                SlideConfig.MANTLE_BOOST.set(boost);
                SlideConfig.SPRINT_SPEED.set(sprintSpeed);
                SlideConfig.PEAK_SPEED_MULTIPLIER.set(peakMultiplier);
                SlideConfig.CLIMB_UP_SPEED.set(climbSpeed);
                SlideConfig.MANTLE_BOOST_SPEED.set(mantleBoostSpeed);
                if (!drag.equals(originalDrag)) {
                    SlideConfig.ENTRY_FRICTION.set(drag.entry());
                    SlideConfig.PEAK_FRICTION.set(drag.peak());
                    SlideConfig.BRAKE_FRICTION.set(drag.brake());
                }
                SlideConfig.MANTLE_TICKS.set(mantleTicks);
                SlideConfig.DASH_SECONDS.set(dashSeconds);
                SlideConfig.DASH_SPEED.set(dashSpeed);
                SlideConfig.SPEC.save();
            }
            if (visual) {
                VisualConfig.AUTO_SPRINT.set(autoSprint);
                if (VisualConfig.controlsOmniSprint()) VisualConfig.OMNI_SPRINT.set(omniSprint);
                VisualConfig.ADVANCED_MOVEMENT.set(advancedMovement);
                VisualConfig.CAMERA_TILT.set(tilt);
                VisualConfig.SLIDE_FOV_EXTRA.set(fov);
                VisualConfig.SPEC.save();
            }
            onClose();
        }).bounds(start, height - 25, controlWidth, 20).build();
        save.active = local || visual;
        addRenderableWidget(save);
        addRenderableWidget(Button.builder(Component.translatable("gui.axle.cancel"), button -> onClose())
                .bounds(right, height - 25, controlWidth, 20).build());
    }

    private void tab(int x,int w,boolean detailed,String name) {
        var tab=Button.builder(Component.translatable("gui.axle.tab."+name),b->{
            advanced=detailed;
            rebuildWidgets();
        }).bounds(x,25,w,20).build();
        tab.active=advanced!=detailed;
        addRenderableWidget(tab);
    }

    private void updateRules(boolean local) {
        stepButton.active = wallButton.active = local && enabled;
        boostButton.active = local && enabled && wallTraversal;
    }

    private CycleButton<Boolean> toggle(int x,int y,int w,String key,boolean value,boolean usable,Consumer<Boolean> set) {
        var button=CycleButton.onOffBuilder(value).create(x,y,w,20,
                Component.translatable("gui.axle.setting."+key),(b,v)->set.accept(v));
        button.active=usable;
        button.setTooltip(Tooltip.create(Component.translatable("gui.axle.help."+key)));
        return addRenderableWidget(button);
    }

    private static int dragLevel(Drag drag) {
        for (int level : DRAG_LEVELS) if (drag.matches(Drag.preset(level))) return level;
        return 0;
    }

    private void addDrag(int x, int y, int width, boolean editable) {
        var levels = new java.util.ArrayList<>(java.util.List.of(DRAG_LEVELS));
        if (dragLevel(originalDrag) == 0) levels.add(0);
        var button = CycleButton.<Integer>builder(level -> level == 0
                ? Component.translatable("gui.axle.custom") : Component.literal(level + "%"))
                .withValues(levels).withInitialValue(dragLevel(drag))
                .create(x, y, width, 20, Component.translatable("gui.axle.setting.drag"), (b,level) -> {
                    drag = level == dragLevel(originalDrag) ? originalDrag : Drag.preset(level);
                    cachedCurveSamples = null;
                });
        button.setTooltip(Tooltip.create(Component.translatable("gui.axle.help.drag")));
        button.active = editable;
        addRenderableWidget(button);
    }

    private void tuning(int start,int right,int controlWidth,boolean local) {
        int y=chartHeight+72;
        addSetting(start, y, controlWidth, "sprintSpeed", sprintSpeed, 4, 10, "speed", local,
                value -> sprintSpeed = value);
        addSetting(start, y + 23, controlWidth, "peakSpeedMultiplier", peakMultiplier, 1, 2.5, "multiplier", local,
                value -> peakMultiplier = value);
        addDrag(start, y + 46, controlWidth, local);
        addSetting(right, y, controlWidth, "climbUpSpeed", climbSpeed, 1, 5, "speed", local && wallTraversal,
                value -> climbSpeed = value);
        addSetting(right, y + 23, controlWidth, "mantleTicks", mantleTicks, 3, 16, "seconds", local && wallTraversal,
                value -> mantleTicks = (int) value);
        addSetting(right, y + 46, controlWidth, "mantleBoostSpeed", mantleBoostSpeed, 4, 15, "speed",
                local && wallTraversal && boost, value -> mantleBoostSpeed = value);
        addSetting(start, y + 69, controlWidth, "dashCooldown", dashSeconds, 5, 15, "seconds", local,
                value -> dashSeconds = (int)value);
        addSetting(right, y + 69, controlWidth, "dashSpeed", dashSpeed, 450, 607, "hu", local,
                value -> dashSpeed = (int)value);
    }

    private void addFov(int x,int y,int width,boolean visual) {
        var fovSlider = new AbstractSliderButton(x, y, width, 20,
                fovLabel(), fov / VisualConfig.MAX_SLIDE_FOV_EXTRA) {
            @Override protected void updateMessage() { setMessage(fovLabel()); }
            @Override protected void applyValue() { fov = Math.round(value * VisualConfig.MAX_SLIDE_FOV_EXTRA * 100) / 100.0; }
        };
        fovSlider.active = visual;
        fovSlider.setTooltip(Tooltip.create(Component.translatable("gui.axle.help.slideFovExtra")));
        addRenderableWidget(fovSlider);
    }

    private void addSetting(int x, int y, int width, String key, double initial, double min,
                            double max, String unit, boolean editable, DoubleConsumer saveValue) {
        boolean integer = key.equals("mantleTicks") || key.startsWith("dash");
        var slider = new AbstractSliderButton(x, y, width, 20,
                movementLabel(key, initial, unit), (initial - min) / (max - min)) {
            private double setting = initial;

            @Override protected void updateMessage() {
                setMessage(movementLabel(key, setting, unit));
            }

            @Override protected void applyValue() {
                double scaled = min + value * (max - min);
                setting = integer ? Math.round(scaled) : Math.round(scaled * 100) / 100.0;
                saveValue.accept(setting);
                cachedCurveSamples = null;
            }
        };
        slider.active = editable;
        slider.setTooltip(Tooltip.create(Component.translatable("gui.axle.help." + key)));
        addRenderableWidget(slider);
    }

    private static Component movementLabel(String key, double value, String unit) {
        double display = key.equals("mantleTicks") ? value / 20.0 : value;
        return Component.translatable("gui.axle.setting." + key)
                .append(String.format(Locale.ROOT, key.startsWith("dash") ? " %.0f" : " %.2f", display))
                .append(Component.translatable("gui.axle.unit." + unit));
    }

    private Component fovLabel() {
        return Component.translatable("gui.axle.setting.slideFovExtra")
                .append(" " + Math.round(fov * 100) + "%");
    }

    @Override
    public void onClose() {
        minecraft.setScreen(previous);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, TEXT);
        if (chartHeight > 0) drawPreview(graphics);
        if (!advanced) {
            graphics.drawCenteredString(font,Component.translatable("gui.axle.personal"),width/2,51,BLUE);
            graphics.drawCenteredString(font,Component.translatable("gui.axle.world"),width/2,114,BLUE);
            if (advancedMovement) {
                String hint = !VisualConfig.controlsOmniSprint() ? "external" : omniSprint ? "on" : "off";
                graphics.drawCenteredString(font,Component.translatable("gui.axle.rs.warning"),width/2,178,0xFFFFCB70);
                graphics.drawCenteredString(font,Component.translatable("gui.axle.rs." + hint),width/2,190,TEXT);
            }
        } else {
            int offset = Math.min(contentWidth / 2 - 4, 200) / 2 + 2;
            graphics.drawCenteredString(font,Component.translatable("gui.axle.ground"),width/2-offset,chartHeight+58,BLUE);
            graphics.drawCenteredString(font,Component.translatable("gui.axle.walls"),width/2+offset,chartHeight+58,BLUE);
        }
        if (!minecraft.isLocalServer()) graphics.drawCenteredString(font,Component.translatable("gui.axle.locked"),width/2,height-38,SUBTLE);
    }

    private void drawPreview(GuiGraphics graphics) {
        int x = left + 9;
        int y = 51;
        int w = contentWidth - 18;
        int h = chartHeight;
        graphics.fill(x, y, x + w, y + h, 0xDD101925);
        graphics.renderOutline(x, y, w, h, 0xFF344960);

        double sprint = sprintSpeed;
        double multiplier = peakMultiplier;
        double window = dev.unikon.axle.physics.SlidePhysics.SLIDE_UNLOCK;
        var params = new SlideCurvePreview.Parameters(sprint, multiplier, drag.entry(),
                drag.peak(), drag.brake(), SlideConfig.END_SPEED);
        double total = params.totalDuration();
        double maxSpeed = Math.max(0.1, params.peak() * 1.1);
        int leftAxis = x + 15;
        int rightAxis = x + w - 12;
        int topAxis = y + 30;
        int bottomAxis = y + h - 13;
        graphics.hLine(leftAxis, rightAxis, bottomAxis, 0xFF536477);
        graphics.vLine(leftAxis, topAxis, bottomAxis, 0xFF536477);
        int count = Math.max(100, Math.min(500, rightAxis - leftAxis));
        if (cachedCurveSamples == null
                || cachedCurveSamples.length != count + 1) {
            cachedCurveSamples = SlideCurvePreview.sampleCurve(params, count);
        }
        double[] speeds = cachedCurveSamples;
        int prevX = leftAxis;
        int prevY = bottomAxis - (int) Math.round(speeds[0] / maxSpeed * (bottomAxis - topAxis));
        for (int n = 1; n <= count; n++) {
            double t = total * n / count;
            double speed = speeds[n];
            int nextX = leftAxis + (rightAxis - leftAxis) * n / count;
            int nextY = bottomAxis - (int) Math.round(speed / maxSpeed * (bottomAxis - topAxis));
            int color = SlideCurvePreview.ready(t, speed, params) ? BLUE : RED;
            line(graphics, prevX, prevY, nextX, nextY, color);
            prevX = nextX;
            prevY = nextY;
        }
        graphics.drawString(font, Component.translatable("gui.axle.curve",
                String.format(Locale.ROOT,"%.2f",params.peak()), String.format(Locale.ROOT,"%.2f",window)),
                x + 13, y + 8, TEXT);
        graphics.drawString(font, Component.translatable("gui.axle.legend.red"), x + 13, y + 19, RED);
        graphics.drawString(font, Component.translatable("gui.axle.legend.blue"), x + Math.max(135, w / 3), y + 19, BLUE);
        graphics.drawString(font, String.format(Locale.ROOT, "%.2f s", total), x + w - 52, bottomAxis + 2, SUBTLE);
    }

    private static void line(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= steps; i++) {
            int x = x1 + (x2 - x1) * i / Math.max(1, steps);
            int y = y1 + (y2 - y1) * i / Math.max(1, steps);
            graphics.fill(x, y, x + 2, y + 2, color);
        }
    }

}
