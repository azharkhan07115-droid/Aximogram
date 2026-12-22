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
                pick(dialog,expected,choice,true);
            });
        }
    };
    View header, card, otherView;
    AxiomCover fromB=new AxiomCover();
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
            for(int i=1;i<=4;i++)check(app.exteraless.status.AxiomBadges.icon(this,i) instanceof app.exteraless.status.AxiomBadges.Pin,"missing badge");
        }catch(Exception ex){throw new RuntimeException(ex);}
        header.post(() -> {
            int[] applied={-1};
            for(boolean apply:new boolean[]{false,true}) {
                Dialog d=new app.exteraless.status.AppearanceSheet(this,true,2,null,n->applied[0]=n);
                d.show();
                pick(d,2,3,apply);
                check(applied[0]==(apply?3:-1),"glass cancel or confirm");
            }
            android.graphics.drawable.Drawable pair=app.exteraless.status.AxiomBadges.group(this,10);
            check(pair.getIntrinsicWidth()>app.exteraless.status.AxiomBadges.icon(this,2).getIntrinsicWidth(),"badge pair width");
            check(app.exteraless.status.AxiomBadges.names(10).equals("Dev Friend · Helper"),"badge labels");
            check(app.exteraless.status.AxiomBadges.group(this,0)==null,"stale icons");
            Bitmap icons=Bitmap.createBitmap(pair.getIntrinsicWidth(),pair.getIntrinsicHeight(),Bitmap.Config.ARGB_8888);
            pair.setBounds(0,0,icons.getWidth(),icons.getHeight());
            pair.draw(new Canvas(icons));
            for(int i=0;i<2;i++){
                int pixels=0;
                for(int x=i*icons.getWidth()/2;x<(i+1)*icons.getWidth()/2;x++)
                    for(int y=0;y<icons.getHeight();y++)if(Color.alpha(icons.getPixel(x,y))>0)pixels++;
                check(pixels>0,"missing badge half");
            }
            Log.i("AxiomProbe","Badge pair and glass previews OK");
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

    void pick(Dialog d,int from,int to,boolean apply) {
        try {
            java.lang.reflect.Field options=d.getClass().getDeclaredField("options");
            java.lang.reflect.Field action=d.getClass().getDeclaredField("action");
            options.setAccessible(true);
            action.setAccessible(true);
            android.widget.TextView[] items=(android.widget.TextView[])options.get(d);
            check(items[from].isSelected(),"wrong stored selection");
            items[to].performClick();
            check(items[to].isSelected() && !items[from].isSelected(),"preview selection");
            if(apply)((View)action.get(d)).performClick();
            else d.cancel();
        }catch(Exception error){throw new RuntimeException(error);}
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
                otherView=new View(this);
                fromB.bindProfile(otherView,1,9000000000L);
                cover.bind(header,0);
                state++; break;
            case 2:
                if (color(cover) == 0 || color(fromB)==0) break;
                check(color(fromB)==color(cover),"B must see A's custom cover");
                check(Color.red(color(cover)) > Color.blue(color(cover)), "custom image not restored");
                select(1,2);
                state++; break;
            case 3:
                if (color(cover) != 0) break;
                check(color(fromB)==0,"No background must follow A");
                check(color(second) != 0, "other user lost cover");
                select(2,0);
                state++; break;
            case 4:
                if (color(cover) != defaultHeader) break;
                check(color(fromB)==defaultHeader,"A restored from B");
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
