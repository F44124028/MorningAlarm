package tw.jeannie.morningalarm;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 早上要唸的稿子。 */
final class Script {
    private Script() {}

    private static final String[] NUM = {"一", "二", "三", "四", "五", "六", "七", "八"};

    static final class Task {
        String text, time = "";
        Task(String text, String time) { this.text = text; this.time = time; }
    }

    static String greeting(String name, LocalDateTime now) {
        return (name.isEmpty() ? "" : name + "，") + "早安。今天是 " + now.getMonthValue() + " 月 " + now.getDayOfMonth() + " 日，星期"
                + "一二三四五六日".charAt(now.getDayOfWeek().getValue() - 1) + "，現在" + clock(now.getHour(), now.getMinute()) + "。";
    }

    static String clock(int h, int m) {
        String part = h < 5 ? "凌晨" : h < 12 ? "早上" : h < 13 ? "中午" : h < 18 ? "下午" : "晚上";
        int h12 = h == 0 ? 12 : h > 12 ? h - 12 : h;
        return part + " " + h12 + " 點" + (m == 0 ? "" : " " + m + " 分");
    }

    static List<String> tasks(List<Task> list) {
        List<String> out = new ArrayList<>();
        if (list.isEmpty()) {
            out.add("你今天沒有列任何重要的事。沒有計畫，不代表可以繼續睡。");
            return out;
        }
        out.add("今天有 " + list.size() + " 件重要的事要完成。");
        for (int i = 0; i < list.size() && i < NUM.length; i++) {
            Task t = list.get(i);
            String time = "";
            if (t.time.length() == 5)
                time = clock(Integer.parseInt(t.time.substring(0, 2)), Integer.parseInt(t.time.substring(3))) + "，";
            out.add("第" + NUM[i] + "，" + time + t.text + "。");
        }
        if (list.size() > NUM.length) out.add("後面還有 " + (list.size() - NUM.length) + " 件，自己看畫面。");
        return out;
    }
}
