package tw.jeannie.morningalarm;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.util.List;

/** 一步一步教怎麼連接 Notion。按鈕名稱照 Notion 畫面上的英文寫。 */
public class ConnectActivity extends Activity {
    private static final String PORTAL = "https://app.notion.com/developers/connections";
    private Ui ui;
    private Store store;
    private LinearLayout page, choices;
    private EditText token;
    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        store = new Store(this);
        page = ui.page(this);
        if (store.notionReady()) connected(); else guide(b == null ? "" : b.getString("token", ""));
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        if (token != null) b.putString("token", token.getText().toString());
    }

    private void head() {
        page.removeAllViews();
        LinearLayout r = ui.row();
        Ui.fill(r, ui.title("連接 Notion", 32, Ui.INK));
        r.addView(ui.link("關閉", Ui.DEEP, v -> finish()));
        ui.add(page, r, 0);
    }

    private void connected() {
        head();
        token = null;
        LinearLayout c = ui.card(page, 16);
        ui.add(c, ui.text("已連接的資料庫", 14, Ui.SOFT), 0);
        String name = store.notionName();
        ui.add(c, ui.strong(name.isEmpty() ? "Notion 資料庫" : name, 18, Ui.INK), 2);
        TextView t = ui.text("正在檢查…", 15, Ui.SOFT);
        ui.add(c, t, 10);
        new Thread(() -> {
            String m;
            try { m = "連線正常，今天有 " + Net.notion(store, LocalDate.now()).size() + " 件未完成的事。"; }
            catch (Notion.Problem e) { m = e.getMessage(); }
            final String msg = m;
            runOnUiThread(() -> t.setText(msg));
        }).start();
        ui.add(page, ui.button("重新連接或換資料庫", v -> guide(store.notionToken())), 16);
        ui.add(page, ui.link("中斷連接", Ui.ROSE_TEXT, v -> { store.saveNotion("", "", ""); guide(""); }), 6);
    }

    private LinearLayout step(int n, String title) {
        LinearLayout c = ui.card(page, 14);
        c.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(18));
        LinearLayout r = ui.row();
        TextView no = ui.strong(String.valueOf(n), 15, Ui.TINT_TEXT);
        no.setGravity(Gravity.CENTER);
        no.setBackground(ui.box(Ui.TINT, 8));
        r.addView(no, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));
        TextView t = ui.title(title, 20, Ui.INK);
        t.setPadding(ui.dp(12), 0, 0, 0);
        Ui.fill(r, t);
        ui.add(c, r, 0);
        return c;
    }

    private void line(LinearLayout c, String s) { ui.add(c, ui.text(s, 16, Ui.INK), 10); }

    private void guide(String old) {
        head();
        ui.add(page, ui.text("大約 5 分鐘，只要做一次。App 只會讀你選的資料庫。", 15, Ui.SOFT), 4);

        LinearLayout c = step(1, "準備待辦資料庫");
        line(c, "Notion 裡要有一個表格資料庫，至少有：\n・名稱：要做的事\n・日期：哪一天做（類型選「日期」）");
        line(c, "如果還有「狀態」欄位，標成完成的就不會唸。");

        c = step(2, "建立連線");
        line(c, "1. 按下面的按鈕，用你的 Notion 帳號登入。\n2. 按「New connection」。\n3. 名稱填「晨報鬧鐘」。\n4. Authentication method 選「API token」。\n5. 按「Create connection」。");
        ui.add(c, ui.button("打開 Notion 開發者頁面", v -> browser()), 14);
        ui.add(c, ui.link("複製網址，改用電腦開", Ui.DEEP, v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Notion", PORTAL));
            ui.toast("網址複製好了，貼到電腦的瀏覽器打開。");
        }), 4);
        ui.add(c, ui.text("手機畫面太小、找不到按鈕時，用電腦比較好操作。要是工作區的擁有者才能建立。", 14, Ui.SOFT), 6);

        c = step(3, "選可以讀的資料庫");
        line(c, "1. 在剛才那一頁，點「Content access」。\n2. 按「Edit access」。\n3. 勾選你的待辦資料庫，再儲存。");
        ui.add(c, ui.text("最多人漏掉這一步。沒選的話，App 什麼都看不到。", 14, Ui.ROSE_TEXT), 8);

        c = step(4, "複製金鑰");
        line(c, "1. 點「Configuration」。\n2. 找到 API token，按複製。它是一長串英文和數字。");
        ui.add(c, ui.text("金鑰就像密碼，不要傳給別人，也不要貼到聊天裡。", 14, Ui.ROSE_TEXT), 8);

        c = step(5, "貼到這裡");
        token = ui.input(old, "貼上金鑰");
        token.setContentDescription("Notion 金鑰");
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        ui.add(c, token, 12);
        ui.add(c, ui.button("貼上", v -> paste()), 8);
        ui.add(c, ui.primary("找我的資料庫", v -> search()), 8);
        status = ui.text("", 15, Ui.INK);
        ui.add(c, status, 10);
        choices = ui.column();
        ui.add(c, choices, 0);
    }

    /** 用瀏覽器開，避免被 Notion App 攔走。 */
    private void browser() {
        Uri u = Uri.parse(PORTAL);
        try {
            startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER).setData(u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (android.content.ActivityNotFoundException e) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, u)); }
            catch (android.content.ActivityNotFoundException x) { ui.toast("這支手機沒有瀏覽器，請用電腦打開。"); }
        }
    }

    private void paste() {
        ClipData d = getSystemService(ClipboardManager.class).getPrimaryClip();
        CharSequence s = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).coerceToText(this);
        if (s == null || s.toString().trim().isEmpty()) { ui.toast("還沒有複製東西。"); return; }
        token.setText(s.toString().trim());
    }

    private void search() {
        String key = token.getText().toString().trim();
        choices.removeAllViews();
        if (key.isEmpty()) { status.setText("先貼上金鑰。"); return; }
        if (key.startsWith("http")) { status.setText("這是網址，不是金鑰。請回到第 4 步複製 API token。"); return; }
        status.setText("正在找…");
        new Thread(() -> {
            List<Notion.Item> found = null;
            String error = null;
            try { found = Net.databases(key); } catch (Notion.Problem e) { error = e.getMessage(); }
            final List<Notion.Item> all = found;
            final String problem = error;
            runOnUiThread(() -> {
                if (isDestroyed() || token == null) return;
                if (problem != null) { status.setText(problem); return; }
                if (all.isEmpty()) { status.setText("金鑰沒問題，但還沒有可以讀的資料庫。請做第 3 步，勾選待辦資料庫後，再按一次「找我的資料庫」。"); return; }
                status.setText("找到了，選你的待辦資料庫：");
                for (Notion.Item d : all) ui.add(choices, ui.button(d.text, v -> choose(key, d)), 8);
            });
        }).start();
    }

    private void choose(String key, Notion.Item d) {
        status.setText("正在測試「" + d.text + "」…");
        new Thread(() -> {
            String error = null;
            try { new Notion((m, u, b) -> Net.call(m, u, b, key)).fetch(d.id, "", LocalDate.now(), java.time.ZoneId.systemDefault()); }
            catch (Notion.Problem e) { error = e.getMessage(); }
            final String problem = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (problem != null) { status.setText(problem); return; }
                store.saveNotion(key, d.id, d.text);
                ui.toast("連上了。");
                connected();
            });
        }).start();
    }
}
