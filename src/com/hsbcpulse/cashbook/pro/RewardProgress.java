package com.hsbcpulse.cashbook.pro;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 「我的进度」计算（纯 JVM）：按当前规则集 + 选定年月的账单，算出每项活动的
 * 门槛进度（如特别奖赏当月合资格签账 / 3,000、内地餐饮 / 1,200）、上限进度
 * （本月返现已得 / 100、赏世界年度合资格签账 / 100,000、Guru 等级与额度），
 * 以及年度额度的月度折算进度。
 *
 * 每条 Task 带 groupId / groupTitle / groupSub / tag，界面按 groupId 分组显示，
 * 同一活动的「门槛」「上限」「月进度」归到同一张卡片，避免平铺难辨认。
 *
 * 口径与 {@link RuleEngine#computeYear} 保持一致：登记生效日、地区/渠道/支付资格、
 * 达标时机（AFTER / MONTH_TOTAL）都沿用同一套判断。
 */
public final class RewardProgress {

    private RewardProgress() {}

    public static final String TAG_THRESHOLD = "门槛";
    public static final String TAG_CAP = "上限";
    public static final String TAG_PACE = "月进度";
    public static final String TAG_TIER = "等级";

    public static class Task {
        public String id = "";
        public String title = "";
        public String detail = "";
        public double current = 0;
        public double target = 0;
        /** 0 ~ 100（四舍五入，超出按 100 截断）。 */
        public int percent = 0;
        public boolean done = false;

        /** 所属活动分组。 */
        public String groupId = "";
        public String groupTitle = "";
        public String groupSub = "";
        /** 性质标签：门槛 / 上限 / 月进度 / 等级。 */
        public String tag = TAG_CAP;
    }

    public static class Report {
        public int year = 0;
        public int month = 1;
        public final List<Task> tasks = new ArrayList<>();

        /** 按首次出现顺序分组（同一活动的任务归在一起）。 */
        public List<List<Task>> groups() {
            List<List<Task>> out = new ArrayList<>();
            List<String> seen = new ArrayList<>();
            for (Task t : tasks) {
                int idx = seen.indexOf(t.groupId);
                if (idx < 0) {
                    seen.add(t.groupId);
                    List<Task> g = new ArrayList<>();
                    g.add(t);
                    out.add(g);
                } else {
                    out.get(idx).add(t);
                }
            }
            return out;
        }
    }

    /** 默认口径：年度进度按固定月均 + 时间进度（B）。 */
    public static Report compute(RuleSet rs, int year, int month, List<Order> yearOrders,
                                 RegState regs) {
        return compute(rs, year, month, yearOrders, regs, false);
    }

    /**
     * @param dynamicAnnualPace false = 固定月均 + 时间进度（B）；
     *                          true  = 剩余目标 ÷ 剩余月份动态摊（C）
     */
    public static Report compute(RuleSet rs, int year, int month, List<Order> yearOrders,
                                 RegState regs, boolean dynamicAnnualPace) {
        Report rep = new Report();
        rep.year = year;
        rep.month = Math.max(1, Math.min(12, month));
        if (rs == null) return rep;
        if (regs == null) regs = new RegState();
        List<Order> orders = yearOrders == null ? new ArrayList<Order>()
                : RuleEngine.sortByDate(yearOrders);
        String monthKey = String.format(Locale.US, "%04d-%02d", year, rep.month);

        Map<Long, Cashback.OrderResult> results = RuleEngine.computeYear(orders, rs, regs);

        // ---------- 各返现活动 ----------
        for (RewardActivity a : rs.activitiesInYear(year)) {
            if (!a.enabled) continue;

            // 月门槛进度
            if (a.minMonthlySpend > 0 && RewardActivity.SCOPE_MONTH.equals(a.capScope)) {
                double cur = monthBasis(a, orders, monthKey, regs);
                Task t = new Task();
                t.groupId = a.id;
                t.groupTitle = a.name;
                t.groupSub = a.describe();
                t.id = a.id + "#threshold";
                t.tag = TAG_THRESHOLD;
                t.title = "当月累计";
                t.current = Cashback.round2(cur);
                t.target = a.minMonthlySpend;
                t.done = cur >= a.minMonthlySpend;
                String basis = basisLabel(a);
                t.detail = basis + " " + Cashback.format(t.current) + " / "
                        + Cashback.n0(t.target)
                        + (t.done ? " · 已达标" : " · 还差 " + Cashback.format(t.target - cur))
                        + (RewardActivity.TIMING_AFTER.equals(a.thresholdTiming)
                        ? "（达标后的签账才享）" : "");
                fillPercent(t);
                rep.tasks.add(t);
            }

            if (a.capAmount <= 0 || RewardActivity.SCOPE_NONE.equals(a.capScope)) continue;

            if (RewardActivity.SCOPE_MONTH.equals(a.capScope)) {
                double rebate = rebateOf(a, orders, results, monthKey);
                Task t = new Task();
                t.groupId = a.id;
                t.groupTitle = a.name;
                t.groupSub = a.describe();
                t.id = a.id + "#cap";
                t.tag = TAG_CAP;
                t.title = "本月返现上限";
                t.current = Cashback.round2(rebate);
                t.target = RewardActivity.LIMIT_REBATE.equals(a.capLimitType)
                        ? a.capAmount : a.capAmount * a.rate;
                t.done = t.current >= t.target - 0.005;
                StringBuilder d = new StringBuilder();
                d.append("已返 ¥").append(Cashback.format(t.current))
                        .append(" / 上限 ¥").append(Cashback.format(t.target));
                double fullSpend = fullCapSpend(a);
                if (fullSpend > 0) {
                    d.append(" · 冲满需合资格签账约 ").append(Cashback.n0(fullSpend))
                            .append("（已 ").append(Cashback.format(monthBasis(a, orders, monthKey, regs)))
                            .append("）");
                }
                t.detail = d.toString();
                fillPercent(t);
                rep.tasks.add(t);
            } else { // YEAR
                double rebate = rebateOf(a, orders, results, yearKey(year));
                double spend = yearQualifiedSpend(a, orders, regs);
                Task t = new Task();
                t.groupId = a.id;
                t.groupTitle = a.name;
                t.groupSub = a.describe();
                t.id = a.id + "#cap";
                t.tag = TAG_CAP;
                t.title = "年度额度";
                if (RewardActivity.LIMIT_SPEND.equals(a.capLimitType)) {
                    t.current = Cashback.round2(spend);
                    t.target = a.capAmount;
                    t.done = t.current >= t.target - 0.005;
                    t.detail = "年度合资格签账 " + Cashback.format(t.current) + " / "
                            + Cashback.n0(t.target)
                            + " · 已返 ¥" + Cashback.format(rebate) + " / ¥"
                            + Cashback.format(a.capAmount * a.rate)
                            + " · 折算月均约 " + Cashback.n0(a.capAmount / 12);
                } else {
                    t.current = Cashback.round2(rebate);
                    t.target = a.capAmount;
                    t.done = t.current >= t.target - 0.005;
                    t.detail = "年度已返 ¥" + Cashback.format(t.current) + " / 上限 ¥"
                            + Cashback.format(t.target) + " · 合资格签账 "
                            + Cashback.format(spend);
                }
                fillPercent(t);
                rep.tasks.add(t);

                // 年度额度的月进度（月均口径）
                double annualSpendTarget = RewardActivity.LIMIT_SPEND.equals(a.capLimitType)
                        ? a.capAmount : (a.rate > 0 ? a.capAmount / a.rate : 0);
                if (annualSpendTarget > 0) {
                    Task p = paceTask(a.id, a.name, a.describe(), a.id + "#pace",
                            annualSpendTarget, spend, monthBasis(a, orders, monthKey, regs),
                            rep.month, dynamicAnnualPace);
                    rep.tasks.add(p);
                }
            }
        }

        // ---------- Travel Guru ----------
        GuruProgram gp = rs.guru();
        if (gp != null) {
            String reg = regs.regDate(gp.id);
            if (!reg.isEmpty()) {
                GuruEngine.Result gr = GuruEngine.evaluate(orders, gp, reg, regs.guruOverride);
                if (gr != null && gr.registered) {
                    String sub = "会籍年度 " + gr.membershipStart + " ~ " + gr.membershipEnd;
                    if (!gr.manual) {
                        GuruTier next = nextTier(gp, gr.tierId);
                        if (next != null) {
                            Task t = new Task();
                            t.groupId = gp.id;
                            t.groupTitle = gp.name;
                            t.groupSub = sub;
                            t.id = gp.id + "#tier";
                            t.tag = TAG_TIER;
                            t.title = "升级进度（" + gr.tierName + " → " + next.name + "）";
                            t.current = Cashback.round2(gr.eligibleSpend);
                            t.target = next.minSpend;
                            boolean spendOk = gr.eligibleSpend >= next.minSpend;
                            boolean bookOk = gr.bookingCount >= next.minBookings;
                            t.done = spendOk && bookOk;
                            t.detail = "累计合资格签账 " + Cashback.format(t.current) + " / "
                                    + Cashback.n0(next.minSpend)
                                    + " · 预订 " + gr.bookingCount + " / " + next.minBookings + " 次"
                                    + (t.done ? " · 达标，下月 1 日生效" : "");
                            fillPercent(t);
                            rep.tasks.add(t);
                        }
                    }
                    Task ct = new Task();
                    ct.groupId = gp.id;
                    ct.groupTitle = gp.name;
                    ct.groupSub = sub;
                    ct.id = gp.id + "#cap";
                    ct.tag = TAG_CAP;
                    ct.title = gr.tierName + " 年度上限" + (gr.manual ? "（手动）" : "");
                    ct.current = Cashback.round2(gr.capUsed);
                    ct.target = gr.capAmount;
                    ct.done = ct.target > 0 && ct.current >= ct.target - 0.005;
                    ct.detail = "已返 ¥" + Cashback.format(ct.current) + " / 上限 ¥"
                            + Cashback.format(ct.target)
                            + " · 累积合资格签账 " + Cashback.format(gr.eligibleSpend)
                            + " · 预订 " + gr.bookingCount + " 次";
                    fillPercent(ct);
                    rep.tasks.add(ct);

                    // Guru 年度上限的月进度
                    GuruTier curTier = gp.tierById(gr.tierId);
                    double rate = curTier != null ? curTier.rate : 0;
                    double annualSpendTarget = rate > 0 && gr.capAmount > 0
                            ? gr.capAmount / rate : 0;
                    if (annualSpendTarget > 0) {
                        double monthEligible = guruMonthSpend(orders, gp, gr, monthKey);
                        rep.tasks.add(paceTask(gp.id, gp.name, sub, gp.id + "#pace",
                                annualSpendTarget, gr.eligibleSpend, monthEligible,
                                rep.month, dynamicAnnualPace));
                    }
                }
            }
        }
        return rep;
    }

    // ---------- 月度折算进度（年度额度） ----------

    /**
     * 年度额度的月进度任务。
     * B（dynamic=false）：目标 = 年度所需签账 ÷ 12，并给出截至本月的应达值（时间进度）。
     * C（dynamic=true）：目标 = 剩余所需签账 ÷ 剩余月份（含本月）。
     */
    private static Task paceTask(String groupId, String groupName, String groupSub, String id,
                                 double annualSpendTarget, double ytdSpend, double monthSpend,
                                 int month, boolean dynamic) {
        int m = Math.max(1, Math.min(12, month));
        Task t = new Task();
        t.groupId = groupId;
        t.groupTitle = groupName;
        t.groupSub = groupSub;
        t.id = id;
        t.tag = TAG_PACE;
        t.title = "本月折算";
        t.current = Cashback.round2(monthSpend);
        if (!dynamic) {
            double monthlyGoal = annualSpendTarget / 12;
            double expected = annualSpendTarget * m / 12;
            double gap = ytdSpend - expected;
            t.target = monthlyGoal;
            t.detail = "本月合资格签账 " + Cashback.format(t.current)
                    + " / 月均目标 " + Cashback.n0(monthlyGoal)
                    + " · 时间进度 " + m + "/12 应达 " + Cashback.n0(expected)
                    + "（累计 " + Cashback.format(ytdSpend) + "，"
                    + (gap >= 0 ? "领先 " : "落后 ") + Cashback.format(Math.abs(gap)) + "）";
            t.done = monthSpend >= monthlyGoal - 0.005;
        } else {
            double before = Math.max(0, ytdSpend - monthSpend);
            double remaining = Math.max(0, annualSpendTarget - before);
            int monthsLeft = 13 - m;
            double monthlyGoal = remaining / monthsLeft;
            t.target = monthlyGoal;
            t.detail = "本月合资格签账 " + Cashback.format(t.current)
                    + " / 剩余月均目标 " + Cashback.n0(monthlyGoal)
                    + "（剩余 " + monthsLeft + " 个月含本月，尚需累计 "
                    + Cashback.format(remaining) + "）";
            t.done = monthSpend >= monthlyGoal - 0.005;
        }
        fillPercent(t);
        return t;
    }

    private static double guruMonthSpend(List<Order> orders, GuruProgram gp,
                                         GuruEngine.Result gr, String monthKey) {
        double sum = 0;
        for (Order o : orders) {
            if (o.date == null || !o.date.startsWith(monthKey)) continue;
            if (gr.membershipStart != null && !gr.membershipStart.isEmpty()
                    && o.date.compareTo(gr.membershipStart) < 0) continue;
            if (gr.membershipEnd != null && !gr.membershipEnd.isEmpty()
                    && o.date.compareTo(gr.membershipEnd) > 0) continue;
            if (o.netAmount() <= 0) continue;
            if (!gp.eligibleOrder(o)) continue;
            sum += o.netAmount();
        }
        return sum;
    }

    // ---------- 内部 ----------

    private static void fillPercent(Task t) {
        if (t.target <= 0) {
            t.percent = 0;
        } else {
            t.percent = (int) Math.round(Math.min(1.0, t.current / t.target) * 100);
            if (t.percent < 0) t.percent = 0;
            if (t.percent > 100) t.percent = 100;
        }
    }

    /** 当月门槛累计（口径与 RuleEngine.precomputeThresholds / AFTER 累计一致）。 */
    private static double monthBasis(RewardActivity a, List<Order> orders, String monthKey,
                                     RegState regs) {
        double sum = 0;
        for (Order o : orders) {
            if (o.date == null || o.date.length() < 7 || !o.date.startsWith(monthKey)) continue;
            if (!a.appliesOn(o.date)) continue;
            if (!RuleEngine.optInOk(a, o, regs)) continue;
            if (RewardActivity.BASIS_ELIGIBLE.equals(a.thresholdBasis)) {
                if (!a.qualifies(o)) continue;
            } else if (RewardActivity.BASIS_REGION.equals(a.thresholdBasis)) {
                if (o.region == null || a.thresholdRegions == null
                        || !a.thresholdRegions.contains(o.region)) continue;
            }
            sum += o.netAmount();
        }
        return sum;
    }

    private static String basisLabel(RewardActivity a) {
        if (RewardActivity.BASIS_REGION.equals(a.thresholdBasis)) {
            String region = a.thresholdRegions == null || a.thresholdRegions.isEmpty()
                    ? "" : Order.regionLabel(a.thresholdRegions.get(0));
            return "当月" + region + "合资格签账";
        }
        if (RewardActivity.BASIS_ELIGIBLE.equals(a.thresholdBasis)) return "当月合资格签账";
        return "当月总签账";
    }

    /** 冲满月度上限所需的当月合资格签账：AFTER 需门槛 + 上限/费率。 */
    private static double fullCapSpend(RewardActivity a) {
        if (a.rate <= 0) return 0;
        if (RewardActivity.LIMIT_REBATE.equals(a.capLimitType)) {
            double need = a.capAmount / a.rate;
            if (a.minMonthlySpend > 0) {
                if (RewardActivity.TIMING_AFTER.equals(a.thresholdTiming)) return a.minMonthlySpend + need;
                return Math.max(a.minMonthlySpend, need);
            }
            return need;
        }
        return a.capAmount;
    }

    /** 某段时间内该活动产生的返现（按分项格汇总；同类型多活动时仅统计其适用期内的订单）。 */
    private static double rebateOf(RewardActivity a, List<Order> orders,
                                   Map<Long, Cashback.OrderResult> results, String periodPrefix) {
        int slot = RuleEngine.slotOf(a.type);
        double sum = 0;
        for (Order o : orders) {
            if (o.date == null || !o.date.startsWith(periodPrefix)) continue;
            if (!a.appliesOn(o.date) || !a.qualifies(o)) continue;
            Cashback.OrderResult r = results.get(o.id);
            if (r == null || slot >= r.components.length) continue;
            sum += r.components[slot];
        }
        return sum;
    }

    /** 年度内该活动的合资格签账（已过登记生效日、地区/渠道/支付方式、日期区间）。 */
    private static double yearQualifiedSpend(RewardActivity a, List<Order> orders, RegState regs) {
        double sum = 0;
        for (Order o : orders) {
            if (!a.appliesOn(o.date)) continue;
            if (!a.qualifies(o)) continue;
            if (!RuleEngine.optInOk(a, o, regs)) continue;
            sum += o.netAmount();
        }
        return sum;
    }

    private static String yearKey(int year) {
        return String.format(Locale.US, "%04d", year);
    }

    private static GuruTier nextTier(GuruProgram gp, String currentId) {
        for (int i = 0; i < gp.tiers.size(); i++) {
            if (gp.tiers.get(i).id.equals(currentId)) {
                return i + 1 < gp.tiers.size() ? gp.tiers.get(i + 1) : null;
            }
        }
        return null;
    }
}
