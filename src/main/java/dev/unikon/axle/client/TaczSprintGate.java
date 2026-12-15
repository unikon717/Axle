package dev.unikon.axle.client;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/** Optional access to TACZ without a required runtime or build dependency. */
public final class TaczSprintGate {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean resolved;
    private static Api api;

    private TaczSprintGate() {}

    public static boolean shouldPause(LocalPlayer player) {
        var mods = ModList.get();
        if (!mods.isLoaded("tacz") || mods.isLoaded("always_sprint_tacz_compat")) return false;
        if (!resolved) {
            resolved = true;
            try {
                api = Api.load();
            } catch (ReflectiveOperationException | LinkageError e) {
                LOGGER.warn("TACZ sprint compatibility API unavailable", e);
            }
        }
        if (api == null || !api.gun().isInstance(player.getMainHandItem().getItem())) return false;
        try {
            return api.shouldPause(player);
        } catch (ReflectiveOperationException | LinkageError e) {
            api = null;
            LOGGER.warn("TACZ sprint compatibility disabled after an API error", e);
            return false;
        }
    }

    private record Api(Class<?> gun, Method clientOperator, Method aiming, Method charging, Method shootCooldown,
                       Method dataHolder, Field shotRecorded, Field shootKey, Field stopSprint) {
        static Api load() throws ReflectiveOperationException {
            Class<?> client = Class.forName("com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator");
            Method holder = client.getMethod("getDataHolder");
            return new Api(Class.forName("com.tacz.guns.api.item.IGun"),
                    client.getMethod("fromLocalPlayer", LocalPlayer.class), client.getMethod("isAim"),
                    client.getMethod("isCharging"), client.getMethod("getClientShootCoolDown"),
                    holder, holder.getReturnType().getField("isShootRecorded"),
                    Class.forName("com.tacz.guns.client.input.ShootKey").getField("SHOOT_KEY"),
                    Class.forName("com.tacz.guns.client.gameplay.LocalPlayerSprint").getField("stopSprint"));
        }

        boolean shouldPause(LocalPlayer player) throws ReflectiveOperationException {
            Object operator = clientOperator.invoke(null, player);
            if ((boolean) aiming.invoke(operator) || (boolean) charging.invoke(operator)
                    || stopSprint.getBoolean(null) || shootKey.get(null) instanceof KeyMapping key && key.isDown()) {
                return true;
            }
            Object holder = dataHolder.invoke(operator);
            return holder != null && shotRecorded.getBoolean(holder) && (long) shootCooldown.invoke(operator) > 0L;
        }
    }
}
