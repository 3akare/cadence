package local.cadence;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.InputMethod;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.SurroundingText;
import android.widget.*;
import static android.view.WindowManager.LayoutParams.*;
import static local.cadence.Style.*;

// Android 13+. No event subscriptions, accessibility tree, or clipboard reads.
public final class Floating extends AccessibilityService implements Recorder.Listener {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Recorder recorder=new Recorder(this,this);
    private WindowManager wm;
    private SharedPreferences prefs;
    private Style style;
    private View overlay;
    private WindowManager.LayoutParams params;
    private TextView transcript;
    private Button done;
    private Draft draft;
    private Selection selected;
    private boolean explicitDone, connected, holding;
    private int language;
    private String error;
    private final Runnable check=this::refresh;

    @Override public InputMethod onCreateInputMethod() {
        return new InputMethod(this) {
            @Override public void onStartInput(EditorInfo info,boolean restart) {
                super.onStartInput(info,restart);
                clear();
                main.post(check);
            }
            @Override public void onFinishInput() {
                clear();
                super.onFinishInput();
            }
        };
    }
    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        wm=getSystemService(WindowManager.class);
        prefs=getSharedPreferences("settings",0);
        style=new Style(this);
        connected=true;
        refresh();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() { clear(); }
    @Override public boolean onUnbind(Intent intent) {
        connected=false;
        clear();
        return super.onUnbind(intent);
    }
    @Override public void onDestroy() {
        connected=false;
        clear();
        recorder.close();
        super.onDestroy();
    }
    private boolean eligible() {
        InputMethod method=getInputMethod();
        if (!connected || method==null || !method.getCurrentInputStarted()) return false;
        EditorInfo info=method.getCurrentInputEditorInfo();
        return info!=null && Engine.allowed(info.inputType) && method.getCurrentInputConnection()!=null;
    }
    private boolean available() {
        return eligible() && !Voice.visible &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED &&
            getSystemService(PowerManager.class).isInteractive() &&
            !getSystemService(KeyguardManager.class).isKeyguardLocked() &&
            wm.getCurrentWindowMetrics().getWindowInsets().isVisible(WindowInsets.Type.ime());
    }
    // Query system geometry only while there is a supported editor. The inset
    // stays observable when the mic is detached, including keyboard reopen.
    private void refresh() {
        main.removeCallbacks(check);
        if (!eligible()) { clear(); return; }
        if (!available()) clear();
        else if (overlay==null) render();
        else if (!dragging && !holding) position();
        main.postDelayed(check,recorder.running()?220:overlay==null?750:450);
    }
    private void remove() {
        holding=false;
        if (overlay!=null) wm.removeViewImmediate(overlay);
        dragging=false;
        overlay=null;
        transcript=null;
        done=null;
    }
    private void clear() {
        main.removeCallbacks(check);
        recorder.cancel();
        draft=null;
        selected=null;
        explicitDone=false;
        error=null;
        remove();
    }
    private void reset() {
        clear();
        main.post(check);
    }
    private void start() {
        if (!available() || recorder.running()) { reset(); return; }
        language=prefs.getInt("language",0);
        recorder.start(language);
        render();
    }
    // Request zero characters on both sides and keep only the selected range.
    private static final class Selection {
        final String value;
        final int offset;
        Selection(String value,int offset) { this.value=value; this.offset=offset; }
        boolean matches(Selection other) {
            return other!=null && offset==other.offset && value.equals(other.value);
        }
    }
    private Selection selection() {
        InputMethod.AccessibilityInputConnection field=getInputMethod().getCurrentInputConnection();
        if (field==null) return null;
        SurroundingText range=field.getSurroundingText(0,0,0);
        if (range==null) return null;
        int a=Math.min(range.getSelectionStart(),range.getSelectionEnd());
        int b=Math.max(range.getSelectionStart(),range.getSelectionEnd());
        if (a<0 || b<=a || b>range.getText().length() || b-a>8000) return null;
        String value=range.getText().subSequence(a,b).toString();
        return value.trim().isEmpty()?null:new Selection(value,range.getOffset()+a);
    }
    private void copy() {
        if (draft==null || !available()) { reset(); return; }
        ClipData clip=ClipData.newPlainText("Cadence",Output.clean(draft.current()));
        PersistableBundle options=new PersistableBundle();
        options.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
        clip.getDescription().setExtras(options);
        getSystemService(ClipboardManager.class).setPrimaryClip(clip);
        reset();
    }
    private void insert() {
        if (draft==null || !available()) { reset(); return; }
        InputMethod.AccessibilityInputConnection field=getInputMethod().getCurrentInputConnection();
        if (selected!=null && !selected.matches(selection())) {
            draft=null;
            selected=null;
            error="Selection changed. Select the text again.";
            render();
            return;
        }
        if (field!=null && !draft.current().isEmpty()) field.commitText(Output.clean(draft.current()),1,null);
        reset();
    }
    @Override public void preview(String live) {
        if (holding && overlay instanceof ImageButton && live.equals("Listening…")) {
            overlay.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            overlay.setContentDescription("Listening. Release to finish or slide left to cancel");
            overlay.setScaleX(1.12f);
            overlay.setScaleY(1.12f);
            return;
        }
        if (transcript==null) return;
        transcript.setText(Output.clean(live));
        transcript.post(()->{
            if (transcript!=null && recorder.running() && transcript.getLayout()!=null)
                transcript.scrollTo(0,Math.max(0,transcript.getLayout().getHeight()-transcript.getLineHeight()*2));
        });
    }
    @Override public void finished(String text,String message) {
        if (!available()) { reset(); return; }
        draft=new Draft(text,language==0);
        if (draft.requested && draft.original.isEmpty()) {
            selected=selection();
            if (selected!=null) draft=new Draft(selected.value,draft.mode);
        }
        if (draft.current().isEmpty()) {
            error=text.isEmpty()?message:"Select up to 8,000 characters in an editable field or dictate before the command.";
            draft=null;
        } else if (draft.quickInsert(explicitDone,prefs.getBoolean("review",true))) {
            insert();
            return;
        }
        render();
    }
    private void render() {
        remove();
        boolean idle=!recorder.running() && draft==null && error==null;
        int size=style.dp(54);
        if (idle) {
            ImageButton mic=new ImageButton(this);
            mic.setContentDescription("Tap or hold to dictate");
            mic.setImageResource(R.drawable.mic);
            GradientDrawable bg=style.box(INK);
            bg.setShape(GradientDrawable.OVAL);
            bg.setStroke(style.dp(2),LIME);
            mic.setBackground(bg);
            mic.setOnClickListener(v->start());
            mic.setOnTouchListener(new Drag());
            overlay=mic;
        } else {
            LinearLayout panel=style.column(12);
            panel.setBackground(style.box(INK));
            String title=error!=null?"Cadence":draft==null?"●  "+Recorder.LANG[language]:
                draft.edited?draft.mode.label:"Full dictation";
            if (draft!=null && language==0) {
                // Each tool starts with the original draft, so edits never compound.
                HorizontalScrollView strip=new HorizontalScrollView(this);
                LinearLayout tools=new LinearLayout(this);
                for (Draft.Mode mode:Draft.Mode.values()) {
                    boolean active=mode==(draft.edited?draft.mode:Draft.Mode.TEXT);
                    Button tool=style.button(mode.label,active?LIME:INK,active?INK:WHITE,v->{
                        draft=new Draft(draft.original,mode);
                        draft.edited=mode!=Draft.Mode.TEXT;
                        render();
                    });
                    tool.setTextSize(14);
                    tool.setPadding(style.dp(10),0,style.dp(10),0);
                    tools.addView(tool,WRAP_CONTENT,style.dp(48));
                    if (active) strip.post(()->strip.scrollTo(Math.max(0,tool.getRight()-strip.getWidth()),0));
                }
                strip.addView(tools);
                style.add(panel,strip,0);
                if (!draft.canSwitch() && draft.mode==Draft.Mode.GRAMMAR)
                    style.add(panel,style.label("No basic corrections found",13,LIME),0);
            } else style.add(panel,style.label(title,13,LIME),0);
            transcript=style.label(error!=null?error:draft==null?"Preparing microphone…":Output.clean(draft.current()),16,WHITE);
            transcript.setLines(draft==null?2:3);
            transcript.setMovementMethod(new android.text.method.ScrollingMovementMethod());
            style.add(panel,transcript,2);
            LinearLayout row=new LinearLayout(this);
            action(row,error!=null?"Close":draft==null?"Cancel":"Discard",false,v->reset());
            if (recorder.running()) {
                done=action(row,prefs.getBoolean("review",true)?"Review":"Finish & insert",true,v->{
                    explicitDone=true;
                    done.setEnabled(false);
                    done.setText("Finishing…");
                    recorder.stop();
                });
                if (explicitDone) {
                    done.setEnabled(false);
                    done.setText("Finishing…");
                    transcript.setText("Finishing dictation…");
                }
            } else if (draft!=null) {
                action(row,"Copy",false,v->copy());
                action(row,selected==null?"Insert":"Replace",true,v->insert());
            }
            style.add(panel,row,6);
            overlay=panel;
        }
        params=new WindowManager.LayoutParams(idle?size:style.dp(360),idle?size:WRAP_CONTENT,
            TYPE_ACCESSIBILITY_OVERLAY,FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCH_MODAL|FLAG_SECURE,
            PixelFormat.TRANSLUCENT);
        params.setFitInsetsTypes(0);
        params.gravity=Gravity.TOP|Gravity.LEFT;
        params.setTitle("Cadence");
        position();
        wm.addView(overlay,params);
    }
    private Button action(LinearLayout row,String label,boolean accent,View.OnClickListener click) {
        Button b=style.button(label,accent?LIME:INK,accent?INK:WHITE,click);
        row.addView(b,new LinearLayout.LayoutParams(0,style.dp(48),accent?1.3f:1));
        return b;
    }

