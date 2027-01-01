package com.hsbcpulse.cashbook.pro;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 规则驱动版返现计算引擎（纯 JVM，无 Android 依赖）。
 *
 * 2027 规则（schemaVersion 2）新增：
 * - 按地区 / 渠道 / 支付方式资格过滤；
 * - 月度门槛按「全部 / 本活动合资格 / 指定地区」累计，并支持「达标后的订单才享（AFTER）」；
 * - 活动报名登记生效日（登记当日 / 登记后 3 个工作日）；
 * - Travel Guru 会员计划（第 5 分项 COMP_GURU），按会籍年度与等级推演。
 *
 * 分项五格：基础 / 支付加成 / 赏世界 / 餐饮 / Travel Guru。
 */
public final class RuleEngine {

    public static final int COMP_BASE = 0;
    public static final int COMP_PAY = 1;
    public static final int COMP_WORLD = 2;
    public static final int COMP_DINING = 3;
    public static final int COMP_GURU = 4;
    public static final int COMP_COUNT = 5;

    private RuleEngine() {}

    // ---------- 批量年度计算 ----------

    /** 兼容旧调用：布尔开关视为 LEGACY 报名（2026 赏世界）。 */
    public static Map<Long, Cashback.OrderResult> computeYear(List<Order> orders, RuleSet rs,
                                                              boolean shopWorldOptIn) {
        return computeYear(orders, rs, RegState.legacy(shopWorldOptIn));
    }

    /**
     * 按日期升序处理某一年的订单，累计消耗各活动额度，并叠加 Travel Guru。
     */
    public static Map<Long, Cashback.OrderResult> computeYear(List<Order> orders, RuleSet rs,
                                                              RegState regs) {
        if (regs == null) regs = new RegState();
        List<Order> sorted = sortByDate(orders);
        Map<String, Double> thresholdTotals = precomputeThresholds(sorted, rs);
        Map<String, Double> afterCum = new HashMap<>();
        Map<String, Double> usage = new HashMap<>();
        Map<Long, double[]> comps = new HashMap<>();

        for (Order o : sorted) {
            double net = o.netAmount();
            double[] comp = new double[COMP_COUNT];
            comp[COMP_BASE] = net * rs.baseRate;

            String month = monthOf(o.date);
            for (RewardActivity a : rs.activities) {
                if (!a.enabled || !a.appliesOn(o.date)) continue;
                if (!a.qualifies(o)) continue;
                if (!optInOk(a, o, regs)) continue;
                if (a.minMonthlySpend > 0) {
                    if (RewardActivity.TIMING_AFTER.equals(a.thresholdTiming)) {
                        String ck = a.id + "|" + month;
                        double before = get(afterCum, ck);
                        afterCum.put(ck, before + net);
                        // 达标「之后」的订单才享：把累计推过门槛的那一笔本身不享
                        if (before < a.minMonthlySpend) continue;
                    } else {
                        double tot = get(thresholdTotals, a.id + "|" + month);
                        if (tot < a.minMonthlySpend) continue;
                    }
                }
                comp[slotOf(a.type)] += apply(o, a, net, usage, month);
            }
            comps.put(o.id, comp);
        }

        // Travel Guru 会员计划（仅登记后生效）
        applyGuru(sorted, rs, regs, comps);

        Map<Long, Cashback.OrderResult> out = new HashMap<>();
        for (Order o : sorted) {
            double[] comp = comps.get(o.id);
            if (comp == null) continue;
            Cashback.OrderResult r = new Cashback.OrderResult();
            r.components = new double[]{
                    round2(comp[0]), round2(comp[1]), round2(comp[2]), round2(comp[3]), round2(comp[4])
            };
            double total = 0;
            for (double v : r.components) total += v;
            r.cashback = round2(total);
            out.put(o.id, r);
        }
        return out;
    }

    // ---------- 单笔计算（旧 API / 兼容旧测试） ----------

