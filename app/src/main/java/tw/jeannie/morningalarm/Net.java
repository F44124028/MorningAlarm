package tw.jeannie.morningalarm;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** 網路讀取。都要在背景執行緒呼叫。 */
final class Net {
    private Net() {}

    static String call(String method, String url, String body, String token) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setRequestMethod(method);
            if (token != null) {
                c.setRequestProperty("Authorization", "Bearer " + token);
                c.setRequestProperty("Notion-Version", Notion.VERSION);
            }
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
            }
            int code = c.getResponseCode();
            try (InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream()) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; in != null && (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
                if (code >= 400) throw new Notion.HttpError(code, b.toString("UTF-8"));
                return b.toString("UTF-8");
            }
        } finally { c.disconnect(); }
    }

    static List<Notion.Item> notion(Store s, LocalDate day) throws Notion.Problem {
        String token = s.notionToken();
        try {
            return new Notion((m, u, b) -> call(m, u, b, token)).fetch(s.notionLink(), "", day, ZoneId.systemDefault());
        } catch (IllegalArgumentException e) { // 金鑰含有換行等不合法字元
            throw new Notion.Problem("Notion 金鑰格式不對，請重新貼上。");
        }
    }

    /** 列出這組金鑰看得到的資料庫。 */
    static List<Notion.Item> databases(String token) throws Notion.Problem {
        try { return new Notion((m, u, b) -> call(m, u, b, token)).databases(); }
        catch (IllegalArgumentException e) { throw new Notion.Problem("金鑰格式不對，請重新複製一次。"); }
    }

    /** 抓最新預報；失敗時改用之前存下來的，都沒有就回傳 null。 */
    static Weather weather(Store s, LocalDate day) {
        int city = s.city();
        try {
            String json = call("GET", Weather.url(city), null, null);
            Weather w = Weather.read(json, day.toString(), Weather.CITIES[city]);
            if (w != null) { s.p.edit().putString("wx_" + city, json).apply(); return w; }
        } catch (Exception e) { /* 改用存檔 */ }
        return saved(s, day);
    }

    static Weather saved(Store s, LocalDate day) {
        int city = s.city();
        try { return Weather.read(s.p.getString("wx_" + city, "{}"), day.toString(), Weather.CITIES[city]); }
        catch (Exception e) { return null; }
    }
}
