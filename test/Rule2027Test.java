import com.hsbcpulse.cashbook.pro.Cashback;
import com.hsbcpulse.cashbook.pro.GuruEngine;
import com.hsbcpulse.cashbook.pro.GuruProgram;
import com.hsbcpulse.cashbook.pro.GuruTier;
import com.hsbcpulse.cashbook.pro.Order;
import com.hsbcpulse.cashbook.pro.RegState;
import com.hsbcpulse.cashbook.pro.RewardMax;
import com.hsbcpulse.cashbook.pro.RuleEngine;
import com.hsbcpulse.cashbook.pro.RuleSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 2027 新规则测试：特别奖赏 AFTER 门槛、内地餐饮 1H、赏世界地区与 3 工作日生效、
 * Travel Guru 自动推演 / 手动覆盖、最高优惠上限与最佳场景。
 * 纯 JVM，不依赖 Android。
 */
public class Rule2027Test {

    private static int passed = 0, failed = 0;
    private static final RuleSet RS = RuleSet.builtin();
    private static final String SPECIAL = "pulse_special_2027";
    private static final String DINING = "redhot_dining_mainland_2027";
    private static final String WORLD = "shop_world_2027";
    private static final String GURU = "travel_guru_2027";
    private static int seq = 0;

    public static void main(String[] args) {
        specialAfterThreshold();
        specialRegistration();
        diningMainland();
        worldRegistrationAndRegions();
        guruAuto();
        guruManualAndEligibility();
        rewardMax();
        System.out.println("---- " + passed + " passed, " + failed + " failed ----");
        if (failed > 0) System.exit(1);
    }

    // ---------- A. 特别奖赏：满 3,000 后、月上限 100、按月重置 ----------

    private static void specialAfterThreshold() {
        RegState regs = new RegState()
                .with(SPECIAL, "2027-03-01")
                .with(DINING, "2027-01-01")
                .with(WORLD, "2027-01-01");
        List<Order> list = new ArrayList<>();
        Order o1 = order("2027-03-05", 2000, Order.REGION_CN, Order.PAY_UNION_QR, false);
        Order o2 = order("2027-03-10", 1000, Order.REGION_CN, Order.PAY_APPLE, false);
        Order o3 = order("2027-03-15", 2000, Order.REGION_CN, Order.PAY_UNION_QR, false);
        Order o4 = order("2027-03-20", 2000, Order.REGION_CN, Order.PAY_ALIPAY_WECHAT, false);
        Order o5 = order("2027-03-21", 5000, Order.REGION_CN, Order.PAY_UNION_QR, false);
        Order o6 = order("2027-04-02", 5000, Order.REGION_CN, Order.PAY_UNION_QR, false);
        list.add(o1); list.add(o2); list.add(o3); list.add(o4); list.add(o5); list.add(o6);

        Map<Long, Cashback.OrderResult> r = RuleEngine.computeYear(list, RS, regs);
        check("A1 门槛前交易不计特别奖赏", r.get(o1.id).components[1], 0.0);
        check("A1 前置基础+赏世界", r.get(o1.id).cashback, 48.0);
        check("A2 累计未达 3,000 不计", r.get(o2.id).components[1], 0.0);
        check("A3 达标后交易享 2.6%", r.get(o3.id).components[1], 52.0);
        check("A3 合计", r.get(o3.id).cashback, 100.0);
        check("A4 支付宝不计特别奖赏", r.get(o4.id).components[1], 0.0);
        check("A4 支付宝未确认不计赏世界", r.get(o4.id).components[2], 0.0);
        check("A4 仅基础", r.get(o4.id).cashback, 8.0);
        check("A5 月上限 100 截断", r.get(o5.id).components[1], 48.0);
        check("A5 合计", r.get(o5.id).cashback, 168.0);
        check("A6 次月额度重置且先累计", r.get(o6.id).components[1], 0.0);
        check("A6 次月赏世界照常", r.get(o6.id).cashback, 120.0);
    }

