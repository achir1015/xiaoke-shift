package com.achir.xiaokeshift;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 特殊假日（原版 HolidayActivity 要上網下載；這裡離線計算台灣國定假日＋使用者自訂）。
 * 依《紀念日及節日實施條例》國定假日：元旦、小年夜、除夕、春節（初一～初三）、和平紀念日、兒童節、
 * 清明節（民族掃墓節）、勞動節、端午節、中秋節、教師節（孔子誕辰紀念日）、國慶日、
 * 臺灣光復暨金門古寧頭大捷紀念日、行憲紀念日。
 * 補假：逢週六於前一上班日補假、逢週日於次一上班日補假；春節假期（小年夜～初三）逢週末一律往後補。
 * 兒童節與清明節同一天時，兒童節提前一天（逢週四則延後一天）。
 * 月曆格子用短名（name），清單、截圖、語音用正式名稱（fullName）。
 */
final class Holidays {
    private static final Map<Integer, Map<String, String>> cache = new HashMap<>();
    private static final Map<String, String> makeupOf = new HashMap<>();   // 補假日 → 原本的假日短名

    static final String[][] FULL = {
            {"元旦", "中華民國開國紀念日（元旦）"}, {"小年夜", "農曆小年夜"}, {"除夕", "農曆除夕"},
            {"清明節", "清明節（民族掃墓節）"}, {"教師節", "孔子誕辰紀念日（教師節）"},
            {"光復節", "臺灣光復暨金門古寧頭大捷紀念日"}};

    static final String RULES =
            "其他放假規定：\n"
            + "・原住民族歲時祭儀：具原住民身分者，可依所屬族別歲時祭儀擇定 3 日放假。\n"
            + "・選舉與公投日：總統副總統、公職人員選舉罷免投票日及公民投票日，具投票權且當日原為工作日者放假 1 日（遇例假或休息日不另補假）。\n"
            + "・特定職業節日：如消防節、警察節、軍人節、海巡節等，依各機關或單位規定辦理。\n"
            + "・補假原則：國定假日逢週六於前一上班日補假、逢週日於次一上班日補假（本 App 已自動計算；實際以行政院人事行政總處公告為準，可用「自訂假日」修正）。";

    /** 沒有補假的國定假日（短名）。 */
    private static Map<String, String> base(int y) {
        Map<String, String> m = new HashMap<>();
        m.put(Store.key(y, 1, 1), "元旦");
        m.put(Store.key(y, 2, 28), "和平紀念日");
        m.put(Store.key(y, 5, 1), "勞動節");
        m.put(Store.key(y, 9, 28), "教師節");
        m.put(Store.key(y, 10, 10), "國慶日");
        m.put(Store.key(y, 10, 25), "光復節");
        m.put(Store.key(y, 12, 25), "行憲紀念日");
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, 0, 1);
        String prev = null, prev2 = null, qingming = null;
        while (c.get(Calendar.YEAR) == y) {
            String k = Store.key(c), lunar = Almanac.lunarString(c);
            if (lunar.equals("正月初一")) {
                m.put(k, "春節");
                if (prev != null) m.put(prev, "除夕");
                if (prev2 != null) m.put(prev2, "小年夜");
            } else if (lunar.equals("正月初二") || lunar.equals("正月初三")) m.put(k, "春節");
            else if (lunar.equals("五月初五")) m.put(k, "端午節");
            else if (lunar.equals("八月十五")) m.put(k, "中秋節");
            if (Almanac.cellText(c).equals("清明")) { m.put(k, "清明節"); qingming = k; }
            prev2 = prev;
            prev = k;
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        String kids = Store.key(y, 4, 4);
        if (kids.equals(qingming)) {
            Calendar k4 = Store.parse(kids);
            k4.add(Calendar.DAY_OF_MONTH, k4.get(Calendar.DAY_OF_WEEK) == Calendar.THURSDAY ? 1 : -1);
            m.put(Store.key(k4), "兒童節");
        } else m.put(kids, "兒童節");
        return m;
    }

    private static boolean weekend(Calendar c) {
        int d = c.get(Calendar.DAY_OF_WEEK);
        return d == Calendar.SATURDAY || d == Calendar.SUNDAY;
    }

    static synchronized Map<String, String> year(int y) {
        Map<String, String> m = cache.get(y);
        if (m != null) return m;
        Map<String, String> all = new HashMap<>(base(y));
        all.put(Store.key(y + 1, 1, 1), "元旦");                // 元旦逢週六 → 前一年 12/31 補假
        List<String> ks = new ArrayList<>(all.keySet());
        Collections.sort(ks);
        Map<String, String> makeup = new HashMap<>();
        for (String k : ks) {
            Calendar c = Store.parse(k);
            if (!weekend(c)) continue;
            String n = all.get(k);
            boolean spring = n.equals("小年夜") || n.equals("除夕") || n.equals("春節");
            int step = !spring && c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ? -1 : 1;
            do c.add(Calendar.DAY_OF_MONTH, step);
            while (weekend(c) || all.containsKey(Store.key(c)) || makeup.containsKey(Store.key(c)));
            makeup.put(Store.key(c), n);
        }
        m = new HashMap<>();
        for (Map.Entry<String, String> e : all.entrySet()) if (e.getKey().startsWith(y + "-")) m.put(e.getKey(), e.getValue());
        for (Map.Entry<String, String> e : makeup.entrySet())
            if (e.getKey().startsWith(y + "-")) { m.put(e.getKey(), "補假"); makeupOf.put(e.getKey(), e.getValue()); }
        cache.put(y, m);
        return m;
    }

