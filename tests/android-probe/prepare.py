"""Compile release sources with offline, fixed-account fixtures, without app credentials."""
from pathlib import Path
import sys, shutil
src = Path(sys.argv[1]) / 'TMessagesProj/src/main'
dest = Path('src/main')
for path in ['java/app/exteraless/status/AppearanceSheet.java','java/app/exteraless/status/AxiomBadges.java','res/drawable-nodpi/axiom_pins.webp','java/app/exteraless/status/AxiomCover.java', 'java/org/telegram/messenger/NotificationsService.java',
             'java/org/telegram/utils/glass/GlassSettings.java', 'res/drawable-nodpi/axiom_seaside.jpg']:
    (dest/path).parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(src/path, dest/path)
(dest/'res/values').mkdir(parents=True, exist_ok=True)
(dest/'res/values/icons.xml').write_text('<resources><item type="drawable" name="exteraless_notification">@android:drawable/ic_dialog_info</item></resources>')
fixtures = {
    'messenger/ApplicationLoader': 'public static android.content.Context applicationContext; public static void postInitApplication() {}',
    'messenger/AndroidUtilities': 'public static void runOnUIThread(Runnable r){ new android.os.Handler(android.os.Looper.getMainLooper()).post(r); } public static void runOnUIThread(Runnable r,long delay){new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(r,delay);} public static boolean addToClipboard(CharSequence text){return true;} public static int dp(float v){return (int)v;}',
    'messenger/UserConfig': 'public boolean isPremium(){return false;} public static java.util.List<Long> getLoggedInAccountIds(){return java.util.Arrays.asList(9000000000L,9000000001L);} private long uid; public static UserConfig getInstance(int slot){UserConfig u=new UserConfig(); u.uid=9000000000L+slot;return u;} public long getClientUserId(){return uid;}',
    'messenger/ImageLoader': 'public static android.graphics.Bitmap loadBitmap(String path,android.net.Uri uri,float w,float h,boolean scale){return android.graphics.BitmapFactory.decodeFile(path);}',
    'ui/ActionBar/BaseFragment': 'public android.app.Activity activity; public int slot; public int getCurrentAccount(){return slot;} public android.app.Activity getParentActivity(){return activity;} public org.telegram.messenger.UserConfig getUserConfig(){return org.telegram.messenger.UserConfig.getInstance(slot);} public void showDialog(android.app.Dialog dialog){dialog.show();} public void startActivityForResult(android.content.Intent i,int request){}'
}
for path, body in fixtures.items():
    folder, name = path.rsplit('/',1)
    dst = dest / ('java/org/telegram/' + path + '.java')
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_text('package org.telegram.' + folder.replace('/','.') + '; public class ' + name + ' { ' + body + ' }')

badge=dest/'java/app/exteraless/status/AxiomBadges.java'
badge.write_text(badge.read_text().replace('org.telegram.ui.ActionBar.AlertDialog','android.app.AlertDialog'))
