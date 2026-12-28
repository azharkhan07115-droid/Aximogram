package app.exteraless.status;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.google.firebase.perf.FirebasePerformance;
import com.google.firebase.perf.metrics.Trace;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import java.util.EnumMap;
import java.util.Set;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Optional diagnostics. Identifiers are used only as in-memory correlation keys, never SDK attributes. */
public final class AxiomDiagnostics {
    private static volatile boolean enabled;
    private static SharedPreferences preferences;
    private static final long PROCESS_START = SystemClock.elapsedRealtime();
    private static final long TIMEOUT_MS = 30_000;
    private static final Semaphore slots = new Semaphore(64);
    private static final Set<Operation> active = Collections.newSetFromMap(new ConcurrentHashMap<Operation, Boolean>());
    private static final ConcurrentHashMap<String, Operation> sends = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "AxiomDiagnostics");
        thread.setDaemon(true);
        return thread;
    });
    private static long lastTimeoutReport;
    private static int timeoutReports;
    private AxiomDiagnostics() {}

    public static void initialize(Context context) {
        preferences = context.getSharedPreferences("axiom_diagnostics", Context.MODE_PRIVATE);
        enabled = BuildConfig.AXIOM_FIREBASE_ENABLED && preferences.getBoolean("consent_v1", false)
                && app.exteraless.general.GeneralConfig.crashReports.Bool();
        applyCollection();
    }

    public static boolean isEnabled() { return enabled; }

    public static void setEnabled(boolean value) {
        enabled = value && BuildConfig.AXIOM_FIREBASE_ENABLED && preferences != null;
        if (preferences != null) preferences.edit().putBoolean("consent_v1", enabled).apply();
        app.exteraless.general.GeneralConfig.crashReports.setConfigBool(enabled);
        applyCollection();
        if (!enabled) {
            // Disable SDK collection before stopping active traces.
            for (Operation operation : active) operation.finish("consent_revoked");
            sends.clear();
        }
    }

    private static void applyCollection() {
        if (!BuildConfig.AXIOM_FIREBASE_ENABLED) return;
        try {
            FirebaseAnalytics analytics = FirebaseAnalytics.getInstance(ApplicationLoader.applicationContext);
            EnumMap<FirebaseAnalytics.ConsentType, FirebaseAnalytics.ConsentStatus> consent =
                    new EnumMap<>(FirebaseAnalytics.ConsentType.class);
            consent.put(FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE,
                    enabled ? FirebaseAnalytics.ConsentStatus.GRANTED : FirebaseAnalytics.ConsentStatus.DENIED);
            consent.put(FirebaseAnalytics.ConsentType.AD_STORAGE, FirebaseAnalytics.ConsentStatus.DENIED);
            consent.put(FirebaseAnalytics.ConsentType.AD_USER_DATA, FirebaseAnalytics.ConsentStatus.DENIED);
            consent.put(FirebaseAnalytics.ConsentType.AD_PERSONALIZATION, FirebaseAnalytics.ConsentStatus.DENIED);
            analytics.setConsent(consent);
            analytics.setAnalyticsCollectionEnabled(enabled);
            FirebasePerformance.getInstance().setPerformanceCollectionEnabled(enabled);
            FirebaseCrashlytics crash = FirebaseCrashlytics.getInstance();
            crash.setCrashlyticsCollectionEnabled(enabled); // Includes opted-in debug/test APKs.
            if (!enabled) crash.deleteUnsentReports();
        } catch (RuntimeException ignored) {
            // SDK availability must never block startup, chats or sending.
        }
    }

    public static Operation beginChatLoad() { return begin("chat_initial_load"); }

    private static Operation begin(String name) {
        if (!enabled || !slots.tryAcquire()) return null;
        Operation operation = null;
        try {
            Trace trace = FirebasePerformance.getInstance().newTrace(name);
            trace.start();
            operation = new Operation(name, trace);
            active.add(operation);
            Operation captured = operation;
            operation.timeout = timer.schedule(() -> captured.finish("timeout"), TIMEOUT_MS, TimeUnit.MILLISECONDS);
            if (operation.closed.get()) operation.timeout.cancel(false);
            if (!enabled) operation.finish("consent_revoked");
            return operation;
        } catch (RuntimeException ignored) {
            if (operation != null) operation.finish("unavailable"); else slots.release();
            return null;
        }
    }

    public static void beginSend(int account, int messageId) {
        if (!enabled) return;
        String key = account + ":" + messageId;
        if (sends.containsKey(key)) return;
        Operation operation = begin("message_sending_queue");
        if (operation == null) return;
        operation.sendKey = key;
        if (sends.putIfAbsent(key, operation) != null) operation.finish("duplicate");
        if (operation.closed.get()) sends.remove(key, operation);
    }

    public static void cancelAccount(int account) {
        String prefix = account + ":";
        for (var entry : sends.entrySet()) {
            if (entry.getKey().startsWith(prefix) && sends.remove(entry.getKey(), entry.getValue())) {
                entry.getValue().finish("closed");
            }
        }
    }

    public static void finishSend(int account, int messageId) {
        Operation operation = sends.remove(account + ":" + messageId);
        finish(operation, "left_queue"); // Queue removal alone is not a successful server acknowledgement.
    }

    public static void finish(Operation operation, String outcome) {
        if (operation != null) operation.finish(outcome);
    }

    /** Explicit user action only; creates no real crash and sends no private app data. */
    public static void sendTestReport() {
        if (!enabled) return;
        try {
            FirebaseCrashlytics.getInstance().recordException(new DiagnosticsTest());
            FirebaseAnalytics.getInstance(ApplicationLoader.applicationContext)
                    .logEvent("diagnostics_test", new Bundle());
        } catch (RuntimeException ignored) {}
    }

    private static synchronized boolean allowTimeoutReport() {
        long now = SystemClock.elapsedRealtime();
        if (timeoutReports >= 5 || timeoutReports > 0 && now - lastTimeoutReport < 60_000) return false;
        timeoutReports++;
        lastTimeoutReport = now;
        return true;
    }

    private static void completed(Operation operation, String outcome) {
        if (!enabled || outcome.equals("duplicate") || outcome.equals("consent_revoked") || outcome.equals("unavailable")) return;
        try {
            Bundle event = new Bundle();
            event.putString("operation", operation.name);
            event.putString("outcome", outcome);
            event.putLong("duration_ms", Math.max(0, SystemClock.elapsedRealtime() - operation.started));
            event.putString("process_age", SystemClock.elapsedRealtime() - PROCESS_START >= 3_600_000 ? "over_hour" : "under_hour");
            FirebaseAnalytics.getInstance(ApplicationLoader.applicationContext).logEvent("diagnostic_operation", event);
            if (outcome.equals("timeout") && !ApplicationLoader.mainInterfacePaused && allowTimeoutReport()) {
                FirebaseCrashlytics.getInstance().recordException(operation.name.equals("chat_initial_load")
                        ? new ChatLoadSlow() : new SendingQueueSlow());
            }
        } catch (RuntimeException ignored) {}
    }

    public static final class Operation {
        private final String name;
        private final Trace trace;
        private final long started = SystemClock.elapsedRealtime();
        private final AtomicBoolean closed = new AtomicBoolean();
        private volatile ScheduledFuture<?> timeout;
        private volatile String sendKey;
        private Operation(String name, Trace trace) { this.name = name; this.trace = trace; }
        private void finish(String outcome) {
            if (!closed.compareAndSet(false, true)) return;
            ScheduledFuture<?> pending = timeout;
            if (pending != null) pending.cancel(false);
            active.remove(this);
            if (sendKey != null) sends.remove(sendKey, this);
            slots.release();
            try {
                trace.putAttribute("outcome", outcome);
                trace.putAttribute("app_state", ApplicationLoader.mainInterfacePaused ? "background" : "foreground");
                trace.stop();
            } catch (RuntimeException ignored) {}
            completed(this, outcome);
        }
    }
    private static final class DiagnosticsTest extends RuntimeException {
        DiagnosticsTest() { super("Axiomgram user-requested diagnostics test; no real crash"); }
    }
    private static final class ChatLoadSlow extends RuntimeException {
        ChatLoadSlow() { super("Initial chat load remained pending for 30 seconds; this does not prove deadlock"); }
    }
    private static final class SendingQueueSlow extends RuntimeException {
        SendingQueueSlow() { super("Message remained in sending queue for 30 seconds; connectivity may explain this"); }
    }
}
