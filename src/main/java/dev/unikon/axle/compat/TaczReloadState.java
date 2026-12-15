package dev.unikon.axle.compat;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/** Read TACZ's synchronized reload state on either side of a connection. */
public final class TaczReloadState {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean resolved;
    private static volatile Api api;

    private record Api(Class<?> gun, Method state, Method type, Method reloading) {}

    private TaczReloadState() {}

    public static boolean holdsGun(Player player) {
        if (!ModList.get().isLoaded("tacz")) return false;
        Api access = resolve();
        return access != null && (access.gun().isInstance(player.getMainHandItem().getItem())
                || access.gun().isInstance(player.getOffhandItem().getItem()));
    }

    public static boolean active(Player player) {
        if (!ModList.get().isLoaded("tacz")) return false;
        Api access = resolve();
        if (access == null || !access.gun().isInstance(player.getMainHandItem().getItem())) return false;
        try {
            Object state = access.state().invoke(player);
            return state != null && (boolean) access.reloading().invoke(access.type().invoke(state));
        } catch (ReflectiveOperationException | LinkageError e) {
            if (api != null) LOGGER.warn("Could not read TACZ reload state", e);
            api = null;
            return false;
        }
    }

    private static synchronized Api resolve() {
        if (resolved) return api;
        resolved = true;
        try {
            Method state = Class.forName("com.tacz.guns.api.entity.IGunOperator").getMethod("getSynReloadState");
            Method type = state.getReturnType().getMethod("getStateType");
            api = new Api(Class.forName("com.tacz.guns.api.item.IGun"), state, type,
                    type.getReturnType().getMethod("isReloading"));
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.warn("TACZ reload compatibility API unavailable", e);
        }
        return api;
    }
}