    private boolean dragging;
    private int minX,maxX,minY,maxY;
    private void position() {
        WindowMetrics m=wm.getCurrentWindowMetrics();
        Insets edges=m.getWindowInsets().getInsets(WindowInsets.Type.systemBars()|
            WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
        int gap=style.dp(8);
        minX=edges.left+gap;
        minY=edges.top+gap;
        int right=m.getBounds().width()-edges.right-gap;
        int bottom=m.getBounds().height()-edges.bottom-gap;
        boolean idle=overlay instanceof ImageButton;
        int width=idle?style.dp(54):Math.min(style.dp(360),Math.max(1,right-minX));
        overlay.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        maxX=Math.max(minX,right-width);
        maxY=Math.max(minY,bottom-overlay.getMeasuredHeight());
        int x=minX+Math.round((maxX-minX)*(idle?prefs.getFloat("x",1f):0.5f));
        int y=idle?minY+Math.round((maxY-minY)*prefs.getFloat("y",1f)):maxY;
        if (params.x==x && params.y==y && params.width==width) return;
        params.x=x;
        params.y=y;
        params.width=width;
        if (overlay.isAttachedToWindow()) wm.updateViewLayout(overlay,params);
    }
    private final class Drag implements View.OnTouchListener {
        private float x,y;
        private int left,top;
        private boolean moved;
        private View target;
        private final Runnable hold=()->{
            if (target==null || target!=overlay || moved || recorder.running() || !available()) return;
            holding=true;
            language=prefs.getInt("language",0);
            GradientDrawable bg=style.box(0xffa12d38);
            bg.setShape(GradientDrawable.OVAL);
            bg.setStroke(style.dp(3),WHITE);
            target.setBackground(bg);
            recorder.start(language);
        };
        public boolean onTouch(View v,MotionEvent event) {
            float dx=event.getRawX()-x,dy=event.getRawY()-y;
            switch(event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x=event.getRawX(); y=event.getRawY();
                    left=params.x; top=params.y; moved=false;
                    target=v;
                    main.postDelayed(hold,300);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (holding) {
                        if (dx < -style.dp(62)) {
                            v.performHapticFeedback(HapticFeedbackConstants.REJECT);
                            reset();
                        }
                        return true;
                    }
                    if (Math.hypot(dx,dy)>ViewConfiguration.get(Floating.this).getScaledTouchSlop()) moved=true;
                    if (moved) {
                        params.x=Math.max(minX,Math.min(maxX,left+(int)dx));
                        params.y=Math.max(minY,Math.min(maxY,top+(int)dy));
                        dragging=true;
                        wm.updateViewLayout(v,params);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    main.removeCallbacks(hold);
                    target=null;
                    if (holding) {
                        holding=false;
                        if (dx < -style.dp(62) || !available()) { reset(); return true; }
                        explicitDone=true;
                        recorder.stop();
                        render();
                        return true;
                    }
                    dragging=false;
                    if (!moved) v.performClick();
                    else prefs.edit().putFloat("x",(params.x-minX)/(float)Math.max(1,maxX-minX))
                        .putFloat("y",(params.y-minY)/(float)Math.max(1,maxY-minY)).apply();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    main.removeCallbacks(hold);
                    target=null;
                    if (holding) reset();
                    dragging=false;
                    break;
            }
            return true;
        }
    }
}
