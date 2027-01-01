package com.hsbcpulse.cashbook.pro;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 一套完整的返现规则（服务端下发 / 内置兜底）。
 *
 * 设计要点：
 * - 带 schemaVersion（当前 2），客户端只认自己支持的版本，避免新格式把老客户端算错；
 * - 带 version 字符串，用于「是否有更新」判断与页面展示；
 * - activities 允许包含起始日期在未来的活动（提前下发），到期自动生效；
 * - programs 目前只承载 Travel Guru 这类多等级会员计划；
 * - 解析与校验都在纯 JVM 完成，服务端返回脏数据时直接拒绝，继续沿用旧规则。
 */
public class RuleSet {

    public static final int SCHEMA_VERSION = 2;

    public int schemaVersion = SCHEMA_VERSION;
    /** 规则版本号，如 2027.1.1；内置为 builtin-2027.1.1。 */
    public String version = "";
    public String updatedAt = "";
    /** 基础返现率，默认 0.4%。 */
    public double baseRate = 0.004;
    /** 餐饮加码的月度签账门槛（用于界面文案，活动本身用 minMonthlySpend）。 */
    public double diningThreshold = 1200;
    public List<RewardActivity> activities = new ArrayList<>();
    /** 会员计划（Travel Guru）。 */
    public List<GuruProgram> programs = new ArrayList<>();

    public RuleSet() {}

    // ---------- 构造 ----------

    /** 内置默认规则（永不失败；解析异常属于代码错误）。 */
    public static RuleSet builtin() {
        try {
            return parse(BuiltinRules.JSON);
        } catch (Exception e) {
            // 兜底：最小可用规则，避免整页返现归零
            RuleSet rs = new RuleSet();
            rs.version = BuiltinRules.VERSION;
            return rs;
        }
    }

    /** 解析并校验。失败抛 IllegalArgumentException（调用方应保留旧规则）。 */
    public static RuleSet parse(String json) {
        Object root = MiniJson.parse(json);
        Map<String, Object> m = MiniJson.asMap(root);
        if (m == null) throw new IllegalArgumentException("规则根节点必须是对象");

        RuleSet rs = new RuleSet();
        // 缺失 schemaVersion 视为 1（旧版规则文件），由 validate 拒绝并提示
        rs.schemaVersion = (int) MiniJson.num(m, "schemaVersion", 1);
        rs.version = MiniJson.str(m, "version", "");
        rs.updatedAt = MiniJson.str(m, "updatedAt", "");
        rs.baseRate = MiniJson.num(m, "baseRate", 0.004);
        rs.diningThreshold = MiniJson.num(m, "diningThreshold", 1200);

        List<Object> arr = MiniJson.asList(m.get("activities"));
        if (arr != null) {
            for (Object o : arr) {
                Map<String, Object> am = MiniJson.asMap(o);
                if (am == null) continue;
                rs.activities.add(activity(am));
            }
        }
        List<Object> progs = MiniJson.asList(m.get("programs"));
        if (progs != null) {
            for (Object o : progs) {
                Map<String, Object> pm = MiniJson.asMap(o);
                if (pm == null) continue;
                rs.programs.add(program(pm));
            }
        }
        rs.validate();
        return rs;
    }

