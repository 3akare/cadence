package local.cadence;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.concurrent.*;

// Only the worker touches native sessions. Main-thread identity checks reject
// late results after cancellation, editor changes, and service shutdown.
final class Recorder {
    static final String[] LANG={"English","Español","Italiano","Português"};
    interface Listener {
        void preview(String text);
        void finished(String text,String error);
    }
    private final Context context;
    private final Listener listener;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private long model;
    private static class Take { volatile boolean stop, cancel; }
    private Take active;

    Recorder(Context context,Listener listener) {
        this.context=context;
        this.listener=listener;
    }
    boolean running() { return active!=null; }
    void start(int language) {
        cancel();
        Take take=new Take();
        active=take;
        worker.execute(()->record(take,language));
    }
    void stop() { if (active!=null) active.stop=true; }
    void cancel() {
        if (active!=null) active.cancel=true;
        active=null;
    }
    void close() {
        cancel();
        worker.execute(()->{ if(model!=0) Engine.unload(model); });
        worker.shutdown();
    }
    private void preview(Take take,String value) {
        ui.post(()->{ if(active==take && !take.stop) listener.preview(value); });
    }
    private ByteBuffer asset(String name) throws IOException {
        try (AssetFileDescriptor fd=context.getAssets().openFd(name);
             FileInputStream file=new FileInputStream(fd.getFileDescriptor())) {
            return file.getChannel().map(FileChannel.MapMode.READ_ONLY,fd.getStartOffset(),fd.getLength());
        }
    }
    private void record(Take take,int selected) {
        AudioRecord mic=null;
        long session=0;
        String result="", error="No speech detected. Try again.";
        try {
            if (take.cancel) return;
            if (model==0) model=Engine.load(asset("en"),asset("vad"));
            if (model==0) throw new IllegalStateException();
            session=Engine.start(model,selected);
            if (session==0) throw new IllegalStateException();
            if (take.cancel || take.stop) return;
            int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_FLOAT);
            mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_FLOAT,Math.max(128000,min));
            mic.startRecording();
            if (mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException();
            preview(take,"Listening…");
            Engine decoder=new Engine();
            float[] pcm=new float[1600];
            int total=0;
            while (!take.cancel && !take.stop && total<16000*120) {
                int n=mic.read(pcm,0,pcm.length,AudioRecord.READ_BLOCKING);
                if (n<=0) throw new IllegalStateException();
                total+=n;
                String live=decoder.update(session,pcm,n);
                if (!live.isEmpty()) preview(take,live);
            }
            mic.stop();
            if (!take.cancel) result=decoder.update(session,null,0);
        } catch (RuntimeException | IOException ex) {
            error="Couldn’t dictate. Check microphone access and try again.";
        } finally {
            if (mic!=null) mic.release();
            if (session!=0) Engine.close(session);
            String finalText=result, message=error;
            ui.post(()->{
                if (active!=take) return;
                active=null;
                listener.finished(finalText,message);
            });
        }
    }
}
