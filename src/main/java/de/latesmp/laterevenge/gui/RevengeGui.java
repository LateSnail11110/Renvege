package de.latesmp.laterevenge.gui;

import de.latesmp.laterevenge.LateRevengePlugin;
import de.latesmp.laterevenge.config.Settings;
import de.latesmp.laterevenge.data.DataStore;
import de.latesmp.laterevenge.data.PlayerData;
import de.latesmp.laterevenge.data.RevengeEntry;
import de.latesmp.laterevenge.tracking.TrackingManager;
import de.latesmp.laterevenge.util.Durations;
import de.latesmp.laterevenge.util.Text;
import com.destroystokyo.paper.profile.PlayerProfile;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class RevengeGui implements Listener {
    /** Markiert unsere Inventare und merkt sich die Belegung der Buttons. */
    private static final class Menu implements InventoryHolder {
        private Inventory inventory;
        private int trackSlot = -1;
        private int stopSlot = -1;
        private int closeSlot = -1;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final LateRevengePlugin plugin;
    private final DataStore store;
    private final TrackingManager tracking;

    public RevengeGui(LateRevengePlugin plugin, DataStore store, TrackingManager tracking) {
        this.plugin = plugin;
        this.store = store;
        this.tracking = tracking;
    }

    public void open(Player player) {
        Settings s = plugin.settings();
        int size = Math.clamp(s.raw().getInt("gui.size", 45) / 9, 1, 6) * 9;
        Menu menu = new Menu();
        menu.inventory = Bukkit.createInventory(menu, size, s.text("gui.title", Map.of()));

        ItemStack filler = item("filler", null, Map.of());
        for (int slot = 0; slot < size; slot++) {
            menu.inventory.setItem(slot, filler);
        }
        menu.closeSlot = place(menu, "close", null, Map.of());

        PlayerData data = store.get(player.getUniqueId());
        RevengeEntry last = data.latest();
        if (last == null) {
            place(menu, "empty", null, Map.of());
        } else {
            Map<String, String> values = values(player, last);
            place(menu, "head", last, values);
            place(menu, "death-time", null, values);
            place(menu, "status", null, values);
            if (tracking.isTracking(player.getUniqueId())) {
                menu.stopSlot = place(menu, "stop", null, values);
            } else if (last.open(System.currentTimeMillis(), s.millis("revenge.expire-hours", 3_600_000L))) {
                menu.trackSlot = place(menu, "track", null, values);
            } else {
                place(menu, "unavailable", null, values);
            }
            // Ältere Einträge der persönlichen Liste
            List<Integer> slots = s.raw().getIntegerList("gui.history-slots");
            for (int i = 1; i < data.entries.size() && i - 1 < slots.size(); i++) {
                int slot = slots.get(i - 1);
                if (slot >= 0 && slot < size) {
                    RevengeEntry entry = data.entries.get(i);
                    menu.inventory.setItem(slot, item("history", entry, values(player, entry)));
                }
            }
        }
        player.openInventory(menu.inventory);
    }

    public Map<String, String> values(Player viewer, RevengeEntry entry) {
        Settings s = plugin.settings();
        long now = System.currentTimeMillis();
        boolean online = tracking.visibleTarget(viewer, entry.killer()) != null;
        String state = entry.completed() ? "completed"
                : entry.expired(now, s.millis("revenge.expire-hours", 3_600_000L)) ? "expired" : "open";
        return Map.of("killer", entry.killerName(),
                "date", s.date(entry.deathTime()),
                "ago", Durations.ago(now - entry.deathTime()),
                "online", s.string("gui.status." + (online ? "online" : "offline")),
                "state", s.string("gui.status." + state),
                "time", Durations.format(tracking.remaining(viewer.getUniqueId())));
    }

    private int place(Menu menu, String key, RevengeEntry head, Map<String, String> values) {
        int slot = plugin.settings().raw().getInt("gui.items." + key + ".slot", -1);
        if (slot < 0 || slot >= menu.inventory.getSize()) {
            return -1;
        }
        menu.inventory.setItem(slot, item(key, head, values));
        return slot;
    }

    /** @param head bei Angabe wird ein Spielerkopf dieses Killers erzeugt */
    private ItemStack item(String key, RevengeEntry head, Map<String, String> values) {
        ConfigurationSection section = plugin.settings().raw().getConfigurationSection("gui.items." + key);
        Material material = head != null ? Material.PLAYER_HEAD
                : Material.matchMaterial(section == null ? "" : section.getString("material", ""));
        if (material == null || !material.isItem() || material.isAir()) {
            material = Material.PAPER;
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (section != null) {
            meta.displayName(Text.item(Text.fill(section.getString("name", " "), values)));
            meta.lore(section.getStringList("lore").stream()
                    .map(line -> Text.item(Text.fill(line, values))).toList());
        }
        if (head != null && meta instanceof SkullMeta skull) {
            Player online = Bukkit.getPlayer(head.killer());
            PlayerProfile profile = online != null ? online.getPlayerProfile()
                    : Bukkit.createProfile(head.killer(), head.killerName());
            if (online == null) {
                profile.completeFromCache(); // nur Cache, blockiert den Server nicht
            }
            skull.setPlayerProfile(profile);
        }
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !event.isLeftClick() && !event.isRightClick()) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= menu.inventory.getSize()
                || slot != menu.closeSlot && slot != menu.trackSlot && slot != menu.stopSlot) {
            return;
        }
        // Inventare nicht während des Klick-Events verändern
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder(false) != menu) {
                return;
            }
            player.closeInventory();
            if (!player.hasPermission("laterevenge.use")) {
                plugin.settings().send(player, "no-permission");
            } else if (slot == menu.trackSlot) {
                tracking.start(player);
            } else if (slot == menu.stopSlot) {
                tracking.stop(player);
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu) {
            event.setCancelled(true);
        }
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
                player.closeInventory();
            }
        }
    }
}
