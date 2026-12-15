package dev.unikon.axle.client;

import dev.unikon.axle.compat.TaczReloadState;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.slf4j.LoggerFactory;

/** Blend out only Axle's additive camera transforms under a custom view. */
public final class FirstPersonEffects {
    private FirstPersonEffects() {}
    private static boolean resolved;
    private static MethodHandle progress;

    private static MethodHandle resolve() throws ReflectiveOperationException {
        Class<?> type = Class.forName("com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator");
        var lookup = MethodHandles.publicLookup();
        var from = lookup.unreflect(type.getMethod("fromLocalPlayer",LocalPlayer.class));
        var read = lookup.unreflect(type.getMethod("getClientAimingProgress",float.class));
        return MethodHandles.filterArguments(read,0,from)
                .asType(MethodType.methodType(float.class,LocalPlayer.class,float.class));
    }

    public static float weight(float zoom) {
        return Float.isFinite(zoom) ? 1-TraversalRig.ease(zoom/.72F) : 0;
    }

    public static float weight(Player p, float partial) {
        if (!(p instanceof LocalPlayer local)) return 1;
        if (local.isScoping()) return 0;
        if (!TaczReloadState.holdsGun(local)) return 1;
        try {
            if (!resolved) {
                resolved = true;
                progress = resolve();
            }
            if (progress == null) return 0;
            return weight((float)progress.invokeExact(local,partial));
        } catch (Throwable e) {
            if (e instanceof Error error && !(e instanceof LinkageError)) throw error;
            progress = null;
            LoggerFactory.getLogger(FirstPersonEffects.class).warn("External camera progress unavailable, leaving its view unchanged",e);
            return 0;
        }
    }
}
