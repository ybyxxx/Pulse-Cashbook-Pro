# 返现规则格式（服务端下发契约 v2）

> 客户端版本：Pulse 账本 Pro 2.3.0+ · `schemaVersion = 2`
> 规则地址：`https://raw.githubusercontent.com/ybyxxx/Pulse-Cashbook-Pro/main/rules.json`
> 客户端行为：启动时读本地缓存 → 无缓存用内置规则 → 后台拉取并校验，通过才替换

> ⚠️ v2 相比 v1 新增了地区/渠道/门槛口径/登记规则/Guru 会员计划。
> 旧版 2.2.1 会因 `schemaVersion` 不符拒绝 v2 并回退内置规则（2027 年起只算基础 0.4%），需随版本升级。

## 一、顶层结构

```json
{
  "schemaVersion": 2,
  "version": "2027.1.1",
  "updatedAt": "2027-01-01",
  "baseRate": 0.004,
  "diningThreshold": 1200,
  "activities": [ /* 返现活动，含 2026 历史与 2027 现行 */ ],
  "programs": [ /* 会员计划（Travel Guru） */ ]
}
```

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `schemaVersion` | int | 是 | 固定 `2`。不符则整份拒绝 |
| `version` | string | 是 | 规则版本号（如 `2027.1.1`），用于展示与判断更新 |
| `updatedAt` | string | 否 | 发布日期 `yyyy-MM-dd` |
| `baseRate` | number | 是 | 基础返现率（0.004 = 0.4%），0 ~ 0.1 |
| `diningThreshold` | number | 否 | 餐饮门槛文案值，默认 1200（实际门槛以活动 `minMonthlySpend` 为准） |
| `activities` | array | 是 | 至少 1 条 |
| `programs` | array | 否 | 目前只支持 `type: "GURU"` |

## 二、活动（activities[]）

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| `id` | string | 是 | — | 唯一；额度按 id 累计，改名等于新活动 |
| `name` | string | 否 | 同 id | 展示名 |
| `type` | enum | 是 | — | `PAY_BONUS` / `SHOP_WORLD` / `DINING`（决定分项归格） |
| `rate` | number | 是 | 0 | 加成费率，0 ~ 0.5 |
| `startsOn` / `endsOn` | date | 否 | 空=不限 | 生效区间，含首尾 |
| `capScope` | enum | 否 | `NONE` | `NONE` / `YEAR` / `MONTH` |
| `capAmount` | number | 否 | 0 | 额度上限；`SPEND` 单位签账额，`REBATE` 单位返现额 |
| `capLimitType` | enum | 否 | `SPEND` | `SPEND` 限可享加成的签账额 / `REBATE` 限返现额 |
| `minMonthlySpend` | number | 否 | 0 | 月度门槛；0 不要求 |
| `thresholdBasis` | enum | 否 | `ALL` | 门槛累计口径：`ALL` 全部签账 / `ELIGIBLE` 本活动合资格签账 / `REGION` 指定地区签账 |
| `thresholdRegions` | string[] | 否 | 空 | `thresholdBasis=REGION` 时统计的地区 |
| `thresholdTiming` | enum | 否 | `MONTH_TOTAL` | `MONTH_TOTAL` 当月达标则当月合资格单都享；`AFTER` 达标「之后」的订单才享（推过门槛那笔本身不享） |
| `diningOnly` | bool | 否 | false | 仅餐饮标记订单 |
| `regions` | string[] | 否 | 空=不限 | 适用交易地区：`CN`/`MO`/`HK`/`OS` |
| `offlineOnly` | bool | 否 | false | 仅到店交易（线上订单不享） |
| `payMethods` | string[] | 否 | 空=不限 | 适用支付方式·白名单（`applepay`/`unionqr`/`alipaywechat`/`jumpunion`/`onlinecard`） |
| `confirmMethods` | string[] | 否 | 空 | 需「自行确认」后适用 |
| `excludeMethods` | string[] | 否 | 空 | 排除；若同时在 `confirmMethods` 则以确认为准 |
| `requiresOptIn` | bool | 否 | false | 需登记 |
| `optInRule` | enum | 否 | `LEGACY` | `LEGACY` 年度布尔（2026 赏世界）；`REGISTER_DAY` 登记当日生效；`PLUS_3_WORKDAYS` 登记后 3 个工作日生效（跳过周末） |
| `enabled` | bool | 否 | true | 关掉整条失效 |

### 资格判断（逐单）

1. `enabled` 且订单日期在 `startsOn ~ endsOn`；
2. 地区在 `regions`（空不限）；`offlineOnly` 时非线上；
3. `diningOnly` 时需餐饮标记；
4. 支付方式通过（白名单/确认/排除）；
5. 登记生效：`requiresOptIn=false` 跳过；`LEGACY` 看年度开关；否则要求「登记日期」非空且订单日期 ≥ 生效日（登记当日 或 登记后第 3 个工作日）；
6. 月度门槛：按 `thresholdBasis` 累计当月签账（`AFTER` 按订单先后累计）；不足则本单不享。

### 额度

- `SPEND`：返现 = min(本单净额, 额度剩余) × 费率（`YEAR` 按年累计，`MONTH` 按月累计）
- `REBATE`：返现 = min(净额 × 费率, 额度剩余)
- 按「卡片 + 活动 id」各自累计（保留按卡独立，不做跨卡合并）

