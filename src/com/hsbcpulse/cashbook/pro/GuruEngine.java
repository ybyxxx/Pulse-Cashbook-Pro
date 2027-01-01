package com.hsbcpulse.cashbook.pro;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Travel Guru 会员计划计算引擎（纯 JVM）。
 *
 * 规则（2027）：
 * - 登记后自动成为 GO 级；GO 的 3% 需「连续 N 个历月累计合资格外币签账 ≥ 8,000」解锁（默认从达标后的下下个月 1 日起，
 *   即第 3 个达标月结束后的次月 1 日，与升级同口径）；
 * - GING：累计合资格外币签账 ≥ 30,000 且合资格机票/邮轮/酒店预订 ≥ 3 次（单笔净额 ≥ 800）；
 * - GURU：累计 ≥ 70,000 且预订 ≥ 6 次；
 * - 等级于达标后的下个月 1 日生效，每月最多升一级（不可跳级），升级后累计清零；
 * - 仅计海外实体店等合资格外币签账（海外 + 澳门；内地不计；网上不计；电子钱包不计）；
 * - 各级别有各自的会籍年度额外回赠上限；
 * - 支持「手动指定等级」覆盖自动推演（C 方案）：覆盖时按该等级费率与上限对全部合资格单计算，不做升级推演。
 */
public final class GuruEngine {

    private GuruEngine() {}

    public static class TierStep {
        public String date = "";
        public String tierId = "";
        public String tierName = "";
    }

    public static class Result {
        public boolean registered = false;
        public boolean manual = false;
        /** 期末等级（自动推演）或手动指定等级。 */
        public String tierId = "";
        public String tierName = "";
        /** 会籍期累计合资格外币签账。 */
        public double eligibleSpend = 0;
        /** 会籍期合资格预订次数（单笔净额 ≥ bookingMinAmount 且带 travelBooking 标记）。 */
        public int bookingCount = 0;
        /** 额外奖赏合计。 */
        public double totalExtra = 0;
        /** 当前等级已用 / 上限。 */
        public double capUsed = 0;
        public double capAmount = 0;
        public String membershipStart = "";
        public String membershipEnd = "";
        /** GO 3% 解锁生效日（未解锁为空串）。 */
        public String goUnlockDate = "";
        public final Map<Long, Double> rebateByOrder = new HashMap<>();
        public final List<TierStep> steps = new ArrayList<>();
    }