    private static RewardActivity activity(Map<String, Object> m) {
        RewardActivity a = new RewardActivity();
        a.id = MiniJson.str(m, "id", "").trim();
        a.name = MiniJson.str(m, "name", a.id);
        a.type = MiniJson.str(m, "type", RewardActivity.TYPE_PAY_BONUS).trim();
        a.rate = MiniJson.num(m, "rate", 0);
        a.startsOn = MiniJson.str(m, "startsOn", "");
        a.endsOn = MiniJson.str(m, "endsOn", "");
        a.capScope = MiniJson.str(m, "capScope", RewardActivity.SCOPE_NONE).trim();
        a.capAmount = MiniJson.num(m, "capAmount", 0);
        a.capLimitType = MiniJson.str(m, "capLimitType", RewardActivity.LIMIT_SPEND).trim();
        a.minMonthlySpend = MiniJson.num(m, "minMonthlySpend", 0);
        a.thresholdBasis = MiniJson.str(m, "thresholdBasis", RewardActivity.BASIS_ALL).trim();
        a.thresholdRegions = MiniJson.strList(m, "thresholdRegions");
        a.thresholdTiming = MiniJson.str(m, "thresholdTiming", RewardActivity.TIMING_MONTH_TOTAL).trim();
        a.diningOnly = MiniJson.bool(m, "diningOnly", false);
        a.regions = MiniJson.strList(m, "regions");
        a.offlineOnly = MiniJson.bool(m, "offlineOnly", false);
        a.payMethods = MiniJson.strList(m, "payMethods");
        a.confirmMethods = MiniJson.strList(m, "confirmMethods");
        a.excludeMethods = MiniJson.strList(m, "excludeMethods");
        a.requiresOptIn = MiniJson.bool(m, "requiresOptIn", false);
        a.optInRule = MiniJson.str(m, "optInRule", RewardActivity.OPTIN_LEGACY).trim();
        a.enabled = MiniJson.bool(m, "enabled", true);
        return a;
    }

    @SuppressWarnings("unchecked")
    private static GuruProgram program(Map<String, Object> m) {
        GuruProgram p = new GuruProgram();
        p.id = MiniJson.str(m, "id", "").trim();
        p.type = MiniJson.str(m, "type", GuruProgram.TYPE_GURU).trim();
        p.name = MiniJson.str(m, "name", p.id);
        p.regStartsOn = MiniJson.str(m, "regStartsOn", "");
        p.regEndsOn = MiniJson.str(m, "regEndsOn", "");
        p.membershipMonths = (int) MiniJson.num(m, "membershipMonths", 12);
        p.regions = MiniJson.strList(m, "regions");
        p.offlineOnly = MiniJson.bool(m, "offlineOnly", true);
        p.excludePayMethods = MiniJson.strList(m, "excludePayMethods");
        p.bookingMinAmount = MiniJson.num(m, "bookingMinAmount", 800);

        Map<String, Object> unlock = MiniJson.asMap(m.get("unlock"));
        if (unlock != null) {
            p.unlockConsecutiveMonths = (int) MiniJson.num(unlock, "consecutiveMonths", 3);
            p.unlockMinSpend = MiniJson.num(unlock, "minSpend", 8000);
        }

        List<Object> tiers = MiniJson.asList(m.get("tiers"));
        if (tiers != null) {
            for (Object o : tiers) {
                Map<String, Object> tm = MiniJson.asMap(o);
                if (tm == null) continue;
                GuruTier t = new GuruTier();
                t.id = MiniJson.str(tm, "id", "").trim();
                t.name = MiniJson.str(tm, "name", t.id);
                t.rate = MiniJson.num(tm, "rate", 0);
                t.capAmount = MiniJson.num(tm, "capAmount", 0);
                t.minSpend = MiniJson.num(tm, "minSpend", 0);
                t.minBookings = (int) MiniJson.num(tm, "minBookings", 0);
                p.tiers.add(t);
            }
        }
        return p;
    }

    // ---------- 校验 ----------

    /** 校验规则合法性；不合法直接抛异常，避免把错误规则算进账里。 */
    public void validate() {
        if (schemaVersion != SCHEMA_VERSION) {
            throw new IllegalArgumentException("不支持的 schemaVersion: " + schemaVersion);
        }
        if (baseRate < 0 || baseRate > 0.1) {
            throw new IllegalArgumentException("baseRate 超出合理范围: " + baseRate);
        }
        if (activities.isEmpty()) {
            throw new IllegalArgumentException("activities 不能为空");
        }
        Set<String> ids = new HashSet<>();
        for (RewardActivity a : activities) {
            validateActivity(a, ids);
        }
        Set<String> pids = new HashSet<>();
        for (GuruProgram p : programs) {
            validateProgram(p, pids);
        }
    }

