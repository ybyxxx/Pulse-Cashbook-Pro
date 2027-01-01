package com.hsbcpulse.cashbook.pro;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.DatePicker;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * 活动与登记（2027）：各返现活动的登记开关与登记日期、Travel Guru 登记与等级（自动推演 / 手动覆盖）。
 * 界面全部程序化构建（避免新增 XML 布局膨胀问题）。
 */
public class RewardsActivity extends Activity {

    private CashbookDb db;
    private LinearLayout content;
    private int year;
    private boolean rebuilding = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = new CashbookDb(this);
        year = Calendar.getInstance().get(Calendar.YEAR);
        Themer.applyStatusBar(this);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(getResources().getColor(R.color.bg, getTheme()));
        sv.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        content.setPadding(pad, pad, pad, pad);
        sv.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    // ---------- 构建界面 ----------

    private void rebuild() {
        if (content == null) return;
        rebuilding = true;
        content.removeAllViews();
        RuleSet rs = Cashback.rules();

        content.addView(buildTitle("活动与登记 · " + year));
        content.addView(buildHint("登记后才能享受对应活动，登记日之前的签账不计。"
                + "返现计算按卡片独立进行，登记状态为应用内共享。"));

        boolean any = false;
        for (final RewardActivity a : rs.activitiesInYear(year)) {
            if (!a.requiresOptIn) continue;
            any = true;
            if (RewardActivity.OPTIN_LEGACY.equals(a.optInRule)) {
                content.addView(buildLegacyCard(a));
            } else {
                content.addView(buildActivityCard(a));
            }
        }
        if (!any) content.addView(buildHint("本年度（" + year + "）没有需要登记的活动。"));

        GuruProgram gp = rs.guru();
        if (gp != null && year >= yearOf(gp.regStartsOn)) {
            content.addView(buildGuruCard(gp, rs));
        }
        rebuilding = false;
    }

