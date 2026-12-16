package dev.unikon.axle.client;

import com.sun.management.HotSpotDiagnosticMXBean;
import java.lang.management.ManagementFactory;

/** Windows HotSpot fallback for launchers missing the 26.3+ stack shadow setting. */
public final class ShaderWorkerStack {
    private ShaderWorkerStack() {}

    private static final boolean NEEDED = needsPreparation();
    private static final ThreadLocal<Boolean> READY = new ThreadLocal<>();

    private static boolean needsPreparation() {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return false;
        try {
            var vm = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
            return vm != null && Integer.parseInt(vm.getVMOption("StackShadowPages").getValue()) < 32;
        } catch (IllegalArgumentException | SecurityException | LinkageError unavailable) {
            return false;
        }
    }

    public static void prepare() {
        if (!NEEDED || READY.get() != null || Thread.currentThread().isVirtual()) return;
        // Windows commits stack pages on demand. Grow through ordinary Java frames
        // once per compiler worker, then unwind fully before shaderc enters native
        // code and calls back into Java. Frame sizes depend on the VM and JIT.
        try {
            // Reloads can run after JIT compilation, when frames are smaller.
            grow(2400, 1, 2, 3, 4, 5, 6, 7, 8);
        } catch (StackOverflowError smallStack) {
            // A custom small stack may hit the Java limit before our bound.
        }
        READY.set(Boolean.TRUE);
    }

    private static long grow(int remaining, long a, long b, long c, long d,
                             long e, long f, long g, long h) {
        if (remaining == 0) return a;
        return a + grow(remaining - 1, b, c, d, e, f, g, h, a + h);
    }
}
