package tw.jeannie.morningalarm;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/** 首頁。平常顯示鬧鐘和清單；早上完成任務後，改成顯示今天的天氣和要做的事。 */
public class MainActivity extends Activity {
    static final String AWAKE = "awake";
    static final int EVENING_STARTS = 18;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Ui ui;
    private Store store;
    private LinearLayout page;
    private boolean demo, showAlarms, resumed, reporting;
    private int load;
    private LocalDate demoDay = LocalDate.now();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        store = new Store(this);
        page = ui.page(this);
        demo = b == null && getIntent().getBooleanExtra(AWAKE, false);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (!i.hasExtra(AWAKE)) return;
        demo = i.getBooleanExtra(AWAKE, false);
        demoDay = LocalDate.now();
        showAlarms = false;
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (!demoDay.equals(LocalDate.now())) demo = false;
        Scheduler.apply(this);
        AlarmService s = AlarmService.current;
        if (s != null && !s.solved) { startActivity(new Intent(this, AlarmActivity.class)); return; }
        draw();
        watch();
    }

    @Override protected void onPause() { super.onPause(); resumed = false; main.removeCallbacksAndMessages(null); }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) { draw(); }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        if (showAlarms && awake()) { showAlarms = false; draw(); }
        else if (demo) { demo = false; draw(); }
        else super.onBackPressed();
    }

    /** 報告唸完時，把「不聽了」的按鈕收起來。 */
    private void watch() {
        if (!resumed) return;
        if (reporting != (AlarmService.current != null)) draw();
        main.postDelayed(this::watch, 500);
    }

    private boolean awake() { return demo || !store.awakeAt().isEmpty() && LocalTime.now().getHour() < EVENING_STARTS; }

    private void draw() {
        load++;
        reporting = AlarmService.current != null;
        page.removeAllViews();
        if (awake() && !showAlarms) drawAwake(); else drawHome();
    }

    // ---- 醒來後的首頁 ----

    private void drawAwake() {
        LocalDate today = LocalDate.now();
        ui.add(page, ui.display("起床了"), 0);
        String at = store.awakeAt();
        ui.add(page, ui.text(date(today) + "　" + (at.isEmpty() ? "這是試聽的畫面。" : "你 " + at + " 就起來了，做得好。"), 16, Ui.SOFT), 2);
        if (reporting) ui.add(page, ui.button("正在唸報告，不聽了", v -> {
            AlarmService s = AlarmService.current;
            if (s != null) s.stop();
            draw();
        }), 14);

        LinearLayout w = ui.card(page, 18);
        LinearLayout head = ui.row();
        Ui.fill(head, ui.title("今天的天氣"));
        head.addView(ui.text(Weather.CITIES[store.city()], 14, Ui.SOFT));
        ui.add(w, head, 0);
        LinearLayout body = ui.column();
        ui.add(w, body, 6);
        drawWeather(body, Net.saved(store, today), true);
        final int id = load;
        new Thread(() -> {
            Weather fresh = Net.weather(store, today);
            runOnUiThread(() -> { if (id == load && !isDestroyed()) drawWeather(body, fresh, false); });
        }).start();

        LinearLayout t = ui.card(page, 18);
        LinearLayout top = ui.row();
        Ui.fill(top, ui.title("今天的事"));
        TextView count = ui.text("", 14, Ui.SOFT);
        top.addView(count);
        ui.add(t, top, 0);
        Store.Plan plan = store.plan(today);
        count(count, plan);
        boolean any = false;
        for (Store.Task x : plan.tasks) {
            if (!x.on) continue;
            any = true;
            CheckBox c = ui.check((x.time.isEmpty() ? "" : x.time + "　") + x.text, x.done, null);
            look(c, x.done);
            c.setOnCheckedChangeListener((v, on) -> { x.done = on; look(c, on); store.savePlan(today, plan); count(count, plan); });
            ui.add(t, c, 0);
        }
        if (!any) ui.add(t, ui.button("今天還沒列，現在寫", v -> startActivity(new Intent(this, PlanActivity.class))), 10);

        long next = Scheduler.next(store, System.currentTimeMillis());
        LinearLayout n = ui.card(page, 18);
        LinearLayout r = ui.row();
        if (next > 0) {
            LocalDateTime d = local(next);
            boolean tomorrow = d.toLocalDate().equals(today.plusDays(1));
            Ui.fill(r, ui.text(tomorrow ? "明天的鬧鐘" : "下一次鬧鐘 " + date(d.toLocalDate()), 16, Ui.INK));
            r.addView(ui.number(d.getHour(), d.getMinute(), 20, "鬧鐘時間", v -> { showAlarms = true; draw(); }));
        } else Ui.fill(r, ui.text("目前沒有會響的鬧鐘", 16, Ui.INK));
        ui.add(n, r, 0);

        ui.spring(page);
        ui.add(page, ui.pair(ui.button("所有鬧鐘", v -> { showAlarms = true; draw(); }), settings()), 0);
    }

    private static void look(CheckBox c, boolean done) {
        c.setTextColor(done ? Ui.SOFT : Ui.INK);
        c.setPaintFlags(done ? c.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG : c.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
    }

    private static void count(TextView t, Store.Plan plan) {
        int all = 0, done = 0;
        for (Store.Task x : plan.tasks) if (x.on) { all++; if (x.done) done++; }
        t.setText(all == 0 ? "" : "完成 " + done + "／" + all);
    }

    private void drawWeather(LinearLayout body, Weather w, boolean loading) {
        body.removeAllViews();
        if (w == null) { ui.add(body, ui.text(loading ? "讀取中…" : AlarmService.NO_WEATHER, 16, Ui.SOFT), 0); return; }
        LinearLayout r = ui.row();
        ImageView i = new ImageView(this);
        i.setImageResource(w.icon == Weather.RAIN ? R.drawable.ic_rain : w.icon == Weather.CLOUD ? R.drawable.ic_cloud : R.drawable.ic_sun);
        r.addView(i, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(44)));
        TextView range = ui.strong(w.range, 26, Ui.INK);
        range.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        r.addView(range);
        Ui.fill(r, ui.text(w.sky + (w.rain.isEmpty() ? "" : "\n" + w.rain), 15, Ui.SOFT));
        ui.add(body, r, 0);
        ui.add(body, wear(ui, w.wear), 10);
    }

    static TextView wear(Ui ui, String s) {
        TextView t = ui.text(s, 15, Ui.TINT_TEXT);
        t.setBackground(ui.box(Ui.TINT, 10));
        t.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        return t;
    }

    // ---- 平常的首頁 ----

    private void drawHome() {
        ui.add(page, ui.display("晨報鬧鐘"), 0);
        long next = Scheduler.next(store, System.currentTimeMillis());
        LocalDateTime d = next > 0 ? local(next) : null;
        ui.add(page, ui.text(d == null ? "目前沒有會響的鬧鐘。" : "下一次：" + date(d.toLocalDate()) + Ui.clock(d.getHour(), d.getMinute()), 16, Ui.SOFT), 2);
        drawPermits();
        for (Schedule.Alarm a : store.alarms()) drawAlarm(a);
        ui.add(page, ui.primary("新增鬧鐘", v -> startActivity(new Intent(this, TimeActivity.class))), 20);

        LocalDate day = Schedule.planDate(LocalDateTime.now());
        List<Script.Task> list = store.plan(day).active();
        LinearLayout c = ui.card(page, 20);
        LinearLayout head = ui.row();
        Ui.fill(head, ui.title(day.equals(LocalDate.now()) ? "今天的事" : "明天的事"));
        head.addView(ui.text(list.isEmpty() ? "" : list.size() + " 件", 14, Ui.SOFT));
        ui.add(c, head, 0);
        if (list.isEmpty()) ui.add(c, ui.text("還沒有列任何事。", 16, Ui.SOFT), 6);
        for (int i = 0; i < Math.min(4, list.size()); i++) {
            Script.Task x = list.get(i);
            ui.add(c, ui.text((x.time.isEmpty() ? "" : x.time + "　") + x.text, 16, Ui.INK), 6);
        }
        if (list.size() > 4) ui.add(c, ui.text("還有 " + (list.size() - 4) + " 件", 14, Ui.SOFT), 6);
        ui.add(c, ui.button("打開清單", v -> startActivity(new Intent(this, PlanActivity.class))), 12);

        ui.spring(page);
        ui.add(page, ui.pair(ui.button("試聽看看", v -> {
            if (AlarmService.current == null)
                startForegroundService(new Intent(this, AlarmService.class).putExtra(AlarmService.TEST, true));
            v.postDelayed(() -> { if (AlarmService.current != null) startActivity(new Intent(this, AlarmActivity.class)); }, 400);
        }), settings()), 0);
        TextView credit = ui.text("天氣資料：Open-Meteo.com（CC BY 4.0）", 12, Ui.SOFT);
        credit.setGravity(Gravity.CENTER);
        ui.add(page, credit, 12);
    }

    private TextView settings() { return ui.button("設定", v -> startActivity(new Intent(this, SettingsActivity.class))); }

    private void drawAlarm(Schedule.Alarm a) {
        LinearLayout card = ui.card(page, 20);
        LinearLayout top = ui.row();
        top.addView(ui.number(a.hour, a.minute, 38, "鬧鐘時間", v -> startActivity(new Intent(this, TimeActivity.class).putExtra(TimeActivity.ID, a.id))));
        top.addView(new android.view.View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(ui.toggle(a.on, "開關鬧鐘", (v, on) -> { a.on = on; TimeActivity.save(this, store, a); draw(); }));
        ui.add(card, top, 0);
        ui.add(card, ui.days(a.days, i -> { a.days ^= 1 << i; a.on = true; TimeActivity.save(this, store, a); draw(); }), 24);
        LinearLayout foot = ui.row();
        Ui.fill(foot, ui.text(TimeActivity.repeat(a.days), 14, Ui.SOFT));
        TextView del = ui.link("刪除", Ui.ROSE_TEXT, v -> new AlertDialog.Builder(this).setMessage("刪除 " + Ui.clock(a.hour, a.minute) + " 的鬧鐘？")
                .setPositiveButton("刪除", (x, w) -> {
                    List<Schedule.Alarm> l = store.alarms();
                    for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id == a.id) l.remove(i);
                    store.saveAlarms(l);
                    Scheduler.apply(this);
                    draw();
                }).setNegativeButton("留著", null).show());
        del.setPadding(ui.dp(16), 0, 0, 0);
        foot.addView(del);
        ui.add(card, foot, 6);
    }

    private static LocalDateTime local(long t) { return Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDateTime(); }

    private static String date(LocalDate d) { return d.getMonthValue() + "/" + d.getDayOfMonth() + "（" + Ui.DAYS[d.getDayOfWeek().getValue() - 1] + "）"; }

    // ---- 權限 ----

    private void drawPermits() {
        NotificationManager n = getSystemService(NotificationManager.class);
        if (!n.areNotificationsEnabled())
            permit("還沒開通知，鬧鐘畫面會跳不出來。", () -> {
                if (Build.VERSION.SDK_INT >= 33 && !store.p.getBoolean("askedNotify", false)) {
                    store.p.edit().putBoolean("askedNotify", true).apply();
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                } else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            });
        if (Build.VERSION.SDK_INT >= 34 && !n.canUseFullScreenIntent())
            permit("還沒開全螢幕通知，鎖定時不會直接顯示題目。", () -> open(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT));
        if (Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager.class).canScheduleExactAlarms())
            permit("還沒允許設定鬧鐘，會不準時。", () -> open(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
    }

    private void open(String action) {
        try { startActivity(new Intent(action, Uri.parse("package:" + getPackageName()))); }
        catch (android.content.ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
    }

    private void permit(String why, Runnable fix) {
        LinearLayout c = ui.card(page, 16);
        c.setBackground(ui.box(Ui.ROSE, 14));
        ui.add(c, ui.text(why, 16, Ui.ROSE_TEXT), 0);
        ui.add(c, ui.button("點這裡去開", v -> fix.run()), 10);
    }
}