    public static double cashbackOf(Order o, RuleSet rs, boolean thresholdMet, boolean shopWorldOptIn,
                                    double payRemaining, double worldRemaining, double diningRemaining) {
        double[] c = components(o, rs, thresholdMet, shopWorldOptIn,
                payRemaining, worldRemaining, diningRemaining);
        double sum = 0;
        for (double v : c) sum += v;
        return round2(sum);
    }

    /**
     * 五格构成（单笔、布尔报名/门槛，兼容旧调用）。Guru 分项需走 computeYear，这里不含。
     */
    public static double[] components(Order o, RuleSet rs, boolean thresholdMet, boolean shopWorldOptIn,
                                      double payRemaining, double worldRemaining, double diningRemaining) {
        RegState regs = RegState.legacy(shopWorldOptIn);
        double net = o.netAmount();
        double[] comp = new double[COMP_COUNT];
        comp[COMP_BASE] = round2(net * rs.baseRate);

        double payLeft = Math.max(0, payRemaining);
        double worldLeft = Math.max(0, worldRemaining);
        double diningLeft = Math.max(0, diningRemaining);

        for (RewardActivity a : rs.activities) {
            if (!a.enabled || !a.appliesOn(o.date)) continue;
            if (!a.qualifies(o)) continue;
            if (!optInOk(a, o, regs)) continue;
            if (a.minMonthlySpend > 0 && !thresholdMet) continue;

            int slot = slotOf(a.type);
            double rebate;
            if (RewardActivity.LIMIT_SPEND.equals(a.capLimitType)
                    && !RewardActivity.SCOPE_NONE.equals(a.capScope)) {
                double remain = slot == COMP_PAY ? payLeft : slot == COMP_WORLD ? worldLeft : diningLeft;
                double eligible = Math.min(net, Math.max(0, remain));
                rebate = eligible * a.rate;
                if (slot == COMP_PAY) payLeft -= eligible;
                else if (slot == COMP_WORLD) worldLeft -= eligible;
                else diningLeft -= eligible;
            } else if (!RewardActivity.SCOPE_NONE.equals(a.capScope) && a.capAmount > 0) {
                double remain = slot == COMP_PAY ? payLeft : slot == COMP_WORLD ? worldLeft : diningLeft;
                rebate = Math.min(net * a.rate, Math.max(0, remain));
                if (slot == COMP_PAY) payLeft -= rebate;
                else if (slot == COMP_WORLD) worldLeft -= rebate;
                else diningLeft -= rebate;
            } else {
                rebate = net * a.rate;
            }
            comp[slot] = round2(comp[slot] + rebate);
        }
        return comp;
    }

    // ---------- 编辑前的额度消耗（兼容旧 API） ----------

