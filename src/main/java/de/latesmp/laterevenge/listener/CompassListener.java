package de.latesmp.laterevenge.listener;

import de.latesmp.laterevenge.LateRevengePlugin;
import de.latesmp.laterevenge.tracking.CompassItems;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Verhindert, dass der Revenge Compass das Inventar seines Besitzers verlässt. */
public final class CompassListener implements Listener {
    private final LateRevengePlugin plugin;
    private final CompassItems compass;

    public CompassListener(LateRevengePlugin plugin, CompassItems compass) {
        this.plugin = plugin;
        this.compass = compass;
    }

    private void deny(HumanEntity player) {
        plugin.settings().send(player, "compass-locked");
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (compass.isCompass(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            deny(event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (compass.isCompass(event.getEntity().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        HumanEntity player = event.getWhoClicked();
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        ItemStack swapped = null;
        if (event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0) {
            swapped = player.getInventory().getItem(event.getHotbarButton());
        } else if (event.getClick() == ClickType.SWAP_OFFHAND) {
            swapped = player.getInventory().getItemInOffHand();
        }
        if (!compass.isCompass(current) && !compass.isCompass(cursor) && !compass.isCompass(swapped)) {
            return;
        }
        // Nur normales Umsortieren im eigenen Inventar ist erlaubt
        boolean ownInventory = event.getView().getTopInventory().getType() == InventoryType.CRAFTING;
        boolean craftingSlot = event.getRawSlot() >= 0 && event.getRawSlot() <= 4;
        if (!ownInventory || craftingSlot || event.getRawSlot() < 0 || isBundle(current) || isBundle(cursor)) {
            event.setCancelled(true);
            deny(player);
        }
    }

    private static boolean isBundle(ItemStack item) {
        return item != null && item.getType().name().endsWith("BUNDLE");
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!compass.isCompass(event.getOldCursor())) {
            return;
        }
        boolean ownInventory = event.getView().getTopInventory().getType() == InventoryType.CRAFTING;
        int topSize = event.getView().getTopInventory().getSize();
        if (!ownInventory || event.getRawSlots().stream().anyMatch(slot -> slot < topSize)) {
            event.setCancelled(true);
            deny(event.getWhoClicked());
        }
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (compass.isCompass(item)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntity(PlayerInteractEntityEvent event) {
        blockEntity(event.getPlayer(), event.getHand(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityAt(PlayerInteractAtEntityEvent event) {
        blockEntity(event.getPlayer(), event.getHand(), event);
    }

    private void blockEntity(Player player, EquipmentSlot hand, Cancellable event) {
        if (compass.isCompass(player.getInventory().getItem(hand))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || !compass.isCompass(event.getItem())) {
            return;
        }
        Material type = block.getType();
        // Leitstein würde das Ziel überschreiben; Regale und Krüge würden den Kompass aufnehmen
        if (type == Material.LODESTONE || type == Material.DECORATED_POT || type.name().endsWith("_SHELF")) {
            event.setUseInteractedBlock(Event.Result.DENY);
            event.setUseItemInHand(Event.Result.DENY);
        }
    }
}