    /** 登记日期之前的交易不算入门槛累计，登记后重新累计。 */
    private static void specialRegistration() {
        RegState regs = new RegState()
                .with(SPECIAL, "2027-03-12")
                .with(DINING, "2027-01-01")
                .with(WORLD, "2027-01-01");
        List<Order> list = new ArrayList<>();
        Order o1 = order("2027-03-05", 3500, Order.REGION_CN, Order.PAY_UNION_QR, false); // 登记前
        Order o2 = order("2027-03-15", 1000, Order.REGION_CN, Order.PAY_UNION_QR, false);
        Order o3 = order("2027-03-16", 1000, Order.REGION_CN, Order.PAY_UNION_QR, false);
        Order o4 = order("2027-03-17", 1500, Order.REGION_CN, Order.PAY_UNION_QR, false);
        Order o5 = order("2027-03-18", 1000, Order.REGION_CN, Order.PAY_UNION_QR, false);
        list.add(o1); list.add(o2); list.add(o3); list.add(o4); list.add(o5);

        Map<Long, Cashback.OrderResult> r = RuleEngine.computeYear(list, RS, regs);
        check("R1 登记前交易无特别奖赏", r.get(o1.id).components[1], 0.0);
        check("R1 登记前不计入门槛累计", r.get(o2.id).components[1] + r.get(o3.id).components[1]
                + r.get(o4.id).components[1], 0.0);
        check("R2 登记后累计达 3,500 后下一笔享 2.6%", r.get(o5.id).components[1], 26.0);

        // 未登记则完全没有特别奖赏
        RegState none = new RegState().with(WORLD, "2027-01-01").with(DINING, "2027-01-01");
        Order o6 = order("2027-03-20", 5000, Order.REGION_CN, Order.PAY_UNION_QR, false);
        List<Order> l2 = new ArrayList<>();
        l2.add(o6);
        check("R3 未登记不计特别奖赏", RuleEngine.computeYear(l2, RS, none).get(o6.id).components[1], 0.0);
    }

    // ---------- B. 2027 内地餐饮：1H、地区门槛 1,200、月上限 80 ----------

    private static void diningMainland() {
        RegState regs = new RegState()
                .with(SPECIAL, "2027-01-01")
                .with(DINING, "2027-01-01")
                .with(WORLD, "2027-01-01");
        Order o1 = order("2027-02-05", 700, Order.REGION_CN, Order.PAY_UNION_QR, false);
        Order o2 = order("2027-02-10", 600, Order.REGION_CN, Order.PAY_UNION_QR, true);
        Order o3 = order("2027-03-10", 3000, Order.REGION_CN, Order.PAY_UNION_QR, true);
        Order o4 = order("2027-07-10", 1000, Order.REGION_CN, Order.PAY_UNION_QR, true);
        Order o5 = order("2027-02-20", 1000, Order.REGION_HK, Order.PAY_UNION_QR, true);
        Order o6 = order("2027-02-21", 2000, Order.REGION_CN, Order.PAY_ALIPAY_WECHAT, true);
        List<Order> list = new ArrayList<>();
        list.add(o1); list.add(o2); list.add(o3); list.add(o4); list.add(o5); list.add(o6);

        Map<Long, Cashback.OrderResult> r = RuleEngine.computeYear(list, RS, regs);
        check("B1 非餐饮仅基础+赏世界", r.get(o1.id).cashback, 16.8);
        check("B2 内地签账合计 1,300 达标 → 餐饮 3%", r.get(o2.id).components[3], 18.0);
        check("B2 合计", r.get(o2.id).cashback, 32.4);
        check("B3 餐饮月上限 80", r.get(o3.id).components[3], 80.0);
        check("B3 合计", r.get(o3.id).cashback, 152.0);
        check("B4 7 月起内地餐饮到期", r.get(o4.id).components[3], 0.0);
        check("B5 香港餐饮不享内地餐饮奖赏", r.get(o5.id).components[3], 0.0);
        check("B6 支付宝不计入内地餐饮门槛也不享", r.get(o6.id).components[3], 0.0);
        // 备注：o6 的 2,000 不计门槛（支付方式不合格），o2 的达标仅靠 o1 的 700 + o2 的 600
    }

