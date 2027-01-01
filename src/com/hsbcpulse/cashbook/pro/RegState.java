package com.hsbcpulse.cashbook.pro;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * 报名登记状态（纯 JVM）。
 *
 * - regDates：活动/计划 id → 登记日期（yyyy-MM-dd，原始登记日，生效日由引擎按 optInRule 推算）；
 * - legacyOptIn：2026 及以前「赏世界年度报名」布尔开关的兼容位；
 * - guruOverride：Travel Guru 等级覆盖：AUTO（自动推演）/ GO / GING / GURU。
 */
public class RegState {

    public static final String GURU_AUTO = "AUTO";

    public final Map<String, String> regDates = new HashMap<>();
    public boolean legacyOptIn = false;
    public String guruOverride = GURU_AUTO;

    public RegState() {}

    public static RegState legacy(boolean shopWorldOptIn) {
        RegState s = new RegState();
        s.legacyOptIn = shopWorldOptIn;
        return s;
    }

    public String regDate(String id) {
        String d = regDates.get(id);
        return d == null ? "" : d;
    }

    public RegState with(String id, String date) {
        if (date != null && !date.isEmpty()) regDates.put(id, date);
        return this;
    }

    public RegState guruOverride(String v) {
        guruOverride = (v == null || v.isEmpty()) ? GURU_AUTO : v;
        return this;
    }

    /** 缓存键用指纹：登记状态一变，缓存 key 就变，无需手动失效。 */
    public String fingerprint() {
        StringBuilder sb = new StringBuilder();
        sb.append('L').append(legacyOptIn ? '1' : '0');
        sb.append('|').append(guruOverride == null ? GURU_AUTO : guruOverride);
        TreeMap<String, String> sorted = new TreeMap<>(regDates);
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            sb.append('|').append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }
}
