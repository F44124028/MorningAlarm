package tw.jeannie.morningalarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 收鬧鐘、睡前提醒、重新開機和時間變更的通知。 */
public class EventReceiver extends BroadcastReceiver {
    static final String RING = "tw.jeannie.morningalarm.RING", EVENING = "tw.jeannie.morningalarm.EVENING";

    @Override public void onReceive(Context c, Intent i) {
        String action = String.valueOf(i.getAction());
        if (action.equals(RING)) {
            c.startForegroundService(new Intent(c, AlarmService.class));
            Scheduler.fired(c);
        } else if (action.equals(EVENING)) {
            Scheduler.apply(c); // 登記明天的提醒
            Context app = c.getApplicationContext();
            PendingResult r = goAsync();
            new Thread(() -> {
                try { evening(app); } finally { r.finish(); }
            }).start();
        } else Scheduler.apply(c); // 開機、更新、改時間或時區
    }

    private static void evening(Context c) {
        Store s = new Store(c);
        if (!s.unlocked()) return;
        LocalDate day = Schedule.planDate(LocalDateTime.now());
        String when = day.equals(LocalDate.now()) ? "今天" : "明天";
        Sync sync = Sync.fetch(c, s, day);
        Store.Plan plan = sync.apply(s, day);
        String error = sync.error;
        Net.weather(s, day); // 先存一份預報，早上沒網路時備用

        StringBuilder b = new StringBuilder();
        int n = 0;
        for (Script.Task t : plan.active()) { b.append("・").append(t.text).append('\n'); n++; }
        if (error != null) b.append(error).append('\n');
        b.append(n == 0 ? "還沒有列任何事，點這裡寫下來。" : "點這裡可以再補充或修改。");

        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel("evening", "睡前列清單", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(c, 4, new Intent(c, MainActivity.class).putExtra(MainActivity.DAY, day.toString()),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        m.notify(20, new Notification.Builder(c, "evening").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(n == 0 ? when + "要做什麼？" : when + "有 " + n + " 件事")
                .setContentText(b.toString().split("\n")[0])
                .setStyle(new Notification.BigTextStyle().bigText(b.toString()))
                .setContentIntent(open).setAutoCancel(true).build());
    }
}
