package dev.unikon.axle.compat;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

/** Read-only compensation for Axle's own movement calculations. */
public final class TaczReloadSpeed {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation EXTRA_SPEED = ResourceLocation.fromNamespaceAndPath("tacz", "extra_speed_modifier");

    private TaczReloadSpeed() {}

    public static double scale(Player player) {
        if (!TaczReloadState.active(player)) return 1.0;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        var modifier = speed == null ? null : speed.getModifier(EXTRA_SPEED);
        var api = Access.api;
        if (api == null || modifier == null || modifier.operation() != AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
                || modifier.amount() <= -1.0) return 1.0;
        try {
            Object cache = api.cache().invoke(player);
            if (cache == null) return 1.0;
            Object movement = api.property().invoke(cache, api.propertyId());
            if (!api.base().getDeclaringClass().isInstance(movement)
                    || modifier.amount() != (float) api.reload().invoke(movement)) return 1.0;
            Method target = (boolean) api.aiming().invoke(player) ? api.aim() : api.base();
            double scale = (1.0 + (float) target.invoke(movement)) / (1.0 + modifier.amount());
            return Double.isFinite(scale) && scale >= 0.0 ? scale : 1.0;
        } catch (ReflectiveOperationException | LinkageError e) {
            Access.api = null;
            LOGGER.warn("TACZ reload speed compensation unavailable", e);
            return 1.0;
        }
    }

    private record Api(Method cache, Method property, String propertyId, Method aiming,
                       Method base, Method aim, Method reload) {}

    private static final class Access {
        private static volatile Api api = load();

        private static Api load() {
            try {
                Class<?> operator = Class.forName("com.tacz.guns.api.entity.IGunOperator");
                Class<?> extra = Class.forName("com.tacz.guns.resource.modifier.custom.ExtraMovementModifier");
                Class<?> speed = Class.forName("com.tacz.guns.resource.pojo.data.gun.MoveSpeed");
                Method cache = operator.getMethod("getCacheProperty");
                return new Api(cache, cache.getReturnType().getMethod("getCache", String.class),
                        (String) extra.getField("ID").get(null), operator.getMethod("getSynIsAiming"),
                        speed.getMethod("getBaseMultiplier"), speed.getMethod("getAimMultiplier"),
                        speed.getMethod("getReloadMultiplier"));
            } catch (ReflectiveOperationException | LinkageError e) {
                LOGGER.warn("TACZ reload speed API unavailable", e);
                return null;
            }
        }
    }
}
