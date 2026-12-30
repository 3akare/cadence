package local.cadence;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class Style {
    static final int INK=0xff103d33, LIME=0xffbef4a5, PAPER=0xfff5f6f0, MUTED=0xff526861, WHITE=0xffffffff;
    final Context c;
    Style(Context context) { c=context; }
    int dp(int n) { return Math.round(n*c.getResources().getDisplayMetrics().density); }
    GradientDrawable box(int color) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(20));
        return bg;
    }
    TextView label(String text,int size,int color) {
        TextView t=new TextView(c);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(0,dp(4),0,dp(4));
        return t;
    }
    Button button(String text,int background,int foreground,View.OnClickListener action) {
        Button b=new Button(c);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(16);
        b.setTextColor(foreground);
        b.setTypeface(Typeface.create("sans-serif-medium",0));
        b.setBackground(box(background));
        b.setStateListAnimator(null);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(6),dp(4),dp(6),dp(4));
        b.setOnClickListener(action);
        return b;
    }
    LinearLayout column(int pad) {
        LinearLayout l=new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(PAPER);
        int p=dp(pad);
        l.setPadding(p,p,p,p);
        return l;
    }
    void add(LinearLayout l,View v,int gap) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(gap);
        l.addView(v,p);
    }
}
