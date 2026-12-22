package de.latesmp.laterevenge.config;

import de.latesmp.laterevenge.util.Text;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/** Typisierter Zugriff auf die config.yml. */
public final class Settings {
    private final FileConfiguration config;
    private final Logger logger;
    private final DateTimeFormatter dateFormat;

    public Settings(FileConfiguration config, Logger logger) {
        this.config = config;
        this.logger = logger;
        this.dateFormat = createDateFormat();
    }

    private DateTimeFormatter createDateFormat() {
        try {
            DateTimeFormatter format = DateTimeFormatter.ofPattern(config.getString("time.format", "dd.MM.yyyy HH:mm"))
                    .withZone(ZoneId.of(config.getString("time.zone", "Europe/Berlin")));
            format.format(ZonedDateTime.now()); // Muster früh prüfen
            return format;
        } catch (RuntimeException e) {
            logger.warning("Ungültiges time.format oder time.zone: " + e.getMessage());
            return DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());
        }
    }

    public FileConfiguration raw() {
        return config;
    }

    public Logger logger() {
        return logger;
    }

    public int integer(String path, int minimum) {
        return Math.max(minimum, config.getInt(path));
    }

    public boolean flag(String path) {
        return config.getBoolean(path);
    }

    public String string(String path) {
        return config.getString(path, "");
    }

    public long millis(String path, long unitMillis) {
        return Math.max(0L, config.getLong(path)) * unitMillis;
    }

    public String date(long epochMillis) {
        return dateFormat.format(Instant.ofEpochMilli(epochMillis));
    }

    public Component text(String path, Map<String, String> placeholders) {
        return Text.parse(Text.fill(string(path), placeholders));
    }

    /** Sendet messages.&lt;key&gt; mit Präfix; leere Nachrichten werden unterdrückt. */
    public void send(CommandSender target, String key, Map<String, String> placeholders) {
        String message = string("messages." + key);
        if (!message.isEmpty()) {
            target.sendMessage(Text.parse(string("messages.prefix") + Text.fill(message, placeholders)));
        }
    }

    public void send(CommandSender target, String key) {
        send(target, key, Map.of());
    }

    public void actionBar(Player player, String key, Map<String, String> placeholders) {
        if (flag("actionbar.enabled") && !string("actionbar." + key).isEmpty()) {
            player.sendActionBar(text("actionbar." + key, placeholders));
        }
    }

    public void playSound(Player player, String key) {
        String path = "sounds." + key + ".";
        String sound = string(path + "sound");
        if (!flag(path + "enabled") || sound.isEmpty()) {
            return;
        }
        try {
            player.playSound(player.getLocation(), sound,
                    (float) config.getDouble(path + "volume", 1), (float) config.getDouble(path + "pitch", 1));
        } catch (RuntimeException e) {
            logger.warning("Ungültiger Sound '" + sound + "': " + e.getMessage());
        }
    }
}
