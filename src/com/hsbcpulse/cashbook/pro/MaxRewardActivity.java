package com.hsbcpulse.cashbook.pro;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * 最高优惠上限：按当前规则集计算「年内最多能拿多少额外奖赏」并以图表展示。
 *
 * 内容：
 * 1) 大数字：全年额外奖赏上限合计（不含基础 0.4%）；
 * 2) 环图 + 图例：各项活动上限构成；
 * 3) 横向条形图：最佳回赠场景（达标后的边际回赠率）；
 * 4) 明细：每项上限及达成上限所需签账。
 *
 * 全部由 RuleSet 推导；规则更新（服务端）后自动变化。
 */
public class MaxRewardActivity extends Activity {

    private CashbookDb db;

    private static final int[] COLORS = {
            0xFF0891B2, 0xFFF59E0B, 0xFF7C3AED, 0xFF16A34A, 0xFFDB2777, 0xFF64748B
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Themer.applyStatusBar(this);

        int year = getIntent().getIntExtra("year", Calendar.getInstance().get(Calendar.YEAR));
        RuleSet rs = Cashback.rules();
        RewardMax.Report rep = RewardMax.compute(rs, year);
        db = new CashbookDb(this);
        Calendar now = Calendar.getInstance();
        int month = (year == now.get(Calendar.YEAR))
                ? now.get(Calendar.MONTH) + 1
                : (year < now.get(Calendar.YEAR) ? 12 : 1);
        long cardId = Prefs.getCurrentCardId(this);
        RegState regs = Prefs.regState(this, rs, year);
        regs.legacyOptIn = Prefs.isShopWorld(this, year);
        RewardProgress.Report prog = RewardProgress.compute(rs, year, month,
                db.getOrdersByYearLight(year, cardId), regs,
                Prefs.isAnnualDynamicPace(this));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(getResources().getColor(R.color.bg, getTheme()));
        sv.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        content.setPadding(pad, pad, pad, pad);
        sv.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);

        content.addView(title("最高优惠上限 · " + year + " 年"));

        // ---------- 1. 大数字 ----------
        LinearLayout top = card();
        TextView big = new TextView(this);
        big.setText("¥" + Cashback.format(rep.totalExtraMax));
        big.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        big.setTypeface(null, Typeface.BOLD);
        big.setTextColor(Themer.primary(this));
        big.setGravity(Gravity.CENTER);
        top.addView(big);

