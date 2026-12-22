package de.latesmp.laterevenge.revenge;

/** Reine Anti-Farming-Regeln, ohne Bukkit-Abhängigkeiten. */
public final class RewardPolicy {
    private RewardPolicy() {
    }

    public enum Denial {
        DISABLED, NOT_TRACKING, TOO_FAST, SAME_IP, SAME_TEAM, LOW_PLAYTIME, PAIR_COOLDOWN, DAILY_LIMIT
    }

    public record Rules(boolean enabled, boolean requireTracking, long minAfterDeath, boolean blockSameIp,
                        boolean blockSameTeam, long minPlaytimeTicks, long pairCooldown, int dailyLimit) {
    }

    public record Attempt(long now, long deathTime, boolean tracking, boolean sameIp, boolean sameTeam,
                          long targetPlaytimeTicks, long lastPairReward, long rewardsLast24h) {
    }

    /** @return null, wenn belohnt werden darf */
    public static Denial check(Rules r, Attempt a) {
        if (!r.enabled()) return Denial.DISABLED;
        if (r.requireTracking() && !a.tracking()) return Denial.NOT_TRACKING;
        if (a.now() - a.deathTime() < r.minAfterDeath()) return Denial.TOO_FAST;
        if (r.blockSameIp() && a.sameIp()) return Denial.SAME_IP;
        if (r.blockSameTeam() && a.sameTeam()) return Denial.SAME_TEAM;
        if (a.targetPlaytimeTicks() < r.minPlaytimeTicks()) return Denial.LOW_PLAYTIME;
        if (a.lastPairReward() > 0 && a.now() - a.lastPairReward() < r.pairCooldown()) return Denial.PAIR_COOLDOWN;
        if (r.dailyLimit() > 0 && a.rewardsLast24h() >= r.dailyLimit()) return Denial.DAILY_LIMIT;
        return null;
    }
}