    /**
     * 指定日期（含当日）之前的额度消耗。
     *
     * @return [支付类已用, 赏世界已用, 当月餐饮已用返现]
     */
    public static double[] capUsageBefore(List<Order> sortedYearOrders, RuleSet rs, String date,
                                          long excludeId, boolean shopWorldOptIn,
                                          boolean monthThresholdMet) {
        RegState regs = RegState.legacy(shopWorldOptIn);
        List<Order> sorted = sortByDate(sortedYearOrders);
        Map<String, Double> thresholdTotals = precomputeThresholds(sorted, rs);
        Map<String, Double> afterCum = new HashMap<>();
        Map<String, Double> usage = new HashMap<>();
        String targetMonth = monthOf(date);

        for (Order o : sorted) {
            if (o.id == excludeId) continue;
            if (o.date != null && date != null && o.date.compareTo(date) > 0) break;
            double net = o.netAmount();
            String month = monthOf(o.date);
            for (RewardActivity a : rs.activities) {
                if (!a.enabled || !a.appliesOn(o.date)) continue;
                if (!a.qualifies(o)) continue;
                if (!optInOk(a, o, regs)) continue;
                if (a.minMonthlySpend > 0) {
                    if (RewardActivity.TIMING_AFTER.equals(a.thresholdTiming)) {
                        String ck = a.id + "|" + month;
                        double before = get(afterCum, ck);
                        afterCum.put(ck, before + net);
                        if (before < a.minMonthlySpend) continue;
                    } else {
                        double tot = get(thresholdTotals, a.id + "|" + month);
                        if (tot < a.minMonthlySpend) continue;
                    }
                }
                apply(o, a, net, usage, month);
            }
        }

        double pay = 0, world = 0, dining = 0;
        for (RewardActivity a : rs.activities) {
            if (RewardActivity.SCOPE_NONE.equals(a.capScope)) continue;
            String scopeKey = RewardActivity.SCOPE_MONTH.equals(a.capScope) ? targetMonth : "Y";
            double used = get(usage, a.id + "|" + scopeKey);
            if (RewardActivity.TYPE_PAY_BONUS.equals(a.type)) pay += used;
            else if (RewardActivity.TYPE_SHOP_WORLD.equals(a.type)) world += used;
            else if (RewardActivity.TYPE_DINING.equals(a.type)) dining += used;
        }
        if (!monthThresholdMet) dining = 0;
        return new double[]{pay, world, dining};
    }

    // ---------- Travel Guru ----------

    /** 计算指定年份订单的 Travel Guru 结果；未配置或未登记返回 registered=false 的结果。 */
    public static GuruEngine.Result evaluateGuru(List<Order> yearOrders, RuleSet rs, RegState regs) {
        GuruProgram gp = rs.guru();
        if (gp == null) return null;
        if (regs == null) return new GuruEngine.Result();
        String gid = regs.regDate(gp.id);
        return GuruEngine.evaluate(sortByDate(yearOrders), gp, gid, regs.guruOverride);
    }

    private static void applyGuru(List<Order> sorted, RuleSet rs, RegState regs,
                                  Map<Long, double[]> comps) {
        GuruProgram gp = rs.guru();
        if (gp == null) return;
        String gid = regs.regDate(gp.id);
        if (gid.isEmpty()) return;
        GuruEngine.Result gr = GuruEngine.evaluate(sorted, gp, gid, regs.guruOverride);
        if (gr == null || !gr.registered) return;
        for (Order o : sorted) {
            Double add = gr.rebateByOrder.get(o.id);
            if (add == null || add == 0) continue;
            double[] comp = comps.get(o.id);
            if (comp != null) comp[COMP_GURU] += add;
        }
    }

    // ---------- 内部 ----------

    /**
     * 订单是否满足活动的地区 / 渠道 / 餐饮 / 支付方式资格。
     */
    static boolean qualifies(RewardActivity a, Order o) {
        return a.qualifies(o);
    }

    /** 报名登记是否生效（按活动 optInRule 计算生效日）。 */
    static boolean optInOk(RewardActivity a, Order o, RegState regs) {
        if (!a.requiresOptIn) return true;
        if (regs == null) return false;
        if (RewardActivity.OPTIN_LEGACY.equals(a.optInRule)) return regs.legacyOptIn;
        String reg = regs.regDate(a.id);
        if (reg.isEmpty()) return false;
        String eff = effectiveDate(reg, a.optInRule);
        if (eff.isEmpty()) return false;
        if (o.date == null || o.date.length() < 10) return true;
        return o.date.compareTo(eff) >= 0;
    }

    /** 按报名规则计算生效日期：REGISTER_DAY=登记当日；PLUS_3_WORKDAYS=登记后第 3 个工作日。 */
    public static String effectiveDate(String regDate, String rule) {
        if (regDate == null || regDate.length() < 10) return "";
        if (RewardActivity.OPTIN_PLUS_3_WORKDAYS.equals(rule)) return addWorkdays(regDate, 3);
        return regDate;
    }

