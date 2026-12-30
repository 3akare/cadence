package local.cadence;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.concurrent.*;

// Both Android services share one native model and a serial decoder.
// Audio capture runs independently so cold model loads cannot clip speech.
final class Recorder {
    static final String[] LANG={"English","Español","Italiano","Português"};
    interface Listener {
        void preview(String text);
        void finished(String text,String error);
    }
    private final Context context;
    private final Listener listener;
    private static final ExecutorService capture=Executors.newSingleThreadExecutor();
    private static final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> eviction;
    private static long model;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private AudioPipe active;

    Recorder(Context context,Listener listener) {
        this.context=context;
        this.listener=listener;
    }
    boolean running() { return active!=null; }
    void start(int language) {
        cancel();
        AudioPipe take=new AudioPipe();
        active=take;
        String words=context.getSharedPreferences("settings",0).getString("words","");
        capture.execute(()->record(take));
        worker.execute(()->decode(take,language,words));
    }
    void stop() { if (active!=null) active.stopped=true; }
    void cancel() {
        if (active!=null) active.cancel();
        active=null;
    }
    void close() { cancel(); }
    private void preview(AudioPipe take,String value) {
        ui.post(()->{ if(active==take && !take.stopped) listener.preview(value); });
    }
    private ByteBuffer asset(String name) throws IOException {
        try (AssetFileDescriptor fd=context.getAssets().openFd(name);
             FileInputStream file=new FileInputStream(fd.getFileDescriptor())) {
            return file.getChannel().map(FileChannel.MapMode.READ_ONLY,fd.getStartOffset(),fd.getLength());
        }
    }
    private void record(AudioPipe take) {
        AudioRecord mic=null;
        try {
            if (take.cancelled || take.stopped) return;
            int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_FLOAT);
            mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_FLOAT,Math.max(128000,min));
            if (take.cancelled || take.stopped) return;
            mic.startRecording();
            if (mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException();
            preview(take,"Listening…");
            int total=0;
            while (!take.cancelled && !take.stopped && total<16000*120) {
                float[] pcm=new float[1600];
                int n=mic.read(pcm,0,pcm.length,AudioRecord.READ_BLOCKING);
                if (n<=0) throw new IllegalStateException();
                total+=n;
                if (!take.offer(n==pcm.length?pcm:java.util.Arrays.copyOf(pcm,n))) break;
            }
        } catch (RuntimeException ex) {
            take.failed=true;
        } finally {
            try { if (mic!=null) mic.release(); }
            finally { take.finish(); }
        }
    }

    private void decode(AudioPipe take,int selected,String words) {
        long session=0;
        String result="", error="No speech detected. Try again.";
        try {
            if (take.cancelled) return;
            if (eviction!=null) eviction.cancel(false);
            if (model==0) model=Engine.load(asset("en"),asset("vad"));
            if (model==0) throw new IllegalStateException();
            if (take.cancelled) return;
            session=Engine.start(model,selected);
            if (session==0) throw new IllegalStateException();
            if (!words.isEmpty()) Engine.vocabulary(session,words.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Engine decoder=new Engine();
            String last="";
            while (!take.cancelled) {
                float[] pcm=take.read();
                if (pcm==null) break;
                String live=decoder.update(session,pcm,pcm.length);
                if (!take.stopped && !live.isEmpty() && !live.equals(last)) {
                    last=live;
                    preview(take,live);
                }
            }
            if (take.failed) throw new IllegalStateException();
            if (!take.cancelled) result=decoder.update(session,null,0);
        } catch (RuntimeException | IOException | InterruptedException ex) {
            take.cancel();
            error="Couldn’t complete dictation. Check microphone access or try a shorter take.";
        } finally {
            if (session!=0) Engine.close(session);
            if (eviction!=null) eviction.cancel(false);
            eviction=worker.schedule(()->{
                if (model!=0) Engine.unload(model);
                model=0;
            },60,TimeUnit.SECONDS);
            String finalText=result, message=error;
            ui.post(()->{
                if (active!=take) return;
                active=null;
                listener.finished(finalText,message);
            });
        }
    }
}
