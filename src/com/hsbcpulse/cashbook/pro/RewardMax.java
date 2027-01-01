package com.hsbcpulse.cashbook.pro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 「最高优惠」计算（纯 JVM）：按当前规则集算出指定自然年的
 * 1) 各项活动可获得的额外奖赏上限及合计；
 * 2) 达成上限所需的大致签账额；
 * 3) 最佳回赠场景（哪类消费叠起来回赠率最高）。
 *
 * 全部由 RuleSet 推导，规则更新后自动变化，不写死任何数字。
 */
public final class RewardMax {

    private RewardMax() {}

    public static class Item {
        public String id = "";
        public String name = "";
        public String type = "";
        /** 该活动在年内的额外奖赏上限合计（奖赏钱）。 */
        public double cap = 0;
        /** 达成上限所需合资格签账（近似；月度上限按每月需求×月数）。 */
        public double spendNeed = 0;
        /** 覆盖的月份数。 */
        public int months = 0;
        /** 月度上限时 = 每月所需签账；年度上限时 = 全年所需签账。 */
        public boolean monthly = false;
        /** 年度型活动的折算月均签账（spendNeed / 覆盖月数）。 */
        public double monthlyAvgSpend = 0;
        /** 有效期描述，如 "1–6 月" / "全年"。 */
        public String period = "";
        public String note = "";
    }

    public static class Scenario {
        public String label = "";
        public double rate = 0;
        public String detail = "";
    }

    public static class Report {
        public int year = 0;
        public double baseRate = 0;
        public double totalExtraMax = 0;
        public final List<Item> items = new ArrayList<>();
        /** 按回赠率从高到低，最多 6 条。 */
        public final List<Scenario> best = new ArrayList<>();
    }

    public static Report compute(RuleSet rs, int year) {
        Report rep = new Report();
        rep.year = year;
        rep.baseRate = rs.baseRate;
        if (rs == null) return rep;

        for (RewardActivity a : rs.activitiesInYear(year)) {
            Item it = item(rs, a, year);
            if (it != null) {
                rep.items.add(it);
                rep.totalExtraMax += it.cap;
            }
        }
        GuruProgram gp = rs.guru();
        if (gp != null && gp.topTier() != null && guruCoversYear(gp, year)) {
            GuruTier top = gp.topTier();
            Item it = new Item();
            it.id = gp.id;
            it.name = gp.name + "（" + top.name + "）";
            it.type = GuruProgram.TYPE_GURU;
            it.cap = top.capAmount;
            it.spendNeed = top.rate > 0 ? top.capAmount / top.rate : 0;
            it.months = 12;
            it.period = "会籍年度";
            it.monthlyAvgSpend = it.spendNeed / 12;
            it.note = "需登记（" + gp.regStartsOn + " ~ " + gp.regEndsOn + "）";
            rep.items.add(it);
            rep.totalExtraMax += it.cap;
        }
        rep.totalExtraMax = RuleEngine.round2(rep.totalExtraMax);

        rep.best.addAll(scenarios(rs, year));
        return rep;
    }

    // ---------- 单项活动上限 ----------

    private static Item item(RuleSet rs, RewardActivity a, int year) {
        int months = monthsCovered(a, year);
        if (months <= 0) return null;
        boolean monthly = RewardActivity.SCOPE_MONTH.equals(a.capScope);
        Item it = new Item();
        it.id = a.id;
        it.name = a.name;
        it.type = a.type;
        it.months = months;
        it.monthly = monthly;
        it.period = periodLabel(a, year);

        if (RewardActivity.SCOPE_NONE.equals(a.capScope) || a.capAmount <= 0) {
            // 无上限：不计入最高上限合计，但列出来提示
            it.cap = 0;
            it.spendNeed = 0;
            it.note = "无上限";
            return it;
        }
        if (RewardActivity.LIMIT_REBATE.equals(a.capLimitType)) {
            it.cap = monthly ? a.capAmount * months : a.capAmount;
            double perMonth = a.rate > 0 ? a.capAmount / a.rate : 0;
            if (monthly) {
                if (RewardActivity.TIMING_AFTER.equals(a.thresholdTiming) && a.minMonthlySpend > 0) {
                    perMonth = a.minMonthlySpend + perMonth;
                    it.note = "每月先满 " + Cashback.n0(a.minMonthlySpend) + "，其后约 "
                            + Cashback.n0(a.capAmount / a.rate) + " 享 " + RuleEngine.pct(a.rate) + "%";
                } else if (a.minMonthlySpend > 0) {
                    perMonth = Math.max(a.minMonthlySpend, perMonth);
                    it.note = "每月满 " + Cashback.n0(a.minMonthlySpend) + " 后合资格签账享 "
                            + RuleEngine.pct(a.rate) + "%";
                }
                it.spendNeed = perMonth;
            } else {
                it.spendNeed = perMonth;
                it.monthlyAvgSpend = it.spendNeed / Math.max(1, months);
                if (a.minMonthlySpend > 0) it.note = "需满足当月门槛";
            }
        } else {
            // LIMIT_SPEND：限签账额
            double yearSpend = monthly ? a.capAmount * months : a.capAmount;
            it.cap = yearSpend * a.rate;
            it.spendNeed = monthly ? a.capAmount : yearSpend;
            if (!monthly) it.monthlyAvgSpend = it.spendNeed / Math.max(1, months);
            it.note = "限签账 " + Cashback.n0(a.capAmount) + (monthly ? " / 月" : " / 年");
        }
        return it;
    }

