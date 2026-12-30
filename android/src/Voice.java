package local.cadence;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.inputmethodservice.InputMethodService;
import android.media.*;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.concurrent.*;
import static local.cadence.Style.*;

public class Voice extends InputMethodService {
    private static final String[] LANG={"English","Español","Italiano","Português"};
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private long model;
    private int language;
    private TextView text;
    private Button primary,secondary,lang;
    private String draft="";
    private static class Take { volatile boolean stop, cancel; }
    private Take active;

    public boolean onEvaluateFullscreenMode() { return false; }
    public View onCreateInputView() {
        Style s=new Style(this);
        LinearLayout panel=s.column(14);
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=s.label("Cadence",23,INK);
        brand.setTypeface(android.graphics.Typeface.SERIF);
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        language=getSharedPreferences("settings",0).getInt("language",0);
        lang=s.button(LANG[language],WHITE,INK,v->{
            PopupMenu choices=new PopupMenu(this,v);
            for (int i=0;i<LANG.length;i++) choices.getMenu().add(0,i,i,LANG[i]);
            choices.setOnMenuItemClickListener(item->{
                language=item.getItemId();
                lang.setText(LANG[language]);
                getSharedPreferences("settings",0).edit().putInt("language",language).apply();
                return true;
            });
            choices.show();
        });
        header.addView(lang,s.dp(112),-2);
        s.add(panel,header,0);
        text=s.label("",18,INK);
        text.setLines(3);
        text.setMovementMethod(new android.text.method.ScrollingMovementMethod());
        s.add(panel,text,6);
        LinearLayout actions=new LinearLayout(this);
        secondary=s.button("Switch",WHITE,INK,v->{
            if (active!=null || !draft.isEmpty()) reset();
            else getSystemService(InputMethodManager.class).showInputMethodPicker();
        });
        primary=s.button("Start",INK,LIME,v->act());
        actions.addView(secondary,new LinearLayout.LayoutParams(0,s.dp(56),1));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,s.dp(56),1.5f);
        p.leftMargin=s.dp(10);
        actions.addView(primary,p);
        s.add(panel,actions,10);
        reset();
        return panel;
    }

    private boolean safe() {
        EditorInfo info=getCurrentInputEditorInfo();
        return info!=null && Engine.allowed(info.inputType) &&
            !getSystemService(android.app.KeyguardManager.class).isDeviceLocked();
    }
    private boolean permission() {
        return checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    private void reset() {
        if (active!=null) active.cancel=true;
        active=null;
        draft="";
        if (text==null) return;
        boolean enabled=safe();
        text.setText(!enabled?"Dictation unavailable in this field.":permission()?"Tap Start to dictate offline.":"Allow microphone access in Cadence.");
        text.scrollTo(0,0);
        lang.setEnabled(enabled);
        primary.setEnabled(enabled);
        primary.setAlpha(enabled?1f:0.4f);
        primary.setText(permission()?"Start":"Setup");
        secondary.setText("Switch");
    }
    public void onStartInput(EditorInfo info,boolean restarting) { super.onStartInput(info,restarting); reset(); }
    public void onStartInputView(EditorInfo info,boolean restarting) { super.onStartInputView(info,restarting); reset(); }
    public void onFinishInputView(boolean finishing) { reset(); super.onFinishInputView(finishing); }
    public void onFinishInput() { reset(); super.onFinishInput(); }
    public void onWindowHidden() { reset(); super.onWindowHidden(); }
    public void onDestroy() {
        reset();
        worker.execute(()->{ if(model!=0) Engine.unload(model); });
        worker.shutdown();
        super.onDestroy();
    }
    private void act() {
        if (!safe()) { reset(); return; }
        if (active!=null) {
            active.stop=true;
            primary.setEnabled(false);
            primary.setText("Finishing…");
        } else if (!draft.isEmpty()) {
            InputConnection field=getCurrentInputConnection();
            if (field!=null && field.commitText(draft,1)) reset();
            else text.setText("Couldn’t insert. Tap Insert to retry.");
        } else if (!permission()) {
            startActivity(new Intent(this,Setup.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            Take take=new Take();
            active=take;
            int selected=language;
            lang.setEnabled(false);
            primary.setText("Stop");
            secondary.setText("Cancel");
            text.setText("Preparing microphone…");
            worker.execute(()->record(take,selected));
        }
    }

    private ByteBuffer asset(String name) throws IOException {
        try (AssetFileDescriptor fd=getAssets().openFd(name);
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
            ui.post(()->{ if(active==take) text.setText("Listening…"); });
            Engine decoder=new Engine();
            float[] pcm=new float[1600];
            int total=0;
            while (!take.cancel && !take.stop && total<16000*120) {
                int n=mic.read(pcm,0,pcm.length,AudioRecord.READ_BLOCKING);
                if (n<=0) throw new IllegalStateException();
                total+=n;
                String live=decoder.update(session,pcm,n);
                if (!live.isEmpty()) ui.post(()->{
                    if (active==take) {
                        text.setText(live);
                        text.post(()->{ if(active==take && text.getLayout()!=null)
                            text.scrollTo(0,Math.max(0,text.getLayout().getHeight()-text.getLineHeight()*3)); });
                    }
                });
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
                reset();
                if (!safe()) return;
                if (finalText.isEmpty()) { text.setText(message); return; }
                draft=finalText;
                text.setText(draft);
                primary.setText("Insert");
                secondary.setText("Discard");
                lang.setEnabled(false);
            });
        }
    }
}
