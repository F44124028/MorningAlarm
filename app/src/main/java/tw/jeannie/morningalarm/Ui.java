package tw.jeannie.morningalarm;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.*;

/** 共用的畫面元件，照「Jeannie不拘泥」設計系統。 */
final class Ui {
    static final int PAPER = 0xFFF6EFE6, CARD = 0xFFFFFBF5, LINEN = 0xFFE7DCCD, INK = 0xFF4A3C33, SOFT = 0xFF7A685A,
            CLAY = 0xFFB86F4B, DEEP = 0xFF9A5A3A, TINT = 0xFFF1DCCD, TINT_TEXT = 0xFF8A4A2C, NUMBER = 0xFFF9F0E7, DAY = 0xFFF8E9DE,
            SAGE = 0xFF5F7556, ROSE = 0xFFF3E2DC, ROSE_TEXT = 0xFF8E5548;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final String[] DAYS = {"一", "二", "三", "四", "五", "六", "日"};

    interface Pick { void at(int i); }

    final Context c;
    private final float d;

    Ui(Context c) { this.c = c; d = c.getResources().getDisplayMetrics().density; }

    int dp(float v) { return Math.round(v * d); }

    /** 可捲動的整頁；內容不滿一頁時會撐滿，讓最下面的按鈕留在底部。 */
    LinearLayout page(Activity a) {
        LinearLayout v = column();
        v.setPadding(dp(24), dp(28), dp(24), dp(24));
        ScrollView s = new ScrollView(a);
        s.setFillViewport(true);
        s.setBackgroundColor(PAPER);
        s.addView(v, new ViewGroup.LayoutParams(MATCH, WRAP));
        bars(a, PAPER);
        a.setContentView(s);
        return v;
    }

