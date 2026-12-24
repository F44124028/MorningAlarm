package tw.jeannie.morningalarm;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.LocalDate;

/** 主畫面：今天、鬧鐘、設定三個分頁，選單固定在下方。 */
public class MainActivity extends Activity {
    static final String DAY = "day";
    static final int CALENDAR_PERMISSION = 2;
    private static final int TODAY = 0, ALARMS = 1, SETTINGS = 2;
    private static final String[] NAMES = {"今天", "鬧鐘", "設定"};
    private static final int[] ICONS = {R.drawable.ic_tab_day, R.drawable.ic_tab_alarm, R.drawable.ic_tab_settings};

    private final Handler main = new Handler(Looper.getMainLooper());
    Ui ui;
    Store store;
    private DayTab day;
    private AlarmsTab alarms;
    private SettingsTab settings;
    private ScrollView scroll;
    private LinearLayout page, nav;
    private int tab;
    private boolean reporting, resumed;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        store = new Store(this);
        day = new DayTab(this);
        alarms = new AlarmsTab(this);
        settings = new SettingsTab(this);
        if (b != null) { tab = b.getInt("tab"); day.date = LocalDate.parse(b.getString("date")); }
        else open(getIntent());

        LinearLayout root = ui.column();
        root.setBackgroundColor(Ui.PAPER);
        page = ui.column();
        page.setPadding(ui.dp(24), ui.dp(24), ui.dp(24), ui.dp(24));
        scroll = new ScrollView(this);
        scroll.addView(page, new ViewGroup.LayoutParams(Ui.MATCH, Ui.WRAP));
        root.addView(scroll, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        View line = new View(this);
        line.setBackgroundColor(Ui.LINEN);
        root.addView(line, new LinearLayout.LayoutParams(Ui.MATCH, ui.dp(1)));
        nav = ui.row();
        nav.setBackgroundColor(Ui.CARD);
        root.addView(nav, new LinearLayout.LayoutParams(Ui.MATCH, ui.dp(68)));
        Ui.bars(this, Ui.PAPER);
        if (android.os.Build.VERSION.SDK_INT >= 27) getWindow().setNavigationBarColor(Ui.CARD);
        setContentView(root);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tab", tab);
        b.putString("date", day.date.toString());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); open(i); }

    private void open(Intent i) {
        String d = i.getStringExtra(DAY);
        if (d != null) { tab = TODAY; day.date = LocalDate.parse(d); }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        Scheduler.apply(this);
        AlarmService s = AlarmService.current;
        if (s != null && !s.solved) { startActivity(new Intent(this, AlarmActivity.class)); return; }
        day.checkDate();
        draw();
        watch();
    }

    @Override protected void onPause() { super.onPause(); resumed = false; main.removeCallbacksAndMessages(null); }

    @Override protected void onDestroy() { settings.close(); super.onDestroy(); }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code == CALENDAR_PERMISSION) settings.calendarAnswered(); else draw();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        settings.picked(code, result, data);
    }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        if (tab != TODAY) go(TODAY); else super.onBackPressed();
    }

    /** 報告唸完時，把「不聽了」收起來。 */
    private void watch() {
        if (!resumed) return;
        if (reporting != (AlarmService.current != null) && tab == TODAY) draw();
        main.postDelayed(this::watch, 500);
    }

    void go(int to) { tab = to; draw(); scroll.scrollTo(0, 0); }
    void goAlarms() { go(ALARMS); }
    void goSettings() { go(SETTINGS); }

    void draw() {
        reporting = AlarmService.current != null;
        page.removeAllViews();
        if (tab == TODAY) day.draw(page);
        else if (tab == ALARMS) alarms.draw(page);
        else settings.draw(page);
        nav.removeAllViews();
        for (int i = 0; i < 3; i++) {
            final int n = i;
            int color = i == tab ? Ui.DEEP : Ui.SOFT;
            LinearLayout b = ui.column();
            b.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(this);
            icon.setImageResource(ICONS[i]);
            icon.setColorFilter(color);
            b.addView(icon, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
            TextView t = ui.strong(NAMES[i], 12, color);
            t.setGravity(Gravity.CENTER);
            b.addView(t);
            b.setFocusable(true);
            b.setSelected(i == tab);
            b.setContentDescription(NAMES[i]);
            b.setOnClickListener(v -> go(n));
            nav.addView(b, new LinearLayout.LayoutParams(0, Ui.MATCH, 1));
        }
    }

    /** 頁面最上面：手寫大標，右邊可以放一個東西。 */
    void header(LinearLayout page, String title, View right) {
        LinearLayout r = ui.row();
        r.setMinimumHeight(ui.dp(60));
        Ui.fill(r, ui.display(title));
        if (right != null) r.addView(right);
        ui.add(page, r, 0);
    }
}