        TextView sub = new TextView(this);
        sub.setText(year + " 年预计最高额外奖赏（不含基础 " + RuleEngine.pct(rep.baseRate) + "%）");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setTextColor(0xFF666666);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, dp(2));
        top.addView(sub);

        TextView sub2 = new TextView(this);
        sub2.setText("含 " + rep.items.size() + " 项活动/计划上限，需完成登记并满足门槛");
        sub2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub2.setTextColor(0xFF999999);
        sub2.setGravity(Gravity.CENTER);
        top.addView(sub2);
        content.addView(top);

        // ---------- 1.5 我的进度 ----------
        LinearLayout progCard = card();
        progCard.addView(sectionTitle(getString(R.string.max_progress_title, year, month)));
        TextView progSub = new TextView(this);
        progSub.setText("按当前卡片账单、登记状态实时计算；含门槛累计与上限使用情况。");
        progSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        progSub.setTextColor(0xFF999999);
        progSub.setPadding(0, dp(4), 0, dp(6));
        progCard.addView(progSub);
        if (prog.tasks.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.max_progress_empty);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.setTextColor(0xFF888888);
            empty.setPadding(0, dp(6), 0, dp(2));
            progCard.addView(empty);
        } else {
            int primary = Themer.primary(this);
            java.util.List<java.util.List<RewardProgress.Task>> groups = prog.groups();
            for (int gi = 0; gi < groups.size(); gi++) {
                java.util.List<RewardProgress.Task> g = groups.get(gi);
                RewardProgress.Task first = g.get(0);

                if (gi > 0) {
                    View div = new View(this);
                    div.setBackgroundColor(0x14000000);
                    LinearLayout.LayoutParams dp1 = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
                    dp1.topMargin = dp(14);
                    dp1.bottomMargin = dp(4);
                    div.setLayoutParams(dp1);
                    progCard.addView(div);
                }

                // 分组标题：活动名 + 规则摘要
                LinearLayout groupBox = new LinearLayout(this);
                groupBox.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                glp.topMargin = dp(10);
                groupBox.setLayoutParams(glp);

                TextView gt = new TextView(this);
                gt.setText(first.groupTitle);
                gt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                gt.setTextColor(0xFF1A1A1A);
                gt.setTypeface(null, Typeface.BOLD);
                groupBox.addView(gt);

                if (first.groupSub != null && !first.groupSub.isEmpty()) {
                    TextView gs = new TextView(this);
                    gs.setText(first.groupSub);
                    gs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                    gs.setTextColor(0xFF999999);
                    gs.setPadding(0, dp(1), 0, dp(2));
                    groupBox.addView(gs);
                }

                for (RewardProgress.Task t : g) {
                    int tagColor = tagColor(t.tag, primary);
                    int barColor = t.done ? 0xFF16A34A : tagColor;

                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rp.topMargin = dp(10);
                    row.setLayoutParams(rp);

                    LinearLayout head = new LinearLayout(this);
                    head.setOrientation(LinearLayout.HORIZONTAL);
                    head.setGravity(Gravity.CENTER_VERTICAL);

                    TextView badge = new TextView(this);
                    badge.setText(t.tag);
                    badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                    badge.setTextColor(tagColor);
                    badge.setTypeface(null, Typeface.BOLD);
                    android.graphics.drawable.GradientDrawable bg =
                            new android.graphics.drawable.GradientDrawable();
                    bg.setCornerRadius(dp(4));
                    bg.setColor((tagColor & 0x00FFFFFF) | 0x22000000);
                    badge.setBackground(bg);
                    badge.setPadding(dp(6), dp(2), dp(6), dp(2));
                    head.addView(badge);

                    TextView titleTv = new TextView(this);
                    titleTv.setText("  " + t.title);
                    titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    titleTv.setTextColor(0xFF333333);
                    head.addView(titleTv, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

                    TextView pctTv = new TextView(this);
                    pctTv.setText(t.percent + "%" + (t.done ? " ✓" : ""));
                    pctTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    pctTv.setTextColor(barColor);
                    pctTv.setTypeface(null, Typeface.BOLD);
                    head.addView(pctTv);
                    row.addView(head);

                    ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                    bar.setMax(100);
                    bar.setProgress(t.percent);
                    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(barColor));
                    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
                    bp.topMargin = dp(4);
                    bar.setLayoutParams(bp);
                    row.addView(bar);

                    TextView dv = new TextView(this);
                    dv.setText(t.detail);
                    dv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                    dv.setTextColor(0xFF666666);
                    dv.setLineSpacing(dp(2), 1f);
                    dv.setPadding(0, dp(3), 0, 0);
                    row.addView(dv);

                    groupBox.addView(row);
                }
                progCard.addView(groupBox);
            }
        }
        content.addView(progCard);

        // ---------- 2. 构成环图 ----------
        LinearLayout compose = card();
        compose.addView(sectionTitle("各项上限构成"));
        List<RewardMax.Item> items = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (int i = 0; i < rep.items.size(); i++) {
            if (rep.items.get(i).cap > 0) {
                items.add(rep.items.get(i));
                colors.add(COLORS[i % COLORS.length]);
            }
        }
        double[] vals = new double[items.size()];
        int[] cols = new int[items.size()];
        for (int i = 0; i < items.size(); i++) {
            vals[i] = items.get(i).cap;
            cols[i] = colors.get(i);
        }
        if (vals.length > 0) {
            FrameLayout chartWrap = new FrameLayout(this);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(210));
            clp.topMargin = dp(6);
            chartWrap.setLayoutParams(clp);
            DonutView donut = new DonutView(this);
            donut.setData(vals, cols, "¥" + Cashback.n0(rep.totalExtraMax), "额外奖赏上限");
            chartWrap.addView(donut, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            compose.addView(chartWrap);

            for (int i = 0; i < items.size(); i++) {
                compose.addView(legendRow(items.get(i), colors.get(i), rep.totalExtraMax));
            }
        }
        content.addView(compose);

        // ---------- 3. 最佳回赠场景条形图 ----------
        if (!rep.best.isEmpty()) {
            LinearLayout bestCard = card();
            bestCard.addView(sectionTitle("最佳回赠场景（达标后的边际回赠率）"));
            TextView bestSub = new TextView(this);
            bestSub.setText("基础 " + RuleEngine.pct(rep.baseRate) + "% + 已登记且可叠加的活动；"
                    + "实际受各项上限与门槛约束。");
            bestSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            bestSub.setTextColor(0xFF999999);
            bestSub.setPadding(0, dp(4), 0, dp(6));
            bestCard.addView(bestSub);

            String[] labels = new String[rep.best.size()];
            double[] rates = new double[rep.best.size()];
            String[] texts = new String[rep.best.size()];
            for (int i = 0; i < rep.best.size(); i++) {
                RewardMax.Scenario sc = rep.best.get(i);
                labels[i] = sc.label;
                rates[i] = sc.rate;
                texts[i] = RuleEngine.pct(sc.rate) + "%";
            }
            HBarChartView bars = new HBarChartView(this);
            bars.setData(labels, rates, texts, Themer.primary(this));
            bestCard.addView(bars, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            for (RewardMax.Scenario sc : rep.best) {
                TextView line = new TextView(this);
                line.setText(RuleEngine.pct(sc.rate) + "%  " + sc.label + "\n      " + sc.detail);
                line.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                line.setTextColor(0xFF666666);
                line.setLineSpacing(dp(2), 1f);
                line.setPadding(0, dp(4), 0, dp(2));
                bestCard.addView(line);
            }
            content.addView(bestCard);
        }

        // ---------- 4. 上限明细 ----------
        LinearLayout detail = card();
        detail.addView(sectionTitle("各项上限与所需签账"));
        for (int i = 0; i < rep.items.size(); i++) {
            RewardMax.Item it = rep.items.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(8);
            row.setLayoutParams(rlp);

            TextView name = new TextView(this);
            name.setText(it.name + "　" + it.period);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            name.setTextColor(0xFF1A1A1A);
            name.setTypeface(null, Typeface.BOLD);
            row.addView(name);

            TextView amt = new TextView(this);
            amt.setText(it.cap > 0 ? "额外上限 ¥" + Cashback.format(it.cap) : "无上限（按费率累计）");
            amt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            amt.setTextColor(0xFF333333);
            amt.setPadding(0, dp(2), 0, 0);
            row.addView(amt);

            String need = "";
            if (it.cap > 0 && it.spendNeed > 0) {
                if (it.monthly) {
                    need = getString(R.string.max_reward_need_month, Cashback.n0(it.spendNeed));
                } else {
                    need = getString(R.string.max_reward_need_year, Cashback.n0(it.spendNeed));
                    if (it.monthlyAvgSpend > 0) {
                        need = need + "\n" + getString(R.string.max_reward_need_avg_month,
                                Cashback.n0(it.monthlyAvgSpend));
                    }
                }
            }
            if (!need.isEmpty() || (it.note != null && !it.note.isEmpty())) {
                TextView n = new TextView(this);
                n.setText((need.isEmpty() ? "" : need + "　") + (it.note == null ? "" : it.note));
                n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                n.setTextColor(0xFF888888);
                n.setPadding(0, dp(2), 0, 0);
                row.addView(n);
            }
            detail.addView(row);
        }
        content.addView(detail);

        // ---------- 5. 说明 ----------
        TextView note = new TextView(this);
        note.setText(R.string.max_reward_note);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        note.setTextColor(0xFF888888);
        note.setLineSpacing(dp(3), 1f);
        note.setPadding(dp(4), dp(14), dp(4), dp(16));
        content.addView(note);
    }

    @Override
    protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }

    /** 按任务性质取色：门槛琥珀 / 上限主题色 / 月进度青 / 等级紫。 */
    private int tagColor(String tag, int primary) {
        if (RewardProgress.TAG_THRESHOLD.equals(tag)) return 0xFFF59E0B;
        if (RewardProgress.TAG_PACE.equals(tag)) return 0xFF0891B2;
        if (RewardProgress.TAG_TIER.equals(tag)) return 0xFF7C3AED;
        return primary;
    }

    // ---------- 视图工具 ----------

    private TextView title(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        tv.setTextColor(0xFF1A1A1A);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, dp(2), 0, dp(8));
        return tv;
    }

    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(0xFF1A1A1A);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.bg_card);
        int pad = dp(14);
        c.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        c.setLayoutParams(lp);
        return c;
    }

    private View legendRow(RewardMax.Item it, int color, double total) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView dot = new TextView(this);
        dot.setText("●");
        dot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        dot.setTextColor(color);
        row.addView(dot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView name = new TextView(this);
        name.setText(it.name + "（" + it.period + "）");
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        name.setTextColor(0xFF333333);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nlp.setMarginStart(dp(8));
        row.addView(name, nlp);

        TextView val = new TextView(this);
        val.setText("¥" + Cashback.format(it.cap));
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        val.setTextColor(0xFF333333);
        val.setTypeface(null, Typeface.BOLD);
        row.addView(val);

        TextView pct = new TextView(this);
        double share = total > 0 ? it.cap / total * 100 : 0;
        pct.setText(String.format(java.util.Locale.US, "  %.0f%%", share));
        pct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pct.setTextColor(0xFF999999);
        row.addView(pct);
        return row;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
