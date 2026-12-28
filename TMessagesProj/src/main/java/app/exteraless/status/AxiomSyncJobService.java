package app.exteraless.status;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;
import android.os.Looper;

/** Android can batch this work in Doze; force-stopped applications cannot run jobs. */
public final class AxiomSyncJobService extends JobService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private long generation;
    private final java.util.Map<Integer, Long> sessions = new java.util.HashMap<>();
    @Override public boolean onStartJob(JobParameters params) {
        if (!AxiomBackgroundSync.enabled(this)) return false;
        final long session = ++generation;
        sessions.put(params.getJobId(), session);
        AxiomControlClient.runInBackground(getApplicationContext(), delay -> main.post(() -> {
            if (!Long.valueOf(session).equals(sessions.get(params.getJobId()))) return;
            sessions.remove(params.getJobId());
            // The persisted hourly job already covers the next run. Avoid a second retry chain.
            jobFinished(params, false);
        }));
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) { sessions.remove(params.getJobId()); return AxiomBackgroundSync.enabled(this); }
    @Override public void onDestroy() { sessions.clear(); super.onDestroy(); }
}
