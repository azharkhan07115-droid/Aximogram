package app.exteraless.status;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

/** System-scheduled work, independent of the chat Activity. No foreground-service notification. */
public final class AxiomBackgroundSync {
    public static final int PERIODIC_ID = 0x415849;
    public static final int RETRY_ID = 0x41584a;
    private AxiomBackgroundSync() {}
    public static SharedPreferences prefs(Context c) { return c.getSharedPreferences("axiomgram_background", Context.MODE_PRIVATE); }
    public static boolean enabled(Context c) { return prefs(c).getBoolean("enabled", true); }
    public static void setEnabled(Context c, boolean enabled) {
        prefs(c).edit().putBoolean("enabled", enabled).apply();
        if (enabled) ensureScheduled(c); else cancel(c);
    }
    private static JobScheduler scheduler(Context c) { return (JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE); }
    public static void ensureScheduled(Context c) {
        if (c == null) return;
        try {
            JobScheduler scheduler = scheduler(c);
            if (scheduler == null) return;
            if (!enabled(c)) { cancel(c); return; }
            for (JobInfo existing : scheduler.getAllPendingJobs()) if (existing.getId() == PERIODIC_ID) return;
            JobInfo.Builder b = new JobInfo.Builder(PERIODIC_ID, new ComponentName(c, AxiomSyncJobService.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true);
            if (Build.VERSION.SDK_INT >= 24) b.setPeriodic(AxiomSyncSchedule.HOUR, 15 * 60_000L);
            else b.setPeriodic(AxiomSyncSchedule.HOUR);
            scheduler.schedule(b.build());
        } catch (RuntimeException ignored) { /* The next application start retries registration. */ }
    }
    public static boolean requestNow(Context c) {
        if (!enabled(c)) return false;
        prefs(c).edit().putBoolean("force_next", true).apply();
        ensureScheduled(c);
        scheduleNext(c, 1_000L);
        return true;
    }
    static void scheduleNext(Context c, long delay) {
        if (!enabled(c)) return;
        try {
            JobScheduler scheduler = scheduler(c);
            if (scheduler != null) scheduler.schedule(new JobInfo.Builder(RETRY_ID, new ComponentName(c, AxiomSyncJobService.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
                    .setMinimumLatency(Math.max(1_000L, Math.min(AxiomSyncSchedule.HOUR, delay))).build());
        } catch (RuntimeException ignored) {}
    }
    private static void cancel(Context c) {
        try { JobScheduler s = scheduler(c); if (s != null) { s.cancel(PERIODIC_ID); s.cancel(RETRY_ID); } } catch (RuntimeException ignored) {}
    }
}