    private TextView buildTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        tv.setTextColor(0xFF1A1A1A);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, dp(4), 0, dp(8));
        return tv;
    }

    private TextView buildHint(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(0xFF888888);
        tv.setLineSpacing(dp(2), 1f);
        tv.setPadding(0, dp(2), 0, dp(6));
        return tv;
    }

    private LinearLayout buildCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        int pad = dp(14);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView buildName(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(0xFF1A1A1A);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    private TextView buildDesc(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(0xFF888888);
        tv.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    // ---------- 旧版（2026 赏世界布尔开关） ----------

    private View buildLegacyCard(final RewardActivity a) {
        LinearLayout card = buildCard();
        card.addView(buildName(a.name + "  " + a.describe()));
        card.addView(buildDesc("有效期 " + a.startsOn + " ~ " + a.endsOn + "（2026 年度旧规则，按年度开关报名）"));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);

        final TextView state = new TextView(this);
        state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        state.setTextColor(0xFF333333);
        boolean on = Prefs.isShopWorld(this, year);
        state.setText(on ? year + " 年度已报名" : year + " 年度未报名");
        row.addView(state, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (rebuilding) return;
                Prefs.setShopWorld(RewardsActivity.this, year, isChecked);
                rebuild();
            }
        });
        row.addView(sw);
        card.addView(row);
        return card;
    }

    // ---------- 2027 活动登记（登记日期 + 生效日） ----------

    private View buildActivityCard(final RewardActivity a) {
        LinearLayout card = buildCard();
        card.addView(buildName(a.name + "  " + a.describe()));
        card.addView(buildDesc(buildActivityDesc(a)));

        final String reg = Prefs.getRegDate(this, a.id);
        final boolean on = !reg.isEmpty();

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);

        TextView state = new TextView(this);
        state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        state.setTextColor(on ? 0xFF16A34A : 0xFF888888);
        state.setText(on ? "已登记" : "未登记");
        row.addView(state, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (rebuilding) return;
                if (isChecked) Prefs.setRegDate(RewardsActivity.this, a.id, today());
                else Prefs.clearRegDate(RewardsActivity.this, a.id);
                rebuild();
            }
        });
        row.addView(sw);
        card.addView(row);

        if (on) {
            final String eff = RuleEngine.effectiveDate(reg, a.optInRule);
            TextView tvReg = new TextView(this);
            tvReg.setText("登记日期：" + reg + "（点击修改）　生效：" + eff);
            tvReg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvReg.setTextColor(0xFF0891B2);
            tvReg.setPadding(0, dp(8), 0, dp(2));
            tvReg.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickDate(reg, new DatePicked() {
                        @Override
                        public void onPicked(String date) {
                            Prefs.setRegDate(RewardsActivity.this, a.id, date);
                            rebuild();
                        }
                    });
                }
            });
            card.addView(tvReg);
            if (RewardActivity.OPTIN_PLUS_3_WORKDAYS.equals(a.optInRule)) {
                card.addView(buildDesc("规则：成功登记后 3 个工作日开始获享额外奖赏（跳过周末，不扣公众假期）。"));
            } else {
                card.addView(buildDesc("规则：登记当日之前的交易不计，登记一次有效。"));
            }
        } else {
            card.addView(buildDesc("打开开关即按今天（" + today() + "）登记；也可登记后再点日期改成实际登记日。"));
        }
        return card;
    }

    private String buildActivityDesc(RewardActivity a) {
        StringBuilder sb = new StringBuilder();
        sb.append("有效期 ").append(a.startsOn).append(" ~ ").append(a.endsOn);
        if (!a.regions.isEmpty()) {
            sb.append(" · 适用地区：");
            for (int i = 0; i < a.regions.size(); i++) {
                if (i > 0) sb.append("/");
                sb.append(Order.regionLabel(a.regions.get(i)));
            }
        }
        if (a.offlineOnly) sb.append(" · 仅到店");
        if (a.offlineOnly && a.id.startsWith("shop_world")) sb.append(" · 外币签账");
        if (a.minMonthlySpend > 0) {
            sb.append(" · 月度门槛 ").append(Cashback.n0(a.minMonthlySpend));
            if (RewardActivity.TIMING_AFTER.equals(a.thresholdTiming)) sb.append("（达标后的签账才享）");
            if (RewardActivity.BASIS_REGION.equals(a.thresholdBasis) && !a.thresholdRegions.isEmpty()) {
                sb.append("（按").append(Order.regionLabel(a.thresholdRegions.get(0))).append("签账计）");
            }
        }
        return sb.toString();
    }

    // ---------- Travel Guru ----------

    private View buildGuruCard(final GuruProgram gp, final RuleSet rs) {
        LinearLayout card = buildCard();
        card.addView(buildName("Travel Guru 会员计划"));
        card.addView(buildDesc("登记期 " + gp.regStartsOn + " ~ " + gp.regEndsOn
                + "（Reward+ 登记；逾期只能按实际登记日手动补记）"));
        card.addView(buildDesc("合资格签账：海外及澳门「到店」外币签账；内地、香港、网上交易、支付宝/微信不计。"));

        final String reg = Prefs.getRegDate(this, gp.id);
        final boolean on = !reg.isEmpty();

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        TextView state = new TextView(this);
        state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        state.setTextColor(on ? 0xFF16A34A : 0xFF888888);
        state.setText(on ? "已登记" : "未登记");
        row.addView(state, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (rebuilding) return;
                if (isChecked) Prefs.setRegDate(RewardsActivity.this, gp.id, today());
                else Prefs.clearRegDate(RewardsActivity.this, gp.id);
                rebuild();
            }
        });
        row.addView(sw);
        card.addView(row);

        if (on) {
            TextView tvReg = new TextView(this);
            tvReg.setText("登记日期：" + reg + "（点击修改）　会籍年度起算：" + reg);
            tvReg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvReg.setTextColor(0xFF0891B2);
            tvReg.setPadding(0, dp(8), 0, dp(2));
            tvReg.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickDate(reg, new DatePicked() {
                        @Override
                        public void onPicked(String date) {
                            Prefs.setRegDate(RewardsActivity.this, gp.id, date);
                            rebuild();
                        }
                    });
                }
            });
            card.addView(tvReg);
        }

        // 等级：自动推演 / 手动覆盖
        LinearLayout lvlRow = new LinearLayout(this);
        lvlRow.setOrientation(LinearLayout.HORIZONTAL);
        lvlRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(10);
        lvlRow.setLayoutParams(llp);
        TextView lvlLabel = new TextView(this);
        lvlLabel.setText("当前等级");
        lvlLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        lvlLabel.setTextColor(0xFF333333);
        lvlRow.addView(lvlLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        final String[] ids = new String[gp.tiers.size() + 1];
        final String[] names = new String[gp.tiers.size() + 1];
        ids[0] = RegState.GURU_AUTO;
        names[0] = "自动推演";
        for (int i = 0; i < gp.tiers.size(); i++) {
            ids[i + 1] = gp.tiers.get(i).id;
            names[i + 1] = gp.tiers.get(i).name;
        }
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, names);
        sp.setAdapter(ad);
        String cur = Prefs.getGuruOverride(this);
        int sel = 0;
        for (int i = 0; i < ids.length; i++) if (ids[i].equals(cur)) sel = i;
        sp.setSelection(sel);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (rebuilding) return;
                String want = ids[pos];
                if (!want.equals(Prefs.getGuruOverride(RewardsActivity.this))) {
                    Prefs.setGuruOverride(RewardsActivity.this, want);
                    rebuild();
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(150), ViewGroup.LayoutParams.WRAP_CONTENT);
        lvlRow.addView(sp, slp);
        card.addView(lvlRow);

        // 当前结果
        TextView tvRes = new TextView(this);
        tvRes.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvRes.setTextColor(0xFF1A1A1A);
        tvRes.setLineSpacing(dp(3), 1f);
        tvRes.setPadding(0, dp(8), 0, 0);
        if (!on) {
            tvRes.setText("未登记：登记后按规则自动推演等级与外币签账进度。");
        } else {
            RegState regs = Prefs.regState(this, rs, year);
            regs.legacyOptIn = Prefs.isShopWorld(this, year);
            long cardId = Prefs.getCurrentCardId(this);
            List<Order> yearOrders = db.getOrdersByYearLight(year, cardId);
            GuruEngine.Result gr = RuleEngine.evaluateGuru(yearOrders, rs, regs);
            StringBuilder sb = new StringBuilder();
            if (gr != null) {
                sb.append(GuruEngine.summary(gp, gr));
                if (gr.manual) sb.append("\n（手动指定等级，不做自动升级推演）");
                if (!gr.manual && "GO".equals(gr.tierId)) {
                    sb.append("\n").append(gr.goUnlockDate.isEmpty()
                            ? "GO 级 3% 未解锁：需连续 " + gp.unlockConsecutiveMonths + " 个历月累计 ≥ " + Cashback.n0(gp.unlockMinSpend)
                            : "GO 级 3% 解锁生效日：" + gr.goUnlockDate);
                }
                if (!gr.steps.isEmpty()) {
                    sb.append("\n升级记录：");
                    for (GuruEngine.TierStep st : gr.steps) {
                        sb.append(st.date).append(" → ").append(st.tierName).append("  ");
                    }
                }
            }
            tvRes.setText(sb.toString());
        }
        card.addView(tvRes);

        // 等级要求说明
        StringBuilder tiersDesc = new StringBuilder("等级要求：");
        for (GuruTier t : gp.tiers) {
            tiersDesc.append("\n· ").append(t.name).append("：额外 ").append(RuleEngine.pct(t.rate))
                    .append("%（上限 $").append(Cashback.n0(t.capAmount)).append("）");
            if (t.minSpend > 0) tiersDesc.append("；累计签账 ").append(Cashback.n0(t.minSpend))
                    .append(" + 预订 ").append(t.minBookings).append(" 次（单笔≥")
                    .append(Cashback.n0(gp.bookingMinAmount)).append("）");
        }
        tiersDesc.append("\nGO 3% 解锁：连续 ").append(gp.unlockConsecutiveMonths).append(" 个历月累计 ≥ ")
                .append(Cashback.n0(gp.unlockMinSpend));
        tiersDesc.append("\n达标后下月 1 日起升级（每月最多升一级，升级后累计清零）；当前仅统计 ")
                .append(year).append(" 年账单。");
        card.addView(buildDesc(tiersDesc.toString()));
        return card;
    }

    // ---------- 工具 ----------

    private interface DatePicked {
        void onPicked(String date);
    }

    private void pickDate(String initial, final DatePicked cb) {
        Calendar cal = Calendar.getInstance();
        if (initial != null && initial.length() >= 10) {
            try {
                String[] p = initial.split("-");
                cal.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]));
            } catch (Exception ignored) {}
        }
        new DatePickerDialog(this, new DatePickerDialog.OnDateSetListener() {
            @Override
            public void onDateSet(DatePicker view, int y, int m, int d) {
                cb.onPicked(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d));
            }
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private String today() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private int yearOf(String date) {
        try { return Integer.parseInt(date.substring(0, 4)); } catch (Exception e) { return 0; }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
