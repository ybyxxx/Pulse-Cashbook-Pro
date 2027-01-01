import com.hsbcpulse.cashbook.pro.Order;
import com.hsbcpulse.cashbook.pro.RegState;
import com.hsbcpulse.cashbook.pro.RewardActivity;
import com.hsbcpulse.cashbook.pro.RewardProgress;
import com.hsbcpulse.cashbook.pro.RuleSet;

import java.util.ArrayList;
import java.util.List;

/** 「我的进度」测试：门槛累计、月上限、赏世界年度额度、Guru 等级进度。 */
public class ProgressTest {

    private static int passed = 0, failed = 0;
    private static final RuleSet RS = RuleSet.builtin();
    private static int seq = 0;

    public static void main(String[] args) {
        specialMonthProgress();
        diningMonthProgress();
        worldYearProgress();
        guruProgress();
        unregisteredProgress();
        groupedAndAnnualPace();
        System.out.println("---- " + passed + " passed, " + failed + " failed ----");
        if (failed > 0) System.exit(1);
    }

    private static void specialMonthProgress() {
        RegState regs = new RegState()
                .with("pulse_special_2027", "2027-03-01")
                .with("redhot_dining_mainland_2027", "2027-01-01")
                .with("shop_world_2027", "2027-01-01");
        List<Order> list = new ArrayList<>();
        list.add(order("2027-03-05", 2000, Order.REGION_CN, Order.PAY_UNION_QR, false));
        list.add(order("2027-03-10", 1000, Order.REGION_CN, Order.PAY_APPLE, false));

        RewardProgress.Report rep = RewardProgress.compute(RS, 2027, 3, list, regs);
        RewardProgress.Task th = find(rep, "pulse_special_2027#threshold");
        check("月门槛任务存在", th != null, true);
        check("月门槛累计 3,000", th.current, 3000.0);
        check("月门槛目标 3,000", th.target, 3000.0);
        check("月门槛已达标", th.done, true);
        check("月门槛进度 100%", th.percent, 100);

        RewardProgress.Task cap = find(rep, "pulse_special_2027#cap");
        check("月上限任务存在", cap != null, true);
        check("当月尚无可计返现（推过门槛那笔本身不享）", cap.current, 0.0);
        check("月上限目标 100", cap.target, 100.0);
        check("冲满需签账 6846", cap.detail.contains("6846"), true);
        check("月上限未达标", cap.done, false);

        // 达标之后的签账才产生上限进度
        list.add(order("2027-03-15", 6000, Order.REGION_CN, Order.PAY_UNION_QR, false));
        RewardProgress.Report rep2 = RewardProgress.compute(RS, 2027, 3, list, regs);
        RewardProgress.Task cap2 = find(rep2, "pulse_special_2027#cap");
        check("达标后返现冲满 100", cap2.current, 100.0);
        check("月上限已达标", cap2.done, true);
        check("月上限 100%", cap2.percent, 100);

        // 换到 4 月：门槛重新归零
        RewardProgress.Report rep3 = RewardProgress.compute(RS, 2027, 4, list, regs);
        RewardProgress.Task th4 = find(rep3, "pulse_special_2027#threshold");
        check("4 月门槛归零", th4.current, 0.0);
        check("4 月还差 3000", th4.detail.contains("还差 3000"), true);
    }

    private static void diningMonthProgress() {
        RegState regs = new RegState()
                .with("redhot_dining_mainland_2027", "2027-02-01");
        List<Order> list = new ArrayList<>();
        list.add(order("2027-02-05", 800, Order.REGION_CN, Order.PAY_APPLE, true));
        list.add(order("2027-02-06", 300, Order.REGION_CN, Order.PAY_APPLE, false));

        RewardProgress.Report rep = RewardProgress.compute(RS, 2027, 2, list, regs);
        RewardProgress.Task th = find(rep, "redhot_dining_mainland_2027#threshold");
        check("餐饮门槛按内地签账累计 1,100", th.current, 1100.0);
        check("餐饮门槛目标 1,200", th.target, 1200.0);
        check("餐饮门槛未达标", th.done, false);
        check("餐饮进度 92%", th.percent, 92);
    }

