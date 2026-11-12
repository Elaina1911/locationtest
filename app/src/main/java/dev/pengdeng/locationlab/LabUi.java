package dev.pengdeng.locationlab;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared native styling; sizes are density independent. */
final class LabUi {
    static final int INK = Color.rgb(24, 42, 51), MUTED = Color.rgb(98, 115, 124);
    static final int ACCENT = Color.rgb(13, 112, 105), PALE = Color.rgb(229, 244, 240);
    private final Activity activity;
    LabUi(Activity activity) { this.activity = activity; }
    int dp(int n) { return Math.round(n * activity.getResources().getDisplayMetrics().density); }
    GradientDrawable background(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    LinearLayout column() { LinearLayout v = new LinearLayout(activity); v.setOrientation(LinearLayout.VERTICAL); return v; }
    LinearLayout page() {
        LinearLayout body = column(); body.setPadding(dp(20), dp(20), dp(20), dp(28));
        ScrollView scroll = new ScrollView(activity); scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(244, 247, 249)); scroll.addView(body);
        activity.setContentView(scroll);
        scroll.post(() -> {
            android.view.WindowInsetsController controller=scroll.getWindowInsetsController();
            int light=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if(controller!=null)controller.setSystemBarsAppearance(light,light);
        });
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        scroll.requestApplyInsets(); return body;
    }
    TextView text(LinearLayout parent, String value, int sp, int color) {
        TextView t = new TextView(activity); t.setText(value); t.setTextSize(sp); t.setTextColor(color);
        t.setLineSpacing(dp(3), 1); t.setPadding(0, dp(5), 0, dp(7)); parent.addView(t); return t;
    }
    void header(LinearLayout parent, String title, String subtitle) {
        TextView heading = text(parent, title, 29, INK); heading.setTypeface(null, Typeface.BOLD);
        text(parent, subtitle, 13, MUTED);
    }
    LinearLayout card(LinearLayout parent) {
        LinearLayout card = column(); card.setPadding(dp(18), dp(15), dp(18), dp(17));
        card.setBackground(background(Color.WHITE, 20));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(14);
        parent.addView(card, p); return card;
    }
    TextView section(LinearLayout parent, String value) {
        TextView t = text(parent, value, 19, INK); t.setTypeface(null, Typeface.BOLD); return t;
    }
    Button button(LinearLayout parent, String title, boolean primary, View.OnClickListener listener) {
        Button b = new Button(activity); b.setText(title); b.setTextSize(15); b.setAllCaps(false);
        b.setTextColor(primary ? Color.WHITE : ACCENT); b.setBackgroundTintList(null);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(primary?0x40FFFFFF:0x200D7069),background(primary ? ACCENT : PALE,13),background(Color.WHITE,13)));
        b.setPadding(dp(12), dp(10), dp(12), dp(10)); b.setMinHeight(dp(50));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(9);
        parent.addView(b, p); b.setOnClickListener(listener); return b;
    }
    Button action(LinearLayout parent,String title,String description,boolean primary,View.OnClickListener listener) {
        Button button=button(parent,title,primary,listener); actionText(button,title,description,primary);
        button.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);
        button.setMinHeight(dp(68)); return button;
    }
    void actionText(Button button,String title,String description,boolean primary) {
        String text=title+"\n"+description;
        android.text.SpannableString styled=new android.text.SpannableString(text);
        styled.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,title.length(),0);
        styled.setSpan(new android.text.style.RelativeSizeSpan(0.78f),title.length()+1,text.length(),0);
        styled.setSpan(new android.text.style.ForegroundColorSpan(primary?Color.rgb(215,241,236):MUTED),title.length()+1,text.length(),0);
        button.setText(styled); button.setContentDescription(title+"："+description);
    }
    TextView notice(LinearLayout parent) {
        TextView text=text(parent,"",14,INK); text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        return text;
    }
    void message(TextView view,String kind,String title,String body) {
        String text=title+(body==null||body.isEmpty()?"":"\n"+body);
        if (text.contentEquals(view.getText())) return;
        int bg="error".equals(kind)?Color.rgb(255,235,232):"warning".equals(kind)?Color.rgb(255,246,221):"success".equals(kind)?PALE:Color.rgb(237,242,247);
        int fg="error".equals(kind)?Color.rgb(154,44,32):"warning".equals(kind)?Color.rgb(128,83,9):"success".equals(kind)?ACCENT:INK;
        android.text.SpannableString styled=new android.text.SpannableString(text);
        styled.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,title.length(),0);
        view.setBackground(background(bg,12));view.setTextColor(fg);view.setPadding(dp(13),dp(12),dp(13),dp(12));view.setText(styled);
    }
    LinearLayout row(LinearLayout parent) {
        LinearLayout row = new LinearLayout(activity); row.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2)); return row;
    }
    void nav(LinearLayout parent, String selected, Runnable location, Runnable device, Runnable diagnostics) {
        LinearLayout nav = row(parent); String[] labels = {"定位", "设备", "诊断"}; Runnable[] actions = {location, device, diagnostics};
        for (int i = 0; i < labels.length; i++) {
            final Runnable action = actions[i]; Button b = new Button(activity); b.setText(labels[i]);
            b.setAllCaps(false); b.setTextColor(labels[i].equals(selected) ? ACCENT : MUTED);
            b.setBackground(background(labels[i].equals(selected) ? PALE : Color.TRANSPARENT, 12));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1); p.topMargin = dp(12);
            nav.addView(b, p); b.setOnClickListener(v -> action.run());
        }
    }
}
