package tw.jeannie.morningalarm;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 只讀取 Notion 資料庫，不會修改任何內容。 */
final class Notion {
    static final String VERSION = "2025-09-03";
    private static final String API = "https://api.notion.com/v1/";

    interface Http { String call(String method, String url, String body) throws IOException; }

    static final class HttpError extends IOException {
        final int code;
        HttpError(int code, String body) { super("HTTP " + code + " " + body); this.code = code; }
    }

    /** 可以直接顯示給使用者看的錯誤。 */
    static final class Problem extends Exception { Problem(String m) { super(m); } }

    static final class Item {
        String id, text, time = "";
    }

    private final Http http;
    Notion(Http http) { this.http = http; }

    static String extractId(String link) {
        String path = link.trim().split("[?#]")[0];
        Matcher m = Pattern.compile("([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}|[0-9a-fA-F]{32})$")
                .matcher(path.replaceAll("/+$", ""));
        return m.find() ? m.group(1) : null;
    }

    List<Item> databases() throws Problem {
        try {
            JSONObject body = new JSONObject().put("page_size", 50)
                    .put("filter", new JSONObject().put("property", "object").put("value", "data_source"));
            JSONArray a = new JSONObject(http.call("POST", API + "search", body.toString())).getJSONArray("results");
            List<Item> out = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item d = new Item();
                d.id = o.getString("id");
                d.text = plain(o);
                if (d.text.isEmpty()) d.text = "沒有名稱的資料庫";
                out.add(d);
            }
            return out;
        } catch (HttpError e) {
            if (e.code == 401) throw new Problem("這組金鑰不能用。請回到第 4 步，重新複製一次。");
            if (e.code == 403) throw new Problem("這組金鑰沒有讀取內容的權限。請在 Configuration 頁打開 Read content。");
            throw new Problem("Notion 暫時沒有回應（" + e.code + "），等一下再試。");
        } catch (IOException e) {
            throw new Problem("連不上 Notion，請檢查網路。");
        } catch (JSONException e) {
            throw new Problem("看不懂 Notion 回傳的資料。");
        }
    }

    List<Item> fetch(String link, String dateName, LocalDate day, ZoneId zone) throws Problem {
        String id = extractId(link);
        if (id == null) throw new Problem("Notion 資料庫連結看起來不對，請重新複製一次。");
        try {
            List<String> sources = new ArrayList<>();
            try {
                JSONArray a = new JSONObject(http.call("GET", API + "databases/" + id, null)).optJSONArray("data_sources");
                for (int i = 0; a != null && i < a.length(); i++) sources.add(a.getJSONObject(i).getString("id"));
            } catch (HttpError e) {
                if (e.code != 404 && e.code != 400) throw e;
                sources.add(id); // 使用者貼的可能是 data source 的 ID
            }
            List<Item> out = new ArrayList<>();
            for (String s : sources) read(s, dateName.trim(), day, zone, out);
            Collections.sort(out, (x, y) -> key(x).compareTo(key(y)));
            return out;
        } catch (HttpError e) {
            if (e.code == 401) throw new Problem("Notion 金鑰失效了，請到「設定 → Notion」重新貼上。");
            if (e.code == 404 || e.code == 400) throw new Problem("找不到這個 Notion 資料庫，可能是權限被拿掉了。請到「設定 → Notion」重新連接。");
            if (e.code == 403) throw new Problem("這組 Notion 金鑰沒有讀取內容的權限。");
            if (e.code == 429) throw new Problem("Notion 請求太頻繁，等一下再試。");
            throw new Problem("Notion 暫時沒有回應（" + e.code + "）。");
        } catch (IOException e) {
            throw new Problem("連不上 Notion，請檢查網路。");
        } catch (JSONException e) {
            throw new Problem("看不懂 Notion 回傳的資料。");
        }
    }

    private static String key(Item i) { return i.time.isEmpty() ? "~" : i.time; }

    private void read(String source, String dateName, LocalDate day, ZoneId zone, List<Item> out) throws IOException, JSONException, Problem {
        JSONObject props = new JSONObject(http.call("GET", API + "data_sources/" + source, null)).getJSONObject("properties");
        String title = null, date = null, check = null, status = null;
        Set<String> doneNames = new HashSet<>();
        for (Iterator<String> it = props.keys(); it.hasNext(); ) {
            String name = it.next();
            JSONObject p = props.getJSONObject(name);
            String low = name.toLowerCase(Locale.ROOT);
            switch (p.optString("type")) {
                case "title": title = name; break;
                case "date":
                    if (!dateName.isEmpty()) { if (name.equals(dateName)) date = name; }
                    else if (date == null || !likelyDate(date) && likelyDate(low)) date = name;
                    break;
                case "checkbox":
                    if (low.contains("完成") || low.contains("done") || low.contains("complete")) check = name;
                    break;
                case "status":
                    status = name;
                    doneNames.addAll(doneOptions(p.optJSONObject("status")));
                    break;
                default:
            }
        }
        if (date == null) throw new Problem("這個資料庫沒有日期欄位，App 不知道哪一天要做。請在 Notion 加一個「日期」類型的欄位。");

        String cursor = null;
        for (int n = 0; n < 5; n++) {
            JSONObject body = new JSONObject().put("page_size", 100);
            if (cursor != null) body.put("start_cursor", cursor);
            body.put("filter", new JSONObject().put("and", new JSONArray()
                    .put(cond(date, "on_or_after", day.minusDays(31)))
                    .put(cond(date, "on_or_before", day.plusDays(1)))));
            JSONObject res = new JSONObject(http.call("POST", API + "data_sources/" + source + "/query", body.toString()));
            JSONArray rows = res.getJSONArray("results");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i), v = row.optJSONObject("properties");
                if (v == null || title == null) continue;
                if (check != null && v.has(check) && v.getJSONObject(check).optBoolean("checkbox")) continue;
                if (status != null && v.has(status)) {
                    JSONObject st = v.getJSONObject(status).optJSONObject("status");
                    if (st != null && doneNames.contains(st.optString("name"))) continue;
                }
                Item item = new Item();
                item.id = row.getString("id");
                item.text = plain(v.optJSONObject(title));
                if (item.text.isEmpty()) continue;
                if (!onDay(v.optJSONObject(date), day, zone, item)) continue;
                out.add(item);
            }
            if (!res.optBoolean("has_more") || res.isNull("next_cursor")) break;
            cursor = res.getString("next_cursor");
        }
    }

    private static boolean likelyDate(String n) {
        String low = n.toLowerCase(Locale.ROOT);
        return low.contains("日期") || low.contains("截止") || low.contains("到期") || low.contains("date") || low.contains("due");
    }

    private static Set<String> doneOptions(JSONObject st) throws JSONException {
        Set<String> names = new HashSet<>(Arrays.asList("完成", "已完成", "Done", "Complete", "Completed"));
        if (st == null) return names;
        Set<String> ids = new HashSet<>();
        JSONArray groups = st.optJSONArray("groups"), options = st.optJSONArray("options");
        for (int i = 0; groups != null && i < groups.length(); i++) {
            JSONObject g = groups.getJSONObject(i);
            String n = g.optString("name");
            if (!n.equalsIgnoreCase("complete") && !n.equals("完成") && !n.equals("已完成")) continue;
            JSONArray o = g.optJSONArray("option_ids");
            for (int k = 0; o != null && k < o.length(); k++) ids.add(o.getString(k));
        }
        for (int i = 0; options != null && i < options.length(); i++)
            if (ids.contains(options.getJSONObject(i).optString("id"))) names.add(options.getJSONObject(i).optString("name"));
        return names;
    }

    private static JSONObject cond(String prop, String op, LocalDate d) throws JSONException {
        return new JSONObject().put("property", prop).put("date", new JSONObject().put(op, d.toString()));
    }

    private static String plain(JSONObject p) throws JSONException {
        JSONArray a = p == null ? null : p.optJSONArray("title");
        StringBuilder s = new StringBuilder();
        for (int i = 0; a != null && i < a.length(); i++) s.append(a.getJSONObject(i).optString("plain_text"));
        return s.toString().trim();
    }

    private static boolean onDay(JSONObject p, LocalDate day, ZoneId zone, Item item) {
        JSONObject d = p == null ? null : p.optJSONObject("date");
        if (d == null || d.isNull("start")) return false;
        String start = d.optString("start");
        LocalDate from = local(start, zone), to = d.isNull("end") ? from : local(d.optString("end"), zone);
        if (day.isBefore(from) || day.isAfter(to)) return false;
        if (start.length() > 10 && from.equals(day)) {
            ZonedDateTime z = OffsetDateTime.parse(start).atZoneSameInstant(zone);
            item.time = String.format(Locale.US, "%02d:%02d", z.getHour(), z.getMinute());
        }
        return true;
    }

    private static LocalDate local(String s, ZoneId zone) {
        return s.length() <= 10 ? LocalDate.parse(s) : OffsetDateTime.parse(s).atZoneSameInstant(zone).toLocalDate();
    }
}
