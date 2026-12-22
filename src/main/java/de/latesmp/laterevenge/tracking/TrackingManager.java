package de.latesmp.laterevenge.tracking;

import de.latesmp.laterevenge.LateRevengePlugin;
import de.latesmp.laterevenge.config.Settings;
import de.latesmp.laterevenge.data.DataStore;
import de.latesmp.laterevenge.data.PlayerData;
import de.latesmp.laterevenge.data.RevengeEntry;
import de.latesmp.laterevenge.util.Durations;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * Verwaltet aktive Verfolgungen. Der Task läuft ausschließlich, solange mindestens
 * ein verfolgender Spieler online ist.
 */
public final class TrackingManager {
    private static final class Session {
        private final String killerName;
        private long lastCheck = System.currentTimeMillis();
        private boolean targetOnline;

        private Session(String killerName, boolean targetOnline) {
            this.killerName = killerName;
            this.targetOnline = targetOnline;
        }
    }

    private final LateRevengePlugin plugin;
    private final DataStore store;
    private final CompassItems compass;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private BukkitTask task;

    public TrackingManager(LateRevengePlugin plugin, DataStore store, CompassItems compass) {
        this.plugin = plugin;
        this.store = store;
        this.compass = compass;
    }

    /** Online und für den Verfolger sichtbar (Vanish wird respektiert). */
    public Player visibleTarget(Player viewer, UUID target) {
        Player player = Bukkit.getPlayer(target);
        return player != null && viewer.canSee(player) ? player : null;
    }

    public void start(Player player) {
        Settings s = plugin.settings();
        PlayerData data = store.get(player.getUniqueId());
        RevengeEntry entry = data.latest();
        long now = System.currentTimeMillis();
        if (entry == null) {
            s.send(player, "no-entry");
            return;
        }
        if (data.trackingTarget != null) {
            resume(player);
            s.send(player, "tracking-already", Map.of("killer", entry.killerName(),
                    "time", Durations.format(remaining(player.getUniqueId()))));
            return;
        }
        if (!entry.open(now, s.millis("revenge.expire-hours", 3_600_000L))) {
            s.send(player, "not-available", Map.of("state",
                    s.string("gui.status." + (entry.completed() ? "completed" : "expired"))));
            return;
        }
        if (data.cooldownUntil > now) {
            s.send(player, "cooldown", Map.of("time", Durations.format(data.cooldownUntil - now)));
            return;
        }
        long duration = s.integer("tracking.duration-seconds", 1) * 1000L;
        Player target = visibleTarget(player, entry.killer());
        Map<String, String> values = Map.of("killer", entry.killerName(), "time", Durations.format(duration));
        if (target == null && !s.flag("tracking.allow-start-while-offline")) {
            s.send(player, "target-offline-start", values);
            return;
        }
        if (player.isDead()) {
            return;
        }
        if (!compass.apply(player, entry.killerName(), location(player, target))) {
            s.send(player, "inventory-full");
            return;
        }
        data.trackingTarget = entry.killer();
        data.trackingRemaining = duration;
        sessions.put(player.getUniqueId(), new Session(entry.killerName(), target != null));
        s.send(player, "tracking-started", values);
        if (target == null) {
            s.send(player, "target-offline", values);
        }
        s.playSound(player, "tracking-start");
        store.save();
        startTask();
    }

    /** Stellt eine gespeicherte Verfolgung wieder her (Join, Respawn, Start) und bereinigt alte Kompasse. */
    public void resume(Player player) {
        UUID id = player.getUniqueId();
        PlayerData data = store.get(id);
        if (data.trackingTarget == null) {
            compass.removeAll(player);
            return;
        }
        if (!sessions.containsKey(id)) {
            RevengeEntry entry = data.latest();
            if (entry == null || !entry.killer().equals(data.trackingTarget) || data.trackingRemaining <= 0
                    || !entry.open(System.currentTimeMillis(),
                    plugin.settings().millis("revenge.expire-hours", 3_600_000L))) {
                end(id, false);
                return;
            }
            sessions.put(id, new Session(entry.killerName(),
                    visibleTarget(player, data.trackingTarget) != null));
            startTask();
        }
        refresh(player);
    }

    /** Verfolger geht offline: Zeit verbuchen, Zustand behalten. */
    public void suspend(Player player) {
        Session session = sessions.remove(player.getUniqueId());
        if (session != null) {
            account(store.get(player.getUniqueId()), session);
            store.save();
        }
        compass.removeAll(player);
        stopTaskIfIdle();
    }

