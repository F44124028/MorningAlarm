package tw.jeannie.morningalarm;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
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
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 「設定」分頁：早上的流程、資料來源、試聽。點一項從下面展開。 */
final class SettingsTab {
    private static final long MAX_MUSIC = 60L * 1024 * 1024;
    private static final String[] WAYS = {"答對 3 題數學", "用力搖手機 30 下"};
    private final MainActivity a;
    private final Ui ui;
    private final Store store;
    private Dialog open;
    private TextToSpeech tts;
    private boolean ttsReady;
    private Runnable waiting;

    SettingsTab(MainActivity a) { this.a = a; ui = a.ui; store = a.store; }

    void close() {
        if (open != null) open.dismiss();
        if (tts != null) tts.shutdown();
        tts = null;
    }

    void draw(LinearLayout page) {
        a.header(page, "設定", null);
        LinearLayout c = group(page, "早上的流程", 8);
        item(c, "音樂", (store.musicFile().exists() ? "自選" : "內建") + "，" + store.musicSeconds() + " 秒", this::music, true);
        item(c, "語音", store.voice().isEmpty() ? "自動" : "自選", this::voice, true);
        item(c, "警告", store.ownLines().isEmpty() ? "每天自動生成" : "自動生成，加自訂", this::warnings, true);
        item(c, "關閉方式", store.challenge() == Store.MATH ? "答對 3 題" : "搖手機", () -> choose("關閉方式", WAYS, 1, store.challenge(), "challenge"), false);
        ui.add(page, ui.link("試聽早上的流程", Ui.DEEP, v -> {
            if (AlarmService.current == null)
                a.startForegroundService(new Intent(a, AlarmService.class).putExtra(AlarmService.TEST, true));
            v.postDelayed(() -> { if (AlarmService.current != null) a.startActivity(new Intent(a, AlarmActivity.class)); }, 400);
        }), 6);

        c = group(page, "資料來源", 14);
        item(c, "Google 日曆", store.calendarOn() && Agenda.allowed(a) ? "已連接" : "未連接", this::calendar, true);
        item(c, "Notion", store.notionReady() ? "已連接" : "未連接", () -> a.startActivity(new Intent(a, ConnectActivity.class)), true);
        item(c, "天氣地點", Weather.CITIES[store.city()], () -> choose("天氣地點", Weather.CITIES, 4, store.city(), "city"), false);
        TextView credit = ui.text("天氣資料：Open-Meteo.com（CC BY 4.0）", 12, Ui.SOFT);
        credit.setGravity(Gravity.CENTER);
        ui.add(page, credit, 20);
    }

    private LinearLayout group(LinearLayout page, String name, int top) {
        ui.add(page, ui.title(name, 21, Ui.INK), top);
        LinearLayout c = ui.card(page, 8);
        c.setPadding(ui.dp(20), ui.dp(2), ui.dp(20), ui.dp(2));
        return c;
    }

    private void item(LinearLayout card, String name, String now, Runnable go, boolean line) {
        LinearLayout r = ui.row();
        r.setMinimumHeight(ui.dp(56));
        r.setFocusable(true);
        r.setOnClickListener(v -> go.run());
        Ui.fill(r, ui.text(name, 16, Ui.INK));
        TextView t = ui.text(now, 15, Ui.SOFT);
        t.setPadding(ui.dp(8), 0, ui.dp(10), 0);
        r.addView(t);
        ImageView next = new ImageView(a);
        next.setImageResource(R.drawable.ic_next);
        r.addView(next, new LinearLayout.LayoutParams(ui.dp(9), ui.dp(15)));
        ui.add(card, r, 0);
        if (line) {
            View l = new View(a);
            l.setBackgroundColor(0xFFEFE6DA);
            card.addView(l, new LinearLayout.LayoutParams(Ui.MATCH, ui.dp(1)));
        }
    }

    // ---- Google 日曆 ----

