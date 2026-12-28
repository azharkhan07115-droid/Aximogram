package app.exteraless.status;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.*;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.WeakHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;

/** Local header artwork only. Never modifies the account's Telegram avatar. */
public final class AxiomCover {
    public static final int PICK = 28461;
    private static final int DEFAULT = 0, CUSTOM = 1, NONE = 2;
    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static Store store;
    private static Bitmap bundled;
    private static final WeakHashMap<View,AxiomCover> views = new WeakHashMap<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix = new Matrix();
    private final RectF bounds = new RectF();
    private Bitmap bitmap;
    private BitmapShader shader;
    private long owner, viewer;
    private int slot;
    private int generation;

    private static final class Store extends SQLiteOpenHelper {
        Store(Context context) { super(context, "axiom_covers.db", null, 1); }
        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE covers(uid INTEGER PRIMARY KEY, mode INTEGER NOT NULL, image BLOB)");
        }
        @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            throw new IllegalStateException("Unsupported cover database version");
        }
    }

    private static SQLiteDatabase database() {
        if (store == null) store = new Store(ApplicationLoader.applicationContext);
        return store.getWritableDatabase();
    }

    private static Bitmap defaultImage() {
        if (bundled == null) bundled = BitmapFactory.decodeResource(
            ApplicationLoader.applicationContext.getResources(), R.drawable.axiom_seaside);
        return bundled;
    }

    private static Bitmap read(long uid) {
        try (Cursor c = database().rawQuery("SELECT mode,image FROM covers WHERE uid=?",
                new String[]{Long.toString(uid)})) {
            if (c.moveToFirst()) {
                if (c.getInt(0) == NONE) return null;
                byte[] data = c.getBlob(1);
                if (data != null) {
                    Bitmap image = BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (image != null) return image;
                }
            }
            return defaultImage();
        }
    }

    public void bind(View view, int account) {
        bindProfile(view,account,UserConfig.getInstance(account).getClientUserId());
    }

    public void bindProfile(View view,int account,long id) {
        if (view == null) return;
        long active = UserConfig.getInstance(account).getClientUserId();
        if (viewer == active && owner == id && slot == account && views.get(view) == this) return;
        views.put(view, this);
        owner = id; viewer = active;
        slot = account;
        set(view, null);
        int token = ++generation;
        if (active <= 0 || id <= 0) return;
        IO.execute(() -> {
            try {
                if (active != id && !UserConfig.getLoggedInAccountIds().contains(id)) return;
                Bitmap image = read(id);
                AndroidUtilities.runOnUIThread(() -> {
                    if (generation == token && views.get(view) == this &&
                            UserConfig.getInstance(account).getClientUserId() == active) set(view, image);
                });
            } catch (RuntimeException | OutOfMemoryError ignored) {
                // A failed decode leaves the native profile background visible.
            }
        });
    }

    private static Bitmap safePhoto(Uri uri) throws IOException {
        android.content.ContentResolver resolver=ApplicationLoader.applicationContext.getContentResolver();
        java.io.File tmp=java.io.File.createTempFile("profile_",".img",ApplicationLoader.applicationContext.getCacheDir());
        try{
            try(java.io.InputStream input=resolver.openInputStream(uri);
                java.io.OutputStream output=new java.io.FileOutputStream(tmp)){
                if(input==null)throw new IOException();
                byte[] bytes=new byte[16384];
                int count=0,n;
                while((n=input.read(bytes))!=-1){
                    count+=n;
                    if(count>5000000)throw new IOException();
                    output.write(bytes,0,n);
                }
            }
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(tmp.getPath(),opts);
            if(opts.outWidth<=0 || opts.outHeight<=0 || opts.outWidth>12000 || opts.outHeight>12000 ||
               (long)opts.outWidth*opts.outHeight>40000000L ||
               !("image/png".equals(opts.outMimeType)||"image/jpeg".equals(opts.outMimeType)||"image/webp".equals(opts.outMimeType)))throw new IOException();
            return ImageLoader.loadBitmap(tmp.getPath(),null,1280,960,true);
        }finally{tmp.delete();}
    }

    private void set(View view, Bitmap image) {
        bitmap = image;
        shader = image == null ? null : new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        paint.setShader(shader);
        view.invalidate();
    }

    public void draw(Canvas canvas, int width, int height, boolean card, boolean dark) {
        if (bitmap == null || shader == null || width <= 0 || height <= 0 ||
                UserConfig.getInstance(slot).getClientUserId() != viewer) return;
        float x = card ? AndroidUtilities.dp(12) : 0;
        float y = card ? AndroidUtilities.dp(2) : 0;
        bounds.set(x, y, width - x, height - (card ? AndroidUtilities.dp(10) : 0));
        if (bounds.isEmpty()) return;
        float radius = card ? AndroidUtilities.dp(22) : 0;
        float scale = Math.max(bounds.width()/bitmap.getWidth(), bounds.height()/bitmap.getHeight());
        matrix.setScale(scale,scale);
        matrix.postTranslate(bounds.centerX() - bitmap.getWidth()*scale*.5f,
                bounds.centerY() - bitmap.getHeight()*scale*.5f);
        shader.setLocalMatrix(matrix);
        paint.setShader(shader);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setShader(null);
        paint.setColor(dark ? 0x8008192D : 0x85FFFFFF);
        canvas.drawRoundRect(bounds, radius, radius, paint);
    }

    public static void choose(BaseFragment fragment) {
        Activity a = fragment.getParentActivity();
        if (a == null || a.isFinishing()) return;
        int account = fragment.getCurrentAccount();
        long id = fragment.getUserConfig().getClientUserId();
        if (id <= 0) return;
        IO.execute(() -> {
            try (Cursor c = database().rawQuery("SELECT mode FROM covers WHERE uid=?",
                    new String[]{String.valueOf(id)})) {
                int selected = c.moveToFirst() ? c.getInt(0) : DEFAULT;
                Bitmap preview = selected==CUSTOM ? read(id) : null;
                AndroidUtilities.runOnUIThread(() -> {
                    if (fragment.getParentActivity() != a || a.isFinishing() || a.isDestroyed()
                            || fragment.getUserConfig().getClientUserId() != id) return;
                    fragment.showDialog(new AppearanceSheet(a,false,selected,preview,which -> {
                                if(fragment.getUserConfig().getClientUserId()!=id)return;
                                if (which != CUSTOM) {
                                    save(account, id, which, null);
                                    return;
                                }
                                try {
                                    Intent picker = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                                        .addCategory(Intent.CATEGORY_OPENABLE)
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                    fragment.startActivityForResult(picker, PICK);
                                } catch (RuntimeException ex) { toast("Could not open the photo picker"); }
                            }));
                });
            } catch (RuntimeException | OutOfMemoryError ex) { toast("Could not load background settings"); }
        });
    }

    public static void picked(BaseFragment fragment, long expectedId, int result, Intent data) {
        if (result != Activity.RESULT_OK || data == null || expectedId <= 0 ||
                fragment.getUserConfig().getClientUserId() != expectedId) return;
        Uri uri = data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            toast("Choose an image from Photos or Files");
            return;
        }
        save(fragment.getCurrentAccount(), expectedId, CUSTOM, uri);
    }

    private static void save(int account, long uid, int mode, Uri uri) {
        IO.execute(() -> {
            try {
                if (UserConfig.getInstance(account).getClientUserId() != uid) return;
                Bitmap image = null;
                byte[] jpeg = null;
                if (mode == CUSTOM) {
                    Bitmap decoded = safePhoto(uri);
                    if (decoded == null) throw new IOException();
                    float factor = Math.min(1f, 1280f / Math.max(decoded.getWidth(), decoded.getHeight()));
                    image = Bitmap.createScaledBitmap(decoded, Math.max(1,Math.round(decoded.getWidth()*factor)),
                            Math.max(1,Math.round(decoded.getHeight()*factor)), true);
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    if (!image.compress(Bitmap.CompressFormat.JPEG, 87, out) || out.size() > 1500000)
                        throw new IOException();
                    jpeg = out.toByteArray();
                } else if (mode == DEFAULT) {
                    image = defaultImage();
                }
                if (UserConfig.getInstance(account).getClientUserId() != uid) return;
                SQLiteDatabase db = database();
                if (mode == DEFAULT) {
                    db.delete("covers","uid=?",new String[]{String.valueOf(uid)});
                } else {
                    ContentValues row = new ContentValues();
                    row.put("uid", uid);
                    row.put("mode", mode);
                    row.put("image", jpeg);
                    db.replaceOrThrow("covers", null, row);
                }
                Bitmap ready = image;
                AndroidUtilities.runOnUIThread(() -> {
                    if (UserConfig.getInstance(account).getClientUserId() != uid) return;
                    publish(uid, ready);
                    toast("Profile background saved on this device");
                });
            } catch (IOException | RuntimeException | OutOfMemoryError error) {
                toast("Choose a valid JPG, PNG or WebP up to 5 MB.");
            }
        });
    }

    private static void publish(long id, Bitmap image) {
        for (java.util.Map.Entry<View,AxiomCover> entry : views.entrySet()) {
            View view = entry.getKey();
            AxiomCover cover = entry.getValue();
            if (view != null && cover.owner == id) {
                cover.generation++;
                cover.set(view, image);
            }
        }
    }

    public static void clear(long id) {
        if (id <= 0) return;
        AndroidUtilities.runOnUIThread(() -> publish(id, null));
        IO.execute(() -> {
            try { database().delete("covers", "uid=?", new String[]{String.valueOf(id)}); }
            catch (RuntimeException ignored) { }
        });
    }

    private static void toast(String text) {
        AndroidUtilities.runOnUIThread(() -> Toast.makeText(ApplicationLoader.applicationContext,
                text, Toast.LENGTH_SHORT).show());
    }
}
