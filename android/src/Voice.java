package local.cadence;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import static local.cadence.Recorder.LANG;
import static local.cadence.Style.*;

public class Voice extends InputMethodService implements Recorder.Listener {
    static boolean visible;
    private final Recorder recorder=new Recorder(this,this);
    private int language;
    private TextView text;
    private Button primary,secondary,lang;
    private String draft="";
    private Draft result;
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
            if (result!=null) {
                result.edited=!result.edited;
                showDraft();
                return;
            }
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
            if (recorder.running() || !draft.isEmpty()) reset();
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
        recorder.cancel();
        draft="";
        result=null;
        if (text==null) return;
        boolean enabled=safe();
        text.setText(!enabled?"Dictation unavailable in this field.":permission()?"Tap Start to dictate offline.":"Allow microphone access in Cadence.");
        text.scrollTo(0,0);
        lang.setText(LANG[language]);
        lang.setEnabled(enabled);
        primary.setEnabled(enabled);
        primary.setAlpha(enabled?1f:0.4f);
        primary.setText(permission()?"Start":"Setup");
        secondary.setText("Switch");
    }
    public void onStartInput(EditorInfo info,boolean restarting) { super.onStartInput(info,restarting); reset(); }
    public void onStartInputView(EditorInfo info,boolean restarting) { super.onStartInputView(info,restarting); visible=true; reset(); }
    public void onFinishInputView(boolean finishing) { visible=false; reset(); super.onFinishInputView(finishing); }
    public void onFinishInput() { reset(); super.onFinishInput(); }
    public void onWindowHidden() { visible=false; reset(); super.onWindowHidden(); }
    public void onDestroy() {
        reset();
        visible=false;
        recorder.close();
        super.onDestroy();
    }
    private void act() {
        if (!safe()) { reset(); return; }
        if (recorder.running()) {
            recorder.stop();
            primary.setEnabled(false);
            primary.setText("Finishing…");
        } else if (!draft.isEmpty()) {
            InputConnection field=getCurrentInputConnection();
            if (field!=null && field.commitText(Output.clean(draft),1)) reset();
            else text.setText("Couldn’t insert. Tap Insert to retry.");
        } else if (!permission()) {
            startActivity(new Intent(this,Setup.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {

            lang.setEnabled(false);
            primary.setText("Stop");
            secondary.setText("Cancel");
            text.setText("Preparing microphone…");
            recorder.start(language);
        }
    }

    public void preview(String live) {
        text.setText(Output.clean(live));
        text.post(()->{ if(recorder.running() && text.getLayout()!=null)
            text.scrollTo(0,Math.max(0,text.getLayout().getHeight()-text.getLineHeight()*3)); });
    }
    public void finished(String finalText,String message) {
        reset();
        if (!safe()) return;
        if (finalText.isEmpty()) { text.setText(message); return; }
        result=new Draft(finalText,language==0);
        if (result.current().isEmpty()) {
            result=null;
            text.setText("Dictate your message first. Use the floating mic for selected text.");
            return;
        }
        showDraft();
    }
    private void showDraft() {
        draft=Output.clean(result.current());
        text.scrollTo(0,0);
        text.setText(draft);
        primary.setText("Insert");
        secondary.setText("Discard");
        lang.setEnabled(result.canSwitch());
        if (result.canSwitch()) lang.setText(result.edited?"Full text":result.mode.label);
    }
}