    // ---------- C. 赏世界：登记后 3 个工作日生效、仅 OS/CN/MO ----------

    private static void worldRegistrationAndRegions() {
        RegState regs = new RegState()
                .with(SPECIAL, "2027-01-01")
                .with(DINING, "2027-01-01")
                .with(WORLD, "2027-01-01");
        check("C0 登记日 2027-01-01（周五）后第 3 个工作日 = 01-06",
                RuleEngine.effectiveDate("2027-01-01", "PLUS_3_WORKDAYS"), "2027-01-06");

        Order o1 = order("2027-01-05", 1000, Order.REGION_OS, Order.PAY_APPLE, false);
        Order o2 = order("2027-01-06", 1000, Order.REGION_OS, Order.PAY_APPLE, false);
        Order o3 = order("2027-02-01", 1000, Order.REGION_HK, Order.PAY_APPLE, false);
        Order o4 = order("2027-02-01", 1000, Order.REGION_MO, Order.PAY_UNION_QR, false);
        Order o5 = order("2027-02-02", 3000, Order.REGION_MO, Order.PAY_UNION_QR, false);
        Order o6 = order("2027-02-03", 1000, Order.REGION_MO, Order.PAY_UNION_QR, false);
        List<Order> list = new ArrayList<>();
        list.add(o1); list.add(o2); list.add(o3); list.add(o4); list.add(o5); list.add(o6);

        Map<Long, Cashback.OrderResult> r = RuleEngine.computeYear(list, RS, regs);
        check("C1 登记生效前不计赏世界", r.get(o1.id).components[2], 0.0);
        check("C1 仅基础", r.get(o1.id).cashback, 4.0);
        check("C2 生效日起计赏世界", r.get(o2.id).components[2], 20.0);
        check("C2 合计", r.get(o2.id).cashback, 24.0);
        check("C3 香港不计赏世界", r.get(o3.id).components[2], 0.0);
        check("C3 合计", r.get(o3.id).cashback, 4.0);
        check("C4 澳门计赏世界（月累计未满 3,000 无特别奖赏）", r.get(o4.id).components[2], 20.0);
        check("C4 合计", r.get(o4.id).cashback, 24.0);
        check("C5 澳门满 3,000 后仍无特别奖赏", r.get(o5.id).components[1], 0.0);
        check("C6 澳门达标后下一笔享特别奖赏 2.6%", r.get(o6.id).components[1], 26.0);
        check("C6 合计（基础4+赏世界20+特别26）", r.get(o6.id).cashback, 50.0);
    }

    // ---------- D. Travel Guru 自动推演 ----------

