package tw.jeannie.morningalarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import java.time.ZoneId;
import java.util.List;

final class Scheduler {
    private Scheduler() {}

    static long next(Store s, long now) {
        long best = -1;
        for (Schedule.Alarm a : s.alarms()) {
            long t = Schedule.next(a, now, ZoneId.systemDefault());
            if (t > 0 && (best < 0 || t < best)) best = t;
        }
        return best;
    }

    /** 依照目前設定重新登記下一次鬧鐘和睡前提醒。 */
    static void apply(Context c, long now) {
        Store s = new Store(c);
        AlarmManager m = c.getSystemService(AlarmManager.class);
        PendingIntent ring = pending(c, EventReceiver.RING, 1);
        long t = next(s, now);
        if (t > 0) {
            PendingIntent show = PendingIntent.getActivity(c, 2, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            m.setAlarmClock(new AlarmManager.AlarmClockInfo(t, show), ring);
        } else m.cancel(ring);

        PendingIntent eve = pending(c, EventReceiver.EVENING, 3);
        if (s.eveningOn())
            m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    Schedule.nextTime(s.eveningHour(), s.eveningMinute(), now, ZoneId.systemDefault()), eve);
        else m.cancel(eve);
    }

    static void apply(Context c) { apply(c, System.currentTimeMillis()); }

    /** 鬧鐘響了之後：把只響一次的關掉，再登記下一次。 */
    static void fired(Context c) {
        Store s = new Store(c);
        long now = System.currentTimeMillis();
        List<Schedule.Alarm> list = s.alarms();
        for (Schedule.Alarm a : list) if (a.days == 0 && a.on && a.onceAt <= now) a.on = false;
        s.saveAlarms(list);
        apply(c, now);
    }

    private static PendingIntent pending(Context c, String action, int code) {
        return PendingIntent.getBroadcast(c, code, new Intent(c, EventReceiver.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