    /** 加 N 个工作日（跳过周六日；不处理公众假期，宁早勿晚）。 */
    public static String addWorkdays(String date, int days) {
        if (date == null || date.length() < 10) return "";
        try {
            LocalDate d = LocalDate.parse(date);
            int added = 0;
            while (added < days) {
                d = d.plusDays(1);
                DayOfWeek w = d.getDayOfWeek();
                if (w != DayOfWeek.SATURDAY && w != DayOfWeek.SUNDAY) added++;
            }
            return d.toString();
        } catch (Exception e) {
            return date;
        }
    }

    /** 预计算 MONTH_TOTAL 类活动的月度门槛累计值（按 thresholdBasis）。 */
    private static Map<String, Double> precomputeThresholds(List<Order> sorted, RuleSet rs) {
        Map<String, Double> map = new HashMap<>();
        for (Order o : sorted) {
            String month = monthOf(o.date);
            for (RewardActivity a : rs.activities) {
                if (!a.enabled || !a.appliesOn(o.date)) continue;
                if (a.minMonthlySpend <= 0) continue;
                if (RewardActivity.TIMING_AFTER.equals(a.thresholdTiming)) continue;
                if (thresholdCounts(a, o)) {
                    String k = a.id + "|" + month;
                    map.put(k, get(map, k) + o.netAmount());
                }
            }
        }
        return map;
    }

    private static boolean thresholdCounts(RewardActivity a, Order o) {
        if (RewardActivity.BASIS_ELIGIBLE.equals(a.thresholdBasis)) return a.qualifies(o);
        if (RewardActivity.BASIS_REGION.equals(a.thresholdBasis)) {
            return o.region != null && a.thresholdRegions != null && a.thresholdRegions.contains(o.region);
        }
        return true;
    }

    /** 计算单笔活动返现并累计额度占用。 */
    private static double apply(Order o, RewardActivity a, double net,
                                Map<String, Double> usage, String month) {
        double rebate = net * a.rate;
        if (RewardActivity.SCOPE_NONE.equals(a.capScope) || a.capAmount <= 0) return rebate;

        String scopeKey = RewardActivity.SCOPE_MONTH.equals(a.capScope) ? month : "Y";
        String key = a.id + "|" + scopeKey;
        double used = get(usage, key);

        if (RewardActivity.LIMIT_SPEND.equals(a.capLimitType)) {
            double eligible = Math.min(net, Math.max(0, a.capAmount - used));
            rebate = eligible * a.rate;
            usage.put(key, used + eligible);
        } else {
            double allowed = Math.min(rebate, Math.max(0, a.capAmount - used));
            rebate = allowed;
            usage.put(key, used + allowed);
        }
        return rebate;
    }

    static List<Order> sortByDate(List<Order> orders) {
        List<Order> sorted = new ArrayList<>(orders);
        sorted.sort((a, b) -> {
            int cmp = String.valueOf(a.date).compareTo(String.valueOf(b.date));
            if (cmp != 0) return cmp;
            return Long.compare(a.createdAt, b.createdAt);
        });
        return sorted;
    }

    static String monthOf(String date) {
        return date != null && date.length() >= 7 ? date.substring(0, 7) : "";
    }

    static int slotOf(String type) {
        if (RewardActivity.TYPE_SHOP_WORLD.equals(type)) return COMP_WORLD;
        if (RewardActivity.TYPE_DINING.equals(type)) return COMP_DINING;
        return COMP_PAY;
    }

    private static double get(Map<String, Double> map, String key) {
        Double v = map.get(key);
        return v == null ? 0 : v;
    }

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /** 费率转百分比文案：0.02 → "2"，0.004 → "0.4"。 */
    public static String pct(double rate) {
        double p = rate * 100;
        if (Math.abs(p - Math.rint(p)) < 1e-9) return String.valueOf((long) Math.rint(p));
        String s = String.format(Locale.US, "%.2f", p);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
