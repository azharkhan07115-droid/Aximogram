package org.telegram.ui;

import android.app.Activity;
import android.content.Intent;
import android.media.*;
import android.net.Uri;
import android.view.Surface;
import android.view.View;
import android.widget.Toast;
import java.nio.*;
import java.util.concurrent.ArrayBlockingQueue;
import org.telegram.messenger.voip.*;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoFrame;
import org.webrtc.audio.WebRtcAudioRecord;

public final class CallStudio {
    private static final int PICK = 26541;
    private static volatile CallStudio current;
    private long account;
    private boolean ready;
    private final java.util.ArrayDeque<Integer> waiting = new java.util.ArrayDeque<>();
    private boolean active() {
        return current==this && service==VoIPService.getSharedInstance() && service.groupCall!=null
            && !host.isFinishing() && !host.isDestroyed();
    }
    private void load() {
        account=org.telegram.messenger.UserConfig.getInstance(service.getAccount()).getClientUserId();
        CallSettings.read(account, values -> {
            if (!active()) return;
            blink=values[0]==1;
            videoSound=values[1]==1;
            effect=values[2];
            ready=true;
            if(blink) pulse.run();
            while(active() && !waiting.isEmpty()) action(waiting.removeFirst());
        });
    }
    private void save() {
        if(active() && ready) CallSettings.write(account,blink,videoSound,effect);
    }
    private final Activity host;
    private final VoIPService service;
    private final View icon;
    private boolean pendingVideo, picking, blink;
    private volatile boolean videoSound = true;
    private volatile int effect;
    private volatile Clip clip;
    private int phase, previousEffect = -1;
    private final short[] delay = new short[8192];
    private CallStudio(Activity activity, View mic, VoIPService owner) {
        host = activity;
        icon = mic;
        service = owner;
    }

    public static void menu(Activity activity, View mic, int id) {
        VoIPService owner = VoIPService.getSharedInstance();
        if (owner == null || owner.groupCall == null) return;
        if (current == null || current.service != owner || current.icon != mic) {
            close();
            current = new CallStudio(activity, mic, owner);
            WebRtcAudioRecord.callProcessor = current::process;
            current.load();
        }
        if(current.ready) current.action(id);
        else if(current.waiting.size()<4) current.waiting.addLast(id);
    }