    static void bars(Activity a, int color) {
        a.getWindow().setStatusBarColor(color);
        int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 27) { a.getWindow().setNavigationBarColor(color); f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; }
        a.getWindow().getDecorView().setSystemUiVisibility(f);
    }

    LinearLayout column() { LinearLayout v = new LinearLayout(c); v.setOrientation(LinearLayout.VERTICAL); return v; }
    LinearLayout row() { LinearLayout v = new LinearLayout(c); v.setGravity(Gravity.CENTER_VERTICAL); return v; }

    LinearLayout card(LinearLayout parent, int top) {
        LinearLayout v = column();
        v.setPadding(dp(24), dp(18), dp(24), dp(18));
        v.setBackground(box(CARD, 14));
        v.setElevation(dp(3));
        if (Build.VERSION.SDK_INT >= 28) { v.setOutlineSpotShadowColor(0xFF4A3C33); v.setOutlineAmbientShadowColor(0xFF4A3C33); }
        add(parent, v, top);
        return v;
    }

    GradientDrawable box(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    GradientDrawable line(int color, int stroke, int radius) {
        GradientDrawable g = box(color, radius);
        g.setStroke(dp(1), stroke);
        return g;
    }

    void add(LinearLayout parent, View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.topMargin = dp(top);
        parent.addView(v, p);
    }

    /** 把後面的東西推到頁面最下方。 */
    void spring(LinearLayout parent) { parent.addView(new View(c), new LinearLayout.LayoutParams(1, dp(16), 1)); }

    static void fill(LinearLayout row, View v) { row.addView(v, new LinearLayout.LayoutParams(0, WRAP, 1)); }

    TextView text(String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setLineSpacing(0, 1.2f);
        return t;
    }

    TextView strong(String s, float sp, int color) { TextView t = text(s, sp, color); t.setTypeface(MEDIUM); return t; }

    /** 每頁一個的手寫大標。字很細，所以加粗一點。 */
    TextView display(String s) {
        TextView t = text(s, 50, CLAY);
        t.setTypeface(c.getResources().getFont(R.font.hand));
        t.getPaint().setFakeBoldText(true);
        t.setLineSpacing(0, 1f);
        return t;
    }

    TextView title(String s, float sp, int color) {
        TextView t = text(s, sp, color);
        t.setTypeface(c.getResources().getFont(R.font.title));
        return t;
    }

    TextView title(String s) { return title(s, 25, INK); }

    private TextView pressable(String s, int color, GradientDrawable bg, View.OnClickListener l) {
        TextView t = strong(s, 16, color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        t.setMinHeight(dp(48));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), bg, box(0xFFFFFFFF, 10)));
        t.setFocusable(true);
        t.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo i) {
                super.onInitializeAccessibilityNodeInfo(v, i);
                i.setClassName("android.widget.Button");
            }
        });
        t.setOnClickListener(l);
        return t;
    }

    TextView primary(String s, View.OnClickListener l) { return pressable(s, CARD, box(DEEP, 10), l); }
    TextView button(String s, View.OnClickListener l) { return pressable(s, INK, line(CARD, LINEN, 10), l); }
    TextView link(String s, int color, View.OnClickListener l) {
        TextView t = pressable(s, color, box(0, 10), l);
        t.setTextSize(15);
        return t;
    }

    /** 可以點的時間數字。 */
    TextView number(int h, int m, float sp, String what, View.OnClickListener l) {
        TextView t = pressable(clock(h, m), TINT_TEXT, box(NUMBER, 10), l);
        t.setTextSize(sp);
        t.setPadding(dp(14), dp(4), dp(14), dp(4));
        t.setContentDescription("更改" + what + "，現在是" + Script.clock(h, m));
        return t;
    }

    static String clock(int h, int m) { return String.format(java.util.Locale.US, "%d:%02d", h, m); }

    LinearLayout pair(View a, View b) {
        LinearLayout r = row();
        r.addView(a, new LinearLayout.LayoutParams(0, WRAP, 1));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
        p.leftMargin = dp(12);
        r.addView(b, p);
        return r;
    }

    LinearLayout days(int mask, Pick l) {
        LinearLayout r = row();
        for (int i = 0; i < 7; i++) {
            final int n = i;
            boolean on = (mask >> i & 1) != 0;
            TextView t = strong(DAYS[i], 15, on ? TINT_TEXT : SOFT);
            t.setGravity(Gravity.CENTER);
            t.setBackground(box(on ? DAY : 0, 10));
            t.setContentDescription("星期" + DAYS[i] + (on ? "，會響" : "，不響"));
            t.setOnClickListener(v -> l.at(n));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), 1);
            p.setMargins(dp(2), 0, dp(2), 0);
            r.addView(t, p);
        }
        return r;
    }

    EditText input(String value, String hint) {
        EditText e = new EditText(c);
        e.setText(value); e.setHint(hint); e.setTextSize(16); e.setTextColor(INK); e.setHintTextColor(SOFT);
        e.setBackground(line(CARD, LINEN, 8));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setMinHeight(dp(48));
        return e;
    }

    Switch toggle(boolean on, String what, CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(c);
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{SAGE, 0xFFFFFBF5}));
        s.setTrackTintList(new ColorStateList(states, new int[]{0xFF7E9474, SOFT}));
        s.setChecked(on);
        s.setMinHeight(dp(48));
        s.setContentDescription(what);
        s.setOnCheckedChangeListener(l);
        return s;
    }

    CheckBox check(String s, boolean on, CompoundButton.OnCheckedChangeListener l) {
        CheckBox b = new CheckBox(c);
        b.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{SAGE, SOFT}));
        b.setText(s); b.setTextSize(16); b.setTextColor(on ? INK : SOFT);
        b.setPadding(dp(8), 0, 0, 0);
        b.setMinHeight(dp(48));
        b.setChecked(on);
        b.setOnCheckedChangeListener(l);
        return b;
    }

    /** 從下面展開的小視窗。回傳放內容的地方。 */
    LinearLayout sheet(Dialog dialog, String title) {
        LinearLayout v = column();
        v.setPadding(dp(24), dp(24), dp(24), dp(24));
        ScrollView s = new ScrollView(c);
        GradientDrawable g = box(CARD, 0);
        g.setCornerRadii(new float[]{dp(14), dp(14), dp(14), dp(14), 0, 0, 0, 0});
        s.setBackground(g);
        s.addView(v);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(s);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setLayout(MATCH, WRAP);
        w.setGravity(Gravity.BOTTOM);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(0.45f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (title != null) add(v, title(title), 0);
        return v;
    }

    TextView wear(String s) {
        TextView t = text(s, 15, TINT_TEXT);
        t.setBackground(box(TINT, 10));
        t.setPadding(dp(16), dp(12), dp(16), dp(12));
        return t;
    }

    void toast(String s) { Toast.makeText(c, s, Toast.LENGTH_LONG).show(); }
}
