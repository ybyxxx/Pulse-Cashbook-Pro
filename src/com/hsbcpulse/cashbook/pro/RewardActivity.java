package com.hsbcpulse.cashbook.pro;

import java.util.ArrayList;
import java.util.List;

/**
 * 单条返现活动（服务端下发的规则单元）。
 *
 * 2027 起新增能力：
 * - regions：适用交易地区（空 = 不限）；
 * - offlineOnly：仅线下（到店）交易；
 * - thresholdBasis：月度门槛按「全部签账 / 本活动合资格签账 / 指定地区签账」累计；
 * - thresholdTiming：MONTH_TOTAL（当月达标则当月合资格单都享）或 AFTER（达标后的订单才享）；
 * - optInRule：登记生效规则（LEGACY 年度布尔 / REGISTER_DAY 登记当日 / PLUS_3_WORKDAYS 登记后 3 个工作日）。
 */
public class RewardActivity {

    /** 活动类型 —— 决定返现分项归到哪一格（见 RuleEngine 的 COMP_*）。 */
    public static final String TYPE_PAY_BONUS = "PAY_BONUS";
    public static final String TYPE_SHOP_WORLD = "SHOP_WORLD";
    public static final String TYPE_DINING = "DINING";

    /** 额度作用域。 */
    public static final String SCOPE_NONE = "NONE";
    public static final String SCOPE_YEAR = "YEAR";
    public static final String SCOPE_MONTH = "MONTH";

    /** 额度限制对象：SPEND=限制可享加成的签账额；REBATE=限制返现金额本身。 */
    public static final String LIMIT_SPEND = "SPEND";
    public static final String LIMIT_REBATE = "REBATE";

    /** 月度门槛累计口径。 */
    public static final String BASIS_ALL = "ALL";
    public static final String BASIS_ELIGIBLE = "ELIGIBLE";
    public static final String BASIS_REGION = "REGION";

    /** 月度门槛生效时机。 */
    public static final String TIMING_MONTH_TOTAL = "MONTH_TOTAL";
    public static final String TIMING_AFTER = "AFTER";

    /** 报名生效规则。 */
    public static final String OPTIN_LEGACY = "LEGACY";
    public static final String OPTIN_REGISTER_DAY = "REGISTER_DAY";
    public static final String OPTIN_PLUS_3_WORKDAYS = "PLUS_3_WORKDAYS";

    public String id = "";
    public String name = "";
    public String type = TYPE_PAY_BONUS;
    /** 加成费率，如 0.02 表示 2%。 */
    public double rate = 0;
    /** 生效区间（含首尾），yyyy-MM-dd。 */
    public String startsOn = "";
    public String endsOn = "";
    /** 额度：作用域 / 上限 / 限制对象。 */
    public String capScope = SCOPE_NONE;
    public double capAmount = 0;
    public String capLimitType = LIMIT_SPEND;
    /** 月度签账门槛（0=不要求）。 */
    public double minMonthlySpend = 0;
    /** 门槛累计口径：ALL / ELIGIBLE / REGION。 */
    public String thresholdBasis = BASIS_ALL;
    /** BASIS_REGION 时统计的地区集合。 */
    public List<String> thresholdRegions = new ArrayList<>();
    /** 门槛生效时机：MONTH_TOTAL / AFTER。 */
    public String thresholdTiming = TIMING_MONTH_TOTAL;
    /** 仅餐饮类订单可享。 */
    public boolean diningOnly = false;
    /** 适用交易地区（CN/MO/HK/OS）；空列表 = 不限。 */
    public List<String> regions = new ArrayList<>();
    /** 仅线下（到店）交易可享。 */
    public boolean offlineOnly = false;
    /** 适用的支付方式；空列表表示不限。 */
    public List<String> payMethods = new ArrayList<>();
    /** 这些支付方式需用户「自行确认」后才适用。 */
    public List<String> confirmMethods = new ArrayList<>();
    /** 这些支付方式排除在外（若同时在 confirmMethods 中，则以确认为准）。 */
    public List<String> excludeMethods = new ArrayList<>();
    /** 是否需要用户报名（如赏世界年度报名）。 */
    public boolean requiresOptIn = false;
    /** 报名生效规则。 */
    public String optInRule = OPTIN_LEGACY;
    public boolean enabled = true;

    public RewardActivity() {}

    /**
     * 活动在指定日期是否处于有效期（含首尾）。
     * 日期为空/异常时不做日期过滤（兼容历史数据与纯逻辑调用）。
     */
    public boolean appliesOn(String date) {
        if (!enabled) return false;
        if (date == null || date.length() < 10) return true;
        if (!startsOn.isEmpty() && date.compareTo(startsOn) < 0) return false;
        if (!endsOn.isEmpty() && date.compareTo(endsOn) > 0) return false;
        return true;
    }

    /** 地区资格：regions 为空不限；否则地区必须命中。 */
    public boolean regionEligible(Order o) {
        if (regions == null || regions.isEmpty()) return true;
        return o.region != null && regions.contains(o.region);
    }

    /** 渠道资格：offlineOnly 时线上交易不适用（渠道为空按到店处理）。 */
    public boolean channelEligible(Order o) {
        if (!offlineOnly) return true;
        return !o.isOnline();
    }

    /** 支付方式资格判断。 */
    public boolean methodEligible(Order o) {
        String m = Order.normalizePayMethod(o.payMethod);
        if (!payMethods.isEmpty() && !payMethods.contains(m)) return false;
        boolean exempt = confirmMethods.contains(m);
        if (!exempt && excludeMethods.contains(m)) return false;
        if (exempt && !o.payConfirmed) return false;
        return true;
    }

    /** 订单层面的资格（地区 / 渠道 / 餐饮 / 支付方式），不含登记与门槛。 */
    public boolean qualifies(Order o) {
        if (!regionEligible(o)) return false;
        if (!channelEligible(o)) return false;
        if (diningOnly && !o.dining) return false;
        return methodEligible(o);
    }

    /** 是否已开始（用于「即将生效」提示）。 */
    public boolean startsLater(String today) {
        return enabled && !startsOn.isEmpty() && today != null && today.compareTo(startsOn) < 0;
    }

    public boolean expiredOn(String today) {
        return !endsOn.isEmpty() && today != null && today.compareTo(endsOn) > 0;
    }

    /** 简洁说明：如 "2.6% · 月上限 $100 · 月满 3,000 后" */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append(RuleEngine.pct(rate)).append('%');
        if (capAmount > 0) {
            sb.append(" · ").append(SCOPE_MONTH.equals(capScope) ? "月" : SCOPE_YEAR.equals(capScope) ? "年" : "")
                    .append(LIMIT_REBATE.equals(capLimitType) ? "上限 $" : "限签账 ")
                    .append(Cashback.n0(capAmount));
        }
        if (minMonthlySpend > 0) {
            sb.append(" · 月满 ").append(Cashback.n0(minMonthlySpend));
            if (TIMING_AFTER.equals(thresholdTiming)) sb.append(" 后");
        }
        return sb.toString();
    }
}