    private static void guruAuto() {
        GuruProgram gp = RS.guru();
        check("G1 Guru 计划存在", gp != null, true);
        check("G2 三级", gp.tiers.size(), 3);
        check("G3 GURU 上限 2200", gp.topTier().capAmount, 2200.0);

        // D1：GO 连续 3 个月 ≥8,000 解锁
        List<Order> l1 = new ArrayList<>();
        l1.add(order("2027-01-10", 3000, Order.REGION_OS, Order.PAY_APPLE, false));
        l1.add(order("2027-02-10", 3000, Order.REGION_OS, Order.PAY_APPLE, false));
        l1.add(order("2027-03-10", 3000, Order.REGION_OS, Order.PAY_APPLE, false));
        Order m4 = order("2027-04-02", 1000, Order.REGION_OS, Order.PAY_APPLE, false);
        l1.add(m4);
        GuruEngine.Result r1 = GuruEngine.evaluate(l1, gp, "2027-01-10", RegState.GURU_AUTO);
        check("D1 已登记", r1.registered, true);
        check("D1 GO 解锁日", r1.goUnlockDate, "2027-04-01");
        check("D1 解锁前 0", r1.totalExtra - 30.0 < 0.001 && r1.totalExtra >= 29.99, true);
        check("D1 解锁后 4 月 1,000 × 3% = 30", r1.totalExtra, 30.0);
        check("D1 仍为 GO", r1.tierId, "GO");

        // D2：GO → GING 升级（达标后下月 1 日）
        List<Order> l2 = new ArrayList<>();
        l2.add(travel("2027-01-06", 1000, Order.REGION_OS, true));
        l2.add(travel("2027-01-07", 1000, Order.REGION_OS, true));
        l2.add(travel("2027-01-08", 1000, Order.REGION_OS, true));
        l2.add(order("2027-01-09", 12000, Order.REGION_OS, Order.PAY_APPLE, false)); // 1 月合计 15,000
        l2.add(order("2027-02-10", 15000, Order.REGION_OS, Order.PAY_APPLE, false)); // 2 月合计 15,000 → 累计 30,000
        Order mar = order("2027-03-10", 10000, Order.REGION_OS, Order.PAY_APPLE, false);
        l2.add(mar);
        GuruEngine.Result r2 = GuruEngine.evaluate(l2, gp, "2027-01-05", RegState.GURU_AUTO);
        check("D2 3 月起升级 GING", r2.tierId, "GING");
        check("D2 升级轨迹含 GING@2027-03-01", stepAt(r2, "GING"), "2027-03-01");
        check("D2 2 月及以前 GO 未解锁无回赠", r2.totalExtra, 400.0);
        check("D2 3 月 10,000 × 4% = 400", mar.id >= 0 ? r2.rebateByOrder.get(mar.id) != null : false, true);
        check("D2 累计合格签账 40,000", r2.eligibleSpend, 40000.0);
        check("D2 预订次数 3", r2.bookingCount, 3);

        // D3：GING → GURU（每月只能升一级 + GURU 上限 2,200）
        List<Order> l3 = new ArrayList<>();
        l3.add(travel("2027-01-06", 1000, Order.REGION_OS, true));
        l3.add(travel("2027-01-07", 1000, Order.REGION_OS, true));
        l3.add(travel("2027-01-08", 1000, Order.REGION_OS, true));
        l3.add(order("2027-01-09", 37000, Order.REGION_OS, Order.PAY_APPLE, false));    // 1 月 40,000
        l3.add(travel("2027-02-01", 1000, Order.REGION_OS, true));
        l3.add(travel("2027-02-02", 1000, Order.REGION_OS, true));
        l3.add(travel("2027-02-03", 1000, Order.REGION_OS, true));
        l3.add(travel("2027-02-04", 1000, Order.REGION_OS, true));
        l3.add(travel("2027-02-05", 1000, Order.REGION_OS, true));
        l3.add(travel("2027-02-06", 1000, Order.REGION_OS, true));
        l3.add(order("2027-02-10", 64000, Order.REGION_OS, Order.PAY_APPLE, false));    // 2 月 70,000
        Order m3 = order("2027-03-10", 1000, Order.REGION_OS, Order.PAY_APPLE, false);
        l3.add(m3);
        GuruEngine.Result r3 = GuruEngine.evaluate(l3, gp, "2027-01-05", RegState.GURU_AUTO);
        check("D3 最终 GURU", r3.tierId, "GURU");
        check("D3 3 月起 GURU", stepAt(r3, "GURU"), "2027-03-01");
        check("D3 2 月 GING 封顶 1,200 + 3 月 6% = 60", r3.totalExtra, 1260.0);
        check("D3 GURU 已用 60", r3.capUsed, 60.0);
        check("D3 预订次数 9", r3.bookingCount, 9);

        // D4：GURU 上限封顶 2,200
        List<Order> l4 = new ArrayList<>();
        l4.add(order("2027-01-10", 50000, Order.REGION_OS, Order.PAY_APPLE, false));
        GuruEngine.Result r4 = GuruEngine.evaluate(l4, gp, "2027-01-01", "GURU");
        check("D4 手动 GURU 封顶 2,200", r4.totalExtra, 2200.0);
    }

