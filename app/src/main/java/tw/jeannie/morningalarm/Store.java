package tw.jeannie.morningalarm;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** 所有設定都只存在手機裡。鬧鐘資料放在開機未解鎖也讀得到的區域；Notion 金鑰則要解鎖後才讀得到。 */
final class Store {
    static final int MATH = 0, SHAKE = 1;
    static final String CALENDAR = "cal:";

    final SharedPreferences p;
    private final Context app;

    Store(Context c) {
        app = c.getApplicationContext() == null ? c : c.getApplicationContext();
        p = app.createDeviceProtectedStorageContext().getSharedPreferences("alarm", Context.MODE_PRIVATE);
    }

    static final class Task {
        String id = "", text = "", time = "";
        boolean on = true, done;
        boolean fromCalendar() { return id.startsWith(CALENDAR); }
        String source() { return id.isEmpty() ? "" : fromCalendar() ? "日曆" : "Notion"; }
    }

    static final class Plan {
        List<Task> tasks = new ArrayList<>();

        List<Script.Task> active() {
            List<Script.Task> out = new ArrayList<>();
            for (Task t : tasks) if (t.on) out.add(new Script.Task(t.text, t.time));
            return out;
        }

        /** 用最新內容更新某一個來源的事項；移除過的不會再跑回來，做完的也會留著。 */
        void merge(List<Notion.Item> items, boolean calendar) {
            List<Task> next = new ArrayList<>(), rest = new ArrayList<>();
            for (Task old : tasks) if (old.id.isEmpty() || old.fromCalendar() != calendar) rest.add(old);
            for (Notion.Item i : items) {
                Task t = new Task();
                t.id = i.id; t.text = i.text; t.time = i.time;
                for (Task old : tasks) if (old.id.equals(i.id)) { t.on = old.on; t.done = old.done; }
                next.add(t);
            }
            for (Task old : tasks) {
                if (old.id.isEmpty() || old.fromCalendar() != calendar || !old.done) continue;
                boolean seen = false;
                for (Task t : next) if (t.id.equals(old.id)) seen = true;
                if (!seen) next.add(old);
            }
            next.addAll(rest);
            // 有時間的照時間排，其他維持原本順序
            Collections.sort(next, (x, y) -> key(x).compareTo(key(y)));
            tasks = next;
        }

        private static String key(Task t) { return t.time.isEmpty() ? "~" : t.time; }
    }

