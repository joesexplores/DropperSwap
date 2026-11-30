package dev.droppersswap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Saves the selected slots for each dropper in Minecraft's config folder. */
public final class DropperSwapConfig {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOGGER = LoggerFactory.getLogger("droppersswap");
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("droppersswap.json");
    private static DropperSwapConfig current = new DropperSwapConfig();
    public boolean[] slotsA = defaults();
    public boolean[] slotsB = defaults();
    public boolean showStatusMessages = true;

    /** Creates default settings before an existing saved file is loaded. */
    private DropperSwapConfig() {
    }

    /** Selects the first eight slots and leaves the bottom-right slot alone by default. */
    private static boolean[] defaults() {
        return new boolean[] {true, true, true, true, true, true, true, true, false};
    }

    /** Returns the settings currently used by the client. */
    public static DropperSwapConfig get() {
        return current;
    }

    /** Loads saved choices, keeping safe defaults if the file is missing or invalid. */
    public static void load() {
        if (!Files.exists(FILE)) {
            save(current.slotsA, current.slotsB, current.showStatusMessages);
            return;
        }
        try {
            DropperSwapConfig loaded = JSON.fromJson(Files.readString(FILE), DropperSwapConfig.class);
            if (loaded == null || loaded.slotsA == null || loaded.slotsA.length != 9
                    || loaded.slotsB == null || loaded.slotsB.length != 9) {
                throw new IllegalArgumentException("Expected two lists of nine booleans");
            }
            current = loaded;
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not read droppersswap.json; using defaults and preserving the original file", exception);
        }
    }

    /** Writes both selections safely, updating active settings only when saving succeeds. */
    public static boolean save(boolean[] a, boolean[] b, boolean showStatusMessages) {
        if (a.length != 9 || b.length != 9) {
            return false;
        }
        DropperSwapConfig updated = new DropperSwapConfig();
        updated.slotsA = a.clone();
        updated.slotsB = b.clone();
        updated.showStatusMessages = showStatusMessages;
        try {
            Files.createDirectories(FILE.getParent());
            Path temporary = Files.createTempFile(FILE.getParent(), "droppersswap-", ".tmp");
            try {
                Files.writeString(temporary, JSON.toJson(updated) + System.lineSeparator());
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            current = updated;
            return true;
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not save droppersswap.json", exception);
            return false;
        }
    }
}