## 三、会员计划（programs[]，Travel Guru）

```json
{
  "id": "travel_guru_2027", "type": "GURU", "name": "Travel Guru",
  "regStartsOn": "2027-01-05", "regEndsOn": "2027-02-12",
  "membershipMonths": 12,
  "regions": ["OS", "MO"], "offlineOnly": true,
  "excludePayMethods": ["alipaywechat"],
  "bookingMinAmount": 800,
  "unlock": { "consecutiveMonths": 3, "minSpend": 8000 },
  "tiers": [
    { "id": "GO",   "name": "GO 级旅人",   "rate": 0.03, "capAmount": 500,  "minSpend": 0,     "minBookings": 0 },
    { "id": "GING", "name": "GING 级旅人", "rate": 0.04, "capAmount": 1200, "minSpend": 30000, "minBookings": 3 },
    { "id": "GURU", "name": "GURU 级旅人", "rate": 0.06, "capAmount": 2200, "minSpend": 70000, "minBookings": 6 }
  ]
}
```

| 字段 | 说明 |
|---|---|
| `regStartsOn/regEndsOn` | 登记期（Reward+ 官方窗口；App 允许逾期手动补登记） |
| `membershipMonths` | 会籍年度月数（自登记日起算 12 个月） |
| `regions` | 合资格地区：`OS` 海外 + `MO` 澳门（到店、外币）；`CN` 内地与 `HK` 香港不计 |
| `offlineOnly` | 只计到店；线上（网购）不计 |
| `excludePayMethods` | 电子钱包（支付宝/微信）不计 |
| `bookingMinAmount` | 「合资格机票/邮轮/酒店预订」单笔最低净签账 |
| `unlock` | GO 级 3% 解锁：连续 N 个历月累计合资格签账 ≥ 该值，达标次月 1 日起解锁 |
| `tiers[]` | 从低到高；`minSpend` 累计合资格签账、`minBookings` 预订单数、`rate` 额外回赠率、`capAmount` 该等级每会籍年度上限 |

计算规则（`GuruEngine`）：
- 月末检查升级：累计签账 ≥ 下一级 `minSpend` 且预订次数 ≥ `minBookings` → 下月 1 日生效；每月最多升一级（不可跳级）；升级后累计清零；
- 各级别额度独立，按会籍年度封顶；
- 手动覆盖（`guru_override` = `GO`/`GING`/`GURU`）：按该等级费率与上限直接计算全部合资格单，不做升级推演；`AUTO` 走自动推演。

## 四、当前规则文件（2027.1.1）包含的活动

| id | 类型 | 费率 | 有效期 | 额度 | 门槛 / 资格 | 登记 |
|---|---|---|---|---|---|---|
| `pay_bonus`（2026 历史） | PAY_BONUS | 2% | ~2026-12-31 | 年 80,000 签账 | ApplePay/云闪付QR(+2%)/跳转云闪付(确认) | 否 |
| `shop_world`（2026 历史） | SHOP_WORLD | 2% | ~2026-12-31 | 年 100,000 签账 | 支付宝/微信需确认 | 年度开关 |
| `dining`（2026 历史） | DINING | 3% | ~2026-12-31 | 月 $80 | 当月总签账满 1,200，餐饮 | 否 |
| `pulse_special_2027` | PAY_BONUS | 2.6% | 2027 全年 | 月 $100（年 $1,200） | 内地/澳门，二維碼/手机闪付；当月合资格签账满 3,000 **后**的订单才享 | 登记当日 |
| `redhot_dining_mainland_2027` | DINING | 3% | 2027-01-01 ~ 06-30 | 月 $80（半年 $480） | 内地餐饮（RMB）；当月内地合资格签账满 1,200 后当月餐饮享；支付宝/微信不计 | 登记当日 |
| `shop_world_2027` | SHOP_WORLD | 2% | 2027 全年 | 年 100,000 签账（$2,000） | 海外/内地/澳门外币签账（线上可计）；支付宝/微信需确认；港币结算不计 | 登记后 3 个工作日生效 |
| `travel_guru_2027`（programs） | GURU | 3/4/6% | 登记 2027-01-05 ~ 02-12，会籍 12 个月 | $500 / $1,200 / $2,200 | 海外+澳门到店外币，线上/内地/香港/电子钱包不计；升级 30,000+3次 / 70,000+6次（单笔≥800） | 登记期内 |

## 五、修改与校验

- 客户端校验：`schemaVersion=2`、活动非空、id 不重复、费率 0~0.5、地区取值合法（CN/MO/HK/OS）、门槛口径/时机/报名规则在白名单、日期合法且起止顺序正确；programs 需有登记起止、≥1 个等级且费率/额度合法。不合法整份丢弃，沿用旧规则。
- 改规则流程：编辑 `rules.json` → 提升 `version` → 运行 `RulesFileTest`（校验与内置一致）→ 推送。客户端启动（距上次同步 >12h）或「设置 → 返现规则 → 检查更新」生效。
- 内置 `BuiltinRules.java` 与 `rules.json` 同源生成（仅 version 前缀 `builtin-`），断网/首次启动兜底。
