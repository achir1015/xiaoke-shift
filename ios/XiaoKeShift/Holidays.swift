import Foundation

/// 特殊假日：離線計算台灣國定假日＋使用者自訂（同 Android Holidays.java）。
/// 依《紀念日及節日實施條例》：元旦、小年夜、除夕、春節（初一～初三）、和平紀念日、兒童節、清明節、勞動節、
/// 端午節、中秋節、教師節、國慶日、臺灣光復暨金門古寧頭大捷紀念日、行憲紀念日。
/// 補假：逢週六於前一上班日、逢週日於次一上班日；春節假期逢週末一律往後補。兒童節與清明同日時提前一天（逢週四延後）。
/// 月曆格子用短名（name），清單、截圖、語音用正式名稱（fullName）。
enum Holidays {
    private static var cache: [Int: [String: String]] = [:]
    private static var makeupOf: [String: String] = [:]

    static let FULL: [String: String] = [
        "元旦": "中華民國開國紀念日（元旦）", "小年夜": "農曆小年夜", "除夕": "農曆除夕",
        "清明節": "清明節（民族掃墓節）", "教師節": "孔子誕辰紀念日（教師節）",
        "光復節": "臺灣光復暨金門古寧頭大捷紀念日"]

    static let RULES = """
    ・原住民族歲時祭儀：具原住民身分者，可依所屬族別歲時祭儀擇定 3 日放假。
    ・選舉與公投日：總統副總統、公職人員選舉罷免投票日及公民投票日，具投票權且當日原為工作日者放假 1 日（遇例假或休息日不另補假）。
    ・特定職業節日：如消防節、警察節、軍人節、海巡節等，依各機關或單位規定辦理。
    ・補假原則：國定假日逢週六於前一上班日補假、逢週日於次一上班日補假（本 App 已自動計算；實際以行政院人事行政總處公告為準，可用「自訂假日」修正）。
    """

    private static func base(_ y: Int) -> [String: String] {
        var m: [String: String] = [
            Day(y, 1, 1).key: "元旦", Day(y, 2, 28).key: "和平紀念日", Day(y, 5, 1).key: "勞動節",
            Day(y, 9, 28).key: "教師節", Day(y, 10, 10).key: "國慶日", Day(y, 10, 25).key: "光復節",
            Day(y, 12, 25).key: "行憲紀念日"]
        var c = Day(y, 1, 1)
        var prev: String?, prev2: String?, qingming: String?
        while c.y == y {
            let k = c.key, lunar = Almanac.lunarString(c)
            if lunar == "正月初一" {
                m[k] = "春節"
                if let p = prev { m[p] = "除夕" }
                if let p = prev2 { m[p] = "小年夜" }
            } else if lunar == "正月初二" || lunar == "正月初三" { m[k] = "春節" }
            else if lunar == "五月初五" { m[k] = "端午節" }
            else if lunar == "八月十五" { m[k] = "中秋節" }
            if Almanac.termOn(c) == "清明" { m[k] = "清明節"; qingming = k }
            prev2 = prev
            prev = k
            c = c.adding(1)
        }
        let kids = Day(y, 4, 4)
        if kids.key == qingming { m[kids.adding(kids.weekday == 5 ? 1 : -1).key] = "兒童節" } else { m[kids.key] = "兒童節" }
        return m
    }

    static func year(_ y: Int) -> [String: String] {
        if let m = cache[y] { return m }
        var all = base(y)
        all[Day(y + 1, 1, 1).key] = "元旦"                  // 元旦逢週六 → 前一年 12/31 補假
        var makeup: [String: String] = [:]
        for k in all.keys.sorted() {
            guard var c = Day(key: k), c.isWeekend, let n = all[k] else { continue }
            let spring = n == "小年夜" || n == "除夕" || n == "春節"
            let step = !spring && c.weekday == 7 ? -1 : 1
            repeat { c = c.adding(step) } while c.isWeekend || all[c.key] != nil || makeup[c.key] != nil
            makeup[c.key] = n
        }
        var m = all.filter { $0.key.hasPrefix("\(y)-") }
        for (k, v) in makeup where k.hasPrefix("\(y)-") { m[k] = "補假"; makeupOf[k] = v }
        cache[y] = m
        return m
    }

