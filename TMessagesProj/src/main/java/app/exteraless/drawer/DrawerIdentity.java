package app.exteraless.drawer;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.*;
import app.exteraless.status.AxiomBadges;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import static org.telegram.messenger.AndroidUtilities.dp;

public final class DrawerIdentity {
    private static final java.util.WeakHashMap<SimpleTextView,Long> bound=new java.util.WeakHashMap<>();
    public static void bind(SimpleTextView name,long uid){
        bound.put(name,uid);
        name.setLeftDrawable(AxiomBadges.group(name.getContext(),AxiomBadges.cached(uid)));
        java.lang.ref.WeakReference<SimpleTextView> ref=new java.lang.ref.WeakReference<>(name);
        AxiomBadges.read(uid,bits->{
            SimpleTextView v=ref.get();
            if(v==null || !Long.valueOf(uid).equals(bound.get(v)))return;
            v.setLeftDrawable(AxiomBadges.group(v.getContext(),bits));
            v.requestLayout();v.invalidate();
        });
    }
    public static long status(int account,TLRPC.User user){
        if(user==null)return 0;
        if(user.premium)return DialogObject.getEmojiStatusDocumentId(user.emoji_status);
        if(!UserConfig.getInstance(account).localStyleEnabled())return 0;
        android.content.SharedPreferences prefs=MessagesController.getGlobalMainSettings();
        String key="axiomgramLocalEmoji."+user.id;
        if(prefs.contains(key))return prefs.getLong(key,0);
        Long fallback=UserObject.getEmojiStatusDocumentId(user);
        return fallback==null?0:fallback;
    }
    public static void choose(BaseFragment f){
        Activity a=f.getParentActivity();
        int slot=f.getCurrentAccount();
        UserConfig cfg=UserConfig.getInstance(slot);
        long uid=cfg.getClientUserId();
        if(a==null||uid<=0||cfg.isPremium())return;
        java.util.ArrayList<TLRPC.EmojiStatus> list=MediaDataController.getInstance(slot).getDefaultEmojiStatuses();
        if(list==null||list.isEmpty()){
            Toast.makeText(a,"Loading emoji. Try again in a moment.",Toast.LENGTH_SHORT).show();
            return;
        }
        GridLayout grid=new GridLayout(a);
        grid.setColumnCount(4);
        grid.setPadding(dp(16),dp(16),dp(16),dp(16));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(a).setTitle("Status emoji")
            .setView(grid).setNegativeButton("Cancel",null)
            .setNeutralButton("Clear",(d,i)->save(slot,uid,0)).create();
        int count=0;
        for(TLRPC.EmojiStatus s:list){
            long id=DialogObject.getEmojiStatusDocumentId(s);
            if(id==0)continue;
            ImageView button=new ImageView(a);
            button.setScaleType(ImageView.ScaleType.CENTER);
            AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emoji=new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(button,dp(30));
            emoji.setCurrentAccount(slot);emoji.set(id,false);
            button.setImageDrawable(emoji);
            button.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
                public void onViewAttachedToWindow(View v){emoji.attach();}
                public void onViewDetachedFromWindow(View v){emoji.detach();}
            });
            button.setSelected(id==status(slot,cfg.getCurrentUser()));
            if(button.isSelected())button.setBackgroundColor(0x443da4ff);
            button.setContentDescription("Status emoji "+(count+1));
            button.setOnClickListener(v->{save(slot,uid,id);dialog.dismiss();});
            grid.addView(button,dp(52),dp(52));
            if(++count==16)break;
        }
        f.showDialog(dialog);
    }
    private static void save(int slot,long uid,long id){
        UserConfig cfg=UserConfig.getInstance(slot);
        if(cfg.getClientUserId()!=uid||cfg.isPremium())return;
        MessagesController.getGlobalMainSettings().edit().putBoolean("axiomLocalOn."+uid,true)
            .putLong("axiomgramLocalEmoji."+uid,id).apply();
        if(cfg.getCurrentUser()!=null)cfg.getCurrentUser().emoji_status=null;
        if(slot==UserConfig.selectedAccount)
            xyz.nextalone.nagram.helper.LocalPremiumStatusHelper.apply(null);
        NotificationCenter.getInstance(slot).postNotificationName(NotificationCenter.userEmojiStatusUpdated,cfg.getCurrentUser());
        NotificationCenter.getInstance(slot).postNotificationName(NotificationCenter.updateInterfaces,MessagesController.UPDATE_MASK_EMOJI_STATUS);
    }
}
