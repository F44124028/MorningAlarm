package tw.jeannie.morningalarm;

import java.time.*;

/** 鬧鐘時間計算（不依賴 Android，方便測試）。 */
final class Schedule {
    private Schedule() {}

    static final class Alarm {
        int id, hour = 7, minute = 0;
        /** 位元 0 = 週一 … 位元 6 = 週日；0 代表只響一次。 */
        int days = 0b0011111;
        boolean on = true;
        long onceAt;
    }

    /** 下一次響鈴的時間（毫秒）；不會響則回傳 -1。 */
    static long next(Alarm a, long now, ZoneId zone) {
        if (!a.on) return -1;
        if (a.days == 0) return a.onceAt > now ? a.onceAt : -1;
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        for (int i = 0; i <= 7; i++) {
            LocalDate d = today.plusDays(i);
            if ((a.days >> (d.getDayOfWeek().getValue() - 1) & 1) == 0) continue;
            long t = at(d, a.hour, a.minute, zone);
            if (t > now) return t;
        }
        return -1;
    }

    /** 今天或明天最近一次的這個時間。 */
    static long nextTime(int hour, int minute, long now, ZoneId zone) {
        LocalDate d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        long t = at(d, hour, minute, zone);
        return t > now ? t : at(d.plusDays(1), hour, minute, zone);
    }

    private static long at(LocalDate d, int h, int m, ZoneId zone) {
        return d.atTime(h, m).atZone(zone).toInstant().toEpochMilli();
    }

    /** 中午以後列的是明天的事，中午以前（含半夜）列的是今天的事。 */
    static LocalDate planDate(LocalDateTime now) {
        return now.getHour() >= 12 ? now.toLocalDate().plusDays(1) : now.toLocalDate();
    }
}
