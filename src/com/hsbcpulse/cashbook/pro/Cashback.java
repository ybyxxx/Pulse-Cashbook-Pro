package com.hsbcpulse.cashbook.pro;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 返现计算门面（规则来自 {@link RuleSet}，不写死在代码里）。
 *
 * 保留旧静态 API（布尔报名、四参预览）以兼容历史调用与回归测试；
 * 2027 新能力（按活动登记日期、地区/渠道、Travel Guru）走 RegState 重载。
 */
public final class Cashback {

    // 以下常量为「2026 内置规则」的镜像值，供旧 UI/测试直接引用；
    // 运行期请优先使用 rules() 中的数值。
    public static final double BASE_RATE = 0.004;
    public static final double PAY_RATE = 0.02;
    public static final double WORLD_RATE = 0.02;
    public static final double DINING_RATE = 0.03;
    public static final double THRESHOLD = 1200.0;
    public static final double PAY_CAP = 80000.0;
    public static final double WORLD_CAP = 100000.0;
    public static final double DINING_MONTHLY_CAP = 80.0;

    /** 当前生效规则集：默认内置，App 启动后由 RulesStore 注入服务端规则。 */
    private static volatile RuleSet rules = RuleSet.builtin();

    /** 规则代次：每次注入新规则 +1，供 DB 缓存等下游判断是否需要重算。 */
    private static final java.util.concurrent.atomic.AtomicLong RULES_GEN =
            new java.util.concurrent.atomic.AtomicLong();

    private Cashback() {}

    // ---------- 规则注入 ----------

    public static RuleSet rules() {
        return rules;
    }

    public static long rulesGeneration() {
        return RULES_GEN.get();
    }

    /** 注入规则集；传 null 忽略，避免把状态弄坏。 */
    public static void setRules(RuleSet rs) {
        if (rs == null) return;
        rules = rs;
        RULES_GEN.incrementAndGet();
    }

    public static double threshold() {
        return rules.diningThreshold;
    }

    /** 取某类活动的年度签账额度（无则 0）。 */
    private static double spendCapOf(String type) {
        for (RewardActivity a : rules.activities) {
            if (a.type.equals(type) && RewardActivity.SCOPE_YEAR.equals(a.capScope)
                    && RewardActivity.LIMIT_SPEND.equals(a.capLimitType)) {
                return a.capAmount;
            }
        }
        return 0;
    }

    public static double payCap() { return spendCapOf(RewardActivity.TYPE_PAY_BONUS); }

    public static double worldCap() { return spendCapOf(RewardActivity.TYPE_SHOP_WORLD); }

    public static double diningCap() {
        for (RewardActivity a : rules.activities) {
            if (a.type.equals(RewardActivity.TYPE_DINING) && RewardActivity.SCOPE_MONTH.equals(a.capScope)
                    && RewardActivity.LIMIT_REBATE.equals(a.capLimitType)) {
                return a.capAmount;
            }
        }
        return 0;
    }

    // ---------- 单笔计算（旧 API） ----------

    public static double cashbackOf(Order o, boolean thresholdMet, boolean shopWorldActive,
                                    double payCapRemaining, double worldCapRemaining,
                                    double diningCapRemaining) {
        return RuleEngine.cashbackOf(o, rules, thresholdMet, shopWorldActive,
                payCapRemaining, worldCapRemaining, diningCapRemaining);
    }

    public static double cashbackOf(Order o, boolean thresholdMet, boolean shopWorldActive) {
        return cashbackOf(o, thresholdMet, shopWorldActive,
                Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE);
    }

    public static double cashbackOf(Order o, boolean thresholdMet, boolean shopWorldActive,
                                    double payCapRemaining, double worldCapRemaining) {
        return cashbackOf(o, thresholdMet, shopWorldActive,
                payCapRemaining, worldCapRemaining, Double.MAX_VALUE);
    }

    public static double[] components(Order o, boolean thresholdMet, boolean shopWorldActive,
                                      double payCapRemaining, double worldCapRemaining,
                                      double diningCapRemaining) {
        return RuleEngine.components(o, rules, thresholdMet, shopWorldActive,
                payCapRemaining, worldCapRemaining, diningCapRemaining);
    }

    public static double[] components(Order o, boolean thresholdMet, boolean shopWorldActive) {
        return components(o, thresholdMet, shopWorldActive,
                Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE);
    }

    // ---------- 年度批量计算 ----------

    public static Map<Long, OrderResult> computeYear(List<Order> yearOrders, boolean shopWorldActive) {
        return RuleEngine.computeYear(yearOrders, rules, shopWorldActive);
    }

    /** 新 API：按报名登记状态（含登记日期、Guru 等级）计算全年。 */
    public static Map<Long, OrderResult> computeYear(List<Order> yearOrders, RegState regs) {
        return RuleEngine.computeYear(yearOrders, rules, regs);
    }

    /** Travel Guru 结果（未配置或未登记返回 registered=false）。 */
    public static GuruEngine.Result guruResult(List<Order> yearOrders, RegState regs) {
        return RuleEngine.evaluateGuru(yearOrders, rules, regs);
    }

    // ---------- 额度消耗（旧 API） ----------

