package tw.jeannie.morningalarm;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 睡前列清單：先帶出 Notion 的事項，再自己補充。 */
public class PlanActivity extends Activity {
    private Ui ui;
    private Store store;
    private LocalDate day;
    private Store.Plan plan;
    private TextView title, status, other;
    private LinearLayout list, remind;
    private int load;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        store = new Store(this);
        LinearLayout page = ui.page(this);
        LinearLayout head = ui.row();
        title = ui.display("");
        Ui.fill(head, title);
        other = ui.button("", v -> show(day.equals(LocalDate.now()) ? LocalDate.now().plusDays(1) : LocalDate.now()));
        head.addView(other);
        ui.add(page, head, 0);

        LinearLayout card = ui.card(page, 18);
        status = ui.text("", 14, Ui.SOFT);
        ui.add(card, status, 0);
        list = ui.column();
        ui.add(card, list, 4);

        LinearLayout more = ui.card(page, 20);
        ui.add(more, ui.title("再補充"), 0);
        EditText input = ui.input("", "例如：交微積分作業");
        input.setContentDescription("再補充一件事");
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setOnEditorActionListener((v, a, e) -> { add(input); return true; });
        LinearLayout line = ui.row();
        Ui.fill(line, input);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        p.leftMargin = ui.dp(8);
        line.addView(ui.button("加入", v -> add(input)), p);
        ui.add(more, line, 10);

        remind = ui.row();
        ui.add(page, remind, 16);

        ui.spring(page);
        ui.add(page, ui.primary("就這樣，明早唸給我聽", v -> {
            add(input); // 忘了按加入也算
            plan.confirmed = true;
            store.savePlan(day, plan);
            ui.toast("好了，已經存起來。早點睡。");
            finish();
        }), 0);
        ui.add(page, ui.link("重新讀取 Notion", Ui.DEEP, v -> {
            if (store.notionReady()) loadNotion();
            else startActivity(new Intent(this, SettingsActivity.class));
        }), 4);
        show(Schedule.planDate(LocalDateTime.now()));
    }

    @Override protected void onResume() {
        super.onResume();
        remind.removeAllViews();
        Ui.fill(remind, ui.text(store.eveningOn() ? "每天提醒我列清單" : "睡前提醒已關閉", 16, Ui.INK));
        remind.addView(ui.number(store.eveningHour(), store.eveningMinute(), 20, "提醒時間",
                v -> startActivity(new Intent(this, TimeActivity.class).putExtra(TimeActivity.EVENING, true))));
    }

    private void show(LocalDate d) {
        day = d;
        load++;
        boolean today = d.equals(LocalDate.now());
        title.setText(today ? "今天的事" : "明天的事");
        other.setText(today ? "看明天" : "看今天");
        plan = store.plan(d);
        status.setText(store.notionReady() ? "勾起來的會在早上唸出來。" : "還沒連接 Notion，可以先自己寫。");
        draw();
        if (store.notionReady() && !plan.confirmed) loadNotion();
    }

    private void loadNotion() {
        final LocalDate d = day;
        final int id = ++load;
        status.setText("正在讀取 Notion…");
        new Thread(() -> {
            List<Notion.Item> items = null;
            String error = null;
            try { items = Net.notion(store, d); } catch (Notion.Problem e) { error = e.getMessage(); }
            final List<Notion.Item> got = items;
            final String problem = error;
            runOnUiThread(() -> {
                if (isDestroyed() || id != load) return;
                if (problem != null) { status.setText(problem); return; }
                plan.merge(got);
                store.savePlan(day, plan);
                boolean undated = !got.isEmpty() && !got.get(0).dated;
                status.setText(got.isEmpty() ? "Notion 裡這一天沒有未完成的事。"
                        : undated ? "這個資料庫沒有日期欄位，請自己勾要做的事。" : "Notion 有 " + got.size() + " 件，不想唸的可以取消勾選。");
                draw();
            });
        }).start();
    }

    private void add(EditText input) {
        String s = input.getText().toString().trim().replace('\n', ' ');
        if (s.isEmpty()) return;
        Store.Task t = new Store.Task();
        t.text = s;
        plan.tasks.add(t);
        input.setText("");
        store.savePlan(day, plan);
        draw();
    }

    private void draw() {
        list.removeAllViews();
        for (Store.Task t : plan.tasks) {
            LinearLayout r = ui.row();
            Ui.fill(r, ui.check((t.time.isEmpty() ? "" : t.time + "　") + t.text, t.on, (v, on) -> {
                t.on = on;
                v.setTextColor(on ? Ui.INK : Ui.SOFT);
                store.savePlan(day, plan);
            }));
            if (t.fromNotion()) r.addView(ui.text("Notion", 13, Ui.SOFT));
            else {
                TextView x = ui.link("刪除", Ui.ROSE_TEXT, v -> { plan.tasks.remove(t); store.savePlan(day, plan); draw(); });
                x.setTextSize(13);
                x.setPadding(ui.dp(12), 0, 0, 0);
                x.setContentDescription("刪除 " + t.text);
                r.addView(x);
            }
            ui.add(list, r, 0);
        }
    }
}
