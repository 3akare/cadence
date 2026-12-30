package local.cadence;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import static android.Manifest.permission.RECORD_AUDIO;
import static local.cadence.Style.*;

public class Setup extends Activity {
    Button mic, keyboard, picker;
    InputMethodManager manager;
    public void onCreate(Bundle state) {
        super.onCreate(state);
        manager=getSystemService(InputMethodManager.class);
        Style s=new Style(this);
        ScrollView scroll=new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);
            return insets;
        });
        LinearLayout page=s.column(24);
        scroll.addView(page);
        ImageView mark=new ImageView(this);
        mark.setImageResource(R.drawable.mark);
        page.addView(mark,s.dp(64),s.dp(64));
        TextView title=s.label("Cadence",44,INK);
        title.setTypeface(Typeface.SERIF);
        s.add(page,title,12);
        s.add(page,s.label("Offline voice keyboard",20,INK),0);
        s.add(page,s.label("Speak, review your words, then tap Insert. Audio stays on this phone. Cadence saves no recordings or transcript history.",16,MUTED),8);
        mic=s.button("",INK,WHITE,v->{
            if (checkSelfPermission(RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
                if (getPreferences(0).getBoolean("asked",false) && !shouldShowRequestPermissionRationale(RECORD_AUDIO)) {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));
                } else {
                    getPreferences(0).edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{RECORD_AUDIO},1);
                }
            }
        });
        keyboard=s.button("",WHITE,INK,v->startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        picker=s.button("3   Choose Cadence",LIME,INK,v->manager.showInputMethodPicker());
        s.add(page,mic,24);
        s.add(page,keyboard,10);
        s.add(page,picker,10);
        s.add(page,s.label("Android warns that keyboards can see what you type. Cadence checks the field type and never requests surrounding text.",14,MUTED),10);
        s.add(page,s.label("Try it here",21,INK),24);
        EditText test=new EditText(this);
        test.setHint("Tap here, then tap Start");
        test.setTextColor(INK);
        test.setHintTextColor(MUTED);
        test.setGravity(Gravity.TOP);
        test.setMinLines(3);
        test.setBackground(s.box(WHITE));
        int p=s.dp(16);
        test.setPadding(p,p,p,p);
        test.setSaveEnabled(false);
        test.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        s.add(page,test,8);
        s.add(page,s.label("Use Switch to return to your usual keyboard.\n\nPowered by TinyASR and Blood  ·  0.1",14,MUTED),12);
        setContentView(scroll);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    protected void onResume() {
        super.onResume();
        boolean granted=checkSelfPermission(RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        mic.setText(granted?"✓   Microphone allowed":"1   Allow microphone");
        mic.setEnabled(!granted);
        boolean enabled=false;
        for (InputMethodInfo info:manager.getEnabledInputMethodList())
            if (getPackageName().equals(info.getPackageName())) enabled=true;
        keyboard.setText(enabled?"✓   Keyboard enabled":"2   Enable Cadence in Settings");
        picker.setEnabled(enabled);
        picker.setAlpha(enabled?1f:0.5f);
    }
}