    public void end(UUID id, boolean cooldown) {
        sessions.remove(id);
        PlayerData data = store.get(id);
        data.trackingTarget = null;
        data.trackingRemaining = 0;
        if (cooldown) {
            data.cooldownUntil = System.currentTimeMillis()
                    + plugin.settings().millis("tracking.cooldown-seconds", 1000);
        }
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            compass.removeAll(player);
        }
        store.save();
        stopTaskIfIdle();
    }

    public void stop(Player player) {
        if (!isTracking(player.getUniqueId())) {
            plugin.settings().send(player, "not-tracking");
            return;
        }
        end(player.getUniqueId(), true);
        plugin.settings().send(player, "tracking-stopped");
    }

    public void onNewKiller(Player victim, UUID killer) {
        UUID current = store.get(victim.getUniqueId()).trackingTarget;
        if (current != null && !current.equals(killer)) {
            end(victim.getUniqueId(), false);
            plugin.settings().send(victim, "tracking-new-killer");
        }
    }

    public void onTargetJoin(Player target) {
        notifyTrackers(target.getUniqueId(), true);
    }

    public void onTargetQuit(Player target) {
        notifyTrackers(target.getUniqueId(), false);
    }

    private void notifyTrackers(UUID target, boolean online) {
        sessions.forEach((id, session) -> {
            PlayerData data = store.get(id);
            Player tracker = Bukkit.getPlayer(id);
            if (tracker != null && target.equals(data.trackingTarget)
                    && (!online || visibleTarget(tracker, target) != null)) {
                setOnline(tracker, data, session, online);
            }
        });
    }

    private void setOnline(Player tracker, PlayerData data, Session session, boolean online) {
        if (session.targetOnline == online) {
            return;
        }
        account(data, session);
        session.targetOnline = online;
        plugin.settings().send(tracker, online ? "target-online" : "target-offline",
                Map.of("killer", session.killerName));
    }

    private void account(PlayerData data, Session session) {
        long now = System.currentTimeMillis();
        if (session.targetOnline || !plugin.settings().flag("tracking.pause-while-target-offline")) {
            data.trackingRemaining = Math.max(0, data.trackingRemaining - (now - session.lastCheck));
        }
        session.lastCheck = now;
    }

    public boolean isTracking(UUID id) {
        return store.get(id).trackingTarget != null;
    }

    public long remaining(UUID id) {
        Session session = sessions.get(id);
        if (session != null) {
            account(store.get(id), session);
        }
        return store.get(id).trackingRemaining;
    }

    /** Aktualisiert Zeit, Kompass und Actionbar eines Verfolgers. */
    public void refresh(Player player) {
        UUID id = player.getUniqueId();
        Session session = sessions.get(id);
        if (session == null) {
            return;
        }
        Settings s = plugin.settings();
        PlayerData data = store.get(id);
        account(data, session);
        if (data.trackingRemaining <= 0) {
            end(id, true);
            s.send(player, "tracking-expired");
            return;
        }
        Player target = visibleTarget(player, data.trackingTarget);
        setOnline(player, data, session, target != null);
        if (player.isDead()) {
            return;
        }
        Location location = location(player, target);
        compass.apply(player, session.killerName, location);

        String key = target == null ? "offline" : location == null ? "other-world"
                : s.flag("actionbar.show-distance") ? "tracking-distance" : "tracking";
        String distance = location == null ? "?" : String.valueOf((int) player.getLocation().distance(location));
        s.actionBar(player, key, Map.of("killer", session.killerName,
                "time", Durations.format(data.trackingRemaining), "distance", distance));
    }

    /** Zielposition nur in derselben Welt, damit keine fremden Koordinaten zum Client gelangen. */
    private static Location location(Player viewer, Player target) {
        return target != null && target.getWorld().equals(viewer.getWorld())
                ? target.getLocation().toBlockLocation() : null;
    }

    private void tick() {
        for (UUID id : List.copyOf(sessions.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                sessions.remove(id);
            } else {
                refresh(player);
            }
        }
        stopTaskIfIdle();
    }

    private void startTask() {
        if (task == null && !sessions.isEmpty()) {
            long interval = plugin.settings().integer("tracking.update-interval-ticks", 5);
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
        }
    }

    private void stopTaskIfIdle() {
        if (task != null && sessions.isEmpty()) {
            task.cancel();
            task = null;
        }
    }

    public void reload() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        List.copyOf(sessions.keySet()).forEach(id -> {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                refresh(player);
            }
        });
        startTask();
    }

    public void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            suspend(player);
        }
        sessions.clear();
        stopTaskIfIdle();
    }
}
