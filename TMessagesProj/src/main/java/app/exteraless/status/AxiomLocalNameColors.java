package app.exteraless.status;

import android.content.Context;
import android.content.SharedPreferences;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Display-only overrides. Never modifies a Telegram User or sends an account.updateColor request. */
public final class AxiomLocalNameColors {
    private static final String PREFIX = "name_color_";
    private static volatile SharedPreferences preferences;
    private static volatile Map<Long, Integer> colors = Collections.emptyMap();
    private static final SharedPreferences.OnSharedPreferenceChangeListener LISTENER = (p, key) -> reload(p);
    private AxiomLocalNameColors() {}
    private static synchronized SharedPreferences preferences() {
        if (preferences == null && ApplicationLoader.applicationContext != null) {
            preferences = ApplicationLoader.applicationContext.getSharedPreferences("axiomgram_local_styles", Context.MODE_PRIVATE);
            reload(preferences);
            preferences.registerOnSharedPreferenceChangeListener(LISTENER);
        }
        return preferences;
    }
    private static void reload(SharedPreferences preferences) {
        Map<Long, Integer> next = new HashMap<>();
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            if (!entry.getKey().startsWith(PREFIX) || !(entry.getValue() instanceof Integer)) continue;
            try {
                long user = Long.parseLong(entry.getKey().substring(PREFIX.length()));
                int color = (Integer)entry.getValue();
                if (user > 0 && color >= 0 && color < 7 && next.size() < 128) next.put(user, color);
            } catch (NumberFormatException ignored) {}
        }
        colors = Collections.unmodifiableMap(next);
    }
    public static Integer colorForUser(long userId) {
        if (userId <= 0) return null;
        SharedPreferences p = preferences;
        if (p == null) p = preferences();
        Integer cached = colors.get(userId);
        if (cached != null || p == null) return cached;
        // The 128-entry cache is an optimization, not a limit on saved identities.
        try {
            int color = p.getInt(PREFIX + userId, -1);
            return color >= 0 && color < 7 ? color : null;
        } catch (ClassCastException ignored) {
            return null;
        }
    }
    public static int currentColor(int account) {
        Integer color = colorForUser(UserConfig.getInstance(account).getClientUserId());
        return color == null ? -1 : color;
    }
    public static boolean setCurrentColor(int account, int color) {
        if (color < -1 || color >= 7) return false;
        long user = UserConfig.getInstance(account).getClientUserId();
        SharedPreferences p = preferences();
        if (user <= 0 || p == null) return false;
        if (color == -1) p.edit().remove(PREFIX + user).apply(); else p.edit().putInt(PREFIX + user, color).apply();
        reload(p);
        return true;
    }
}