    private static void worldYearProgress() {
        RegState regs = new RegState()
                .with("shop_world_2027", "2027-01-01");
        List<Order> list = new ArrayList<>();
        // 登记 2027-01-01 → 生效 1/6（+3 工作日）；1/5 的单不计
        list.add(order("2027-01-05", 5000, Order.REGION_OS, Order.PAY_APPLE, false));
        Order a = order("2027-02-10", 12000, Order.REGION_OS, Order.PAY_APPLE, false);
        Order b = order("2027-03-10", 8000, Order.REGION_MO, Order.PAY_APPLE, false);
        Order c = order("2027-03-12", 6000, Order.REGION_HK, Order.PAY_APPLE, false); // 香港不计
        list.add(a); list.add(b); list.add(c);

        RewardProgress.Report rep = RewardProgress.compute(RS, 2027, 1, list, regs);
        RewardProgress.Task t = find(rep, "shop_world_2027#cap");
        check("赏世界年度任务存在", t != null, true);
        check("年度合资格签账 20,000", t.current, 20000.0);
        check("年度额度目标 100,000", t.target, 100000.0);
        check("年度进度 20%", t.percent, 20);
        check("折算月均 8333", t.detail.contains("8333"), true);
        check("未满年度上限", t.done, false);

        // 上限明细项的折算月均签账
        com.hsbcpulse.cashbook.pro.RewardMax.Report mr =
                com.hsbcpulse.cashbook.pro.RewardMax.compute(RS, 2027);
        double avg = 0, need = 0;
        for (com.hsbcpulse.cashbook.pro.RewardMax.Item it : mr.items) {
            if ("shop_world_2027".equals(it.id)) {
                avg = it.monthlyAvgSpend;
                need = it.spendNeed;
            }
        }
        check("赏世界全年所需签账 100,000", need, 100000.0);
        check("赏世界折算月均 8333.33", Math.abs(avg - 100000.0 / 12) < 0.01, true);

        // 最佳场景回赠率为分数口径（0.11 = 11%）
        check("最佳场景 11%（分数口径 0.11）", mr.best.isEmpty() ? -1 : mr.best.get(0).rate, 0.11);
    }

    private static void guruProgress() {
        RegState regs = new RegState().with("travel_guru_2027", "2027-01-05");
        List<Order> list = new ArrayList<>();
        Order o1 = order("2027-02-10", 20000, Order.REGION_OS, Order.PAY_APPLE, false);
        o1.travelBooking = true;
        Order o2 = order("2027-02-15", 15000, Order.REGION_MO, Order.PAY_APPLE, false);
        o2.travelBooking = true;
        Order o3 = order("2027-02-20", 5000, Order.REGION_CN, Order.PAY_APPLE, false); // 内地不计
        list.add(o1); list.add(o2); list.add(o3);

        RewardProgress.Report rep = RewardProgress.compute(RS, 2027, 2, list, regs);
        RewardProgress.Task tier = find(rep, "travel_guru_2027#tier");
        check("Guru 升级进度存在", tier != null, true);
        check("Guru 累计合资格签账 35,000", tier.current, 35000.0);
        check("Guru 下一级门槛 30,000", tier.target, 30000.0);
        check("Guru 预订 2 次未达 3 次", tier.detail.contains("预订 2 / 3 次"), true);
        check("Guru 未满足升级", tier.done, false);

        RewardProgress.Task cap = find(rep, "travel_guru_2027#cap");
        check("Guru 额度任务存在", cap != null, true);
        check("Guru 上限目标 500（GO）", cap.target, 500.0);
    }

    private static void unregisteredProgress() {
        RegState regs = new RegState();
        List<Order> list = new ArrayList<>();
        list.add(order("2027-03-05", 5000, Order.REGION_CN, Order.PAY_UNION_QR, false));
        RewardProgress.Report rep = RewardProgress.compute(RS, 2027, 3, list, regs);
        RewardProgress.Task th = find(rep, "pulse_special_2027#threshold");
        check("未登记时门槛累计为 0", th.current, 0.0);
        check("未登记不显示 Guru 任务", find(rep, "travel_guru_2027#tier") == null, true);
    }