    private void validateActivity(RewardActivity a, Set<String> ids) {
        if (a.id.isEmpty()) throw new IllegalArgumentException("活动缺少 id");
        if (!ids.add(a.id)) throw new IllegalArgumentException("活动 id 重复: " + a.id);
        if (a.rate < 0 || a.rate > 0.5) {
            throw new IllegalArgumentException("活动 " + a.id + " 费率异常: " + a.rate);
        }
        if (!RewardActivity.TYPE_PAY_BONUS.equals(a.type)
                && !RewardActivity.TYPE_SHOP_WORLD.equals(a.type)
                && !RewardActivity.TYPE_DINING.equals(a.type)) {
            throw new IllegalArgumentException("活动 " + a.id + " 类型未知: " + a.type);
        }
        if (!a.startsOn.isEmpty()) checkDate(a.id, "startsOn", a.startsOn);
        if (!a.endsOn.isEmpty()) checkDate(a.id, "endsOn", a.endsOn);
        if (!a.startsOn.isEmpty() && !a.endsOn.isEmpty()
                && a.startsOn.compareTo(a.endsOn) > 0) {
            throw new IllegalArgumentException("活动 " + a.id + " 结束日期早于开始日期");
        }
        if (!RewardActivity.SCOPE_NONE.equals(a.capScope)
                && !RewardActivity.SCOPE_YEAR.equals(a.capScope)
                && !RewardActivity.SCOPE_MONTH.equals(a.capScope)) {
            throw new IllegalArgumentException("活动 " + a.id + " 额度作用域未知: " + a.capScope);
        }
        if (!RewardActivity.LIMIT_SPEND.equals(a.capLimitType)
                && !RewardActivity.LIMIT_REBATE.equals(a.capLimitType)) {
            throw new IllegalArgumentException("活动 " + a.id + " 额度类型未知: " + a.capLimitType);
        }
        if (!RewardActivity.SCOPE_NONE.equals(a.capScope) && a.capAmount < 0) {
            throw new IllegalArgumentException("活动 " + a.id + " 额度为负");
        }
        if (!RewardActivity.BASIS_ALL.equals(a.thresholdBasis)
                && !RewardActivity.BASIS_ELIGIBLE.equals(a.thresholdBasis)
                && !RewardActivity.BASIS_REGION.equals(a.thresholdBasis)) {
            throw new IllegalArgumentException("活动 " + a.id + " 门槛口径未知: " + a.thresholdBasis);
        }
        if (!RewardActivity.TIMING_MONTH_TOTAL.equals(a.thresholdTiming)
                && !RewardActivity.TIMING_AFTER.equals(a.thresholdTiming)) {
            throw new IllegalArgumentException("活动 " + a.id + " 门槛时机未知: " + a.thresholdTiming);
        }
        if (!RewardActivity.OPTIN_LEGACY.equals(a.optInRule)
                && !RewardActivity.OPTIN_REGISTER_DAY.equals(a.optInRule)
                && !RewardActivity.OPTIN_PLUS_3_WORKDAYS.equals(a.optInRule)) {
            throw new IllegalArgumentException("活动 " + a.id + " 报名规则未知: " + a.optInRule);
        }
        for (String r : a.regions) checkRegion(a.id, r);
        for (String r : a.thresholdRegions) checkRegion(a.id, r);
    }

