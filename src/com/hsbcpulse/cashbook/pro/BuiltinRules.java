package com.hsbcpulse.cashbook.pro;

/**
 * 内置默认规则集（与仓库 rules.json 同源，仅 version 前缀 builtin-）。
 *
 * 含两类活动：
 * - 2026 三项（已到期，保留用于历史账单按旧规则回算）；
 * - 2027 三项 + Travel Guru 会员计划（现行）。
 *
 * 2027 新规：
 * - pulse_special_2027：每月内地/澳门二维码/手机闪付合资格签账满 3,000 后，其后订单额外 2.6%，月上限 $100；
 * - redhot_dining_mainland_2027：1H，当月内地合资格签账满 1,200 后，内地餐饮额外 3%，月上限 $80；
 * - shop_world_2027：海外/内地/澳门外币签账额外 2%，年上限首 100,000 签账（$2,000），登记后 3 个工作日生效；
 * - travel_guru_2027：登记 2027-01-05 ~ 02-12；GO/GING/GURU 额外 3%/4%/6%，上限 $500/$1,200/$2,200；
 *   仅海外+澳门到店外币（内地不计、网上不计）；升级需累计 30,000/70,000 且预订 3/6 次（单笔净额 ≥ 800），
 *   达标后下月 1 日生效、不可跳级、升级清零；GO 3% 需连续 3 个历月累计 ≥ 8,000 解锁。
 */
public final class BuiltinRules {

    public static final String VERSION = "builtin-2027.1.1";

    private BuiltinRules() {}

