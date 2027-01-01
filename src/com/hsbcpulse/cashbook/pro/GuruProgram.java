package com.hsbcpulse.cashbook.pro;

import java.util.ArrayList;
import java.util.List;

/**
 * Travel Guru 会员计划规则（2027 起，规则 JSON 的 programs 数组）。
 *
 * 与普通活动的区别：多等级、按会籍年度封顶、升级看累计外币签账 + 预订次数、下月 1 日生效。
 */
public class GuruProgram {
    public static final String TYPE_GURU = "GURU";

    public String id = "";
    public String type = TYPE_GURU;
    public String name = "Travel Guru";

    /** 登记期（含首尾）。 */
    public String regStartsOn = "";
    public String regEndsOn = "";
    /** 会籍年度月数（12）。 */
    public int membershipMonths = 12;

    /** 合资格交易地区（OS 海外、MO 澳门；不含 CN 内地、HK 香港）。 */
    public List<String> regions = new ArrayList<>();
    /** 仅线下（到店）交易。 */
    public boolean offlineOnly = true;
    /** 排除的支付方式（电子钱包）。 */
    public List<String> excludePayMethods = new ArrayList<>();
    /** 视为「合资格预订」的单笔最低净签账。 */
    public double bookingMinAmount = 800;

    /** GO 级解锁额外回赠的条件：连续 N 个历月累计合资格签账 ≥ unlockMinSpend。 */
    public int unlockConsecutiveMonths = 3;
    public double unlockMinSpend = 8000;

    /** 等级列表，从低到高（GO → GING → GURU）。 */
    public List<GuruTier> tiers = new ArrayList<>();

    public GuruTier tierById(String tierId) {
        if (tierId == null) return null;
        for (GuruTier t : tiers) {
            if (t.id.equals(tierId)) return t;
        }
        return null;
    }

    public GuruTier topTier() {
        GuruTier best = null;
        for (GuruTier t : tiers) {
            if (best == null || t.capAmount > best.capAmount) best = t;
        }
        return best;
    }

    /** 登记期是否包含该日期。 */
    public boolean inRegWindow(String date) {
        if (date == null || date.length() < 10) return false;
        if (!regStartsOn.isEmpty() && date.compareTo(regStartsOn) < 0) return false;
        if (!regEndsOn.isEmpty() && date.compareTo(regEndsOn) > 0) return false;
        return true;
    }

    public boolean registrationOpen(String date) {
        return inRegWindow(date);
    }

    /** 该笔订单是否符合 Guru 的合资格外币签账口径（不看是否登记/是否在会籍期）。 */
    public boolean eligibleOrder(Order o) {
        if (o == null) return false;
        if (regions != null && !regions.isEmpty()) {
            if (o.region == null || !regions.contains(o.region)) return false;
        }
        if (offlineOnly && o.isOnline()) return false;
        String m = Order.normalizePayMethod(o.payMethod);
        if (excludePayMethods != null && excludePayMethods.contains(m)) return false;
        return true;
    }
}
