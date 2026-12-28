package app.exteraless.status;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import com.radolyn.ayugram.messages.AyuMessagesController;
import com.radolyn.ayugram.messages.AyuSavePreferences;
import tw.nekomimi.nekogram.helpers.TimeStringHelper;
import xyz.nextalone.nagram.NaConfig;

/** Shared switch for the supplied pre-delete archive and the existing inline Ayu history. */
public final class AxiomAntiDelete {
    private AxiomAntiDelete() {}
    public static boolean enabled() { return NaConfig.INSTANCE.getEnableSaveDeletedMessages().Bool(); }
    public static void setEnabled(boolean enabled) {
        NaConfig.INSTANCE.getEnableSaveDeletedMessages().setConfigBool(enabled);
    }
    public static boolean allowedContent(long dialog, TLRPC.Message message) {
        return message != null && !DialogObject.isEncryptedDialog(dialog) && (message.media == null || message.media.ttl_seconds == 0);
    }
    public static void setMarkColor(int color) {
        NaConfig.INSTANCE.getDeletedMarkColor().setConfigInt(color);
        TimeStringHelper.refreshDeletedMarkColor();
        NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
    }
}
