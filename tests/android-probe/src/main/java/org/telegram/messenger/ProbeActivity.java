package org.telegram.messenger;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import android.view.View;
import app.exteraless.status.AxiomCover;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.utils.glass.GlassSettings;

public class ProbeActivity extends Activity {
    final Handler main = new Handler(Looper.getMainLooper());
    final Bitmap sample = Bitmap.createBitmap(320, 160, Bitmap.Config.ARGB_8888);
    final BaseFragment editor = new BaseFragment() {
        @Override public void showDialog(Dialog dialog) {
            super.showDialog(dialog);
            main.post(() -> {
                android.widget.ListView list = ((AlertDialog) dialog).getListView();
                check(list.getCheckedItemPosition() == expected, "wrong stored selection");
                list.performItemClick(list.getChildAt(choice), choice, choice);
            });
        }
    };
    View header, card;
    AxiomCover cover = new AxiomCover(), second = new AxiomCover();
    int choice, expected, state;
    long firstPost;
    int defaultHeader, defaultCard;

    @Override protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        ApplicationLoader.applicationContext = getApplicationContext();
        header = new View(this);
        card = new View(this);
        setContentView(header);
        editor.activity = this;
        sample.eraseColor(Color.RED);
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(getCacheDir(),"test.png"))){
            sample.compress(Bitmap.CompressFormat.PNG,100,out);
            Class<?> styles=app.exteraless.status.AxiomStyles.class;
            java.lang.reflect.Method pack=styles.getDeclaredMethod("pack",Bitmap.class),unpack=styles.getDeclaredMethod("unpack",String.class);
            pack.setAccessible(true);unpack.setAccessible(true);
            String pixels=(String)pack.invoke(null,sample);
            check(pixels.length()==393216 && ((Bitmap)unpack.invoke(null,pixels)).getPixel(42,30)==Color.RED,"pixel roundtrip");
            check(unpack.invoke(null,"bad")==null,"malformed cover");
            for(int i=1;i<=4;i++)check(app.exteraless.status.AxiomBadges.icon(this,i) instanceof app.exteraless.status.AxiomBadges.Pin,"missing badge");
        }catch(Exception ex){throw new RuntimeException(ex);}
        header.post(() -> {
            check(!new GlassSettings(true,true,1).equals(new GlassSettings(true,true,3)), "lens level equality");
            startForegroundService(new Intent(this, NotificationsService.class));
            cover.bind(header,0);
            second.bind(card,1);
            main.postDelayed(this::step,250);
        });
    }

    void check(boolean pass, String reason) {
        if (!pass) throw new IllegalStateException(reason);
    }

    int color(AxiomCover c) {
        sample.eraseColor(0);
        c.draw(new Canvas(sample),320,160,c == second,true);
        return sample.getPixel(160,80);
    }

    void select(int from, int to) {
        expected = from;
        choice = to;
        AxiomCover.choose(editor);
    }

    long notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        StatusBarNotification[] entries = manager.getActiveNotifications();
        check(entries.length == 1 && entries[0].getId() == 9999, "push count");
        Notification n = entries[0].getNotification();
        NotificationChannel channel = manager.getNotificationChannel(n.getChannelId());
        check(channel.getSound() == null && !channel.shouldVibrate() && !channel.shouldShowLights(), "push channel");
        check((n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0, "repeat alert");
        return entries[0].getPostTime();
    }

    void step() {
        switch (state) {
            case 0:
                if (color(cover) == 0 || color(second) == 0 || !NotificationsService.active ||
                        getSystemService(NotificationManager.class).getActiveNotifications().length == 0) break;
                // Settings uses inset card bounds. Compare the same crop across accounts,
                // and keep each view's own reference for reset and isolation checks.
                defaultHeader = color(cover);
                defaultCard = color(second);
                sample.eraseColor(0);
                second.draw(new Canvas(sample),320,160,false,true);
                check(defaultHeader == sample.getPixel(160,80), "initial default");
                check(Color.blue(defaultHeader) > Color.red(defaultHeader), "expected blue seaside");
                firstPost = notification();
                startForegroundService(new Intent(this, NotificationsService.class));
                Log.i("AxiomProbe","Default image renders for two users");
                AxiomCover.picked(editor, editor.getUserConfig().getClientUserId(), RESULT_OK,
                        new Intent().setData(androidx.core.content.FileProvider.getUriForFile(this,"dev.axiom.probe.files",new java.io.File(getCacheDir(),"test.png"))));
                state++; break;
            case 1:
                if (Color.red(color(cover)) <= Color.blue(color(cover))) break;
                check(color(second) == defaultCard, "cross-account write");
                check(firstPost == notification(), "repeated service posted another notification");
                Log.i("AxiomProbe","Silent service and custom image OK");
                cover = new AxiomCover();
                cover.bind(header,0);
                state++; break;
            case 2:
                if (color(cover) == 0) break;
                check(Color.red(color(cover)) > Color.blue(color(cover)), "custom image not restored");
                select(1,2);
                state++; break;
            case 3:
                if (color(cover) != 0) break;
                check(color(second) != 0, "other user lost cover");
                select(2,0);
                state++; break;
            case 4:
                if (color(cover) != defaultHeader) break;
                check(color(second) == defaultCard, "cross-account reset");
                check(color(cover) != 0, "default missing");
                Log.i("AxiomProbe","No background and default reset OK");
                stopService(new Intent(this, NotificationsService.class));
                main.postDelayed(this::step,1500);
                state++; return;
            case 5:
                check(!NotificationsService.active, "service restarted");
                Log.i("AxiomProbe","PASSED");
                return;
        }
        main.postDelayed(this::step,250);
    }
}
