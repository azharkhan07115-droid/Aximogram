package app.exteraless.status;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.widget.Toast;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.TextCheckCell;
import java.text.DateFormat;
import java.util.Date;

/** A visible home for features that used to be buried behind unrelated settings. */
public final class AxiomFeatureSettings {
    private static final String[] COLORS = {"Red", "Orange", "Violet", "Green", "Cyan", "Blue", "Pink"};
    private AxiomFeatureSettings() {}
    public static void show(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        String build = activity.getPackageName();
        try {
            PackageInfo info = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            build = info.versionName + " (" + (Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode) + ")\n" + activity.getPackageName();
        } catch (Exception ignored) {}
        new AlertDialog.Builder(activity).setTitle("Axiomgram features & build").setMessage(build)
                .setItems(new CharSequence[]{"Hourly background verification", "Local name colors", "Chat text formatting", "Control Center connection & diagnostics", "Anti-Delete Messages"}, (dialog, index) -> {
                    if (index == 0) showBackground(activity);
                    else if (index == 1) showNameColors(activity);
                    else if (index == 2) new AlertDialog.Builder(activity).setTitle("Chat text formatting")
                            .setMessage("Type a message and tap Aa. Select a part first to format only that selection. Bold, italic, underline, strike, monospace, spoilers, links and quotes use Telegram's normal message entities.\n\nLong-press Aa opens Telegram's separate article editor when available. Premium-only rich-message features keep their original account requirements.")
                            .setPositiveButton("Done", null).show();
                    else if (index == 3) AxiomControlClient.showConnectionSettings(activity);
                    else showAntiDelete(activity);
                }).setPositiveButton("Done", null).show();
    }
    public static void showAntiDelete(Activity activity) {
        TextCheckCell toggle = new TextCheckCell(activity);
        toggle.setTextAndCheck("Save deleted messages", AxiomAntiDelete.enabled(), false);
        toggle.setOnClickListener(v -> { boolean enabled = !toggle.isChecked(); AxiomAntiDelete.setEnabled(enabled); toggle.setChecked(enabled); });
        new AlertDialog.Builder(activity).setTitle("Anti-Delete Messages")
                .setMessage("Keeps eligible messages already received by this app before they are deleted. Deleted messages remain inline with a colored delete icon below the message text. Secret Chats and disappearing media are excluded. Turning this off stops future archiving; existing history stays local.")
                .setView(toggle).setNeutralButton("Delete icon color", (d, w) -> showDeletedColor(activity)).setPositiveButton("Done", null).show();
    }
    public static void showDeletedColor(Activity activity) {
        final int[] values = {0xFFFF5A66, 0xFF68BAFF, 0xFF81DFA2, 0xFFFFCB67, 0xFFC4A2FF, 0xFFFF93CB, 0xFFFFA374, 0xFF74E2DD, 0xFFFFFFFF, 0};
        new AlertDialog.Builder(activity).setTitle("Delete icon color")
                .setItems(new CharSequence[]{"Red", "Blue", "Green", "Gold", "Violet", "Pink", "Orange", "Teal", "White", "Follow theme"},
                        (d, which) -> AxiomAntiDelete.setMarkColor(values[which]))
                .setNegativeButton("Cancel", null).show();
    }
    public static void showBackground(Activity activity) {
        SharedPreferences p = AxiomBackgroundSync.prefs(activity);
        long last = p.getLong("last_success_at", 0), job = p.getLong("last_job_at", 0);
        String status = p.getString("last_result", "Scheduled; first background job has not run yet");
        String detail = "Hourly checks continue outside the chat screen. Temporary network errors retry silently; normal app use stays available. Android may defer jobs in Doze; a force-stopped app resumes jobs after it is opened again.\n\nLast job: " + when(job) + "\nLast successful verification: " + when(last) + "\n" + status;
        TextCheckCell toggle = new TextCheckCell(activity);
        toggle.setTextAndCheck("Hourly background verification", AxiomBackgroundSync.enabled(activity), false);
        toggle.setOnClickListener(v -> { boolean enabled = !toggle.isChecked(); toggle.setChecked(enabled); AxiomBackgroundSync.setEnabled(activity, enabled); });
        new AlertDialog.Builder(activity).setTitle("Background verification").setMessage(detail).setView(toggle)
                .setPositiveButton("Run background check", (d, which) -> {
                    boolean scheduled = AxiomBackgroundSync.requestNow(activity);
                    Toast.makeText(activity, scheduled ? "Background job scheduled silently" : "Enable background verification first", Toast.LENGTH_SHORT).show();
                }).setNegativeButton("Close", null).show();
    }
    public static void showNameColors(Activity activity) {
        int account = UserConfig.selectedAccount;
        int selected = AxiomLocalNameColors.currentColor(account);
        CharSequence[] choices = new CharSequence[8];
        choices[0] = (selected == -1 ? "✓ " : "") + "Use Telegram account color";
        for (int i = 0; i < COLORS.length; i++) choices[i + 1] = (selected == i ? "✓ " : "") + COLORS[i];
        new AlertDialog.Builder(activity).setTitle("Local name colors")
                .setMessage("Change the name accent used for your account on this device. Your Telegram account color and what other people see stay unchanged.")
                .setItems(choices, (dialog, choice) -> {
                    if (!AxiomLocalNameColors.setCurrentColor(account, choice - 1)) {
                        Toast.makeText(activity, "Sign in to Telegram first", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_NAME | MessagesController.UPDATE_MASK_AVATAR);
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
                    Toast.makeText(activity, choice == 0 ? "Telegram color restored" : "Local name color: " + COLORS[choice - 1], Toast.LENGTH_SHORT).show();
                }).setNegativeButton("Close", null).show();
    }
    private static String when(long time) { return time <= 0 ? "Not yet" : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(time)); }
}