    public static double[] capUsageBefore(List<Order> sortedYearOrders, String date,
                                          long excludeId, boolean shopWorldActive,
                                          boolean monthThresholdMet) {
        return RuleEngine.capUsageBefore(sortedYearOrders, rules, date, excludeId,
                shopWorldActive, monthThresholdMet);
    }

    // ---------- 备用文案 ----------

    public static String breakdown(Order o, boolean thresholdMet, boolean shopWorldActive,
                                   double payCapRemaining, double worldCapRemaining,
                                   double diningCapRemaining) {
        double[] c = components(o, thresholdMet, shopWorldActive,
                payCapRemaining, worldCapRemaining, diningCapRemaining);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "基础 %s%% ＝ %.2f",
                RuleEngine.pct(rules.baseRate), c[0]));
        if (c[1] > 0) sb.append(String.format(Locale.US, "\n支付加成 ＝ %.2f", c[1]));
        if (c[2] > 0) sb.append(String.format(Locale.US, "\n赏世界 ＝ %.2f", c[2]));
        if (c[3] > 0) sb.append(String.format(Locale.US, "\n餐饮加成 ＝ %.2f", c[3]));
        return sb.toString();
    }

    public static String breakdown(Order o, boolean thresholdMet, boolean shopWorldActive) {
        return breakdown(o, thresholdMet, shopWorldActive,
                Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE);
    }

    /**
     * 2027 版预览文案：按整年重算后的该单结果，列出各分项金额，并对未生效的活动给出原因提示。
     */
    public static String explain(Order o, OrderResult r, List<Order> yearOrders, RegState regs) {
        RuleSet rs = rules;
        double net = o.netAmount();
        StringBuilder sb = new StringBuilder();
        if (o.hasRefund()) {
            sb.append(String.format(Locale.US, "净签账 %.2f（原 %.2f − 退款 %.2f）\n",
                    net, o.amount, o.refundAmount));
        }
        sb.append(String.format(Locale.US, "基础 %s%% ＝ %.2f",
                RuleEngine.pct(rs.baseRate), round2(net * rs.baseRate)));
        double[] c = r != null ? r.components : new double[RuleEngine.COMP_COUNT];
        if (c.length > 1 && c[1] > 0) sb.append(String.format(Locale.US, "\n支付加成 ＝ %.2f", c[1]));
        if (c.length > 2 && c[2] > 0) sb.append(String.format(Locale.US, "\n赏世界 ＝ %.2f", c[2]));
        if (c.length > 3 && c[3] > 0) sb.append(String.format(Locale.US, "\n餐饮加成 ＝ %.2f", c[3]));
        if (c.length > 4 && c[4] > 0) sb.append(String.format(Locale.US, "\nTravel Guru ＝ %.2f", c[4]));

        for (RewardActivity a : rs.activities) {
            if (!a.enabled || !a.appliesOn(o.date)) continue;
            if (a.requiresOptIn && !RuleEngine.optInOk(a, o, regs)) {
                sb.append("\n· ").append(a.name).append("：未登记或尚未生效");
                continue;
            }
            if (!a.qualifies(o)) {
                sb.append("\n· ").append(a.name).append("：本单不符合资格（地区/渠道/支付/餐饮）");
                continue;
            }
            if (a.minMonthlySpend > 0) {
                double total = monthBasisTotal(a, o.date, yearOrders);
                if (total < a.minMonthlySpend) {
                    sb.append("\n· ").append(a.name).append("：本月累计 ").append(format(total))
                            .append(" 未满 ").append(n0(a.minMonthlySpend)).append("，暂不生效");
                }
            }
        }
        GuruProgram gp = rs.guru();
        if (gp != null) {
            String gid = regs == null ? "" : regs.regDate(gp.id);
            if (gid.isEmpty()) sb.append("\n· ").append(gp.name).append("：未登记");
        }
        return sb.toString();
    }

    private static double monthBasisTotal(RewardActivity a, String date, List<Order> yearOrders) {
        if (yearOrders == null || date == null || date.length() < 7) return 0;
        String month = date.substring(0, 7);
        double sum = 0;
        for (Order x : yearOrders) {
            if (x.date == null || x.date.length() < 7 || !x.date.substring(0, 7).equals(month)) continue;
            if (RewardActivity.BASIS_ELIGIBLE.equals(a.thresholdBasis)) {
                if (!a.qualifies(x)) continue;
            } else if (RewardActivity.BASIS_REGION.equals(a.thresholdBasis)) {
                if (x.region == null || a.thresholdRegions == null || !a.thresholdRegions.contains(x.region)) continue;
            }
            sum += x.netAmount();
        }
        return sum;
    }

    // ---------- 工具 ----------

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public static String format(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    /** 整数金额文案（阈值 1200 → "1200"）。 */
    public static String n0(double v) {
        return String.format(Locale.US, "%.0f", v);
    }

    /** 单笔订单批量计算结果。 */
    public static class OrderResult {
        public double cashback;
        /** [基础, 支付加成, 赏世界, 餐饮, Travel Guru] */
        public double[] components = new double[RuleEngine.COMP_COUNT];
    }
}