    public static final String JSON =
            "{\n" +
            "  \"schemaVersion\": 2,\n" +
            "  \"version\": \"builtin-2027.1.1\",\n" +
            "  \"updatedAt\": \"2027-01-01\",\n" +
            "  \"baseRate\": 0.004,\n" +
            "  \"diningThreshold\": 1200,\n" +
            "  \"activities\": [\n" +
            "    {\n" +
            "      \"id\": \"pay_bonus\",\n" +
            "      \"name\": \"支付加成 2%\",\n" +
            "      \"type\": \"PAY_BONUS\",\n" +
            "      \"rate\": 0.02,\n" +
            "      \"startsOn\": \"2000-01-01\",\n" +
            "      \"endsOn\": \"2026-12-31\",\n" +
            "      \"capScope\": \"YEAR\",\n" +
            "      \"capAmount\": 80000,\n" +
            "      \"capLimitType\": \"SPEND\",\n" +
            "      \"payMethods\": [\n" +
            "        \"applepay\",\n" +
            "        \"unionqr\",\n" +
            "        \"jumpunion\"\n" +
            "      ],\n" +
            "      \"confirmMethods\": [\n" +
            "        \"jumpunion\"\n" +
            "      ],\n" +
            "      \"requiresOptIn\": false,\n" +
            "      \"enabled\": true\n" +
            "    },\n" +
            "    {\n" +
            "      \"id\": \"shop_world\",\n" +
            "      \"name\": \"赏世界 2%\",\n" +
            "      \"type\": \"SHOP_WORLD\",\n" +
            "      \"rate\": 0.02,\n" +
            "      \"startsOn\": \"2000-01-01\",\n" +
            "      \"endsOn\": \"2026-12-31\",\n" +
            "      \"capScope\": \"YEAR\",\n" +
            "      \"capAmount\": 100000,\n" +
            "      \"capLimitType\": \"SPEND\",\n" +
            "      \"payMethods\": [],\n" +
            "      \"excludeMethods\": [\n" +
            "        \"alipaywechat\"\n" +
            "      ],\n" +
            "      \"confirmMethods\": [\n" +
            "        \"alipaywechat\"\n" +
            "      ],\n" +
            "      \"requiresOptIn\": true,\n" +
            "      \"optInRule\": \"LEGACY\",\n" +
            "      \"enabled\": true\n" +
            "    },\n" +
            "    {\n" +
            "      \"id\": \"dining\",\n" +
            "      \"name\": \"餐饮加码 3%\",\n" +
            "      \"type\": \"DINING\",\n" +
            "      \"rate\": 0.03,\n" +
            "      \"startsOn\": \"2000-01-01\",\n" +
            "      \"endsOn\": \"2026-12-31\",\n" +
            "      \"capScope\": \"MONTH\",\n" +
            "      \"capAmount\": 80,\n" +
            "      \"capLimitType\": \"REBATE\",\n" +
            "      \"minMonthlySpend\": 1200,\n" +
            "      \"diningOnly\": true,\n" +
            "      \"payMethods\": [],\n" +
            "      \"requiresOptIn\": false,\n" +
            "      \"enabled\": true\n" +
            "    },\n" +
            "    {\n" +
            "      \"id\": \"pulse_special_2027\",\n" +
            "      \"name\": \"Pulse 特别奖赏 2.6%\",\n" +
            "      \"type\": \"PAY_BONUS\",\n" +
            "      \"rate\": 0.026,\n" +
            "      \"startsOn\": \"2027-01-01\",\n" +
            "      \"endsOn\": \"2027-12-31\",\n" +
            "      \"capScope\": \"MONTH\",\n" +
            "      \"capAmount\": 100,\n" +
            "      \"capLimitType\": \"REBATE\",\n" +
            "      \"minMonthlySpend\": 3000,\n" +
            "      \"thresholdBasis\": \"ELIGIBLE\",\n" +
            "      \"thresholdTiming\": \"AFTER\",\n" +
            "      \"regions\": [\n" +
            "        \"CN\",\n" +
            "        \"MO\"\n" +
            "      ],\n" +
            "      \"payMethods\": [\n" +
            "        \"applepay\",\n" +
            "        \"unionqr\",\n" +
            "        \"jumpunion\"\n" +
            "      ],\n" +
            "      \"confirmMethods\": [\n" +
            "        \"jumpunion\"\n" +
            "      ],\n" +
            "      \"requiresOptIn\": true,\n" +
            "      \"optInRule\": \"REGISTER_DAY\",\n" +
            "      \"enabled\": true\n" +
            "    },\n" +
            "    {\n" +
            "      \"id\": \"redhot_dining_mainland_2027\",\n" +
            "      \"name\": \"最红签账奖赏 · 内地餐饮 3%\",\n" +
            "      \"type\": \"DINING\",\n" +
            "      \"rate\": 0.03,\n" +
            "      \"startsOn\": \"2027-01-01\",\n" +
            "      \"endsOn\": \"2027-06-30\",\n" +
            "      \"capScope\": \"MONTH\",\n" +
            "      \"capAmount\": 80,\n" +
            "      \"capLimitType\": \"REBATE\",\n" +
            "      \"minMonthlySpend\": 1200,\n" +
            "      \"thresholdBasis\": \"REGION\",\n" +
            "      \"thresholdRegions\": [\n" +
            "        \"CN\"\n" +
            "      ],\n" +
            "      \"thresholdTiming\": \"MONTH_TOTAL\",\n" +
            "      \"diningOnly\": true,\n" +
            "      \"regions\": [\n" +
            "        \"CN\"\n" +
            "      ],\n" +
            "      \"payMethods\": [],\n" +
            "      \"excludeMethods\": [\n" +
            "        \"alipaywechat\"\n" +
            "      ],\n" +
            "      \"requiresOptIn\": true,\n" +
            "      \"optInRule\": \"REGISTER_DAY\",\n" +
            "      \"enabled\": true\n" +
            "    },\n" +
            "    {\n" +
            "      \"id\": \"shop_world_2027\",\n" +
            "      \"name\": \"最红自主奖赏 · 赏世界 2%\",\n" +
            "      \"type\": \"SHOP_WORLD\",\n" +
            "      \"rate\": 0.02,\n" +
            "      \"startsOn\": \"2027-01-01\",\n" +
            "      \"endsOn\": \"2027-12-31\",\n" +
            "      \"capScope\": \"YEAR\",\n" +
            "      \"capAmount\": 100000,\n" +
            "      \"capLimitType\": \"SPEND\",\n" +
            "      \"regions\": [\n" +
            "        \"OS\",\n" +
            "        \"CN\",\n" +
            "        \"MO\"\n" +
            "      ],\n" +
            "      \"payMethods\": [],\n" +
            "      \"excludeMethods\": [\n" +
            "        \"alipaywechat\"\n" +
            "      ],\n" +
            "      \"confirmMethods\": [\n" +
            "        \"alipaywechat\"\n" +
            "      ],\n" +
            "      \"requiresOptIn\": true,\n" +
            "      \"optInRule\": \"PLUS_3_WORKDAYS\",\n" +
            "      \"enabled\": true\n" +
            "    }\n" +
            "  ],\n" +
            "  \"programs\": [\n" +
            "    {\n" +
            "      \"id\": \"travel_guru_2027\",\n" +
            "      \"type\": \"GURU\",\n" +
            "      \"name\": \"Travel Guru\",\n" +
            "      \"regStartsOn\": \"2027-01-05\",\n" +
            "      \"regEndsOn\": \"2027-02-12\",\n" +
            "      \"membershipMonths\": 12,\n" +
            "      \"regions\": [\n" +
            "        \"OS\",\n" +
            "        \"MO\"\n" +
            "      ],\n" +
            "      \"offlineOnly\": true,\n" +
            "      \"excludePayMethods\": [\n" +
            "        \"alipaywechat\"\n" +
            "      ],\n" +
            "      \"bookingMinAmount\": 800,\n" +
            "      \"unlock\": {\n" +
            "        \"consecutiveMonths\": 3,\n" +
            "        \"minSpend\": 8000\n" +
            "      },\n" +
            "      \"tiers\": [\n" +
            "        {\n" +
            "          \"id\": \"GO\",\n" +
            "          \"name\": \"GO 级旅人\",\n" +
            "          \"rate\": 0.03,\n" +
            "          \"capAmount\": 500,\n" +
            "          \"minSpend\": 0,\n" +
            "          \"minBookings\": 0\n" +
            "        },\n" +
            "        {\n" +
            "          \"id\": \"GING\",\n" +
            "          \"name\": \"GING 级旅人\",\n" +
            "          \"rate\": 0.04,\n" +
            "          \"capAmount\": 1200,\n" +
            "          \"minSpend\": 30000,\n" +
            "          \"minBookings\": 3\n" +
            "        },\n" +
            "        {\n" +
            "          \"id\": \"GURU\",\n" +
            "          \"name\": \"GURU 级旅人\",\n" +
            "          \"rate\": 0.06,\n" +
            "          \"capAmount\": 2200,\n" +
            "          \"minSpend\": 70000,\n" +
            "          \"minBookings\": 6\n" +
            "        }\n" +
            "      ]\n" +
            "    }\n" +
            "  ]\n" +
            "}";
}
