package tw.jeannie.morningalarm;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Dialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

/** 「鬧鐘」分頁：起床鬧鐘和睡前提醒。點時間就從下面滑出來改。 */
final class AlarmsTab {
    private final MainActivity a;
    AlarmsTab(MainActivity a) { this.a = a; }

    void draw(LinearLayout page) {
        Ui ui = a.ui;
        ImageView add = new ImageView(a);
        add.setImageResource(R.drawable.ic_add);
        add.setColorFilter(Ui.CARD);
        add.setScaleType(ImageView.ScaleType.CENTER);
        add.setBackground(ui.box(Ui.DEEP, 10));
        add.setContentDescription("新增鬧鐘");
        add.setFocusable(true);
        add.setOnClickListener(v -> edit(null));
        add.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        a.header(page, "鬧鐘", add);
        permits(page);
        List<Schedule.Alarm> all = a.store.alarms();
        if (all.isEmpty()) {
            LinearLayout c = ui.card(page, 14);
            ui.add(c, ui.text("還沒有鬧鐘。", 16, Ui.INK), 0);
            ui.add(c, ui.primary("新增鬧鐘", v -> edit(null)), 12);
        }
        for (Schedule.Alarm x : all)
            card(page, Ui.clock(x.hour, x.minute), 40, days(x.days), x.on, "鬧鐘", () -> edit(x), on -> { x.on = on; save(x); });
        ui.add(page, ui.title("睡前提醒", 21, Ui.INK), 24);
        card(page, Ui.clock(a.store.eveningHour(), a.store.eveningMinute()), 28, "每天，列好明天要做的事", a.store.eveningOn(), "睡前提醒", this::editEvening, on -> {
            a.store.p.edit().putBoolean("eveOn", on).commit();
            Scheduler.apply(a);
        });
    }

    private interface Flip { void to(boolean on); }

