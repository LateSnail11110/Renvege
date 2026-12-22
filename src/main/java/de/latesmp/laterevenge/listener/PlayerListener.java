package de.latesmp.laterevenge.listener;

import de.latesmp.laterevenge.LateRevengePlugin;
import de.latesmp.laterevenge.data.DataStore;
import de.latesmp.laterevenge.revenge.RevengeService;
import de.latesmp.laterevenge.revenge.RewardService;
import de.latesmp.laterevenge.tracking.CompassItems;
import de.latesmp.laterevenge.tracking.TrackingManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class PlayerListener implements Listener {
    private final LateRevengePlugin plugin;
    private final RevengeService revenge;
    private final TrackingManager tracking;
    private final RewardService rewards;
    private final CompassItems compass;
    private final DataStore store;

    public PlayerListener(LateRevengePlugin plugin, RevengeService revenge, TrackingManager tracking,
                          RewardService rewards, CompassItems compass, DataStore store) {
        this.plugin = plugin;
        this.revenge = revenge;
        this.tracking = tracking;
        this.rewards = rewards;
        this.compass = compass;
        this.store = store;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeathDrops(PlayerDeathEvent event) {
        event.getDrops().removeIf(compass::isCompass);
        event.getItemsToKeep().removeIf(compass::isCompass);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer != null) {
            revenge.handleKill(victim, killer);
        }
        store.save();
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        // Erst im nächsten Tick ist das Inventar nach dem Respawn gültig
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                tracking.resume(player);
                rewards.deliverPending(player);
            }
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        tracking.resume(player);
        rewards.deliverPending(player);
        tracking.onTargetJoin(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        tracking.suspend(event.getPlayer());
        tracking.onTargetQuit(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        tracking.refresh(event.getPlayer());
    }
}
