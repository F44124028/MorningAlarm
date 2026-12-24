package tw.jeannie.morningalarm;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 讀手機裡已經同步的日曆（包含 Google 日曆），只讀不寫，不需要金鑰。 */
final class Agenda {
    private static final int EPOCH_JULIAN_DAY = 2440588;
    private Agenda() {}

    static final class Source {
        long id;
        String name, account;
        boolean noise; // 節日、生日這類預設不唸
    }

    static boolean allowed(Context c) { return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED; }

    static List<Source> sources(Context c) {
        List<Source> out = new ArrayList<>();
        String[] cols = {CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.OWNER_ACCOUNT};
        try (Cursor q = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, cols, null, null, CalendarContract.Calendars.ACCOUNT_NAME)) {
            while (q != null && q.moveToNext()) {
                Source s = new Source();
                s.id = q.getLong(0);
                s.name = q.isNull(1) ? "日曆" : q.getString(1);
                s.account = q.isNull(2) ? "" : q.getString(2);
                String owner = q.isNull(3) ? "" : q.getString(3);
                s.noise = owner.contains("#holiday@") || owner.contains("#contacts@") || owner.contains("#weeknum@");
                out.add(s);
            }
        } catch (RuntimeException e) { /* 沒有權限或手機沒有日曆 */ }
        return out;
    }

    static List<Notion.Item> read(Context c, LocalDate day, Set<String> chosen, ZoneId zone) {
        List<Notion.Item> out = new ArrayList<>();
        long julian = day.toEpochDay() + EPOCH_JULIAN_DAY;
        Uri uri = ContentUris.withAppendedId(ContentUris.withAppendedId(CalendarContract.Instances.CONTENT_BY_DAY_URI, julian), julian);
        String[] cols = {CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_ID, CalendarContract.Instances.SELF_ATTENDEE_STATUS};
        try (Cursor q = c.getContentResolver().query(uri, cols, null, null, CalendarContract.Instances.BEGIN)) {
            while (q != null && q.moveToNext()) {
                if (!chosen.contains(q.getString(4))) continue;
                if (q.getInt(5) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue;
                String title = q.isNull(1) ? "" : q.getString(1).trim().replace('\n', ' ');
                if (title.isEmpty()) continue;
                Notion.Item i = new Notion.Item();
                i.id = Store.CALENDAR + q.getLong(0) + ":" + q.getLong(2);
                i.text = title;
                if (q.getInt(3) == 0) {
                    ZonedDateTime t = Instant.ofEpochMilli(q.getLong(2)).atZone(zone);
                    if (t.toLocalDate().equals(day)) i.time = String.format(Locale.US, "%02d:%02d", t.getHour(), t.getMinute());
                }
                out.add(i);
            }
        } catch (RuntimeException e) { return null; }
        return out;
    }
}
