package tw.jeannie.morningalarm;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Locale;

/** 天氣資料來自 Open-Meteo（CC BY 4.0），不需要金鑰。 */
final class Weather {
    static final int SUN = 0, CLOUD = 1, RAIN = 2;
    static final String[] CITIES = {"基隆","台北","新北","桃園","新竹市","新竹縣","苗栗","台中","彰化","南投","雲林",
            "嘉義市","嘉義縣","台南","高雄","屏東","宜蘭","花蓮","台東","澎湖","金門","馬祖"};
    static final double[][] COORDS = {{25.13,121.74},{25.04,121.56},{25.01,121.46},{24.99,121.30},{24.81,120.97},{24.84,121.01},
            {24.56,120.82},{24.15,120.67},{24.08,120.54},{23.91,120.68},{23.71,120.54},{23.48,120.45},{23.46,120.33},{22.99,120.21},
            {22.63,120.30},{22.68,120.49},{24.75,121.75},{23.99,121.60},{22.76,121.14},{23.57,119.58},{24.43,118.32},{26.16,119.95}};

    String city, sky, range, rain, summary, wear;
    int icon;

    private Weather() {}

    static String url(int city) {
        return String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max,apparent_temperature_min,"
                + "precipitation_probability_max,uv_index_max,wind_gusts_10m_max&timezone=Asia%%2FTaipei&forecast_days=3",
                COORDS[city][0], COORDS[city][1]);
    }

    /** 讀出某一天的天氣和穿衣建議；資料不完整就回傳 null。 */
    static Weather read(String json, String date, String city) throws JSONException {
        JSONObject d = new JSONObject(json).optJSONObject("daily");
        JSONArray t = d == null ? null : d.optJSONArray("time");
        int i = 0;
        while (t != null && i < t.length() && !date.equals(t.optString(i))) i++;
        if (t == null || i == t.length()) return null;
        double hi = val(d, "temperature_2m_max", i, Double.NaN), lo = val(d, "temperature_2m_min", i, Double.NaN);
        if (Double.isNaN(hi) || Double.isNaN(lo)) return null;
        int code = (int) val(d, "weather_code", i, 2);
        double rain = val(d, "precipitation_probability_max", i, -1);
        long h = Math.round(hi), l = Math.round(lo);
        boolean wet = rain >= 50 || code >= 61 && code <= 67 || code >= 80 && code <= 82 || code >= 95;

        Weather w = new Weather();
        w.city = city;
        w.sky = name(code);
        w.range = l + "–" + h + "°";
        w.rain = rain < 0 ? "" : "降雨 " + Math.round(rain) + "%";
        w.icon = wet || code >= 51 && code <= 57 ? RAIN : code <= 2 ? SUN : CLOUD;
        w.summary = city + "今天" + w.sky + "，" + deg(l) + " 到 " + deg(h) + " 度"
                + (rain < 0 ? "" : "，降雨機率百分之 " + Math.round(rain)) + "。";
        w.wear = wear(val(d, "apparent_temperature_min", i, lo), val(d, "apparent_temperature_max", i, hi), l, h, wet, rain, code,
                val(d, "uv_index_max", i, 0), val(d, "wind_gusts_10m_max", i, 0));
        return w;
    }

    /** 用體感溫度決定穿什麼，唸出來的則是實際溫度。 */
    private static String wear(double cold, double hot, long lo, long hi, boolean wet, double rain, int code, double uv, double gust) {
        StringBuilder s = new StringBuilder();
        if (cold <= 10) s.append("早上只有").append(lo < 0 ? "" : " ").append(deg(lo)).append(" 度，毛衣加厚外套，圍巾也帶著。");
        else if (cold <= 15) s.append("早上 ").append(deg(lo)).append(" 度有點冷，長袖加一件厚外套。");
        else if (cold <= 20) s.append("早上 ").append(deg(lo)).append(" 度偏涼，穿薄長袖加一件外套。");
        else if (cold <= 24) s.append("早上 ").append(deg(lo)).append(" 度，穿短袖加一件薄外套。");
        else s.append("一整天都不冷，穿短袖就好。");

        if (hot >= 33) s.append("中午很悶熱，選透氣的衣服，水要多喝。");
        else if (hot >= 24 && hot - cold >= 7) {
            s.append("中午會到 ").append(deg(hi)).append(" 度，").append(cold <= 20 ? "裡面穿短袖，熱了可以脫。" : "熱了把外套脫掉。");
        }
        if (code >= 95) s.append("可能打雷下雨，雨衣要帶，鞋子穿不怕濕的。");
        else if (wet) s.append("會下雨，帶傘，騎車帶雨衣，鞋子穿不怕濕的。");
        else if (rain >= 30) s.append("可能飄雨，包包放一把折傘。");
        if (gust >= 60) s.append("風很大，外套選擋風的，騎車小心。");
        if (uv >= 8) s.append("太陽很強，防曬要擦，帽子戴著。");
        return s.toString();
    }

    private static double val(JSONObject d, String key, int i, double fallback) {
        JSONArray a = d.optJSONArray(key);
        return a == null || a.isNull(i) ? fallback : a.optDouble(i, fallback);
    }

    private static String deg(long v) { return v < 0 ? "零下 " + -v : String.valueOf(v); }

    private static String name(int c) {
        if (c == 0) return "晴天";
        if (c == 1) return "大致晴朗";
        if (c == 2) return "晴時多雲";
        if (c == 3) return "陰天";
        if (c == 45 || c == 48) return "有霧";
        if (c >= 51 && c <= 57) return "有毛毛雨";
        if (c == 65 || c == 67 || c == 82) return "有大雨";
        if (c >= 61 && c <= 66) return "會下雨";
        if (c == 80 || c == 81) return "有陣雨";
        if (c >= 71 && c <= 77 || c == 85 || c == 86) return "會下雪";
        if (c >= 95) return "有雷雨";
        return "多雲";
    }
}
