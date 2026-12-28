package app.exteraless.status;

/** Wall-clock persistence across process death, without trusting a clock that moved backwards. */
public final class AxiomSyncSchedule {
    public static final long HOUR = 3_600_000L;
    private static final long[] RETRY = {5_000L, 30_000L, 120_000L};
    private AxiomSyncSchedule() {}
    public static long remaining(long lastSuccess, long now) {
        if (lastSuccess <= 0 || now < lastSuccess) return 0;
        return Math.max(0, HOUR - (now - lastSuccess));
    }
    public static long afterFailure(int consecutiveFailures) {
        return consecutiveFailures >= 1 && consecutiveFailures <= RETRY.length ? RETRY[consecutiveFailures - 1] : HOUR;
    }
}
