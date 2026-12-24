package tw.jeannie.morningalarm;

import android.content.Context;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** 從 Notion 和日曆把某一天的事帶進清單。fetch 要在背景執行，apply 只碰手機裡的資料。 */
final class Sync {
    private List<Notion.Item> notion, calendar;
    String error;

    static boolean connected(Context c, Store s) { return s.notionReady() || s.calendarOn() && Agenda.allowed(c); }

    static Sync fetch(Context c, Store s, LocalDate day) {
        Sync r = new Sync();
        if (!s.unlocked()) return r;
        if (s.calendarOn() && Agenda.allowed(c)) {
            r.calendar = Agenda.read(c, day, s.calendars(), ZoneId.systemDefault());
            if (r.calendar == null) r.error = "讀不到日曆。";
        }
        if (s.notionReady()) {
            try { r.notion = Net.notion(s, day); } catch (Notion.Problem e) { r.error = e.getMessage(); }
        }
        return r;
    }

    /** 重新讀一次清單再合併，避免蓋掉讀網路期間的修改。 */
    Store.Plan apply(Store s, LocalDate day) {
        Store.Plan p = s.plan(day);
        if (calendar != null) p.merge(calendar, true);
        if (notion != null) p.merge(notion, false);
        if (calendar != null || notion != null) s.savePlan(day, p);
        return p;
    }
}