    /// 短名的正式名稱；補假寫成「補假（端午節）」。
    static func full(_ key: String, _ short: String) -> String {
        if short == "補假" { return makeupOf[key].map { "補假（" + $0 + "）" } ?? "補假" }
        return FULL[short] ?? short
    }

    // MARK: 每年重覆的自訂假日（同 Android）
    // 和一次性的自訂假日存在同一個 holidays：「S05-20」＝每年國曆 5/20，「L03-23」＝每年農曆 3/23（閏月不算）。
    // 農曆 30 日的規則，遇到小月（只有 29 天）就放在 29 日。

    static func solarRuleKey(_ day: Day) -> String { "S" + String(day.key.dropFirst(5)) }

    static func lunarRuleKey(_ day: Day) -> String? {
        guard let md = Almanac.lunarMD(day), !md.leap else { return nil }
        return String(format: "L%02d-%02d", md.m, md.d)
    }

    static func isRule(_ k: String) -> Bool { k.hasPrefix("S") || k.hasPrefix("L") }

    /// 規則鍵的說明，例如「每年農曆 3/23」。
    static func ruleText(_ k: String) -> String {
        let p = k.dropFirst().split(separator: "-").compactMap { Int($0) }
        guard p.count == 2 else { return k }
        if !k.hasPrefix("L") { return "每年國曆 \(p[0])/\(p[1])" }
        let d = p[1], DG = Array("一二三四五六七八九"), TP = Array("初十廿"), MN = Array("正二三四五六七八九十冬臘")
        guard (1...12).contains(p[0]), (1...30).contains(d) else { return k }
        let ds = d == 10 ? "初十" : d == 20 ? "二十" : d == 30 ? "三十" : String(TP[d / 10]) + String(DG[d % 10 - 1])
        return "每年農曆 \(MN[p[0] - 1])月" + ds
    }

    /// 這天的自訂假日來源鍵：一次性日期優先，再來每年國曆、每年農曆；沒有回 nil。
    static func customSource(_ s: Store, _ day: Day) -> String? {
        if !s.customHoliday(day.key).isEmpty { return day.key }
        let sk = solarRuleKey(day)
        if !s.customHoliday(sk).isEmpty { return sk }
        guard let lk = lunarRuleKey(day) else { return nil }
        if !s.customHoliday(lk).isEmpty { return lk }
        if lk.hasSuffix("-29"), let n = Almanac.lunarMD(day.adding(1)), n.d == 1 {   // 小月：30 日的規則放在 29 日
            let l30 = String(lk.prefix(4)) + "30"
            if !s.customHoliday(l30).isEmpty { return l30 }
        }
        return nil
    }

    static func custom(_ s: Store, _ day: Day) -> String {
        customSource(s, day).map { s.customHoliday($0) } ?? ""
    }

    /// 某天的假日名稱（自訂優先），沒有就回空字串。月曆格子用。
    static func name(_ s: Store, _ day: Day) -> String {
        let custom = Self.custom(s, day)
        if !custom.isEmpty { return custom }
        if !s.flag("showHolidays", true) { return "" }
        return year(day.y)[day.key] ?? ""
    }

    /// 正式名稱（清單、截圖、語音用）。
    static func fullName(_ s: Store, _ day: Day) -> String {
        let custom = Self.custom(s, day)
        if !custom.isEmpty { return custom }
        let n = name(s, day)
        return n.isEmpty ? "" : full(day.key, n)
    }

    /// 發薪日：每月固定日期，或從起始日起固定週期。
    static func isPayday(_ s: Store, _ day: Day) -> Bool {
        switch s.pref("payMode", "none") {
        case "day":
            return day.d == min(s.num("payDay", 5), Day.daysIn(day.y, day.m))
        case "period":
            let start = s.pref("payStart", "")
            let period = max(1, s.num("payPeriod", 14))
            if start.isEmpty || day.key < start { return false }
            return Day.between(start, day.key) % period == 0
        default:
            return false
        }
    }
}