    private static void groupedAndAnnualPace() {
        RegState regs = new RegState()
                .with("pulse_special_2027", "2027-03-01")
                .with("redhot_dining_mainland_2027", "2027-01-01")
                .with("shop_world_2027", "2027-01-01");
        List<Order> list = new ArrayList<>();
        list.add(order("2027-02-10", 12000, Order.REGION_OS, Order.PAY_APPLE, false));
        list.add(order("2027-03-10", 8000, Order.REGION_MO, Order.PAY_APPLE, false));

        // 分组：同一活动的门槛/上限归到一个 group
        RewardProgress.Report rep = RewardProgress.compute(RS, 2027, 3, list, regs);
        List<List<RewardProgress.Task>> groups = rep.groups();
        check("分组数 3（特别奖赏/内地餐饮/赏世界）", groups.size(), 3);
        check("特别奖赏组含 2 条", groups.get(0).size(), 2);
        check("组内第 1 条为门槛", groups.get(0).get(0).tag, RewardProgress.TAG_THRESHOLD);
        check("组内第 2 条为上限", groups.get(0).get(1).tag, RewardProgress.TAG_CAP);
        check("分组标题为活动名", groups.get(0).get(0).groupTitle, "Pulse 特别奖赏 2.6%");

        // B：固定月均 + 时间进度（3 月：月均目标 8333，应达 25000，累计 20000 → 落后）
        RewardProgress.Task paceB = find(rep, "shop_world_2027#pace");
        check("月进度任务存在", paceB != null, true);
        check("B 当月合资格签账 8,000", paceB.current, 8000.0);
        check("B 月均目标 8333.33", paceB.target, 100000.0 / 12);
        check("B 含时间进度 3/12", paceB.detail.contains("时间进度 3/12 应达 25000"), true);
        check("B 落后提示", paceB.detail.contains("落后 5000"), true);
        check("B 本月进度 96%", paceB.percent, 96);

        // C：剩余目标 ÷ 剩余月份（已过 2 月累计 12,000 → 剩 88,000 / 10 个月 = 8,800）
        RewardProgress.Report repC = RewardProgress.compute(RS, 2027, 3, list, regs, true);
        RewardProgress.Task paceC = find(repC, "shop_world_2027#pace");
        check("C 月均目标 8,800", paceC.target, 8800.0);
        check("C 含剩余月数", paceC.detail.contains("剩余 10 个月含本月"), true);
        check("C 本月已 8,000", paceC.current, 8000.0);

        // 1 月：B 与 C 同为 8,333
        List<Order> janEmpty = new ArrayList<>();
        RewardProgress.Report janB = RewardProgress.compute(RS, 2027, 1, janEmpty, regs, false);
        RewardProgress.Report janC = RewardProgress.compute(RS, 2027, 1, janEmpty, regs, true);
        check("1 月 B 月均目标 8333", find(janB, "shop_world_2027#pace").target, 100000.0 / 12);
        check("1 月 C 月均目标 8333", find(janC, "shop_world_2027#pace").target, 100000.0 / 12);

        // Guru 月进度（登记 1/5，2 月 OS 20,000 → GO 上限 500 @3% → 年需 16,667，月均 1,389）
        RegState gregs = new RegState().with("travel_guru_2027", "2027-01-05");
        List<Order> glist = new ArrayList<>();
        glist.add(order("2027-02-10", 20000, Order.REGION_OS, Order.PAY_APPLE, false));
        RewardProgress.Report grep = RewardProgress.compute(RS, 2027, 2, glist, gregs);
        RewardProgress.Task gp = find(grep, "travel_guru_2027#pace");
        check("Guru 月进度存在", gp != null, true);
        check("Guru 年需签账 16,667", Math.abs(gp.target * 12 - 500.0 / 0.03) < 0.01, true);
        check("Guru 本月合资格签账 20,000", gp.current, 20000.0);
        check("Guru 本月超额完成", gp.done, true);
    }

    // ---------- 工具 ----------

    private static RewardProgress.Task find(RewardProgress.Report rep, String id) {
        for (RewardProgress.Task t : rep.tasks) if (id.equals(t.id)) return t;
        return null;
    }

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

    private static void check(String name, boolean actual, boolean expected) {
        report(name, actual == expected, expected, actual);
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
