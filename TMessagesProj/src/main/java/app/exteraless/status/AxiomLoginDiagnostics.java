package app.exteraless.status;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.ui.ActionBar.AlertDialog;

/** Local fixed phase labels only: no number, OTP, password, response or account data. */
public final class AxiomLoginDiagnostics {
    private AxiomLoginDiagnostics() {}
    public static void phase(String phase) {
        Context context = ApplicationLoader.applicationContext;
        if (context != null) context.getSharedPreferences("axiom_login_diagnostics", Context.MODE_PRIVATE).edit()
                .putString("phase", phase).putLong("at", System.currentTimeMillis()).apply();
    }
    public static void show(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        String phase = activity.getSharedPreferences("axiom_login_diagnostics", Context.MODE_PRIVATE).getString("phase", "Sign-in not completed yet");
        new AlertDialog.Builder(activity).setTitle("Axiomgram build & diagnostics")
                .setMessage(BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\n" + activity.getPackageName()
                        + "\nAndroid " + Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT
                        + "\nLast local sign-in phase: " + phase + "\n\nNo login code or password is recorded.")
                .setPositiveButton("Done", null).show();
    }
}