    private void toast(String s) { Toast.makeText(host,s,Toast.LENGTH_SHORT).show(); }
    private final Runnable pulse = new Runnable() {
        public void run() {
            if(!blink || !active()) return;
            icon.setAlpha(service.isMicMute() ? 1f : icon.getAlpha() == 1f ? .45f : 1f);
            icon.postDelayed(this,450);
        }
    };
    private void action(int id) {
        if (id == 811) {
            blink = !blink; save();
            icon.removeCallbacks(pulse);
            icon.setAlpha(1f);
            if (blink) pulse.run();
            toast(blink ? "Mic blink on" : "Mic blink off");
        } else if (id == 812) {
            String[] options = {"Normal","Robot","Echo"};
            new android.app.AlertDialog.Builder(host).setTitle("Voice effect")
                .setSingleChoiceItems(options,effect,(d,i)->{ effect=i; save(); d.dismiss(); }).show();
        } else if (id == 813) {
            videoSound = !videoSound; save();
            Clip c=clip;
            if(c!=null && c.video) safely(c::volume);
            toast(videoSound ? "Video sound on" : "Video sound off");
        } else if (id == 816) {
            stop();
        } else {
            pendingVideo = id == 815;
            if (pendingVideo && host.checkSelfPermission(android.Manifest.permission.CAMERA)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                host.requestPermissions(new String[]{android.Manifest.permission.CAMERA},104);
                toast("After granting permission, select Play Local Video again");
                return;
            }
            picking = true;
            try {
                host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType(pendingVideo ? "video/*" : "audio/*"),PICK);
            } catch (RuntimeException e) { picking=false; toast("File picker unavailable"); }
        }
    }
    public static boolean result(int code,int status,Intent data) {
        if (code != PICK) return false;
        CallStudio s = current;
        if (s == null || !s.picking) return true;
        s.picking=false;
        if (status == Activity.RESULT_OK && data != null && data.getData()!=null &&
                s.active()) {
            Uri uri=data.getData();
            boolean video=s.pendingVideo;
            new android.app.AlertDialog.Builder(s.host).setTitle("Share with this call?")
                .setMessage((video ? "Uses the camera track. If already live, your camera returns after playback. Otherwise the track stops automatically. " : "") +
                    "You hear playback locally. Unmute to send file sound instead of your mic. Your live mic returns after playback. Stop in the call menu.")
                .setPositiveButton("Share",(d,i)->{
                    if (!s.active()) return;
                    if(video && s.service.getVideoState(true)==Instance.VIDEO_STATE_ACTIVE) {
                        s.toast("Stop screen sharing first"); return;
                    }
                    s.stop();
                    try {
                        s.clip=s.new Clip(video);
                        s.clip.start(uri);
                    } catch(RuntimeException e) { s.stop(); s.toast("Player unavailable"); }
                }).setNegativeButton("Cancel",null).show();
        }
        return true;
    }
    public static void close() {
        CallStudio s=current;
        if (s==null) return;
        s.stop();
        current=null;
        WebRtcAudioRecord.callProcessor=null;
        s.icon.removeCallbacks(s.pulse);
        s.icon.setAlpha(1f);
    }
    private void stop() {
        Clip c=clip;
        if(c==null)return;
        if(c.openedTrack && service==VoIPService.getSharedInstance()) {
            c.openedTrack=false;
            safely(()->service.setVideoState(false,Instance.VIDEO_STATE_INACTIVE));
        }
        clip=null;
        c.release();
    }
    private void process(ByteBuffer b,int rate,int channels) {
        if(current!=this || service!=VoIPService.getSharedInstance() || rate<=0 || channels<1 || channels>2) return;
        boolean muted=service.isMicMute();
        Clip c=clip;
        int fx=effect;
        if(muted || previousEffect!=fx || c!=null && (!c.video || videoSound)) {
            if(previousEffect==2) java.util.Arrays.fill(delay,(short)0);
            phase=0;
            previousEffect=muted || c!=null && (!c.video || videoSound) ? -1 : fx;
        }
        if(!muted && c==null && fx==0)return;
        b.order(ByteOrder.LITTLE_ENDIAN);
        for(int i=0;i+2*channels<=b.capacity();i+=2*channels) {
            short sample=c==null?0:c.next(rate);
            if(muted){for(int j=0;j<channels;j++)b.putShort(i+2*j,(short)0);continue;}
            if(c!=null && (!c.video || videoSound)) {
                short v=sample;
                for(int j=0;j<channels;j++) b.putShort(i+j*2,v);
            } else if(fx!=0) {
                int v=b.getShort(i);
                int idx=phase & 8191;
                if(fx==1) v=((phase/Math.max(1,rate/150))&1)==0?v:-v;
                else { int original=v; v=(v*2+delay[idx])/3; delay[idx]=(short)original; }
                phase++;
                for(int j=0;j<channels;j++) b.putShort(i+2*j,(short)v);
            }
        }
    }

    private static void safely(Runnable task) {
        try { task.run(); } catch(RuntimeException e){org.telegram.messenger.FileLog.e(e);}
    }
    private final class Clip {
        final boolean video;
        boolean openedTrack;
        volatile boolean sentFrame, audioRead;
        boolean warned;
        void volume() {
            float level=video && !videoSound ? 0f : 1f;
            player.setVolume(level,level);
        }
        final MediaPlayer player=new MediaPlayer();
        SurfaceTextureHelper texture;
        Surface surface;
        final ArrayBlockingQueue<short[]> queue=new ArrayBlockingQueue<>(10);
        volatile int sourceRate=48000;
        volatile boolean playing;
        volatile long position;
        final Runnable monitor=new Runnable(){
            public void run(){
                if(clip!=Clip.this || !playing)return;
                if(!active() || (video && service.getVideoState(false)==Instance.VIDEO_STATE_INACTIVE)){stop();return;}
                try { position=player.getCurrentPosition(); }
                catch(IllegalStateException e){ fail();return; }
                if(position>4000 && video && !sentFrame){
                    stop();toast("No video frames. Check camera access and call video permissions.");return;
                }
                if(position>3000 && !warned && !audioRead && !service.isMicMute() && (!video || videoSound)){
                    warned=true;toast("Playing locally • No call audio input detected");
                }
                org.telegram.messenger.AndroidUtilities.runOnUIThread(this,40);
            }
        };
        Thread decoder;
        short[] block;
        int cursor, fraction;
        Clip(boolean v){video=v;}
        void fail(){ host.runOnUiThread(()->{if(clip==this){stop();toast("Cannot play this file");}}); }
        void start(Uri uri) {
            try {
                if(video) {
                    texture=SurfaceTextureHelper.create("CallFile",VideoCapturerDevice.getEglBase().getEglBaseContext());
                    surface=new Surface(texture.getSurfaceTexture());
                    player.setSurface(surface);
                    player.setOnVideoSizeChangedListener((p,w,h)->{if(clip==this && w>0 && h>0){
                        double scale=Math.min(1d,1280d/Math.max(w,h));
                        texture.setTextureSize(Math.max(2,((int)(w*scale))&~1),Math.max(2,((int)(h*scale))&~1));
                    }});
                    texture.startListening(frame->{
                        if(clip!=this)return;
                        VideoFrame.I420Buffer copy;
                        try { copy=frame.getBuffer().toI420(); }
                        catch(RuntimeException e){fail();return;}
                        if(copy!=null) {
                            synchronized(CallStudio.class) {
                                if(clip==this) { clearFrame(); replacement=copy; }
                                else copy.release();
                            }
                        }
                    });
                }
                player.setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build());
                volume();
                player.setDataSource(host,uri);
                player.setOnErrorListener((p,w,e)->{fail();return true;});
                player.setOnCompletionListener(p->{if(clip==this)stop();});
                player.setOnPreparedListener(p->{
                    if(clip!=this)return;
                    if(!active()){stop();return;}
                    try {
                        if(video && service.getVideoState(false)!=Instance.VIDEO_STATE_ACTIVE){
                            if(host.checkSelfPermission(android.Manifest.permission.CAMERA)
                                    != android.content.pm.PackageManager.PERMISSION_GRANTED) { fail(); return; }
                            openedTrack=true;
                            service.createCaptureDevice(false);
                            service.setupCaptureDevice(false,!service.isMicMute());
                            if(service.getVideoState(false)!=Instance.VIDEO_STATE_ACTIVE){
                                stop();toast("Video track unavailable in this call");return;
                            }
                        }
                        volume();
                        decoder=new Thread(()->decode(uri),"CallFileAudio");
                        decoder.start();
                        p.start();
                        playing=true; monitor.run();
                        toast(service.isMicMute() ? "Playing locally • Unmute to share sound" :
                            video && !videoSound ? "Sharing video • File sound off" : "Playing file • Stop in call menu");
                    } catch(RuntimeException e){fail();}
                });
                player.prepareAsync();
            } catch(Exception e){fail();}
        }
        void release(){
            playing=false; org.telegram.messenger.AndroidUtilities.cancelRunOnUIThread(monitor);
            if(decoder!=null)decoder.interrupt();
            clearFrame();
            safely(player::release);
            if(surface!=null)safely(surface::release);
            if(texture!=null){safely(texture::stopListening);safely(texture::dispose);}
        }
        short next(int rate) {
            if(!playing)return 0;
            while(block==null || cursor>=block.length){
                if(block!=null)cursor-=block.length;
                block=queue.poll();
                if(block==null){cursor=0;return 0;}
            }
            if(!audioRead && !service.isMicMute())audioRead=true;
            short v=block[cursor];
            fraction+=sourceRate; cursor+=fraction/rate; fraction%=rate;
            return v;
        }
        void decode(Uri uri) {
            MediaExtractor ex=null;
            MediaCodec codec=null;
            try {
                ex=new MediaExtractor();
                ex.setDataSource(host,uri,null);
                for(int t=0;t<ex.getTrackCount();t++){
                    MediaFormat fmt=ex.getTrackFormat(t);
                    String mime=fmt.getString(MediaFormat.KEY_MIME);
                    if(mime==null || !mime.startsWith("audio/"))continue;
                    ex.selectTrack(t);
                    codec=MediaCodec.createDecoderByType(mime);
                    codec.configure(fmt,null,null,0);codec.start();
                    MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                    boolean eof=false;
                    while(clip==this && !Thread.interrupted()){
                        int in=eof?-1:codec.dequeueInputBuffer(5000);
                        if(in>=0){
                            int size=ex.readSampleData(codec.getInputBuffer(in),0);
                            eof=size<0;
                            codec.queueInputBuffer(in,0,Math.max(0,size),eof?0:ex.getSampleTime(),eof?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
                            if(!eof)ex.advance();
                        }
                        int out=codec.dequeueOutputBuffer(info,5000);
                        if(out<0)continue;
                        if(info.size>0){
                            MediaFormat output=codec.getOutputFormat();
                            sourceRate=output.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                            int ch=output.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                            ByteBuffer pcm=codec.getOutputBuffer(out).order(ByteOrder.LITTLE_ENDIAN);
                            short[] mono=new short[info.size/(2*ch)];
                            for(int i=0;i<mono.length;i++){
                                int sum=0;
                                for(int j=0;j<ch;j++)sum+=pcm.getShort();
                                mono[i]=(short)(sum/ch);
                            }
                            if(mono.length>0) {
                                long ahead = info.presentationTimeUs/1000 - position;
                                while(clip==this && ahead>120) {
                                    Thread.sleep(10);
                                    ahead=info.presentationTimeUs/1000-position;
                                }
                                if(ahead>=-120 && clip==this) {
                                    if(!queue.offer(mono)){queue.poll();queue.offer(mono);}
                                }
                            }
                        }
                        codec.releaseOutputBuffer(out,false);
                        if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                    }
                    return;
                }
                if(!video)fail();
            }catch(Exception e){if(clip==this)fail();}
            finally{if(codec!=null)safely(codec::release);if(ex!=null)safely(ex::release);}
        }
    }
    private static VideoFrame.I420Buffer replacement;
    private static synchronized void clearFrame(){
        if(replacement!=null)replacement.release();
        replacement=null;
    }
    public static synchronized boolean share(org.webrtc.CapturerObserver target,long time) {
        CallStudio owner=current;
        if(owner==null || owner.service!=VoIPService.getSharedInstance())return false;
        Clip c=owner.clip;
        if(c==null || !c.video)return false;
        // Suppress live camera frames while waiting for the first decoded frame.
        if(replacement==null)return true;
        c.sentFrame=true;
        target.onFrameCaptured(new VideoFrame(replacement,0,time));
        return true;
    }
}