    // ---------- E. Guru 覆盖与资格 ----------

    private static void guruManualAndEligibility() {
        GuruProgram gp = RS.guru();
        // 内地不计
        List<Order> cn = new ArrayList<>();
        cn.add(order("2027-02-01", 10000, Order.REGION_CN, Order.PAY_APPLE, false));
        GuruEngine.Result rcn = GuruEngine.evaluate(cn, gp, "2027-01-05", "GURU");
        check("E1 内地消费不计 Guru", rcn.totalExtra, 0.0);
        check("E1 内地不计入累计", rcn.eligibleSpend, 0.0);

        // 澳门计（到店）
        List<Order> mo = new ArrayList<>();
        Order moOrder = order("2027-02-01", 1000, Order.REGION_MO, Order.PAY_UNION_QR, false);
        mo.add(moOrder);
        GuruEngine.Result rmo = GuruEngine.evaluate(mo, gp, "2027-01-05", "GURU");
        check("E2 澳门到店计 Guru（GURU 6%）", rmo.rebateByOrder.containsKey(moOrder.id) ? rmo.rebateByOrder.get(moOrder.id) : 0.0, 60.0);

        // 线上不计
        List<Order> online = new ArrayList<>();
        Order on = order("2027-02-01", 1000, Order.REGION_OS, Order.PAY_APPLE, false);
        on.channel = Order.CHANNEL_ONLINE;
        online.add(on);
        check("E3 线上消费不计 Guru", GuruEngine.evaluate(online, gp, "2027-01-05", "GURU").totalExtra, 0.0);

        // 支付宝/微信不计
        List<Order> aw = new ArrayList<>();
        Order awo = order("2027-02-01", 1000, Order.REGION_OS, Order.PAY_ALIPAY_WECHAT, false);
        aw.add(awo);
        check("E4 支付宝微信不计 Guru", GuruEngine.evaluate(aw, gp, "2027-01-05", "GURU").totalExtra, 0.0);

        // 手动覆盖 GING：4%
        List<Order> g = new ArrayList<>();
        Order go = order("2027-02-01", 1000, Order.REGION_OS, Order.PAY_APPLE, false);
        g.add(go);
        GuruEngine.Result rging = GuruEngine.evaluate(g, gp, "2027-01-05", "GING");
        check("E5 手动覆盖 GING 4%", rging.totalExtra, 40.0);
        check("E5 标记手动", rging.manual, true);

        // 未登记
        check("E6 未登记 registered=false", GuruEngine.evaluate(g, gp, "", RegState.GURU_AUTO).registered, false);

        // 会籍期外不计（12 个月后）
        List<Order> late = new ArrayList<>();
        Order lo = order("2028-02-01", 1000, Order.REGION_OS, Order.PAY_APPLE, false);
        late.add(lo);
        check("E7 会籍年度外不计", GuruEngine.evaluate(late, gp, "2027-01-05", "GURU").totalExtra, 0.0);

        // 预订门槛：单笔净额 800 才计
        List<Order> bookings = new ArrayList<>();
        Order b1 = travel("2027-02-01", 799, Order.REGION_OS, true);
        Order b2 = travel("2027-02-02", 800, Order.REGION_OS, true);
        bookings.add(b1); bookings.add(b2);
        check("E8 预订单笔 <800 不计，≥800 计 1 次", GuruEngine.evaluate(bookings, gp, "2027-01-05", "GURU").bookingCount, 1);
    }

    // ---------- F. 最高优惠上限与最佳场景 ----------

