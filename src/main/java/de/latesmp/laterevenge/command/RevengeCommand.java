package de.latesmp.laterevenge.command;

import de.latesmp.laterevenge.LateRevengePlugin;
import de.latesmp.laterevenge.config.Settings;
import de.latesmp.laterevenge.data.DataStore;
import de.latesmp.laterevenge.data.RevengeEntry;
import de.latesmp.laterevenge.gui.RevengeGui;
import de.latesmp.laterevenge.tracking.TrackingManager;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

public final class RevengeCommand implements TabExecutor {
    private final LateRevengePlugin plugin;
    private final DataStore store;
    private final TrackingManager tracking;
    private final RevengeGui gui;

    public RevengeCommand(LateRevengePlugin plugin, DataStore store, TrackingManager tracking, RevengeGui gui) {
        this.plugin = plugin;
        this.store = store;
        this.tracking = tracking;
        this.gui = gui;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Settings s = plugin.settings();
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            if (!sender.hasPermission("laterevenge.reload")) {
                s.send(sender, "no-permission");
            } else {
                boolean ok = plugin.reload();
                plugin.settings().send(sender, ok ? "reloaded" : "reload-failed");
            }
            return true;
        }
        if (!(sender instanceof Player player)) {
            s.send(sender, "players-only");
            return true;
        }
        if (!player.hasPermission("laterevenge.use")) {
            s.send(player, "no-permission");
            return true;
        }
        switch (sub) {
            case "" -> gui.open(player);
            case "track" -> tracking.start(player);
            case "stop" -> tracking.stop(player);
            case "info" -> {
                RevengeEntry entry = store.get(player.getUniqueId()).latest();
                if (entry == null) {
                    s.send(player, "no-entry");
                } else {
                    s.send(player, "info", gui.values(player, entry));
                }
            }
            default -> s.send(player, "usage");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        Stream<String> options = sender.hasPermission("laterevenge.use")
                ? Stream.of("track", "stop", "info") : Stream.empty();
        if (sender.hasPermission("laterevenge.reload")) {
            options = Stream.concat(options, Stream.of("reload"));
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.startsWith(prefix)).toList();
    }
}
