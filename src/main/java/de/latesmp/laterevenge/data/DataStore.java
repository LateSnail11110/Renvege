package de.latesmp.laterevenge.data;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/**
 * Persistenz in data.yml. Der Zustand wird nur auf dem Main-Thread verändert und serialisiert,
 * das Schreiben erledigt ein einzelner Hintergrund-Thread (Reihenfolge bleibt erhalten).
 */
public final class DataStore {
    private final Plugin plugin;
    private final Path file;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> new Thread(r, "LateRevenge-IO"));
    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final Map<String, Long> pairRewards = new HashMap<>();
    private boolean saveQueued;

    public DataStore(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml").toPath();
    }

    public PlayerData get(UUID id) {
        return players.computeIfAbsent(id, key -> new PlayerData());
    }

    private static String pairKey(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + "_" + b : b + "_" + a;
    }

    public long lastPairReward(UUID a, UUID b) {
        return pairRewards.getOrDefault(pairKey(a, b), 0L);
    }

    public void setPairReward(UUID a, UUID b, long time) {
        pairRewards.put(pairKey(a, b), time);
    }

    public void load() {
        if (!Files.exists(file)) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException e) {
            Path backup = file.resolveSibling("data.broken-" + System.currentTimeMillis() + ".yml");
            try {
                Files.move(file, backup);
            } catch (IOException moveError) {
                e.addSuppressed(moveError);
                // Niemals eine nicht gesicherte Datei überschreiben
                throw new IllegalStateException("data.yml ist defekt und nicht verschiebbar", e);
            }
            plugin.getLogger().log(Level.SEVERE, "data.yml war defekt und wurde gesichert als " + backup, e);
            return;
        }
        deserialize(yaml);
    }

    private void deserialize(YamlConfiguration yaml) {
        ConfigurationSection pairs = yaml.getConfigurationSection("pairs");
        if (pairs != null) {
            pairs.getKeys(false).forEach(key -> pairRewards.put(key, pairs.getLong(key)));
        }
        ConfigurationSection root = yaml.getConfigurationSection("players");
        if (root == null) {
            return;
        }
        for (String id : root.getKeys(false)) {
            try {
                ConfigurationSection section = root.getConfigurationSection(id);
                if (section == null) {
                    continue;
                }
                PlayerData data = new PlayerData();
                for (Map<?, ?> map : section.getMapList("entries")) {
                    data.entries.add(new RevengeEntry(UUID.fromString(String.valueOf(map.get("killer"))),
                            String.valueOf(map.get("name")), number(map.get("death")), number(map.get("completed"))));
                }
                data.rewardTimes.addAll(section.getLongList("reward-times"));
                data.pendingRewards.addAll(section.getStringList("pending"));
                String target = section.getString("tracking.target");
                if (target != null) {
                    data.trackingTarget = UUID.fromString(target);
                    data.trackingRemaining = section.getLong("tracking.remaining");
                }
                data.cooldownUntil = section.getLong("cooldown-until");
                players.put(UUID.fromString(id), data);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Überspringe defekten Datensatz " + id + ": " + e.getMessage());
            }
        }
    }

    private static long number(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }

    private YamlConfiguration serialize() {
        YamlConfiguration yaml = new YamlConfiguration();
        pairRewards.forEach((key, time) -> yaml.set("pairs." + key, time));
        players.forEach((id, data) -> {
            String path = "players." + id + ".";
            if (!data.entries.isEmpty()) {
                List<Map<String, Object>> list = new ArrayList<>();
                for (RevengeEntry entry : data.entries) {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("killer", entry.killer().toString());
                    map.put("name", entry.killerName());
                    map.put("death", entry.deathTime());
                    map.put("completed", entry.completedAt());
                    list.add(map);
                }
                yaml.set(path + "entries", list);
            }
            if (!data.rewardTimes.isEmpty()) {
                yaml.set(path + "reward-times", data.rewardTimes);
            }
            if (!data.pendingRewards.isEmpty()) {
                yaml.set(path + "pending", data.pendingRewards);
            }
            if (data.trackingTarget != null) {
                yaml.set(path + "tracking.target", data.trackingTarget.toString());
                yaml.set(path + "tracking.remaining", data.trackingRemaining);
            }
            if (data.cooldownUntil > System.currentTimeMillis()) {
                yaml.set(path + "cooldown-until", data.cooldownUntil);
            }
        });
        return yaml;
    }

    /** Bündelt alle Änderungen eines Ticks zu einem Schreibvorgang. */
    public void save() {
        if (saveQueued || !plugin.isEnabled()) {
            return;
        }
        saveQueued = true;
        plugin.getServer().getScheduler().runTask(plugin, this::flush);
    }

    private void flush() {
        saveQueued = false;
        String content = serialize().saveToString();
        writer.execute(() -> write(content));
    }

    private void write(String content) {
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling("data.yml.tmp");
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "data.yml konnte nicht gespeichert werden", e);
        }
    }

    public void close() {
        flush();
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                plugin.getLogger().severe("Speichern wurde nicht rechtzeitig beendet.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
