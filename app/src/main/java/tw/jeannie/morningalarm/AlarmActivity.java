package tw.jeannie.morningalarm;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.*;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalTime;
import java.util.List;
import java.util.Random;

/** 鬧鐘響起時的畫面，會顯示在鎖定畫面上。先報告，再警告；答完題目就停。 */
public class AlarmActivity extends Activity implements SensorEventListener {
    private static final int QUESTIONS = 3, SHAKES = 30;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private Ui ui;
    private View root;
    private ImageView sun;
    private TextView clock, stage, warning, weather, wear, tasks, start, hint, stop, question, answer, progress;
    private LinearLayout task, report;
    private String typed = "";
    private int solved, expected, shakes, color;
    private long lastShake;
    private SensorManager sensors;
    private boolean math, early, leaving;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (AlarmService.current == null) { finish(); return; }

        ui = new Ui(this);
        LinearLayout page = ui.page(this);
        root = (View) page.getParent();
        sun = new ImageView(this);
        sun.setImageResource(R.drawable.ic_rise);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ui.dp(96), ui.dp(60));
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(sun, sp);
        clock = center(ui.strong("", 68, Ui.INK));
        clock.setLineSpacing(0, 1f);
        ui.add(page, clock, 0);
        stage = center(ui.text("", 16, Ui.SOFT));
        ui.add(page, stage, 0);
        warning = center(ui.title("", 24, Ui.ROSE_TEXT));
        warning.setMinHeight(ui.dp(132));
        ui.add(page, warning, 8);

        task = ui.card(page, 14);
        task.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(12));
        sensors = getSystemService(SensorManager.class);
        math = AlarmService.current.challenge == Store.MATH || sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) == null;
        if (math) buildMath(); else buildShake();

        report = ui.column();
        ui.add(page, report, 0);
        LinearLayout w = ui.card(report, 18);
        ui.add(w, ui.title("今天的天氣"), 0);
        weather = ui.text("", 17, Ui.INK);
        ui.add(w, weather, 6);
        wear = MainActivity.wear(ui, "");
        ui.add(w, wear, 10);
        LinearLayout t = ui.card(report, 18);
        ui.add(t, ui.title("今天的事"), 0);
        tasks = ui.text("", 17, Ui.INK);
        tasks.setLineSpacing(0, 1.4f);
        ui.add(t, tasks, 6);

        ui.spring(page);
        start = ui.primary(math ? "我醒了，先做題目" : "我醒了，先搖手機", v -> early = true);
        ui.add(page, start, 0);
        hint = center(ui.text(math ? "先答對 3 題，等一下就不用被罵。" : "先搖完，等一下就不用被罵。", 14, Ui.SOFT));
        ui.add(page, hint, 8);
        stop = ui.link("停止試聽", Ui.DEEP, v -> { AlarmService s = AlarmService.current; if (s != null) s.stop(); });
        ui.add(page, stop, 6);
        refresh();
    }

    private static TextView center(TextView t) { t.setGravity(Gravity.CENTER); return t; }
    private static void show(View v, boolean on) { v.setVisibility(on ? View.VISIBLE : View.GONE); }

    private void refresh() {
        AlarmService s = AlarmService.current;
        if (leaving) return;
        if (s == null || s.solved) { finish(); return; }
        boolean warn = s.stage == AlarmService.WARN, working = warn || early;
        int bg = warn ? Ui.ROSE : Ui.PAPER;
        if (bg != color) { color = bg; root.setBackgroundColor(bg); Ui.bars(this, bg); }
        LocalTime t = LocalTime.now();
        set(clock, Ui.clock(t.getHour(), t.getMinute()));
        set(stage, s.stage == AlarmService.MUSIC ? "先聽一小段音樂" : "正在報告今天的狀況");
        set(warning, s.spoken);
        set(weather, s.weather != null ? s.weather.summary : s.stage == AlarmService.MUSIC ? "讀取中…" : AlarmService.NO_WEATHER);
        set(wear, s.weather == null ? "" : s.weather.wear);
        StringBuilder b = new StringBuilder();
        List<Script.Task> list = s.tasks;
        for (int i = 0; i < list.size(); i++)
            b.append(i == 0 ? "" : "\n").append(i + 1).append(". ").append(list.get(i).time.isEmpty() ? "" : list.get(i).time + "　").append(list.get(i).text);
        set(tasks, b.length() == 0 ? "沒有列任何事。" : b.toString());
        show(sun, !working);
        show(stage, !warn);
        show(warning, warn);
        show(task, working);
        show(report, !working);
        show(wear, s.weather != null);
        show(start, !working);
        show(hint, !working);
        show(stop, s.test);
        main.postDelayed(this::refresh, 300);
    }

    private static void set(TextView v, String s) { if (!s.contentEquals(v.getText())) v.setText(s); }

    /** 完成任務：停掉鬧鐘，打開顯示天氣和事項的首頁。 */
    private void done() {
        AlarmService s = AlarmService.current;
        if (s == null || leaving) return;
        leaving = true;
        s.solve();
        Intent home = new Intent(this, MainActivity.class).putExtra(MainActivity.AWAKE, s.test || LocalTime.now().getHour() >= MainActivity.EVENING_STARTS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        KeyguardManager k = getSystemService(KeyguardManager.class);
        if (!k.isKeyguardLocked()) { startActivity(home); finish(); return; }
        k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() { startActivity(home); finish(); }
            @Override public void onDismissCancelled() { finish(); }
            @Override public void onDismissError() { startActivity(home); finish(); }
        });
    }

    // ---- 數學題 ----

    private void buildMath() {
        progress = center(ui.text("", 14, Ui.SOFT));
        ui.add(task, progress, 0);
        question = center(ui.strong("", 34, Ui.INK));
        ui.add(task, question, 4);
        answer = center(ui.strong("", 26, Ui.DEEP));
        answer.setMinHeight(ui.dp(50));
        answer.setBackground(ui.line(Ui.PAPER, Ui.LINEN, 8));
        ui.add(task, answer, 6);
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"清除", "0", "確定"}};
        for (String[] line : keys) {
            LinearLayout r = ui.row();
            for (String k : line) {
                TextView key = k.equals("確定") ? ui.primary(k, v -> press(k)) : ui.button(k, v -> press(k));
                if (k.length() == 1) key.setTextSize(21);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ui.dp(52), 1);
                p.setMargins(ui.dp(4), 0, ui.dp(4), 0);
                r.addView(key, p);
            }
            ui.add(task, r, 8);
        }
        ask("");
    }

    private void ask(String note) {
        int a, b;
        if (random.nextBoolean()) {
            a = 3 + random.nextInt(7); b = 12 + random.nextInt(8);
            expected = a * b;
            question.setText(b + " × " + a);
        } else {
            a = 25 + random.nextInt(65); b = 17 + random.nextInt(70);
            expected = a + b;
            question.setText(a + " + " + b);
        }
        typed = "";
        answer.setText("");
        progress.setText(note + "第 " + (solved + 1) + " 題，共 " + QUESTIONS + " 題。全部答對才會停。");
    }

    private void press(String k) {
        if (k.equals("清除")) typed = "";
        else if (!k.equals("確定")) { if (typed.length() < 4) typed += k; }
        else if (typed.isEmpty()) return;
        else if (Integer.parseInt(typed) == expected) {
            if (++solved >= QUESTIONS) { done(); return; }
            ask("答對了。");
            return;
        } else { ask("答錯了，換一題。"); return; }
        answer.setText(typed);
    }

    // ---- 搖手機 ----

    private void buildShake() {
        ui.add(task, center(ui.title("用力搖手機", 28, Ui.INK)), 8);
        question = center(ui.strong("還要 " + SHAKES + " 下", 28, Ui.DEEP));
        ui.add(task, question, 8);
    }

    @Override protected void onResume() {
        super.onResume();
        if (sensors != null && !math)
            sensors.registerListener(this, sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_GAME);
    }

    @Override protected void onPause() {
        super.onPause();
        if (sensors != null) sensors.unregisterListener(this);
    }

    @Override public void onSensorChanged(SensorEvent e) {
        double g = Math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]);
        long now = SystemClock.elapsedRealtime();
        if (task.getVisibility() != View.VISIBLE || g < 20 || now - lastShake < 250 || shakes >= SHAKES) return;
        lastShake = now;
        shakes++;
        question.setText("還要 " + (SHAKES - shakes) + " 下");
        if (shakes >= SHAKES) done();
    }

    @Override public void onAccuracyChanged(Sensor s, int a) {}

    @Override protected void onDestroy() { main.removeCallbacksAndMessages(null); super.onDestroy(); }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() { /* 不能用返回鍵逃走 */ }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        boolean volume = code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_MUTE;
        return volume || super.onKeyDown(code, e);
    }
}
