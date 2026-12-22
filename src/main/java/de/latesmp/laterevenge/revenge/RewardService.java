package de.latesmp.laterevenge.revenge;

import de.latesmp.laterevenge.LateRevengePlugin;
import de.latesmp.laterevenge.config.Settings;
import de.latesmp.laterevenge.data.DataStore;
import de.latesmp.laterevenge.data.PlayerData;
import de.latesmp.laterevenge.util.Text;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class RewardService {
    private final LateRevengePlugin plugin;
    private final DataStore store;

    public RewardService(LateRevengePlugin plugin, DataStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    public void grant(Player player, PlayerData data, String targetName) {
        data.pendingRewards.add(targetName);
        if (player.isDead() || !player.isOnline()) {
            plugin.settings().send(player, "reward-pending");
        } else {
            deliverPending(player);
        }
        store.save();
    }

    public void deliverPending(Player player) {
        PlayerData data = store.get(player.getUniqueId());
        if (data.pendingRewards.isEmpty() || player.isDead()) {
            return;
        }
        List<String> targets = List.copyOf(data.pendingRewards);
        data.pendingRewards.clear();
        store.save();
        targets.forEach(target -> give(player, target));
    }

    private void give(Player player, String targetName) {
        Settings s = plugin.settings();
        Map<String, String> values = Map.of("player", player.getName(), "killer", targetName);
        for (Map<?, ?> spec : s.raw().getMapList("rewards.items")) {
            try {
                ItemStack item = createItem(spec, values);
                // Kein Platz: Rest vor die Füße legen
                player.getInventory().addItem(item).values()
                        .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest)
                                .setOwner(player.getUniqueId()));
            } catch (RuntimeException e) {
                s.logger().warning("Ungültiges Belohnungs-Item " + spec + ": " + e.getMessage());
            }
        }
        player.giveExpLevels(s.integer("rewards.xp-levels", 0));
        for (String command : s.raw().getStringList("rewards.commands")) {
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), Text.fill(command, values));
            } catch (RuntimeException e) {
                s.logger().warning("Belohnungsbefehl fehlgeschlagen '" + command + "': " + e.getMessage());
            }
        }
        s.send(player, "reward-received");
    }

    private static ItemStack createItem(Map<?, ?> spec, Map<String, String> values) {
        Material material = Material.matchMaterial(String.valueOf(spec.get("material")));
        if (material == null || !material.isItem() || material.isAir()) {
            throw new IllegalArgumentException("unbekanntes Material");
        }
        int amount = spec.get("amount") instanceof Number n ? Math.clamp(n.intValue(), 1, 2304) : 1;
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (spec.get("name") != null) {
            meta.displayName(Text.item(Text.fill(spec.get("name").toString(), values)));
        }
        if (spec.get("lore") instanceof List<?> lore) {
            meta.lore(lore.stream().map(line -> Text.item(Text.fill(String.valueOf(line), values))).toList());
        }
        item.setItemMeta(meta);
        return item;
    }

    public void particles(Location location) {
        Settings s = plugin.settings();
        String path = "particles.revenge-success.";
        if (!s.flag(path + "enabled")) {
            return;
        }
        try {
            Particle particle = Particle.valueOf(s.string(path + "type").toUpperCase(Locale.ROOT));
            double offset = s.raw().getDouble(path + "offset");
            location.getWorld().spawnParticle(particle, location.clone().add(0, 1, 0),
                    Math.clamp(s.raw().getInt(path + "count"), 0, 500), offset, offset, offset,
                    s.raw().getDouble(path + "speed"));
        } catch (IllegalArgumentException e) {
            s.logger().warning("Ungültiger Partikel: " + e.getMessage());
        }
    }
}
