package tw.jeannie.morningalarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 音樂 → 早安和天氣 → 今天的事 → 一直重複的警告，直到任務完成。所有狀態都只在主執行緒改動。 */
public class AlarmService extends Service {
    static final String TEST = "test";
    static final int MUSIC = 0, REPORT = 1, WARN = 2;
    static final String NO_WEATHER = "今天抓不到天氣資料，出門前自己看一下天空。";
    private static final long GIVE_UP_MS = 30 * 60_000L;
    private static final AudioAttributes ALARM = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();

    /** 正在響的鬧鐘；畫面會定時讀取它。 */
    static AlarmService current;

    int stage;
    boolean test, solved;
    Weather weather;
    String spoken = "";
    List<Script.Task> tasks = Collections.emptyList();
    int challenge;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Store store;
    private AudioManager audio;
    private Vibrator vibrator;
    private PowerManager.WakeLock wake;
    private MediaPlayer player;
    private TextToSpeech tts;
    private List<String> saying = Collections.emptyList();
    private boolean offline, sayingStern;
    private boolean ttsDone, ttsOk, weatherDone, tasksDone, running;
    private int savedVolume = -1, run, utterance;
    private long startedAt;
    private Runnable afterSpeech;
    private List<String> warnings = new ArrayList<>();

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        boolean wantTest = i != null && i.getBooleanExtra(TEST, false);
        if (running && !(test && !wantTest)) { foreground(); return START_REDELIVER_INTENT; }
        if (running) reset(); // 試聽到一半，真的鬧鐘響了
        test = wantTest;
        foreground();
        begin();
        return START_REDELIVER_INTENT;
    }

    private void begin() {
        running = true;
        current = this;
        final int r = ++run;
        stage = MUSIC; solved = false; weatherDone = false; tasksDone = false; ttsDone = false; ttsOk = false;
        weather = null; spoken = ""; tasks = Collections.emptyList();
        startedAt = SystemClock.elapsedRealtime();
        store = new Store(this);
        challenge = store.challenge();
        audio = getSystemService(AudioManager.class);
        vibrator = getSystemService(Vibrator.class);
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "morningalarm:ring");
        wake.acquire(GIVE_UP_MS + 5 * 60_000L);
        raiseVolume();
        playMusic();
        startTts(r);

        Store s = store;
        new Thread(() -> {
            LocalDate today = LocalDate.now();
            Store.Plan plan = s.plan(today);
            List<Script.Task> saved = plan.active();
            main.post(() -> { if (r == run) tasks = saved; }); // Notion 太慢時至少有昨晚存的清單
            Sync sync = Sync.fetch(this, s, today);
            if (sync.error != null) Log.w("MorningAlarm", sync.error);
            List<Script.Task> list = sync.apply(s, today).active();
            main.post(() -> { if (r == run && stage == MUSIC) { tasks = list; tasksDone = true; } });
        }).start();
        new Thread(() -> {
            Weather wx = Net.weather(s, LocalDate.now());
            main.post(() -> { if (r == run && stage == MUSIC) { weather = wx; weatherDone = true; } });
        }).start();

        long music = (test ? Math.min(8, store.musicSeconds()) : store.musicSeconds()) * 1000L;
        main.postDelayed(() -> { if (r == run) waitForReport(r, SystemClock.elapsedRealtime() + 12_000); }, music);
    }

    /** 音樂播完後，最多再等 12 秒讓天氣和語音準備好。 */
    private void waitForReport(int r, long deadline) {
        if (r != run || stage != MUSIC) return;
        if (weatherDone && tasksDone && ttsDone || SystemClock.elapsedRealtime() > deadline) report(r);
        else main.postDelayed(() -> waitForReport(r, deadline), 300);
    }

    private void report(int r) {
        stage = REPORT;
        stopPlayer();
        warnings = store.newWarnings(40, tasks);
        List<String> lines = new ArrayList<>();
        lines.add(Script.greeting(store.name(), LocalDateTime.now()));
        lines.add(weather == null ? NO_WEATHER : weather.summary + weather.wear);
        lines.addAll(Script.tasks(tasks));
        say(lines, false, () -> { if (solved) finish(); else warn(r, 0); });
    }

    private void warn(int r, int n) {
        if (r != run) return;
        if (solved) { finish(); return; }
        if (SystemClock.elapsedRealtime() - startedAt > GIVE_UP_MS) { giveUp(); return; }
        stage = WARN;
        if (audio.getMode() != AudioManager.MODE_NORMAL) { // 正在講電話就先等
            main.postDelayed(() -> warn(r, n), 5000);
            return;
        }
        raiseVolume();
        buzz();
        play(R.raw.siren, () -> {
            if (r != run) return;
            String line = warnings.get(n % warnings.size());
            if (!test) store.rememberWarning(line);
            say(Collections.singletonList(line), true,
                    () -> main.postDelayed(() -> warn(r, n + 1), 1200));
        });
    }

    /** 任務完成。還沒報告完就先把報告唸完，不再警告。 */
    void solve() {
        solved = true;
        if (!test) store.markAwake();
        if (stage == WARN) finish();
        else if (stage == MUSIC) waitForReport(run, SystemClock.elapsedRealtime() + 12_000);
    }

    void stop() { if (test || solved) finish(); }

    private void giveUp() {
        NotificationManager m = getSystemService(NotificationManager.class);
        m.notify(11, new Notification.Builder(this, "ring").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("鬧鐘響了 30 分鐘都沒有人關")
                .setContentText("為了省電已經自動停止。").setAutoCancel(true).build());
        finish();
    }

    private void finish() {
        reset();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void reset() {
        run++;
        running = false;
        if (current == this) current = null;
        main.removeCallbacksAndMessages(null);
        afterSpeech = null;
        stopPlayer();
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        if (vibrator != null) vibrator.cancel();
        if (savedVolume >= 0) {
            try { audio.setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0); } catch (SecurityException e) { /* 勿擾模式 */ }
            savedVolume = -1;
        }
        if (wake != null && wake.isHeld()) wake.release();
    }

    @Override public void onDestroy() { reset(); super.onDestroy(); }

    // ---- 聲音 ----

    private void raiseVolume() {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        if (savedVolume < 0) savedVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM);
        try { audio.setStreamVolume(AudioManager.STREAM_ALARM, Math.max(1, max * store.volume() / 100), 0); }
        catch (SecurityException e) { /* 勿擾模式不允許時維持原音量 */ }
    }

    private void playMusic() {
        if (store.musicFile().exists()) {
            try {
                MediaPlayer m = new MediaPlayer();
                player = m;
                m.setAudioAttributes(ALARM);
                m.setDataSource(store.musicFile().getPath());
                m.setLooping(true);
                m.prepare();
                fadeIn(m, 0);
                m.start();
                return;
            } catch (Exception e) { stopPlayer(); } // 檔案壞掉就用內建音樂
        }
        play(R.raw.morning, null);
        if (player != null) { player.setLooping(true); fadeIn(player, 0); }
    }

    private void fadeIn(MediaPlayer m, int step) {
        if (m != player) return;
        float v = Math.min(1f, 0.15f + step * 0.085f);
        m.setVolume(v, v);
        if (v < 1f) main.postDelayed(() -> fadeIn(m, step + 1), 500);
    }

    private void play(int res, Runnable after) {
        stopPlayer();
        MediaPlayer m = MediaPlayer.create(this, res, ALARM, AudioManager.AUDIO_SESSION_ID_GENERATE);
        player = m;
        if (m == null) { if (after != null) main.postDelayed(after, 1000); return; }
        if (after != null) m.setOnCompletionListener(x -> { if (x == player) { stopPlayer(); after.run(); } });
        m.start();
    }

    private void stopPlayer() {
        if (player != null) { player.release(); player = null; }
    }

    private void buzz() {
        if (vibrator != null) vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0, 400, 200, 400, 200, 700}, -1), ALARM);
    }

    // ---- 語音 ----

    private void startTts(int r) {
        offline = false;
        tts = Speaker.open(this, status -> main.post(() -> {
            if (r != run || tts == null) return;
            if (status == TextToSpeech.SUCCESS) {
                ttsOk = Speaker.setup(tts, store, false);
                tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {}
                    @Override public void onDone(String id) { main.post(() -> spoken(id)); }
                    @Override public void onError(String id) { main.post(() -> failed(id)); }
                });
            }
            ttsDone = true;
        }));
    }

    private void say(List<String> lines, boolean stern, Runnable after) {
        spoken = String.join("\n", lines);
        saying = lines;
        sayingStern = stern;
        final String id = ++utterance + "/end";
        afterSpeech = after;
        boolean queued = ttsOk;
        if (ttsOk) {
            Speaker.tone(tts, store, stern);
            for (int i = 0; i < lines.size(); i++) {
                boolean last = i == lines.size() - 1;
                if (i > 0) tts.playSilentUtterance(350, TextToSpeech.QUEUE_ADD, utterance + "/gap"); // 句子之間換口氣
                int e = tts.speak(lines.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, last ? id : utterance + "/part");
                if (last && e != TextToSpeech.SUCCESS) queued = false;
            }
        }
        if (!queued) { // 手機沒有中文語音時，用鈴聲代替，文字會顯示在畫面上
            play(R.raw.siren, () -> main.postDelayed(() -> spoken(id), stern ? 500 : 6000));
            return;
        }
        // 語音引擎沒有回報時，避免鬧鐘卡住不出聲
        main.postDelayed(() -> spoken(id), 12_000 + lines.size() * 400L + spoken.length() * 45_000L / store.speed());
    }

    /** 線上語音失敗（通常是沒網路）就改用手機裡的語音重唸一次。 */
    private void failed(String id) {
        if (!id.startsWith(utterance + "/") || afterSpeech == null || tts == null) return;
        if (offline) { spoken(id); return; }
        offline = true;
        ttsOk = Speaker.setup(tts, store, true);
        say(saying, sayingStern, afterSpeech);
    }

    private void spoken(String id) {
        if (!id.equals(utterance + "/end") || afterSpeech == null) return;
        Runnable r = afterSpeech;
        afterSpeech = null;
        r.run();
    }

    // ---- 通知 ----

    private void foreground() {
        NotificationManager m = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel("ring", "鬧鐘響起", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null); // 聲音由 App 自己播放
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        m.createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(this, 5, new Intent(this, AlarmActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "ring").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(test ? "晨報鬧鐘試聽中" : "起床了").setContentText("點這裡做任務，完成才會停。")
                .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true).setContentIntent(open).setFullScreenIntent(open, true).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(10, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(10, n);
    }
}
