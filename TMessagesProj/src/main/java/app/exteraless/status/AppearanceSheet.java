package app.exteraless.status;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import org.telegram.messenger.R;
import static org.telegram.messenger.AndroidUtilities.dp;

/** A preview is staged until the user commits a choice. */
public final class AppearanceSheet extends Dialog {
    public interface Choice { void pick(int value); }
    private final Activity host;
    private final boolean glass;
    private final LinearLayout body;
    private final TextView[] options;
    private final TextView note, action, lens;
    private final ImageView photo;
    private final Bitmap currentPhoto;
    private final String[] names;
    private int selection;
    private final int ink=0xfff6f8ff, muted=0xffb9cbe0, gold=0xfff1d7a6;
    private GradientDrawable surface(int a,int b,int radius,int stroke){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1),stroke);
        return g;
    }
    private TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(host);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif-medium",bold?Typeface.BOLD:Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        return t;
    }
    private LinearLayout.LayoutParams row(int height,int space){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));
        lp.topMargin=dp(space);
        return lp;
    }

    public AppearanceSheet(Activity host,boolean glass,int initial,Bitmap custom,Choice callback){
        super(host,android.R.style.Theme_Material_Dialog);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        this.host=host; this.glass=glass; currentPhoto=custom;
        names=glass?new String[]{"Off","Silk","Crystal","Prism"}:new String[]{"Seaside","My photo","None"};
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setGravity(Gravity.BOTTOM);
        w.setDimAmount(.52f);
        w.setWindowAnimations(android.R.style.Animation_Dialog);
        setCanceledOnTouchOutside(true);
        ScrollView scroll=new ScrollView(host);
        scroll.setPadding(dp(10),dp(12),dp(10),dp(14));
        body=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(18),dp(12),dp(18),dp(18));
        body.setBackground(surface(0xff21344c,0xff0a1222,30,0x40ffffff));
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        setContentView(scroll);
        View handle=new View(host);
        handle.setBackground(surface(0x65ffffff,0x50ffffff,3,0));
        body.addView(handle,new LinearLayout.LayoutParams(dp(38),dp(4)));
        TextView title=label(glass?"Liquid Glass":"Profile background",22,ink,true);
        body.addView(title,row(-2,16));

        FrameLayout scene=new FrameLayout(host);
        scene.setBackground(surface(0xff254565,0xff0c2036,21,0));
        scene.setClipToOutline(true);
        body.addView(scene,row(138,16));
        photo=new ImageView(host);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setImageResource(R.drawable.axiom_seaside);
        scene.addView(photo,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(host);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x10001122,0x70001122}));
        scene.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        lens=label(glass?"Message":"Your profile",15,ink,true);
        lens.setPadding(dp(16),dp(8),dp(16),dp(8));
        lens.setShadowLayer(3,0,1,0x99001024);
        FrameLayout.LayoutParams lensLp=new FrameLayout.LayoutParams(glass?-1:-2,dp(46),Gravity.CENTER);
        lensLp.setMargins(dp(24),0,dp(24),0);
        scene.addView(lens,lensLp);
        if(glass){
            lens.setGravity(Gravity.CENTER_VERTICAL);
            lens.setCompoundDrawablesWithIntrinsicBounds(null,null,host.getDrawable(android.R.drawable.ic_menu_send),null);
        }
        LinearLayout strip=new LinearLayout(host);
        strip.setBackground(surface(0x60020812,0x44010914,20,0x18ffffff));
        strip.setPadding(dp(3),dp(3),dp(3),dp(3));
        body.addView(strip,row(-2,16));
        options=new TextView[names.length];
        for(int i=0;i<names.length;i++){
            final int which=i;
            TextView option=options[i]=label(names[i],13,muted,false);
            option.setMinHeight(dp(50));
            option.setFocusable(true);
            option.setOnClickListener(v->select(which));
            strip.addView(option,new LinearLayout.LayoutParams(0,-2,1));
        }
        note=label("",14,muted,false);
        note.setMinHeight(dp(46));
        body.addView(note,row(-2,6));
        action=label("Apply",16,0xff261e13,true);
        action.setMinHeight(dp(52));
        action.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22000000),
            surface(0xffffeac0,0xffdab479,19,0x77ffffff),null));
        action.setOnClickListener(v->{
            dismiss();
            if(!host.isFinishing()&&!host.isDestroyed())callback.pick(selection);
        });
        body.addView(action,row(-2,6));
        TextView cancel=label("Cancel",14,muted,false);
        cancel.setMinHeight(dp(48));
        cancel.setOnClickListener(v->cancel());
        body.addView(cancel,row(-2,2));
        select(Math.max(0,Math.min(names.length-1,initial)));
    }
    @Override public void show(){
        super.show();
        getWindow().setLayout(Math.min(dp(510),host.getResources().getDisplayMetrics().widthPixels),-2);
    }
    private void select(int n){
        selection=n;
        for(int i=0;i<options.length;i++){
            boolean active=i==n;
            TextView t=options[i];
            t.setSelected(active);
            t.setTextColor(active?gold:muted);
            t.setBackground(active?surface(0xff36495e,0xff27364c,17,0x88f1d7a6):null);
        }
        if(glass){
            note.setText(new String[]{"Solid surfaces without glass","A light tint with soft edges","Frosted controls with a defined rim","Deep refraction and brighter highlights"}[n]);
            int[] start={0xff17263c,0x66345576,0xaa6594bd,0xd390b7df};
            int[] end={0xff17263c,0x99101f36,0x98203853,0xb2213c58};
            int[] rim={0,0x45ffffff,0x99ffffff,0xeeffffff};
            lens.setBackground(surface(start[n],end[n],n==0?12:24,rim[n]));
            if(Build.VERSION.SDK_INT>=31)photo.setRenderEffect(n==0?null:android.graphics.RenderEffect.createBlurEffect(dp(n*2),dp(n*2),Shader.TileMode.CLAMP));
            action.setText(n==0?"Turn off glass":"Apply "+names[n]);
        }else{
            photo.setVisibility(n==2||n==1&&currentPhoto==null?View.INVISIBLE:View.VISIBLE);
            if(n==0)photo.setImageResource(R.drawable.axiom_seaside);
            if(n==1&&currentPhoto!=null)photo.setImageBitmap(currentPhoto);
            lens.setText(n==1&&currentPhoto==null?"Choose a photo":"Your profile");
            note.setText(new String[]{"Restore the original seaside cover","JPG, PNG or WebP · Up to 5 MB","Use the standard profile background"}[n]);
            action.setText(new String[]{"Use Seaside",currentPhoto==null?"Choose photo":"Replace photo","Remove background"}[n]);
        }
        lens.animate().cancel();
        lens.setScaleX(.97f);lens.setScaleY(.97f);
        lens.animate().scaleX(1).scaleY(1).setDuration(180).start();
    }
}
