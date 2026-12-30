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
    Button mic, keyboard, picker, floating;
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
        boolean supported=getResources().getBoolean(R.bool.supports_float);
        s.add(page,s.label(supported?"Speak over your usual keyboard":"Offline voice keyboard",20,INK),0);
        s.add(page,s.label("Your voice stays on this phone. Cadence saves no recordings or transcript history.",16,MUTED),8);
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
        picker=s.button("Choose Cadence keyboard",LIME,INK,v->manager.showInputMethodPicker());
        s.add(page,mic,24);
        android.content.SharedPreferences prefs=getSharedPreferences("settings",0);
        if (supported) {
            floating=s.button("",LIME,INK,v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
            s.add(page,s.label("To show the mic, enable Cadence floating mic in Accessibility. This gives Cadence access to the active editor so it can insert text. Standalone editing commands request the selected text only. Cadence never reads the clipboard.",15,MUTED),12);
            s.add(page,floating,8);
            s.add(page,s.label("Keep your usual keyboard selected. Tap to start or hold until the mic grows, then speak. Release to finish or slide left while holding to cancel. Drag immediately to reposition.",15,MUTED),8);
            Switch review=new Switch(this);
            review.setText("Review before inserting");
            review.setTextColor(INK);
            review.setMinHeight(s.dp(48));
            review.setChecked(prefs.getBoolean("review",true));
            review.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("review",on).apply());
            s.add(page,review,8);
            Button language=s.button("Language  ·  "+Recorder.LANG[prefs.getInt("language",0)],WHITE,INK,v->{
                new android.app.AlertDialog.Builder(this).setTitle("Dictation language")
                    .setItems(Recorder.LANG,(dialog,index)->{
                        prefs.edit().putInt("language",index).apply();
                        ((Button)v).setText("Language  ·  "+Recorder.LANG[index]);
                    }).show();
            });
            s.add(page,language,4);
        }
        s.add(page,s.label("Personal vocabulary",21,INK),20);
        s.add(page,s.label("Add names or uncommon terms to guide recognition. Saved on this phone only.",15,MUTED),4);
        s.add(page,s.button("Edit vocabulary",WHITE,INK,v->{
            EditText words=new EditText(this);
            words.setHint("One name or term per line");
            words.setMinLines(3);
            words.setMaxLines(7);
            words.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1000)});
            words.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            words.setText(prefs.getString("words",""));
            new android.app.AlertDialog.Builder(this).setTitle("Personal vocabulary").setView(words)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->
                    prefs.edit().putString("words",words.getText().toString().trim()).apply()).show();
        }),8);
        s.add(page,s.label("English voice commands",21,INK),20);
        s.add(page,s.label("Finish with “summarize my rant”, “turn it into a list” or “turn it into a lettered list”. Review the result before inserting.",15,MUTED),4);
        if (supported) s.add(page,s.label("To edit existing text, select it, tap the floating mic and say “correct the grammar”. Review basic fixes, then tap Copy or Replace.",15,MUTED),6);
        s.add(page,s.label("Voice keyboard"+(supported?"  ·  optional":""),20,INK),22);
        s.add(page,s.label("Use this mode without Accessibility. Tap Switch to go back to your usual keyboard.",15,MUTED),4);
        s.add(page,keyboard,10);
        s.add(page,picker,10);
        s.add(page,s.label("Android warns that keyboards can see what you type. Cadence checks the field type and never requests surrounding text.",14,MUTED),10);
        s.add(page,s.label("Try it here",21,INK),24);
        EditText test=new EditText(this);
        test.setHint("Tap here to try dictation");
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
        s.add(page,s.label("Powered by TinyASR and Blood  ·  0.3",14,MUTED),12);
        setContentView(scroll);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    protected void onResume() {
        super.onResume();
        boolean granted=checkSelfPermission(RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        mic.setText(granted?"✓   Microphone allowed":"1   Allow microphone");
        mic.setEnabled(!granted);
        if (floating!=null) {
            boolean on=false;
            android.view.accessibility.AccessibilityManager accessibility=getSystemService(android.view.accessibility.AccessibilityManager.class);
            for (android.accessibilityservice.AccessibilityServiceInfo service:accessibility.getEnabledAccessibilityServiceList(-1)) {
                if (getPackageName().equals(service.getResolveInfo().serviceInfo.packageName)) on=true;
            }
            floating.setText(on?"✓   Floating mic enabled":"2   Open Accessibility settings");
        }
        boolean enabled=false;
        for (InputMethodInfo info:manager.getEnabledInputMethodList())
            if (getPackageName().equals(info.getPackageName())) enabled=true;
        keyboard.setText(enabled?"✓   Keyboard enabled":"Enable voice keyboard");
        picker.setEnabled(enabled);
        picker.setAlpha(enabled?1f:0.5f);
    }
}
