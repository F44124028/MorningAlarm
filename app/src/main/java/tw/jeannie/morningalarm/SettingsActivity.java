package tw.jeannie.morningalarm;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/** 設定：一頁看完，點一項才從下面展開。 */
public class SettingsActivity extends Activity {
    private static final long MAX_MUSIC = 60L * 1024 * 1024;
    private static final String[] WAYS = {"答對 3 題數學", "用力搖手機 30 下"};
    private Ui ui;
    private Store store;
    private LinearLayout page;
    private Dialog open;
    private TextToSpeech tts;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        store = new Store(this);
        page = ui.page(this);
    }

    @Override protected void onResume() { super.onResume(); draw(); }

    @Override protected void onDestroy() {
        if (open != null) open.dismiss();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    private void draw() {
        page.removeAllViews();
        LinearLayout head = ui.row();
        Ui.fill(head, ui.display("設定"));
        head.addView(ui.link("回首頁", Ui.DEEP, v -> finish()));
        ui.add(page, head, 0);

        LinearLayout c = ui.card(page, 16);
        c.setPadding(ui.dp(20), ui.dp(6), ui.dp(20), ui.dp(6));
        String music = store.musicFile().exists() ? store.musicName() : "內建音樂";
        item(c, R.drawable.ic_music, "音樂和音量", music + "，" + store.musicSeconds() + " 秒，音量 " + store.volume() + "%", this::music, true);
        item(c, R.drawable.ic_place, "看哪裡的天氣", Weather.CITIES[store.city()], () -> choose("看哪裡的天氣", Weather.CITIES, 4, store.city(), "city"), true);
        item(c, R.drawable.ic_done, "怎麼關鬧鐘", WAYS[store.challenge()], () -> choose("怎麼關鬧鐘", WAYS, 1, store.challenge(), "challenge"), true);
        int own = store.ownLines().size();
        item(c, R.drawable.ic_warn, "警告", "每天自動生成" + (own == 0 ? "" : "，加上你寫的 " + own + " 句"), this::warnings, true);
        item(c, R.drawable.ic_link, "Notion", store.notionReady() ? "已填好金鑰和連結" : "還沒連接", this::notion, false);

        LinearLayout e = ui.card(page, 20);
        e.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(12));
        LinearLayout r = ui.row();
        Ui.fill(r, ui.strong("睡前提醒我列清單", 16, Ui.INK));
        r.addView(ui.number(store.eveningHour(), store.eveningMinute(), 20, "提醒時間",
                v -> startActivity(new Intent(this, TimeActivity.class).putExtra(TimeActivity.EVENING, true))));
        View gap = new View(this);
        r.addView(gap, new LinearLayout.LayoutParams(ui.dp(12), 1));
        r.addView(ui.toggle(store.eveningOn(), "睡前提醒", (v, on) -> { store.p.edit().putBoolean("eveOn", on).commit(); Scheduler.apply(this); }));
        ui.add(e, r, 0);
    }

    private void item(LinearLayout card, int icon, String name, String now, Runnable go, boolean line) {
        LinearLayout r = ui.row();
        r.setMinimumHeight(ui.dp(70));
        r.setFocusable(true);
        r.setOnClickListener(v -> go.run());
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        r.addView(i, new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)));
        LinearLayout t = ui.column();
        t.setPadding(ui.dp(14), ui.dp(8), ui.dp(8), ui.dp(8));
        ui.add(t, ui.strong(name, 16, Ui.INK), 0);
        ui.add(t, ui.text(now, 14, Ui.SOFT), 0);
        Ui.fill(r, t);
        ImageView next = new ImageView(this);
        next.setImageResource(R.drawable.ic_next);
        r.addView(next, new LinearLayout.LayoutParams(ui.dp(10), ui.dp(16)));
        ui.add(card, r, 0);
        if (line) {
            View l = new View(this);
            l.setBackgroundColor(Ui.LINEN);
            card.addView(l, new LinearLayout.LayoutParams(Ui.MATCH, Math.max(1, ui.dp(1))));
        }
    }

    private interface Fill { void into(LinearLayout v); }

    /** 展開一項設定；不管怎麼關掉都會先存起來。 */
    private void sheet(String title, Fill fill, Runnable save) {
        if (open != null) open.dismiss();
        Dialog d = new Dialog(this);
        open = d;
        LinearLayout v = ui.sheet(d, title);
        fill.into(v);
        ui.add(v, ui.primary("好了", x -> d.dismiss()), 18);
        d.setOnDismissListener(x -> { save.run(); if (open == d) open = null; if (!isDestroyed()) draw(); });
        d.show();
    }

    // ---- 音樂 ----

    private void music() {
        sheet("音樂和音量", v -> {
            boolean mine = store.musicFile().exists();
            TextView a = ui.button("內建音樂", x -> {
                store.musicFile().delete();
                store.p.edit().remove("musicName").apply();
                music();
            }), b = ui.button("選手機裡的歌", x -> {
                try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 1); }
                catch (android.content.ActivityNotFoundException e) { ui.toast("這支手機沒有檔案選擇器。"); }
            });
            chosen(mine ? b : a);
            ui.add(v, ui.pair(a, b), 14);
            if (mine) ui.add(v, ui.text("現在用：" + store.musicName(), 14, Ui.SOFT), 8);
            slider(v, "播放多久", "musicSec", store.musicSeconds(), 5, 60, 5, " 秒");
            slider(v, "鬧鐘音量", "volume", store.volume(), 30, 100, 10, "%");
        }, () -> {});
    }

    private void chosen(TextView t) {
        t.setTextColor(Ui.TINT_TEXT);
        t.setBackground(ui.line(Ui.TINT, Ui.CLAY, 10));
        t.setSelected(true);
    }

    private void slider(LinearLayout v, String label, String key, int value, int min, int max, int step, String unit) {
        LinearLayout r = ui.row();
        Ui.fill(r, ui.strong(label, 15, Ui.INK));
        TextView n = ui.strong(value + unit, 15, Ui.INK);
        r.addView(n);
        ui.add(v, r, 16);
        SeekBar s = new SeekBar(this);
        s.setProgressTintList(ColorStateList.valueOf(Ui.DEEP));
        s.setThumbTintList(ColorStateList.valueOf(Ui.DEEP));
        s.setMax((max - min) / step);
        s.setProgress((value - min) / step);
        s.setContentDescription(label);
        s.setPadding(ui.dp(10), ui.dp(12), ui.dp(10), ui.dp(12));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) {
                int x = min + p * step;
                n.setText(x + unit);
                if (user) store.p.edit().putInt(key, x).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        ui.add(v, s, 0);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != 1 || result != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        ui.toast("正在把這首歌存進來…");
        new Thread(() -> {
            String error = null;
            File tmp = new File(store.musicFile().getPath() + ".tmp");
            try (InputStream in = getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(tmp)) {
                if (in == null) throw new IOException();
                byte[] buf = new byte[65536];
                long total = 0;
                for (int n; (n = in.read(buf)) > 0; out.write(buf, 0, n))
                    if ((total += n) > MAX_MUSIC) throw new IOException("檔案太大，請選 60 MB 以內的音樂。");
            } catch (IOException | SecurityException e) {
                error = e.getMessage() != null && e.getMessage().startsWith("檔案") ? e.getMessage() : "讀不到這個檔案，請換一首。";
            }
            if (error == null) {
                android.media.MediaPlayer m = new android.media.MediaPlayer();
                try { m.setDataSource(tmp.getPath()); m.prepare(); } catch (Exception e) { error = "這個檔案播不出來，請換一首。"; }
                m.release();
            }
            if (error == null && !tmp.renameTo(store.musicFile())) error = "存檔失敗，請再試一次。";
            if (error == null) store.p.edit().putString("musicName", title(uri)).apply(); else tmp.delete();
            final String msg = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                ui.toast(msg != null ? msg : "好了，明天就放這首。");
                draw();
                if (msg == null && open != null) music();
            });
        }).start();
    }

    private String title(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (RuntimeException e) { /* 沒有檔名也沒關係 */ }
        return "自選音樂";
    }

    // ---- 單選 ----

    private void choose(String title, String[] items, int cols, int now, String key) {
        sheet(title, v -> {
            LinearLayout r = null;
            for (int i = 0; i < items.length; i++) {
                final int n = i;
                if (i % cols == 0) { r = ui.row(); ui.add(v, r, i == 0 ? 14 : 8); }
                TextView t = ui.button(items[i], x -> { store.p.edit().putInt(key, n).apply(); open.dismiss(); });
                t.setTextSize(15);
                t.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
                if (i == now) chosen(t);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.WRAP, 1);
                p.setMargins(ui.dp(4), 0, ui.dp(4), 0);
                r.addView(t, p);
            }
            for (int i = items.length; i % cols != 0; i++) r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        }, () -> {});
    }

    // ---- 警告 ----

    private void warnings() {
        EditText name = ui.input(store.name(), "名字或綽號，可以空白"), own = ui.input(store.own(), "一行一句，會混在警告裡一起唸");
        name.setSingleLine(true);
        own.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        own.setGravity(Gravity.TOP);
        own.setMinLines(3);
        own.setMaxLines(5);
        Runnable save = () -> store.p.edit().putString("name", name.getText().toString().trim()).putString("own", own.getText().toString().trim()).commit();
        sheet("警告", v -> {
            ui.add(v, ui.text("每天自動生成不一樣的，也會用到你當天的事。", 15, Ui.SOFT), 6);
            field(v, "怎麼叫你", name);
            field(v, "想對自己說的話", own);
            TextView said = ui.title("", 20, Ui.ROSE_TEXT);
            said.setVisibility(View.GONE);
            ui.add(v, said, 14);
            ui.add(v, ui.button("試聽一句", x -> {
                save.run();
                List<Script.Task> tasks = store.plan(Schedule.planDate(LocalDateTime.now())).active();
                String line = store.newWarnings(1, tasks).get(0);
                said.setText(line);
                said.setVisibility(View.VISIBLE);
                speak(line);
            }), 14);
        }, () -> { save.run(); if (tts != null) tts.stop(); });
    }

    private void speak(String line) {
        if (tts != null) { sayNow(line); return; }
        tts = new TextToSpeech(this, status -> runOnUiThread(() -> {
            if (tts == null) return;
            if (status != TextToSpeech.SUCCESS || tts.setLanguage(Locale.TAIWAN) < TextToSpeech.LANG_AVAILABLE && tts.setLanguage(Locale.CHINA) < TextToSpeech.LANG_AVAILABLE)
                ui.toast("手機還沒有中文語音，請到系統設定安裝「文字轉語音」。");
            else sayNow(line);
        }));
    }

    private void sayNow(String line) {
        tts.setPitch(0.75f);
        tts.setSpeechRate(1.05f);
        tts.speak(line, TextToSpeech.QUEUE_FLUSH, null, "try");
    }

    private void field(LinearLayout v, String label, EditText e) {
        ui.add(v, ui.strong(label, 15, Ui.INK), 14);
        e.setContentDescription(label);
        ui.add(v, e, 6);
    }

    // ---- Notion ----

    private void notion() {
        EditText token = ui.input(store.notionToken(), "ntn_ 開頭"), link = ui.input(store.notionLink(), "貼上資料庫的連結"),
                date = ui.input(store.notionDate(), "空白 = 自動找");
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        link.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        date.setSingleLine(true);
        Runnable save = () -> store.saveNotion(token.getText().toString(), link.getText().toString(), date.getText().toString());
        sheet("Notion", v -> {
            ui.add(v, ui.text("金鑰只存在這支手機裡。App 只會讀，不會改你的 Notion。", 14, Ui.SOFT), 6);
            field(v, "Notion 金鑰", token);
            field(v, "資料庫連結", link);
            field(v, "日期欄位名稱", date);
            TextView result = ui.text("", 15, Ui.INK);
            ui.add(v, ui.button("測試連線", x -> {
                save.run();
                if (!store.notionReady()) { result.setText("金鑰和資料庫連結都要填。"); return; }
                result.setText("連線中…");
                LocalDate day = Schedule.planDate(LocalDateTime.now());
                new Thread(() -> {
                    String m;
                    try { m = "連上了。" + day.getMonthValue() + "/" + day.getDayOfMonth() + " 有 " + Net.notion(store, day).size() + " 件未完成的事。"; }
                    catch (Notion.Problem e) { m = e.getMessage(); }
                    final String msg = m;
                    runOnUiThread(() -> result.setText(msg));
                }).start();
            }), 14);
            ui.add(v, result, 8);
        }, save);
    }
}