    private static int monthsCovered(RewardActivity a, int year) {
        int n = 0;
        for (int m = 1; m <= 12; m++) {
            String first = String.format(java.util.Locale.US, "%04d-%02d-01", year, m);
            String last = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, m,
                    java.time.YearMonth.of(year, m).lengthOfMonth());
            String s = a.startsOn == null || a.startsOn.isEmpty() ? "0000-01-01" : a.startsOn;
            String e = a.endsOn == null || a.endsOn.isEmpty() ? "9999-12-31" : a.endsOn;
            if (e.compareTo(first) < 0 || s.compareTo(last) > 0) continue;
            n++;
        }
        return n;
    }

    private static String periodLabel(RewardActivity a, int year) {
        int firstM = 0, lastM = 0;
        for (int m = 1; m <= 12; m++) {
            String first = String.format(java.util.Locale.US, "%04d-%02d-01", year, m);
            String last = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, m,
                    java.time.YearMonth.of(year, m).lengthOfMonth());
            String s = a.startsOn == null || a.startsOn.isEmpty() ? "0000-01-01" : a.startsOn;
            String e = a.endsOn == null || a.endsOn.isEmpty() ? "9999-12-31" : a.endsOn;
            if (e.compareTo(first) < 0 || s.compareTo(last) > 0) continue;
            if (firstM == 0) firstM = m;
            lastM = m;
        }
        if (firstM == 0) return "";
        if (firstM == 1 && lastM == 12) return "全年";
        if (firstM == lastM) return firstM + " 月";
        return firstM + "–" + lastM + " 月";
    }

    // ---------- 最佳回赠场景 ----------

    private static List<Scenario> scenarios(RuleSet rs, int year) {
        String date = sampleDate(rs, year);
        if (date.isEmpty()) return new ArrayList<>();
        List<Scenario> all = new ArrayList<>();
        String[] regions = {Order.REGION_CN, Order.REGION_MO, Order.REGION_OS, Order.REGION_HK};
        String[] methods = {Order.PAY_APPLE, Order.PAY_UNION_QR, Order.PAY_JUMP_UNION,
                Order.PAY_ALIPAY_WECHAT, Order.PAY_ONLINE_CARD};
        boolean[] channels = {false, true}; // true = 线上
        boolean[] dinings = {true, false};

        for (String region : regions) {
            for (boolean dining : dinings) {
                for (boolean online : channels) {
                    for (String method : methods) {
                        Order o = new Order();
                        o.region = region;
                        o.dining = dining;
                        o.channel = online ? Order.CHANNEL_ONLINE : Order.CHANNEL_OFFLINE;
                        o.payMethod = method;
                        o.payConfirmed = true;
                        o.date = date;
                        o.amount = 100000;
                        double rate = rs.baseRate;
                        StringBuilder detail = new StringBuilder("基础 " + RuleEngine.pct(rs.baseRate) + "%");
                        for (RewardActivity a : rs.activitiesInYear(year)) {
                            if (!a.appliesOn(date)) continue;
                            if (!a.qualifies(o)) continue;
                            // 场景假设：已登记、当月门槛可满足（分析「达标后」的边际回赠率）
                            rate += a.rate;
                            detail.append(" + ").append(a.name);
                        }
                        GuruProgram gp = rs.guru();
                        if (gp != null && gp.topTier() != null && gp.eligibleOrder(o)) {
                            rate += gp.topTier().rate;
                            detail.append(" + ").append(gp.name).append(" ").append(gp.topTier().name);
                        }
                        Scenario sc = new Scenario();
                        // 存「分数」口径（0.11 = 11%），展示统一走 RuleEngine.pct()
                        sc.rate = Math.round(rate * 10000) / 10000.0;
                        sc.label = Order.regionLabel(region)
                                + (online ? " · 线上" : " · 到店")
                                + (dining ? " · 餐饮" : "")
                                + " · " + Order.methodLabel(method);
                        sc.detail = detail.toString();
                        all.add(sc);
                    }
                }
            }
        }
        all.sort((x, y) -> Double.compare(y.rate, x.rate));
        // 同一回赠率只保留第一条（first 已按方法顺序，Apple Pay 在前）
        List<Scenario> out = new ArrayList<>();
        List<Double> seen = new ArrayList<>();
        for (Scenario s : all) {
            if (s.rate <= 0) continue;
            boolean dup = false;
            for (Double v : seen) if (Math.abs(v - s.rate) < 0.001) { dup = true; break; }
            if (dup) continue;
            seen.add(s.rate);
            out.add(s);
            if (out.size() >= 6) break;
        }
        Collections.sort(out, (x, y) -> Double.compare(y.rate, x.rate));
        return out;
    }

    private static boolean guruCoversYear(GuruProgram gp, int year) {
        try {
            int regYear = Integer.parseInt(gp.regStartsOn.substring(0, 4));
            return year >= regYear;
        } catch (Exception e) {
            return true;
        }
    }

    /** 选一个当月活动最多的日期作为场景样例（通常 3 月 15 日，全年/上半年活动都在）。 */
    private static String sampleDate(RuleSet rs, int year) {
        String best = "";
        int bestCount = -1;
        for (int m = 1; m <= 12; m++) {
            String d = String.format(java.util.Locale.US, "%04d-%02d-15", year, m);
            int c = 0;
            for (RewardActivity a : rs.activitiesInYear(year)) {
                if (a.appliesOn(d)) c++;
            }
            if (c > bestCount) { bestCount = c; best = d; }
        }
        return best;
    }
}
