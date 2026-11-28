package dev.mclectric.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;

/**
 * Brings an older config.yml up to date. Version 2 rebalanced the generator tiers (each tier is
 * twice the one below), so an old file's {@code generators} section is replaced with the new
 * defaults. Every other setting the server owner changed is kept, and the old file is backed up.
 */
public final class ConfigMigrator {
    public static final int CURRENT = 2;

    private ConfigMigrator() { }

    /** @return true if the file was migrated */
    public static boolean migrate(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        if (!file.isFile()) return false;
        YamlConfiguration old = YamlConfiguration.loadConfiguration(file);
        int version = old.getInt("config-version", 1);
        if (version >= CURRENT) return false;

        File backup = new File(plugin.getDataFolder(), "config-v" + version + ".yml.bak");
        try {
            Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Files.delete(file.toPath());
            plugin.saveDefaultConfig();
            YamlConfiguration fresh = YamlConfiguration.loadConfiguration(file);
            for (String key : old.getKeys(true)) {
                if (old.isConfigurationSection(key) || key.equals("generators") || key.startsWith("generators.")
                        || key.equals("config-version")) {
                    continue;
                }
                fresh.set(key, old.get(key));
            }
            fresh.set("config-version", CURRENT);
            fresh.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not update config.yml - using built-in defaults", e);
            return false;
        }
        plugin.reloadConfig();
        plugin.getLogger().warning("config.yml updated to version " + CURRENT + ": generator tiers were rebalanced, "
                + "so the generators section was reset to the new defaults (your other settings were kept). "
                + "The old file is saved as " + backup.getName() + ".");
        return true;
    }
}
