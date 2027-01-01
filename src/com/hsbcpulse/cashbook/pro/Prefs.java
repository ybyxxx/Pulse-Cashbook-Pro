package com.hsbcpulse.cashbook.pro;

import android.content.Context;
import android.content.SharedPreferences;

/** 全局设置：赏世界活动按年度报名。 */
public final class Prefs {

    private static final String NAME = "cashbook_settings";

    private Prefs() {}

    private static SharedPreferences sp(Context ctx) {
        return ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    /** 该年度是否已报名赏世界活动。 */
    public static boolean isShopWorld(Context ctx, int year) {
        return sp(ctx).getBoolean("shopworld_" + year, false);
    }

    public static void setShopWorld(Context ctx, int year, boolean enabled) {
        sp(ctx).edit().putBoolean("shopworld_" + year, enabled).apply();
    }

    /** 主题颜色索引（Themer.COLORS）。 */
    public static int getThemeIndex(Context ctx) {
        return sp(ctx).getInt("theme_index", 0);
    }

    public static void setThemeIndex(Context ctx, int index) {
        sp(ctx).edit().putInt("theme_index", index).apply();
    }

    /** 当前选中的卡片 id（多卡支持）。 */
    public static long getCurrentCardId(Context ctx) {
        return sp(ctx).getLong("current_card_id", 1);
    }

    public static void setCurrentCardId(Context ctx, long id) {
        sp(ctx).edit().putLong("current_card_id", id).apply();
    }

    /** 下卡日期 yyyy-MM-dd（旧版全局设置，仅供 v4 迁移时读取）。 */
    public static String getCardIssueDate(Context ctx) {
        return sp(ctx).getString("card_issue_date", "");
    }

    public static void setCardIssueDate(Context ctx, String date) {
        sp(ctx).edit().putString("card_issue_date", date == null ? "" : date).apply();
    }

    /** 迎新活动模式开关。 */
    public static boolean isWelcomeEnabled(Context ctx) {
        return sp(ctx).getBoolean("welcome_enabled", false);
    }

    public static void setWelcomeEnabled(Context ctx, boolean enabled) {
        sp(ctx).edit().putBoolean("welcome_enabled", enabled).apply();
    }

    // ---------- 活动登记（2027 起） ----------

    /** 活动登记日期 yyyy-MM-dd（原始登记日；生效日由规则 optInRule 推算）。 */
    public static String getRegDate(Context ctx, String activityId) {
        String v = sp(ctx).getString("reg_" + activityId, "");
        return v == null ? "" : v;
    }

    public static void setRegDate(Context ctx, String activityId, String date) {
        sp(ctx).edit().putString("reg_" + activityId, date == null ? "" : date).apply();
    }

    public static void clearRegDate(Context ctx, String activityId) {
        sp(ctx).edit().remove("reg_" + activityId).apply();
    }

    /** 年度额度月进度口径：false = 固定月均+时间进度（B）；true = 剩余月份动态摊（C）。 */
    public static boolean isAnnualDynamicPace(Context ctx) {
        return sp(ctx).getBoolean("annual_dynamic_pace", false);
    }

    public static void setAnnualDynamicPace(Context ctx, boolean v) {
        sp(ctx).edit().putBoolean("annual_dynamic_pace", v).apply();
    }

        /** Travel Guru 等级覆盖：AUTO（自动推演）/ GO / GING / GURU。 */
    public static String getGuruOverride(Context ctx) {
        String v = sp(ctx).getString("guru_override", RegState.GURU_AUTO);
        return (v == null || v.isEmpty()) ? RegState.GURU_AUTO : v;
    }

    public static void setGuruOverride(Context ctx, String v) {
        sp(ctx).edit().putString("guru_override", v == null ? RegState.GURU_AUTO : v).apply();
    }

    /** 按当前规则集与年份构建报名状态（登记日期 + 旧版赏世界开关 + Guru 覆盖）。 */
    public static RegState regState(Context ctx, RuleSet rs, int year) {
        RegState st = new RegState();
        st.legacyOptIn = isShopWorld(ctx, year);
        if (rs != null) {
            for (RewardActivity a : rs.activities) {
                if (!a.requiresOptIn) continue;
                if (RewardActivity.OPTIN_LEGACY.equals(a.optInRule)) continue;
                String d = getRegDate(ctx, a.id);
                if (!d.isEmpty()) st.regDates.put(a.id, d);
            }
            GuruProgram gp = rs.guru();
            if (gp != null) {
                String d = getRegDate(ctx, gp.id);
                if (!d.isEmpty()) st.regDates.put(gp.id, d);
            }
        }
        st.guruOverride = getGuruOverride(ctx);
        return st;
    }

    /** 自定义快捷按钮（JSON 数组字符串）。 */
    public static String getQuickButtons(Context ctx) {
        return sp(ctx).getString("quick_buttons", "[]");
    }

    public static void setQuickButtons(Context ctx, String json) {
        sp(ctx).edit().putString("quick_buttons", json == null ? "[]" : json).apply();
    }
}
