package tw.jeannie.morningalarm;

import android.app.AlertDialog;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** 「今天」分頁：天氣和要做的事，可以切到明天。改了就自動存。 */
final class DayTab {
    private final MainActivity a;
    LocalDate date = LocalDate.now();
    private LocalDate seen = LocalDate.now();
    private int load;
    private LinearLayout list;
    private TextView count, status;

    DayTab(MainActivity a) { this.a = a; }

    /** 過了午夜就回到新的今天。 */
    void checkDate() {
        LocalDate now = LocalDate.now();
        if (!now.equals(seen) && date.isBefore(now)) date = now;
        seen = now;
    }

    private boolean today() { return date.equals(LocalDate.now()); }

    void draw(LinearLayout page) {
        Ui ui = a.ui;
        LinearLayout tabs = ui.row();
        tabs.setBackground(ui.box(0xFFEEE3D6, 10));
        tabs.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        tabs.addView(dayButton("今天", LocalDate.now()));
        tabs.addView(dayButton("明天", LocalDate.now().plusDays(1)));
        a.header(page, today() ? "今天" : "明天", tabs);

        String awake = a.store.awakeAt();
        if (today() && !awake.isEmpty()) ui.add(page, ui.text("你 " + awake + " 就起來了，做得好。", 16, Ui.SOFT), 2);
        if (AlarmService.current != null) ui.add(page, ui.button("停止唸報告", v -> {
            AlarmService s = AlarmService.current;
            if (s != null) s.stop();
            a.draw();
        }), 12);

        if (AlarmsTab.missing(a)) {
            LinearLayout m = ui.card(page, 14);
            m.setBackground(ui.box(Ui.ROSE, 14));
            ui.add(m, ui.text("鬧鐘還缺權限，可能不會響。", 16, Ui.ROSE_TEXT), 0);
            ui.add(m, ui.button("去開啟", v -> a.goAlarms()), 10);
        }

        LinearLayout w = ui.card(page, 14);
        w.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(16));
        final int id = ++load;
        final LocalDate d = date;
        weather(w, Net.saved(a.store, d), true);
        new Thread(() -> {
            Weather fresh = Net.weather(a.store, d);
            a.runOnUiThread(() -> { if (id == load && !a.isDestroyed()) weather(w, fresh, false); });
        }).start();

