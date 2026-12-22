package de.latesmp.laterevenge.data;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PlayerData {
    /** Neueste Einträge zuerst. */
    public final List<RevengeEntry> entries = new ArrayList<>();
    /** Zeitpunkte erhaltener Belohnungen (für das Tageslimit). */
    public final List<Long> rewardTimes = new ArrayList<>();
    /** Gegnernamen noch nicht ausgezahlter Belohnungen. */
    public final List<String> pendingRewards = new ArrayList<>();
    public UUID trackingTarget;
    public long trackingRemaining;
    public long cooldownUntil;

    public RevengeEntry latest() {
        return entries.isEmpty() ? null : entries.getFirst();
    }

    /** Pro Killer existiert höchstens ein Eintrag. */
    public void addDeath(UUID killer, String name, long now, int maxEntries) {
        entries.removeIf(entry -> entry.killer().equals(killer));
        entries.addFirst(new RevengeEntry(killer, name, now, 0));
        while (entries.size() > Math.max(1, maxEntries)) {
            entries.removeLast();
        }
    }
}