    private void card(LinearLayout page, String time, int size, String note, boolean on, String what, Runnable edit, Flip flip) {
        Ui ui = a.ui;
        LinearLayout c = ui.card(page, 14);
        c.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(10));
        LinearLayout r = ui.row();
        LinearLayout t = ui.column();
        TextView n = ui.strong(time, size, on ? Ui.INK : Ui.SOFT);
        n.setLineSpacing(0, 1f);
        ui.add(t, n, 4);
        ui.add(t, ui.text(note, 14, Ui.SOFT), 0);
        t.setPadding(0, 0, 0, ui.dp(4));
        t.setFocusable(true);
        t.setContentDescription(what + " " + time + "，" + note + "。按一下更改");
        t.setOnClickListener(v -> edit.run());
        Ui.fill(r, t);
        r.addView(ui.toggle(on, "開關" + what, (v, x) -> { flip.to(x); a.draw(); }));
        ui.add(c, r, 0);
    }

    static String days(int d) {
        if (d == 0) return "只響一次";
        if (d == 127) return "每天";
        if (d == 31) return "週一到週五";
        if (d == 96) return "週末";
        StringBuilder s = new StringBuilder("週");
        for (int i = 0; i < 7; i++) if ((d >> i & 1) != 0) s.append(s.length() > 1 ? "、" : "").append(Ui.DAYS[i]);
        return s.toString();
    }

    private void edit(Schedule.Alarm old) {
        Schedule.Alarm x = old == null ? new Schedule.Alarm() : old;
        Ui ui = a.ui;
        Dialog d = new Dialog(a);
        sheet(d, old == null ? "新增鬧鐘" : "起床時間", x.hour, x.minute, (h, m) -> { x.hour = h; x.minute = m; x.on = true; save(x); }, v -> {
            LinearLayout box = ui.column();
            ui.add(v, box, 16);
            drawDays(box, x);
            if (old != null) ui.add(v, ui.link("刪除鬧鐘", Ui.ROSE_TEXT, z -> {
                List<Schedule.Alarm> l = a.store.alarms();
                for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id == x.id) l.remove(i);
                a.store.saveAlarms(l);
                Scheduler.apply(a);
                d.dismiss();
                a.draw();
            }), 8);
        });
    }

    private void drawDays(LinearLayout box, Schedule.Alarm x) {
        box.removeAllViews();
        a.ui.add(box, a.ui.days(x.days, i -> { x.days ^= 1 << i; drawDays(box, x); }), 0);
        TextView t = a.ui.text(days(x.days), 14, Ui.SOFT);
        t.setGravity(Gravity.CENTER);
        a.ui.add(box, t, 8);
    }

    private void editEvening() {
        sheet(new Dialog(a), "睡前提醒", a.store.eveningHour(), a.store.eveningMinute(), (h, m) -> {
            a.store.p.edit().putInt("eveH", h).putInt("eveM", m).putBoolean("eveOn", true).commit();
            Scheduler.apply(a);
        }, v -> {});
    }

    private interface Time { void set(int h, int m); }
    private interface More { void into(LinearLayout v); }

    private void sheet(Dialog d, String title, int hour, int minute, Time save, More more) {
        Ui ui = a.ui;
        LinearLayout v = ui.sheet(d, null);
        NumberPicker h = wheel(23, hour, "%d", "小時"), m = wheel(59, minute, "%02d", "分鐘");
        LinearLayout bar = ui.row();
        TextView no = ui.link("取消", Ui.SOFT, x -> d.dismiss()), ok = ui.link("儲存", Ui.DEEP, x -> { save.set(h.getValue(), m.getValue()); d.dismiss(); a.draw(); });
        no.setTextSize(16); ok.setTextSize(16);
        no.setPadding(0, 0, ui.dp(16), 0); ok.setPadding(ui.dp(16), 0, 0, 0);
        TextView t = ui.title(title, 21, Ui.INK);
        t.setGravity(Gravity.CENTER);
        bar.addView(no); Ui.fill(bar, t); bar.addView(ok);
        ui.add(v, bar, 0);
        LinearLayout w = ui.row();
        w.setGravity(Gravity.CENTER);
        w.setBackground(ui.box(Ui.NUMBER, 10));
        w.addView(h, new LinearLayout.LayoutParams(ui.dp(104), ui.dp(190)));
        w.addView(m, new LinearLayout.LayoutParams(ui.dp(104), ui.dp(190)));
        ui.add(v, w, 12);
        more.into(v);
        d.show();
    }

    private NumberPicker wheel(int max, int value, String format, String what) {
        NumberPicker p = new NumberPicker(a);
        String[] labels = new String[max + 1];
        for (int i = 0; i <= max; i++) labels[i] = String.format(Locale.US, format, i);
        p.setMinValue(0);
        p.setMaxValue(max);
        p.setDisplayedValues(labels);
        p.setValue(value);
        p.setWrapSelectorWheel(true);
        p.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        p.setContentDescription(what);
        if (Build.VERSION.SDK_INT >= 29) { p.setTextColor(Ui.INK); p.setTextSize(32 * a.getResources().getDisplayMetrics().scaledDensity); }
        return p;
    }

    private void save(Schedule.Alarm x) {
        if (x.days == 0) x.onceAt = Schedule.nextTime(x.hour, x.minute, System.currentTimeMillis(), ZoneId.systemDefault());
        List<Schedule.Alarm> l = a.store.alarms();
        int max = 0;
        boolean found = false;
        for (int i = 0; i < l.size(); i++) {
            max = Math.max(max, l.get(i).id);
            if (x.id != 0 && l.get(i).id == x.id) { l.set(i, x); found = true; }
        }
        if (!found) { x.id = max + 1; l.add(x); }
        a.store.saveAlarms(l);
        Scheduler.apply(a);
    }

    // ---- 權限 ----

    private void permits(LinearLayout page) {
        NotificationManager n = a.getSystemService(NotificationManager.class);
        if (!n.areNotificationsEnabled())
            permit(page, "還沒開通知，鬧鐘畫面會跳不出來。", () -> {
                if (Build.VERSION.SDK_INT >= 33 && !a.store.p.getBoolean("askedNotify", false)) {
                    a.store.p.edit().putBoolean("askedNotify", true).apply();
                    a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                } else a.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName()));
            });
        if (Build.VERSION.SDK_INT >= 34 && !n.canUseFullScreenIntent())
            permit(page, "還沒開全螢幕通知，鎖定時不會直接顯示題目。", () -> open(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT));
        if (Build.VERSION.SDK_INT >= 31 && !a.getSystemService(AlarmManager.class).canScheduleExactAlarms())
            permit(page, "還沒允許設定鬧鐘，會不準時。", () -> open(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
    }

    static boolean missing(MainActivity a) {
        NotificationManager n = a.getSystemService(NotificationManager.class);
        return !n.areNotificationsEnabled() || Build.VERSION.SDK_INT >= 34 && !n.canUseFullScreenIntent()
                || Build.VERSION.SDK_INT >= 31 && !a.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    private void open(String action) {
        Uri me = Uri.parse("package:" + a.getPackageName());
        try { a.startActivity(new Intent(action, me)); }
        catch (android.content.ActivityNotFoundException e) { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me)); }
    }

    private void permit(LinearLayout page, String why, Runnable fix) {
        LinearLayout c = a.ui.card(page, 14);
        c.setBackground(a.ui.box(Ui.ROSE, 14));
        a.ui.add(c, a.ui.text(why, 16, Ui.ROSE_TEXT), 0);
        a.ui.add(c, a.ui.button("開啟權限", v -> fix.run()), 10);
    }
}