        LinearLayout c = ui.card(page, 18);
        c.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(8));
        LinearLayout head = ui.row();
        Ui.fill(head, ui.title("要做的事", 23, Ui.INK));
        count = ui.text("", 14, Ui.SOFT);
        head.addView(count);
        ui.add(c, head, 0);
        list = ui.column();
        ui.add(c, list, 4);
        items();
        LinearLayout add = ui.row();
        ImageView plus = new ImageView(a);
        plus.setImageResource(R.drawable.ic_add);
        plus.setColorFilter(Ui.DEEP);
        add.addView(plus, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        EditText in = ui.input("", "新增一件事");
        in.setBackground(null);
        in.setSingleLine(true);
        in.setContentDescription("新增一件事");
        in.setImeOptions(EditorInfo.IME_ACTION_DONE);
        TextView ok = ui.link("加入", Ui.DEEP, v -> add(in));
        ok.setVisibility(View.GONE);
        in.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(android.text.Editable e) { ok.setVisibility(e.toString().trim().isEmpty() ? View.GONE : View.VISIBLE); }
        });
        in.setOnEditorActionListener((v, act, e) -> { add(in); return true; });
        Ui.fill(add, in);
        add.addView(ok);
        ui.add(c, add, 0);

        status = ui.text("", 14, Ui.SOFT);
        status.setGravity(Gravity.CENTER);
        ui.add(page, status, 14);
        if (Sync.connected(a, a.store)) sync(id);
        else {
            status.setText(foot());
            LinearLayout tip = ui.card(page, 14);
            tip.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(16));
            ui.add(tip, ui.text("連接 Google 日曆或 Notion，要做的事會自動帶進來。", 15, Ui.INK), 0);
            ui.add(tip, ui.button("去連接", v -> a.goSettings()), 10);
        }
    }

    private TextView dayButton(String name, LocalDate d) {
        boolean on = d.equals(date);
        TextView t = a.ui.strong(name, 15, on ? Ui.INK : 0xFF6F5E51);
        t.setGravity(Gravity.CENTER);
        t.setBackground(a.ui.box(on ? Ui.CARD : 0, 8));
        t.setLayoutParams(new LinearLayout.LayoutParams(a.ui.dp(62), a.ui.dp(42)));
        t.setSelected(on);
        t.setFocusable(true);
        t.setOnClickListener(v -> { date = d; a.draw(); });
        return t;
    }

    private void weather(LinearLayout w, Weather x, boolean loading) {
        Ui ui = a.ui;
        w.removeAllViews();
        if (x == null) { ui.add(w, ui.text(loading ? "正在讀取天氣…" : "抓不到天氣資料，請檢查網路。", 16, Ui.SOFT), 0); return; }
        LinearLayout r = ui.row();
        ImageView i = new ImageView(a);
        i.setImageResource(x.icon == Weather.RAIN ? R.drawable.ic_rain : x.icon == Weather.CLOUD ? R.drawable.ic_cloud : R.drawable.ic_sun);
        r.addView(i, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(44)));
        TextView range = ui.strong(x.range, 26, Ui.INK);
        range.setSingleLine(true);
        range.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        r.addView(range);
        Ui.fill(r, ui.text(x.city + "，" + x.sky + (x.rain.isEmpty() ? "" : "\n" + x.rain), 14, Ui.SOFT));
        ui.add(w, r, 0);
        ui.add(w, ui.text(x.wear, 15, Ui.INK), 8);
    }

    /** 清單下面的說明：明天幾點會唸。 */
    private String foot() {
        if (today()) return "";
        long next = Scheduler.next(a.store, LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1);
        if (next < 0) return "明天沒有鬧鐘，不會唸出來";
        LocalDateTime t = Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).toLocalDateTime();
        return t.toLocalDate().equals(date) ? "明天 " + Ui.clock(t.getHour(), t.getMinute()) + " 的鬧鐘會唸給你聽" : "明天沒有鬧鐘，不會唸出來";
    }

    private void sync(int id) {
        final LocalDate d = date;
        status.setText("正在更新…");
        new Thread(() -> {
            Sync s = Sync.fetch(a, a.store, d);
            a.runOnUiThread(() -> {
                if (a.isDestroyed()) return;
                s.apply(a.store, d);
                if (id != load) return;
                status.setText(s.error != null ? s.error : foot());
                items();
            });
        }).start();
    }

    private interface Change { void on(Store.Plan p); }

    private void change(Change c) {
        Store.Plan p = a.store.plan(date);
        c.on(p);
        a.store.savePlan(date, p);
    }

    private void add(EditText in) {
        String s = in.getText().toString().trim().replace('\n', ' ');
        if (s.isEmpty()) return;
        Store.Task t = new Store.Task();
        t.text = s;
        change(p -> p.tasks.add(t));
        in.setText("");
        items();
    }

    private void items() {
        Ui ui = a.ui;
        list.removeAllViews();
        Store.Plan p = a.store.plan(date);
        for (int i = 0; i < p.tasks.size(); i++) {
            Store.Task t = p.tasks.get(i);
            if (!t.on) continue;
            final int at = i;
            LinearLayout r = ui.row();
            CheckBox c = ui.check((t.time.isEmpty() ? "" : t.time + "　") + t.text, t.done, null);
            look(c, t.done);
            c.setOnCheckedChangeListener((v, on) -> {
                look(c, on);
                change(q -> { Store.Task x = same(q, t, at); if (x != null) x.done = on; });
                t.done = on;
                count();
            });
            Ui.fill(r, c);
            if (!t.source().isEmpty()) r.addView(ui.text(t.source(), 13, Ui.SOFT));
            ImageView x = new ImageView(a);
            x.setImageResource(R.drawable.ic_close);
            x.setScaleType(ImageView.ScaleType.CENTER);
            x.setContentDescription("移除 " + t.text);
            x.setFocusable(true);
            x.setOnClickListener(v -> remove(t, at));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(44), ui.dp(48));
            lp.rightMargin = -ui.dp(14);
            r.addView(x, lp);
            ui.add(list, r, 0);
            View line = new View(a);
            line.setBackgroundColor(0xFFEFE6DA);
            list.addView(line, new LinearLayout.LayoutParams(Ui.MATCH, ui.dp(1)));
        }
        count();
    }

    /** 清單可能剛更新過，用 ID 或位置找回同一件事。 */
    private static Store.Task same(Store.Plan p, Store.Task t, int at) {
        if (!t.id.isEmpty()) { for (Store.Task x : p.tasks) if (x.id.equals(t.id)) return x; return null; }
        if (at < p.tasks.size() && p.tasks.get(at).id.isEmpty() && p.tasks.get(at).text.equals(t.text)) return p.tasks.get(at);
        for (Store.Task x : p.tasks) if (x.id.isEmpty() && x.text.equals(t.text)) return x;
        return null;
    }

    private void remove(Store.Task t, int at) {
        Runnable go = () -> {
            change(p -> {
                Store.Task x = same(p, t, at);
                if (x == null) return;
                if (x.id.isEmpty()) p.tasks.remove(x); else x.on = false; // 只在這裡隱藏，不會動到 Notion 或日曆
            });
            items();
        };
        new AlertDialog.Builder(a).setMessage("移除「" + t.text + "」？" + (t.id.isEmpty() ? "" : "\n只會從這裡拿掉，" + t.source() + " 裡的不會變。"))
                .setPositiveButton("移除", (x, w) -> go.run()).setNegativeButton("取消", null).show();
    }

    private static void look(CheckBox c, boolean done) {
        c.setTextColor(done ? Ui.SOFT : Ui.INK);
        c.setPaintFlags(done ? c.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG : c.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
    }

    private void count() {
        int all = 0, done = 0;
        for (Store.Task x : a.store.plan(date).tasks) if (x.on) { all++; if (x.done) done++; }
        count.setText(all == 0 ? "還沒有" : today() ? "完成 " + done + "／" + all : all + " 件");
    }
}