    /** 短名的正式名稱；補假寫成「補假（端午節）」。 */
    static String full(String key, String shortName) {
        if (shortName.equals("補假")) {
            String o = makeupOf.get(key);
            return o == null ? "補假" : "補假（" + o + "）";
        }
        for (String[] f : FULL) if (f[0].equals(shortName)) return f[1];
        return shortName;
    }

    // ---------------------------------------------------------------- 每年重覆的自訂假日
    // 和一次性的自訂假日存在同一個 holidays 物件：「S05-20」＝每年國曆 5/20，「L03-23」＝每年農曆 3/23（閏月不算）。
    // 農曆 30 日的規則，遇到小月（只有 29 天）就放在 29 日。

    static String solarRuleKey(String key) { return "S" + key.substring(5); }

    /** 這天對應的農曆規則鍵（閏月回 null）。 */
    static String lunarRuleKey(String key) {
        int[] md = Almanac.lunarMD(Store.parse(key));
        if (md == null || md[2] == 1) return null;
        return String.format(java.util.Locale.US, "L%02d-%02d", md[0], md[1]);
    }

    static boolean isRule(String k) { return k.startsWith("S") || k.startsWith("L"); }

    /** 規則鍵的說明，例如「每年農曆 3/23」。 */
    static String ruleText(String k) {
        String[] p = k.substring(1).split("-");
        int m = Integer.parseInt(p[0]), d = Integer.parseInt(p[1]);
        if (!k.startsWith("L")) return "每年國曆 " + m + "/" + d;
        String dg = "一二三四五六七八九";
        String ds = d == 10 ? "初十" : d == 20 ? "二十" : d == 30 ? "三十" : "初十廿".charAt(d / 10) + "" + dg.charAt(d % 10 - 1);
        return "每年農曆 " + "正二三四五六七八九十冬臘".charAt(m - 1) + "月" + ds;
    }

    /** 這天的自訂假日來源鍵：一次性日期優先，再來每年國曆、每年農曆；沒有回 null。 */
    static String customSource(Store s, String key) {
        if (!s.customHoliday(key).isEmpty()) return key;
        String sk = solarRuleKey(key);
        if (!s.customHoliday(sk).isEmpty()) return sk;
        String lk = lunarRuleKey(key);
        if (lk == null) return null;
        if (!s.customHoliday(lk).isEmpty()) return lk;
        if (lk.endsWith("-29")) {                          // 小月：農曆 30 日的規則放在 29 日
            Calendar n = Store.parse(key);
            n.add(Calendar.DAY_OF_MONTH, 1);
            int[] md = Almanac.lunarMD(n);
            String l30 = lk.substring(0, 4) + "30";
            if (md != null && md[1] == 1 && !s.customHoliday(l30).isEmpty()) return l30;
        }
        return null;
    }

    static String custom(Store s, String key) {
        String src = customSource(s, key);
        return src == null ? "" : s.customHoliday(src);
    }

    /** 某天的假日名稱（自訂優先），沒有就回空字串。月曆格子用。 */
    static String name(Store s, String key) {
        String custom = custom(s, key);
        if (!custom.isEmpty()) return custom;
        if (!s.flag("showHolidays", true)) return "";
        try {
            String n = year(Integer.parseInt(key.substring(0, 4))).get(key);
            return n == null ? "" : n;
        } catch (Exception e) { return ""; }
    }

    /** 正式名稱（清單、截圖、語音用）。 */
    static String fullName(Store s, String key) {
        String custom = custom(s, key);
        if (!custom.isEmpty()) return custom;
        String n = name(s, key);
        return n.isEmpty() ? "" : full(key, n);
    }

    /** 發薪日：每月固定日期，或從起始日起固定週期。 */
    static boolean isPayday(Store s, String key) {
        String mode = s.pref("payMode", "none");
        if (mode.equals("day")) {
            Calendar c = Store.parse(key);
            if (c == null) return false;
            int d = Math.min(s.num("payDay", 5), c.getActualMaximum(Calendar.DAY_OF_MONTH));
            return c.get(Calendar.DAY_OF_MONTH) == d;
        }
        if (mode.equals("period")) {
            String start = s.pref("payStart", "");
            int period = Math.max(1, s.num("payPeriod", 14));
            if (start.isEmpty() || key.compareTo(start) < 0) return false;
            return Store.daysBetween(start, key) % period == 0;
        }
        return false;
    }
}