    private void calendar() {
        sheet("Google 日曆", v -> {
            if (!Agenda.allowed(a)) {
                ui.add(v, ui.text("App 會讀手機裡已經同步的日曆，把當天的行程帶進「要做的事」。只會讀，不會修改，也不用另外登入。", 15, Ui.INK), 8);
                ui.add(v, ui.text("按「允許讀取」，手機會跳出詢問，選「允許」就好。", 15, Ui.INK), 8);
                ui.add(v, ui.button("允許讀取", x -> {
                    if (store.p.getBoolean("askedCal", false) && !a.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)) {
                        ui.toast("請在下一頁點「權限」→「日曆」→「允許」。");
                        go(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())));
                        return;
                    }
                    store.p.edit().putBoolean("askedCal", true).apply();
                    a.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, MainActivity.CALENDAR_PERMISSION);
                }), 14);
                return;
            }
            List<Agenda.Source> all = Agenda.sources(a);
            if (all.isEmpty()) {
                ui.add(v, ui.text("手機裡找不到日曆。請確認三件事：\n1. 手機有登入你的 Google 帳號。\n2. 系統設定 → 帳戶 → Google → 帳戶同步，「日曆」有打開。\n3. 打開一次 Google 日曆 App，看得到行程。", 15, Ui.INK), 8);
                ui.add(v, ui.button("打開帳戶同步設定", x -> go(new Intent(android.provider.Settings.ACTION_SYNC_SETTINGS))), 14);
                return;
            }
            Set<String> ids = store.calendars();
            ui.add(v, ui.text("勾選要帶進來的日曆。", 15, Ui.SOFT), 6);
            String account = null;
            for (Agenda.Source s : all) {
                if (!s.account.equals(account)) { account = s.account; ui.add(v, ui.text(account, 13, Ui.SOFT), 12); }
                String id = String.valueOf(s.id);
                ui.add(v, ui.check(s.name, store.calendarOn() && ids.contains(id), (x, on) -> {
                    x.setTextColor(on ? Ui.INK : Ui.SOFT);
                    if (on) ids.add(id); else ids.remove(id);
                    store.saveCalendars(!ids.isEmpty(), ids);
                }), 0);
            }
            ui.add(v, ui.text("少了某個日曆？請到 Google 日曆 App 的設定，把它的「同步」打開。", 13, Ui.SOFT), 10);
        }, () -> {});
    }

    /** 剛允許權限：先幫忙勾好一般的日曆，節日和生日不勾。 */
    void calendarAnswered() {
        if (!Agenda.allowed(a)) { ui.toast("沒有權限就讀不到日曆，想連的時候再按一次就好。"); return; }
        Set<String> ids = new HashSet<>();
        for (Agenda.Source s : Agenda.sources(a)) if (!s.noise) ids.add(String.valueOf(s.id));
        store.saveCalendars(!ids.isEmpty(), ids);
        calendar();
    }

    private interface Fill { void into(LinearLayout v); }

    /** 展開一項設定；不管怎麼關掉都會先存起來。 */
    private void sheet(String title, Fill fill, Runnable save) {
        if (open != null) open.dismiss();
        Dialog d = new Dialog(a);
        open = d;
        LinearLayout v = ui.sheet(d, title);
        fill.into(v);
        ui.add(v, ui.primary("完成", x -> d.dismiss()), 18);
        d.setOnDismissListener(x -> { save.run(); if (open == d) open = null; if (!a.isDestroyed()) a.draw(); });
        d.show();
    }

    // ---- 音樂 ----

    private void music() {
        sheet("音樂", v -> {
            boolean mine = store.musicFile().exists();
            TextView own = ui.button("內建音樂", x -> {
                store.musicFile().delete();
                store.p.edit().remove("musicName").apply();
                music();
            }), b = ui.button("選手機裡的歌", x -> {
                try { a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 1); }
                catch (android.content.ActivityNotFoundException e) { ui.toast("這支手機沒有檔案選擇器。"); }
            });
            chosen(mine ? b : own);
            ui.add(v, ui.pair(own, b), 14);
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
        SeekBar s = new SeekBar(a);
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

    /** 選好音樂檔案。 */
    void picked(int code, int result, Intent data) {
        if (code != 1 || result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        ui.toast("正在把這首歌存進來…");
        new Thread(() -> {
            String error = null;
            File tmp = new File(store.musicFile().getPath() + ".tmp");
            try (InputStream in = a.getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(tmp)) {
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
            a.runOnUiThread(() -> {
                if (a.isDestroyed()) return;
                ui.toast(msg != null ? msg : "好了，明天就放這首。");
                a.draw();
                if (msg == null && open != null) music();
            });
        }).start();
    }

    private String title(Uri uri) {
        try (Cursor c = a.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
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
            for (int i = items.length; i % cols != 0; i++) r.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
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
            field(v, "稱呼", name);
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

    /** 語音準備好之後才執行；沒有中文語音就提醒。 */
    private void withVoice(Runnable go) {
        if (ttsReady) { go.run(); return; }
        if (tts != null) { waiting = go; return; }
        waiting = go;
        tts = Speaker.open(a, status -> a.runOnUiThread(() -> {
            if (a.isDestroyed() || tts == null) return;
            if (status != TextToSpeech.SUCCESS || !Speaker.setup(tts, store, false)) {
                ui.toast("手機還沒有中文語音，請按「手機的語音設定」安裝。");
                tts.shutdown();
                tts = null;
                return;
            }
            ttsReady = true;
            if (waiting != null) waiting.run();
        }));
    }

    private void speak(String line) {
        withVoice(() -> {
            Speaker.setup(tts, store, false);
            Speaker.tone(tts, store, true);
            tts.speak(line, TextToSpeech.QUEUE_FLUSH, null, "try");
        });
    }

    // ---- 聲音 ----

    private void voice() {
        sheet("語音", v -> {
            ui.add(v, ui.text("點一下就會試聽，也會選起來。標「線上」的通常比較自然，但要有網路，要唸的內容會傳到語音服務；沒網路時會自動換成手機裡的聲音。", 14, Ui.SOFT), 6);
            LinearLayout box = ui.column();
            ui.add(v, box, 6);
            ui.add(box, ui.text("正在找手機裡的聲音…", 15, Ui.SOFT), 8);
            withVoice(() -> voices(box));
            slider(v, "說話速度", "speed", store.speed(), 70, 130, 5, "%");
            if (!Speaker.hasGoogle(a)) ui.add(v, ui.button("安裝 Google 語音", x -> go(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Speaker.GOOGLE)))), 12);
            ui.add(v, ui.button("手機的語音設定", x -> go(new Intent("com.android.settings.TTS_SETTINGS"))), 12);
        }, () -> { if (tts != null) tts.stop(); });
    }

    private void voices(LinearLayout box) {
        box.removeAllViews();
        List<Voice> all = Speaker.voices(tts);
        if (all.isEmpty()) { ui.add(box, ui.text("這支手機只有一種中文聲音。", 15, Ui.SOFT), 8); return; }
        String now = tts.getVoice() == null ? "" : tts.getVoice().getName();
        for (int i = 0; i < all.size(); i += 2) {
            View other = i + 1 < all.size() ? voiceButton(box, all, i + 1, now) : new View(a);
            ui.add(box, ui.pair(voiceButton(box, all, i, now), other), 8);
        }
    }

    private TextView voiceButton(LinearLayout box, List<Voice> all, int i, String now) {
        Voice x = all.get(i);
        TextView t = ui.button("聲音 " + (i + 1) + (x.isNetworkConnectionRequired() ? "・線上" : ""), v -> {
            store.p.edit().putString("voice", x.getName()).commit();
            speak("早安，今天早上十九度，記得帶一件外套。你想成為的那個人，現在會躺在這裡嗎？起來。");
            voices(box);
        });
        t.setTextSize(15);
        if (x.getName().equals(now)) chosen(t);
        return t;
    }

    private void go(Intent i) {
        try { a.startActivity(i); } catch (android.content.ActivityNotFoundException e) { ui.toast("這支手機打不開這一頁，請到系統設定裡找。"); }
    }

    private void field(LinearLayout v, String label, EditText e) {
        ui.add(v, ui.strong(label, 15, Ui.INK), 14);
        e.setContentDescription(label);
        ui.add(v, e, 6);
    }
}