    /** 按登记日期与覆盖设置计算；regDate 为空返回 registered=false 的空结果。 */
    public static Result evaluate(List<Order> orders, GuruProgram p, String regDate, String override) {
        Result res = new Result();
        if (p == null || orders == null) return res;
        if (regDate == null || regDate.length() < 10) return res;
        LocalDate start;
        try {
            start = LocalDate.parse(regDate);
        } catch (Exception e) {
            return res;
        }
        LocalDate end = start.plusMonths(Math.max(1, p.membershipMonths)).minusDays(1);
        res.registered = true;
        res.membershipStart = start.toString();
        res.membershipEnd = end.toString();
        res.tierId = p.tiers.isEmpty() ? "GO" : p.tiers.get(0).id;
        res.tierName = p.tiers.isEmpty() ? "" : p.tiers.get(0).name;
        res.capAmount = p.tiers.isEmpty() ? 0 : p.tiers.get(0).capAmount;

        // 合资格订单（会籍期内 + 地区/渠道/支付方式资格），按日期升序
        List<Order> elig = new ArrayList<>();
        for (Order o : orders) {
            if (o == null || o.date == null || o.date.length() < 10) continue;
            if (o.date.compareTo(res.membershipStart) < 0 || o.date.compareTo(res.membershipEnd) > 0) continue;
            if (o.netAmount() <= 0) continue;
            if (!p.eligibleOrder(o)) continue;
            elig.add(o);
        }
        elig.sort((a, b) -> {
            int c = a.date.compareTo(b.date);
            if (c != 0) return c;
            return Long.compare(a.createdAt, b.createdAt);
        });

        for (Order o : elig) {
            res.eligibleSpend += o.netAmount();
            if (o.travelBooking && o.netAmount() >= p.bookingMinAmount) res.bookingCount++;
        }
        res.eligibleSpend = Cashback.round2(res.eligibleSpend);

        if (p.tiers.isEmpty()) return res;

        // ---------- 手动覆盖 ----------
        String ov = override == null ? "" : override.trim();
        if (!ov.isEmpty() && !RegState.GURU_AUTO.equalsIgnoreCase(ov)) {
            GuruTier t = p.tierById(ov);
            if (t != null) {
                res.manual = true;
                res.tierId = t.id;
                res.tierName = t.name;
                res.capAmount = t.capAmount;
                double used = 0;
                for (Order o : elig) {
                    double rebate = o.netAmount() * t.rate;
                    if (t.capAmount > 0) {
                        double remain = Math.max(0, t.capAmount - used);
                        rebate = Math.min(rebate, remain);
                        used += rebate;
                    }
                    if (rebate > 0) {
                        res.rebateByOrder.put(o.id, rebate);
                        res.totalExtra += rebate;
                    }
                }
                res.capUsed = Cashback.round2(used);
                res.totalExtra = Cashback.round2(res.totalExtra);
                return res;
            }
        }

        // ---------- 自动推演 ----------
        // 按月分组（只取会籍期内月份）
        YearMonth startYm = YearMonth.from(start);
        YearMonth endYm = YearMonth.from(end);
        Map<String, List<Order>> byMonth = new HashMap<>();
        Map<String, Double> spendByMonth = new HashMap<>();
        for (Order o : elig) {
            String mk = o.date.substring(0, 7);
            List<Order> list = byMonth.get(mk);
            if (list == null) {
                list = new ArrayList<>();
                byMonth.put(mk, list);
            }
            list.add(o);
            Double s = spendByMonth.get(mk);
            spendByMonth.put(mk, (s == null ? 0 : s) + o.netAmount());
        }

        // GO 解锁：连续 unlockConsecutiveMonths 个历月累计 ≥ unlockMinSpend → 之后的下个月 1 日
        List<YearMonth> months = new ArrayList<>();
        for (YearMonth ym = startYm; !ym.isAfter(endYm); ym = ym.plusMonths(1)) months.add(ym);
        String goUnlock = "";
        int need = Math.max(1, p.unlockConsecutiveMonths);
        for (int i = 0; i + need <= months.size(); i++) {
            double sum = 0;
            for (int k = 0; k < need; k++) {
                Double s = spendByMonth.get(months.get(i + k).toString());
                sum += s == null ? 0 : s;
            }
            if (sum >= p.unlockMinSpend) {
                YearMonth after = months.get(i + need - 1).plusMonths(1);
                goUnlock = after.atDay(1).toString();
                break;
            }
        }
        res.goUnlockDate = goUnlock;

        int cur = 0;                     // 当前等级下标
        int pending = -1;                // 下月 1 日待生效的等级下标
        double spendSince = 0;           // 当前等级内累计（用于下次升级）
        int bookingsSince = 0;
        double[] capUsed = new double[p.tiers.size()];
        boolean unlocked = false;

        for (YearMonth ym : months) {
            String firstDay = ym.atDay(1).toString();
            // 月初：生效待升级
            if (pending >= 0) {
                cur = pending;
                pending = -1;
                spendSince = 0;
                bookingsSince = 0;
                TierStep step = new TierStep();
                step.date = firstDay;
                step.tierId = p.tiers.get(cur).id;
                step.tierName = p.tiers.get(cur).name;
                res.steps.add(step);
            }
            if (!unlocked && !goUnlock.isEmpty() && firstDay.compareTo(goUnlock) >= 0) unlocked = true;

            List<Order> monthOrders = byMonth.get(ym.toString());
            if (monthOrders != null) {
                GuruTier curTier = p.tiers.get(cur);
                for (Order o : monthOrders) {
                    spendSince += o.netAmount();
                    if (o.travelBooking && o.netAmount() >= p.bookingMinAmount) bookingsSince++;
                    double rate = curTier.rate;
                    if (cur == 0 && !unlocked) rate = 0; // GO 未解锁
                    if (rate > 0) {
                        double rebate = o.netAmount() * rate;
                        if (curTier.capAmount > 0) {
                            double remain = Math.max(0, curTier.capAmount - capUsed[cur]);
                            rebate = Math.min(rebate, remain);
                            capUsed[cur] += rebate;
                        }
                        if (rebate > 0) {
                            res.rebateByOrder.put(o.id, rebate);
                            res.totalExtra += rebate;
                        }
                    }
                }
            }

            // 月末：判断能否升到下一级（每月最多升一级，不可跳级）
            if (pending < 0 && cur + 1 < p.tiers.size()) {
                GuruTier next = p.tiers.get(cur + 1);
                if (spendSince >= next.minSpend && bookingsSince >= next.minBookings) {
                    pending = cur + 1;
                }
            }
        }

        GuruTier finalTier = p.tiers.get(cur);
        res.tierId = finalTier.id;
        res.tierName = finalTier.name;
        res.capAmount = finalTier.capAmount;
        res.capUsed = Cashback.round2(capUsed[cur]);
        res.totalExtra = Cashback.round2(res.totalExtra);
        return res;
    }

    /** 等级进度摘要（用于主页/登记页文案）。 */
    public static String summary(GuruProgram p, Result r) {
        if (p == null || r == null) return "";
        if (!r.registered) return "未登记";
        StringBuilder sb = new StringBuilder();
        sb.append(r.tierName.isEmpty() ? r.tierId : r.tierName);
        sb.append(" · 外币签账 ").append(Cashback.n0(r.eligibleSpend));
        if (r.bookingCount > 0) sb.append(" · 预订 ").append(r.bookingCount).append(" 次");
        if (r.capAmount > 0) {
            sb.append(" · 额外返现已用 ").append(Cashback.format(r.capUsed)).append(" / ").append(Cashback.n0(r.capAmount));
        }
        if ("GO".equals(r.tierId) && !r.manual && r.goUnlockDate.isEmpty()) {
            sb.append(" · GO 3% 未解锁");
        }
        return sb.toString();
    }
}
