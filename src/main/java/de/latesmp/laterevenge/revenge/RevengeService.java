package de.latesmp.laterevenge.revenge;

import de.latesmp.laterevenge.LateRevengePlugin;
import de.latesmp.laterevenge.config.Settings;
import de.latesmp.laterevenge.data.DataStore;
import de.latesmp.laterevenge.data.PlayerData;
import de.latesmp.laterevenge.data.RevengeEntry;
import de.latesmp.laterevenge.tracking.TrackingManager;
import de.latesmp.laterevenge.util.Text;
import java.net.InetSocketAddress;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Team;

public final class RevengeService {
    private static final long DAY = 86_400_000L;

    private final LateRevengePlugin plugin;
    private final DataStore store;
    private final TrackingManager tracking;
    private final RewardService rewards;

    public RevengeService(LateRevengePlugin plugin, DataStore store, TrackingManager tracking, RewardService rewards) {
        this.plugin = plugin;
        this.store = store;
        this.tracking = tracking;
        this.rewards = rewards;
    }

    public void handleKill(Player victim, Player killer) {
        Settings s = plugin.settings();
        if (victim.getUniqueId().equals(killer.getUniqueId())
                || victim.getGameMode() == GameMode.CREATIVE || victim.getGameMode() == GameMode.SPECTATOR
                || s.raw().getStringList("revenge.disabled-worlds").contains(victim.getWorld().getName())) {
            return;
        }
        long now = System.currentTimeMillis();
        PlayerData killerData = store.get(killer.getUniqueId());
        RevengeEntry open = killerData.latest();
        boolean revenge = open != null && open.killer().equals(victim.getUniqueId())
                && open.open(now, s.millis("revenge.expire-hours", 3_600_000L));
        if (revenge) {
            complete(killer, victim, killerData, open, now);
        }
        if (!revenge || s.flag("revenge.counter-revenge")) {
            PlayerData victimData = store.get(victim.getUniqueId());
            victimData.addDeath(killer.getUniqueId(), killer.getName(), now, s.integer("revenge.max-entries", 1));
            tracking.onNewKiller(victim, killer.getUniqueId());
            s.send(victim, "new-revenge", Map.of("killer", killer.getName()));
        }
        store.save();
    }

    private void complete(Player revenger, Player target, PlayerData data, RevengeEntry entry, long now) {
        Settings s = plugin.settings();
        boolean wasTracking = target.getUniqueId().equals(data.trackingTarget);
        data.rewardTimes.removeIf(time -> now - time > DAY);

        RewardPolicy.Denial denial = RewardPolicy.check(
                new RewardPolicy.Rules(s.flag("rewards.enabled"), s.flag("anti-farm.require-tracking"),
                        s.millis("anti-farm.min-seconds-after-death", 1000),
                        s.flag("anti-farm.block-same-ip"), s.flag("anti-farm.block-same-team"),
                        s.millis("anti-farm.min-target-playtime-minutes", 60 * 20),
                        s.millis("anti-farm.pair-cooldown-hours", 3_600_000L),
                        s.integer("anti-farm.daily-reward-limit", 0)),
                new RewardPolicy.Attempt(now, entry.deathTime(), wasTracking, sameIp(revenger, target),
                        sameTeam(revenger, target), target.getStatistic(Statistic.PLAY_ONE_MINUTE),
                        store.lastPairReward(revenger.getUniqueId(), target.getUniqueId()),
                        data.rewardTimes.size()));

        // Erst markieren, dann auszahlen: derselbe Eintrag kann nie zweimal belohnt werden
        entry.complete(now);
        if (wasTracking) {
            tracking.end(revenger.getUniqueId(), true);
        }
        Map<String, String> values = Map.of("player", revenger.getName(), "killer", target.getName());
        s.send(revenger, "success", values);
        s.playSound(revenger, "revenge-success");
        rewards.particles(target.getLocation());

        if (denial == null) {
            data.rewardTimes.add(now);
            store.setPairReward(revenger.getUniqueId(), target.getUniqueId(), now);
            rewards.grant(revenger, data, target.getName());
        } else {
            s.send(revenger, "denied." + denial.name());
        }
        if (s.flag("broadcast.enabled") && (denial == null || s.flag("broadcast.also-without-reward"))) {
            Bukkit.broadcast(Text.parse(Text.fill(s.string("broadcast.message"), values)));
        }
    }

    private static boolean sameIp(Player a, Player b) {
        InetSocketAddress first = a.getAddress();
        InetSocketAddress second = b.getAddress();
        return first != null && second != null && first.getAddress() != null
                && first.getAddress().equals(second.getAddress());
    }

    private static boolean sameTeam(Player a, Player b) {
        Team team = Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(a.getName());
        return team != null && team.hasEntry(b.getName());
    }
}
