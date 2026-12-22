package de.latesmp.laterevenge.tracking;

import de.latesmp.laterevenge.LateRevengePlugin;
import de.latesmp.laterevenge.util.Text;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.persistence.PersistentDataType;

/** Erkennung und Verwaltung des Revenge Compass über eine unsichtbare Markierung. */
public final class CompassItems {
    private final LateRevengePlugin plugin;
    private final NamespacedKey key;

    public CompassItems(LateRevengePlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "compass");
    }

    public boolean isCompass(ItemStack item) {
        return item != null && item.getType() == Material.COMPASS && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private ItemStack create(String killerName, Location target) {
        ItemStack item = new ItemStack(Material.COMPASS);
        CompassMeta meta = (CompassMeta) item.getItemMeta();
        Map<String, String> values = Map.of("killer", killerName);
        meta.displayName(Text.item(plugin.settings().string("compass.name")));
        meta.lore(plugin.settings().raw().getStringList("compass.lore").stream()
                .map(line -> Text.item(Text.fill(line, values))).toList());
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        meta.setLodestoneTracked(false);
        meta.setLodestone(target);
        item.setItemMeta(meta);
        return item;
    }

    public void removeAll(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (isCompass(inventory.getItem(slot))) {
                inventory.setItem(slot, null);
            }
        }
        if (isCompass(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    /**
     * Sorgt dafür, dass genau ein aktueller Kompass vorhanden ist.
     *
     * @return false, wenn kein Platz im Inventar ist
     */
    public boolean apply(Player player, String killerName, Location target) {
        ItemStack fresh = create(killerName, target);
        PlayerInventory inventory = player.getInventory();
        boolean found = isCompass(player.getItemOnCursor());
        if (found) {
            update(player.getItemOnCursor(), fresh, player::setItemOnCursor);
        }
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (!isCompass(item)) {
                continue;
            }
            if (found) {
                inventory.setItem(slot, null); // Duplikat entfernen
            } else {
                int index = slot;
                update(item, fresh, changed -> inventory.setItem(index, changed));
                found = true;
            }
        }
        if (found) {
            return true;
        }
        int free = inventory.firstEmpty();
        if (free < 0) {
            return false;
        }
        inventory.setItem(free, fresh);
        return true;
    }

    private static void update(ItemStack current, ItemStack fresh, Consumer<ItemStack> setter) {
        if (!current.isSimilar(fresh) || current.getAmount() != 1) {
            setter.accept(fresh.clone());
        }
    }
}
