package de.latesmp.laterevenge.data;

import java.util.UUID;

/** Ein Tod durch einen anderen Spieler. */
public final class RevengeEntry {
    private final UUID killer;
    private final String killerName;
    private final long deathTime;
    private long completedAt;

    public RevengeEntry(UUID killer, String killerName, long deathTime, long completedAt) {
        this.killer = killer;
        this.killerName = killerName;
        this.deathTime = deathTime;
        this.completedAt = completedAt;
    }

    public UUID killer() {
        return killer;
    }

    public String killerName() {
        return killerName;
    }

    public long deathTime() {
        return deathTime;
    }

    public long completedAt() {
        return completedAt;
    }

    public boolean completed() {
        return completedAt > 0;
    }

    public void complete(long now) {
        completedAt = now;
    }

    public boolean expired(long now, long maxAgeMillis) {
        return !completed() && maxAgeMillis > 0 && now - deathTime > maxAgeMillis;
    }

    public boolean open(long now, long maxAgeMillis) {
        return !completed() && !expired(now, maxAgeMillis);
    }
}