    private void validateProgram(GuruProgram p, Set<String> pids) {
        if (p.id.isEmpty()) throw new IllegalArgumentException("program 缺少 id");
        if (!pids.add(p.id)) throw new IllegalArgumentException("program id 重复: " + p.id);
        if (!GuruProgram.TYPE_GURU.equals(p.type)) {
            throw new IllegalArgumentException("program " + p.id + " 类型未知: " + p.type);
        }
        if (p.regStartsOn.isEmpty() || p.regEndsOn.isEmpty()) {
            throw new IllegalArgumentException("program " + p.id + " 缺少登记起止日期");
        }
        checkDate(p.id, "regStartsOn", p.regStartsOn);
        checkDate(p.id, "regEndsOn", p.regEndsOn);
        if (p.regStartsOn.compareTo(p.regEndsOn) > 0) {
            throw new IllegalArgumentException("program " + p.id + " 登记结束早于开始");
        }
        if (p.membershipMonths < 1 || p.membershipMonths > 24) {
            throw new IllegalArgumentException("program " + p.id + " membershipMonths 异常");
        }
        if (p.tiers.isEmpty()) throw new IllegalArgumentException("program " + p.id + " 缺少 tiers");
        Set<String> tids = new HashSet<>();
        for (GuruTier t : p.tiers) {
            if (t.id.isEmpty()) throw new IllegalArgumentException("program " + p.id + " 等级缺少 id");
            if (!tids.add(t.id)) throw new IllegalArgumentException("program " + p.id + " 等级 id 重复: " + t.id);
            if (t.rate < 0 || t.rate > 0.5) {
                throw new IllegalArgumentException("program " + p.id + " 等级 " + t.id + " 费率异常");
            }
            if (t.capAmount < 0) {
                throw new IllegalArgumentException("program " + p.id + " 等级 " + t.id + " 额度为负");
            }
        }
        for (String r : p.regions) checkRegion(p.id, r);
    }

    private static void checkRegion(String id, String r) {
        if (!Order.REGION_CN.equals(r) && !Order.REGION_MO.equals(r)
                && !Order.REGION_HK.equals(r) && !Order.REGION_OS.equals(r)) {
            throw new IllegalArgumentException(id + " 地区取值未知: " + r);
        }
    }

    private static void checkDate(String id, String field, String date) {
        if (date.length() != 10 || date.charAt(4) != '-' || date.charAt(7) != '-') {
            throw new IllegalArgumentException("活动 " + id + " 的 " + field + " 格式应为 yyyy-MM-dd");
        }
        try {
            Integer.parseInt(date.substring(0, 4));
            Integer.parseInt(date.substring(5, 7));
            Integer.parseInt(date.substring(8, 10));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("活动 " + id + " 的 " + field + " 不是合法日期");
        }
    }

    // ---------- 查询 ----------

    public List<RewardActivity> ofType(String type) {
        List<RewardActivity> out = new ArrayList<>();
        for (RewardActivity a : activities) {
            if (a.enabled && a.type.equals(type)) out.add(a);
        }
        return out;
    }

    public RewardActivity findById(String id) {
        for (RewardActivity a : activities) {
            if (a.id.equals(id)) return a;
        }
        return null;
    }

    /** 与指定自然年有交集的活动（用于登记页/上限页），按规则顺序。 */
    public List<RewardActivity> activitiesInYear(int year) {
        String ys = year + "-01-01";
        String ye = year + "-12-31";
        List<RewardActivity> out = new ArrayList<>();
        for (RewardActivity a : activities) {
            if (!a.enabled) continue;
            String s = a.startsOn == null || a.startsOn.isEmpty() ? "0000-01-01" : a.startsOn;
            String e = a.endsOn == null || a.endsOn.isEmpty() ? "9999-12-31" : a.endsOn;
            if (e.compareTo(ys) < 0 || s.compareTo(ye) > 0) continue;
            out.add(a);
        }
        return out;
    }

    /** Travel Guru 计划（无则 null）。 */
    public GuruProgram guru() {
        for (GuruProgram p : programs) {
            if (GuruProgram.TYPE_GURU.equals(p.type)) return p;
        }
        return null;
    }

    /** 是否需要用户报名（任一活动要求报名即为 true），用于决定是否显示年度开关。 */
    public boolean hasOptInActivity() {
        for (RewardActivity a : activities) {
            if (a.enabled && a.requiresOptIn) return true;
        }
        return programs.size() > 0;
    }

    /** 规则摘要，用于设置页展示（例：7 个活动 · 基础 0.4%）。 */
    public String summary() {
        return activities.size() + " 个活动" + (programs.isEmpty() ? "" : " · " + programs.size() + " 个会员计划")
                + " · 基础 " + RuleEngine.pct(baseRate) + "%";
    }
}
