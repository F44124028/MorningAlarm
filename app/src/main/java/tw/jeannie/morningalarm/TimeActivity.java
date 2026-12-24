package tw.jeannie.morningalarm;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

/** 選時間：鬧鐘或睡前提醒共用。 */
public class TimeActivity extends Activity {
    static final String EVENING = "evening", ID = "id";
    private Ui ui;
    private Store store;
    private Schedule.Alarm alarm = new Schedule.Alarm();
    private LinearLayout days;
    private TextView repeat;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        store = new Store(this);
        boolean evening = getIntent().getBooleanExtra(EVENING, false);
        int id = getIntent().getIntExtra(ID, 0);
        if (evening) { alarm.hour = store.eveningHour(); alarm.minute = store.eveningMinute(); }
        else for (Schedule.Alarm a : store.alarms()) if (a.id == id) alarm = a;
        if (b != null) { alarm.hour = b.getInt("h"); alarm.minute = b.getInt("m"); alarm.days = b.getInt("d"); }

        LinearLayout page = ui.page(this);
        ui.add(page, ui.title(evening ? "幾點提醒你列清單？" : "幾點叫你起床？", 32, Ui.INK), 0);
        LinearLayout card = ui.card(page, 20);
        LinearLayout wheels = ui.row();
        wheels.setGravity(Gravity.CENTER);
        NumberPicker h = wheel(23, alarm.hour, "%d", "小時"), m = wheel(59, alarm.minute, "%02d", "分鐘");
        h.setOnValueChangedListener((p, o, n) -> alarm.hour = n);
        m.setOnValueChangedListener((p, o, n) -> alarm.minute = n);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ui.dp(104), ui.dp(210));
        wheels.addView(h, size);
        TextView colon = ui.strong(":", 38, Ui.INK);
        colon.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        wheels.addView(colon);
        wheels.addView(m, new LinearLayout.LayoutParams(size));
        ui.add(card, wheels, 0);
        TextView tip = ui.text("上下滑動選時間", 14, Ui.SOFT);
        tip.setGravity(Gravity.CENTER);
        ui.add(card, tip, 4);

        if (evening) ui.add(page, ui.text("到時候會跳出通知，先列出 Notion 裡明天的事，你再補充。", 16, Ui.SOFT), 20);
        else {
            LinearLayout c = ui.card(page, 20);
            ui.add(c, ui.title("哪幾天響"), 0);
            days = ui.column();
            ui.add(c, days, 10);
            repeat = ui.text("", 14, Ui.SOFT);
            ui.add(c, repeat, 8);
            drawDays();
        }
        ui.spring(page);
        ui.add(page, ui.primary("就這個時間", v -> {
            h.clearFocus(); m.clearFocus(); // 把用鍵盤輸入的數字也收進來
            alarm.hour = h.getValue(); alarm.minute = m.getValue();
            if (evening) {
                store.p.edit().putInt("eveH", alarm.hour).putInt("eveM", alarm.minute).putBoolean("eveOn", true).commit();
                Scheduler.apply(this);
            } else { alarm.on = true; save(this, store, alarm); }
            finish();
        }), 0);
        ui.add(page, ui.link("先不改", Ui.DEEP, v -> finish()), 4);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("h", alarm.hour); b.putInt("m", alarm.minute); b.putInt("d", alarm.days);
    }

    private NumberPicker wheel(int max, int value, String format, String what) {
        NumberPicker p = new NumberPicker(this);
        String[] labels = new String[max + 1];
        for (int i = 0; i <= max; i++) labels[i] = String.format(Locale.US, format, i);
        p.setMinValue(0);
        p.setMaxValue(max);
        p.setDisplayedValues(labels);
        p.setValue(value);
        p.setWrapSelectorWheel(true);
        p.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        p.setContentDescription(what);
        p.setBackground(ui.box(Ui.NUMBER, 10));
        if (Build.VERSION.SDK_INT >= 29) { p.setTextColor(Ui.TINT_TEXT); p.setTextSize(36 * getResources().getDisplayMetrics().scaledDensity); }
        return p;
    }

    private void drawDays() {
        days.removeAllViews();
        ui.add(days, ui.days(alarm.days, i -> { alarm.days ^= 1 << i; drawDays(); }), 0);
        repeat.setText(repeat(alarm.days));
    }

    static String repeat(int days) { return days == 0 ? "都不選，只響一次" : days == 127 ? "每天都響" : "每週重複"; }

    /** 存鬧鐘；id 是 0 就新增一個。 */
    static void save(Activity c, Store store, Schedule.Alarm a) {
        if (a.days == 0) a.onceAt = Schedule.nextTime(a.hour, a.minute, System.currentTimeMillis(), ZoneId.systemDefault());
        List<Schedule.Alarm> l = store.alarms();
        int max = 0;
        boolean found = false;
        for (int i = 0; i < l.size(); i++) {
            max = Math.max(max, l.get(i).id);
            if (a.id != 0 && l.get(i).id == a.id) { l.set(i, a); found = true; }
        }
        if (!found) { a.id = max + 1; l.add(a); }
        store.saveAlarms(l);
        Scheduler.apply(c);
    }
}
