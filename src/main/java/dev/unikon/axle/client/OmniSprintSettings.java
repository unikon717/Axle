package dev.unikon.axle.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/** Preserves the user's Omni sprint toggle. All directions use the normal sprint speed. */
public final class OmniSprintSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("omni.properties");
    private static boolean currentEnabled = true;
    private static long nextCheck;
    private static long modified = Long.MIN_VALUE;

    private OmniSprintSettings() {}

    public static boolean integrated() {
        return !ModList.get().isLoaded("omni");
    }

    public static boolean enabled() {
        if (!integrated()) return false;
        refresh();
        return currentEnabled;
    }

    public static boolean reload() {
        try {
            currentEnabled = readEnabled();
            modified = stamp();
            return true;
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.warn("Could not read Omni sprint settings", e);
            return false;
        }
    }

    public static boolean setEnabled(boolean enabled) {
        try {
            Properties values = read();
            values.setProperty("enabled", Boolean.toString(enabled));
            Files.createDirectories(FILE.getParent());
            try (var output = Files.newOutputStream(FILE)) {
                values.store(output, "Omni sprint settings used by Axle");
            }
            return reload();
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.warn("Could not save Omni sprint settings", e);
            return false;
        }
    }

    private static void refresh() {
        long now = System.nanoTime();
        if (nextCheck != 0 && now - nextCheck < 0) return;
        nextCheck = now + 1_000_000_000L;
        try {
            long stamp = stamp();
            if (stamp != modified) {
                modified = stamp;
                currentEnabled = readEnabled();
            }
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.warn("Could not refresh Omni sprint settings", e);
        }
    }

    private static long stamp() throws IOException {
        return Files.exists(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : -1;
    }

    private static Properties read() throws IOException {
        Properties values = new Properties();
        if (Files.exists(FILE)) {
            try (var input = Files.newInputStream(FILE)) {
                values.load(input);
            }
        }
        return values;
    }

    private static boolean readEnabled() throws IOException {
        String enabled = read().getProperty("enabled", "true").trim().toLowerCase(Locale.ROOT);
        return !enabled.equals("false") && !enabled.equals("no") && !enabled.equals("off");
    }
}
