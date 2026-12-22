package de.latesmp.laterevenge;

import de.latesmp.laterevenge.command.RevengeCommand;
import de.latesmp.laterevenge.config.Settings;
import de.latesmp.laterevenge.data.DataStore;
import de.latesmp.laterevenge.gui.RevengeGui;
import de.latesmp.laterevenge.listener.CompassListener;
import de.latesmp.laterevenge.listener.PlayerListener;
import de.latesmp.laterevenge.revenge.RevengeService;
import de.latesmp.laterevenge.revenge.RewardService;
import de.latesmp.laterevenge.tracking.CompassItems;
import de.latesmp.laterevenge.tracking.TrackingManager;
import java.io.File;
import java.io.IOException;
import java.util.Objects;
import java.util.logging.Level;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class LateRevengePlugin extends JavaPlugin {
    private Settings settings;
    private DataStore store;
    private TrackingManager tracking;
    private RevengeGui gui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!loadSettings()) {
            getLogger().severe("config.yml ist fehlerhaft, es werden die Standardwerte verwendet.");
            // Eingebaute Standardwerte aus der JAR verwenden
            settings = new Settings(YamlConfiguration.loadConfiguration(
                    Objects.requireNonNull(getTextResource("config.yml"))), getLogger());
        }
        store = new DataStore(this);
        store.load();

        CompassItems compass = new CompassItems(this);
        tracking = new TrackingManager(this, store, compass);
        RewardService rewards = new RewardService(this, store);
        RevengeService revenge = new RevengeService(this, store, tracking, rewards);
        gui = new RevengeGui(this, store, tracking);

        getServer().getPluginManager().registerEvents(gui, this);
        getServer().getPluginManager().registerEvents(new CompassListener(this, compass), this);
        getServer().getPluginManager().registerEvents(
                new PlayerListener(this, revenge, tracking, rewards, compass, store), this);

        PluginCommand command = Objects.requireNonNull(getCommand("revenge"), "Befehl fehlt in plugin.yml");
        RevengeCommand executor = new RevengeCommand(this, store, tracking, gui);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        // Falls Spieler bereits online sind (z. B. Plugin-Manager)
        for (Player player : getServer().getOnlinePlayers()) {
            tracking.resume(player);
        }
    }

    @Override
    public void onDisable() {
        if (gui != null) {
            gui.closeAll();
        }
        if (tracking != null) {
            tracking.shutdown();
        }
        if (store != null) {
            store.close();
        }
    }

    /** Lädt config.yml. Bei Fehlern bleiben die bisherigen Einstellungen aktiv. */
    private boolean loadSettings() {
        try {
            new YamlConfiguration().load(new File(getDataFolder(), "config.yml"));
            reloadConfig();
            settings = new Settings(getConfig(), getLogger());
            return true;
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "config.yml konnte nicht geladen werden", e);
            return false;
        }
    }

    public boolean reload() {
        saveDefaultConfig();
        if (!loadSettings()) {
            return false;
        }
        gui.closeAll();
        tracking.reload();
        return true;
    }

    public Settings settings() {
        return settings;
    }
}