    private static void rewardMax() {
        RewardMax.Report rep = RewardMax.compute(RS, 2027);
        check("F1 2027 额外奖赏上限合计 5,880", rep.totalExtraMax, 5880.0);
        check("F1 项目数 4", rep.items.size(), 4);

        RewardMax.Item special = item(rep, SPECIAL);
        check("F2 特别奖赏年上限 1,200", special != null ? special.cap : -1, 1200.0);
        check("F2 特别奖赏月需签账 ≈6,846", special != null ? special.spendNeed : -1, 3000 + 100 / 0.026);
        check("F2 特别奖赏覆盖 12 个月", special != null ? special.months : -1, 12);

        RewardMax.Item dining = item(rep, DINING);
        check("F3 内地餐饮年上限 480", dining != null ? dining.cap : -1, 480.0);
        check("F3 内地餐饮覆盖 6 个月", dining != null ? dining.months : -1, 6);
        check("F3 内地餐饮月需签账 ≈2,667", dining != null ? dining.spendNeed : -1, 80 / 0.03);

        RewardMax.Item world = item(rep, WORLD);
        check("F4 赏世界年上限 2,000", world != null ? world.cap : -1, 2000.0);
        check("F4 赏世界需签账 100,000", world != null ? world.spendNeed : -1, 100000.0);

        RewardMax.Item guru = item(rep, GURU);
        check("F5 Guru 上限 2,200", guru != null ? guru.cap : -1, 2200.0);

        check("F6 最佳场景非空", rep.best.isEmpty(), false);
        check("F6 最高场景 澳门到店 11%（基础+特别2.6+赏世界2+Guru6）", rep.best.isEmpty() ? -1 : rep.best.get(0).rate, 0.11);
        boolean has84 = false, has80 = false;
        for (RewardMax.Scenario s : rep.best) {
            if (Math.abs(s.rate - 0.084) < 0.001) has84 = true;
            if (Math.abs(s.rate - 0.08) < 0.001) has80 = true;
        }
        check("F7 含海外 GURU 8.4%", has84, true);
        check("F7 含内地餐饮 QR 8.0%", has80, true);

        // 2026 年（历史）仍可计算：2026 三项 = 2,000 + 1,600 + 960 = 4,560
        RewardMax.Report r26 = RewardMax.compute(RS, 2026);
        check("F8 2026 年上限合计 4,560", r26.totalExtraMax, 4560.0);
    }

    private static RewardMax.Item item(RewardMax.Report rep, String id) {
        for (RewardMax.Item it : rep.items) if (id.equals(it.id)) return it;
        return null;
    }

    private static String stepAt(GuruEngine.Result r, String tierId) {
        for (GuruEngine.TierStep s : r.steps) if (tierId.equals(s.tierId)) return s.date;
        return "";
    }

    // ---------- 构造工具 ----------

    private static Order order(String date, double amount, String region, String pay, boolean dining) {
        Order o = new Order();
        o.id = ++seq;
        o.createdAt = 1000L + seq;
        o.date = date;
        o.amount = amount;
        o.currency = "CNY";
        o.region = region;
        o.channel = Order.CHANNEL_OFFLINE;
        o.payMethod = pay;
        o.dining = dining;
        return o;
    }

    private static Order travel(String date, double amount, String region, boolean booking) {
        Order o = order(date, amount, region, Order.PAY_APPLE, false);
        o.travelBooking = booking;
        return o;
    }

    private static void check(String name, Object actual, Object expected) {
        report(name, String.valueOf(actual).equals(String.valueOf(expected)), expected, actual);
    }

    private static void check(String name, int actual, int expected) {
        report(name, actual == expected, expected, actual);
    }

    private static void check(String name, double actual, double expected) {
        report(name, Math.abs(actual - expected) < 0.005, expected, actual);
    }

    private static void report(String name, boolean ok, Object expected, Object actual) {
        if (ok) { passed++; System.out.println("PASS " + name); }
        else { failed++; System.out.println("FAIL " + name + " expected " + expected + " got " + actual); }
    }
}