    List<Schedule.Alarm> alarms() {
        List<Schedule.Alarm> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("alarms", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Schedule.Alarm x = new Schedule.Alarm();
                x.id = o.getInt("id"); x.hour = o.getInt("h"); x.minute = o.getInt("m");
                x.days = o.getInt("d"); x.on = o.getBoolean("on"); x.onceAt = o.optLong("once");
                out.add(x);
            }
        } catch (JSONException e) { /* 資料損壞時視為沒有鬧鐘 */ }
        return out;
    }

    void saveAlarms(List<Schedule.Alarm> list) {
        JSONArray a = new JSONArray();
        try {
            for (Schedule.Alarm x : list)
                a.put(new JSONObject().put("id", x.id).put("h", x.hour).put("m", x.minute)
                        .put("d", x.days).put("on", x.on).put("once", x.onceAt));
        } catch (JSONException e) { throw new IllegalStateException(e); }
        p.edit().putString("alarms", a.toString()).commit();
    }

    Plan plan(LocalDate day) {
        Plan plan = new Plan();
        try {
            JSONObject o = new JSONObject(p.getString("plan_" + day, "{}"));
            JSONArray a = o.optJSONArray("tasks");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject j = a.getJSONObject(i);
                Task t = new Task();
                t.id = j.optString("id"); t.text = j.optString("text"); t.time = j.optString("time"); t.on = j.optBoolean("on", true);
                t.done = j.optBoolean("done");
                plan.tasks.add(t);
            }
        } catch (JSONException e) { /* 視為空清單 */ }
        return plan;
    }

    void savePlan(LocalDate day, Plan plan) {
        JSONArray a = new JSONArray();
        SharedPreferences.Editor e = p.edit();
        try {
            for (Task t : plan.tasks)
                a.put(new JSONObject().put("id", t.id).put("text", t.text).put("time", t.time).put("on", t.on).put("done", t.done));
            e.putString("plan_" + day, new JSONObject().put("tasks", a).toString());
        } catch (JSONException x) { throw new IllegalStateException(x); }
        String oldest = "plan_" + day.minusDays(14);
        Set<String> keys = new HashSet<>(p.getAll().keySet());
        for (String k : keys) if (k.startsWith("plan_") && k.compareTo(oldest) < 0) e.remove(k);
        e.commit();
    }

    int city() { return Math.max(0, Math.min(Weather.CITIES.length - 1, p.getInt("city", 13))); }
    int musicSeconds() { return p.getInt("musicSec", 20); }
    String voice() { return p.getString("voice", ""); }
    int speed() { return p.getInt("speed", 100); }
    int volume() { return p.getInt("volume", 80); }
    int challenge() { return p.getInt("challenge", MATH); }
    boolean eveningOn() { return p.getBoolean("eveOn", true); }
    int eveningHour() { return p.getInt("eveH", 21); }
    int eveningMinute() { return p.getInt("eveM", 30); }
    String name() { return p.getString("name", "").trim(); }
    String own() { return p.getString("own", ""); }
    List<String> ownLines() {
        List<String> out = new ArrayList<>();
        for (String s : own().split("\n")) if (!s.trim().isEmpty()) out.add(s.trim());
        return out;
    }

    private List<String> usedWarnings() {
        List<String> used = new ArrayList<>();
        for (String s : p.getString("used", "").split("\n")) if (!s.isEmpty()) used.add(s);
        return used;
    }

    /** 產生今天的警告，避開最近唸過的。 */
    List<String> newWarnings(int count, List<Script.Task> tasks) {
        return Warnings.generate(count, new Random(), usedWarnings(), tasks.isEmpty() ? null : tasks.get(0).text, name(), ownLines());
    }

    void rememberWarning(String s) {
        String prefix = name() + "。";
        if (!name().isEmpty() && s.startsWith(prefix)) s = s.substring(prefix.length());
        List<String> used = usedWarnings();
        used.add(s);
        p.edit().putString("used", String.join("\n", used.subList(Math.max(0, used.size() - 120), used.size()))).apply();
    }

    /** 今天是幾點起床的；還沒起床就是空字串。 */
    String awakeAt() { return LocalDate.now().toString().equals(p.getString("awakeDate", "")) ? p.getString("awakeTime", "") : ""; }
    void markAwake() {
        LocalTime t = LocalTime.now();
        p.edit().putString("awakeDate", LocalDate.now().toString())
                .putString("awakeTime", String.format(Locale.US, "%d:%02d", t.getHour(), t.getMinute())).apply();
    }
    String musicName() { return p.getString("musicName", ""); }
    File musicFile() { return new File(app.createDeviceProtectedStorageContext().getFilesDir(), "music"); }

    boolean unlocked() {
        UserManager m = app.getSystemService(UserManager.class);
        return m == null || m.isUserUnlocked();
    }

    private SharedPreferences secret() { return app.getSharedPreferences("notion", Context.MODE_PRIVATE); }
    String notionToken() { return unlocked() ? secret().getString("token", "") : ""; }
    String notionLink() { return unlocked() ? secret().getString("link", "") : ""; }
    String notionName() { return unlocked() ? secret().getString("name", "") : ""; }
    boolean notionReady() { return !notionToken().isEmpty() && !notionLink().isEmpty(); }
    void saveNotion(String token, String id, String name) {
        secret().edit().putString("token", token.trim()).putString("link", id).putString("name", name).apply();
    }

    boolean calendarOn() { return p.getBoolean("calOn", false); }
    Set<String> calendars() { return new HashSet<>(p.getStringSet("calIds", Collections.emptySet())); }
    void saveCalendars(boolean on, Set<String> ids) { p.edit().putBoolean("calOn", on).putStringSet("calIds", new HashSet<>(ids)).commit(); }
}
