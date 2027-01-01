# Pulse 账本 Pro

汇丰 Pulse 信用卡返现记账 Android 应用（Pro 分支）。本地记账，返现规则由服务端下发，当前版本 **2.3.2（2027 规则）**。

- 包名 `com.hsbcpulse.cashbook.pro`，可与主线版本同时安装，数据互不干扰
- 纯 Java + 系统控件，无 Gradle、无 AndroidX、无第三方依赖
- 数据只存本机 SQLite / SharedPreferences，联网仅用于拉取规则 JSON

## 功能

- **2027 返现规则**：Pulse 特别奖赏 2.6%（月满 3,000 后、月上限 $100）、最红自主奖赏·赏世界 2%（登记后 3 个工作日生效）、内地餐饮 3%（1–6 月、内地签账满 1,200、月上限 $80）
- **Travel Guru**：登记 2027-01-05 ~ 02-12；GO/GING/GURU 额外 3%/4%/6%（上限 $500/$1,200/$2,200）；自动推演等级与进度，或手动指定等级覆盖
- **活动与登记**：各活动登记开关、登记日期与生效日；Travel Guru 进度与升级记录
- **最高优惠上限**：按当前规则计算年度额外奖赏上限合计、各项构成环图、最佳回赠场景条形图；含「我的进度」（月门槛、本月上限、赏世界年度额度、Guru 升级与上限）
- **多卡片**：每张卡独立的账单、迎新窗口与年度额度，主页一键切换
- **返现规则可下发**：活动费率、额度、有效期、地区/渠道/门槛口径来自 `rules.json`，新增活动无需更新 App
- **账单导出 / 数据恢复**：CSV（Excel / WPS 可开）与 JSON 备份；按「日期+金额+创建时间」去重合并，或恢复为新卡 / 覆盖当前卡
- **返现明细**：五格构成环图（含 Travel Guru）、每日柱状图
- **迎新追踪**：下卡日起 60 日窗口、8,000 签账门槛、QR 加码
- **卡片信息**：指纹验证 + Android Keystore 加密存储

> 订单新增三个字段以支持 2027 活动：**交易地区**（中国内地 / 澳门 / 香港 / 海外）、**线上·到店**、**旅行预订**（机票/邮轮/酒店，Guru 升级次数用）。数据库 v5。

## 数据恢复

「设置 → 数据恢复」选一份 JSON 备份，先看摘要（版本 / 导出时间 / 来源卡片 / 笔数），再选恢复方式：

| 方式 | 行为 |
|---|---|
| 合并到当前卡片 | 按「日期+金额+创建时间」去重，只补缺失的，可反复导入 |
| 恢复为新卡片 | 新建一张卡（同名自动加序号）并切过去，现有数据不动 |
| 覆盖当前卡片 | 先清空当前卡片账单（含截图）再导入，需二次确认 |

导入按事务写入，格式异常的条目逐条跳过并提示条数。注意：**备份不含截图附件**，恢复后附件需要重新添加。

## 构建

```bash
# 需要 Android SDK platform-35 + build-tools 35.0.0 与 JDK 17（路径见 build.sh 顶部）
bash build.sh
# 产物：PulseCashbookPro.apk
```

## 测试

纯 JVM，不需要设备（共 430 项）：

```bash
javac --release 11 -encoding UTF-8 -d build/test-classes \
  src/com/hsbcpulse/cashbook/pro/{Order,Cashback,Welcome,CsvExport,BuiltinRules,RuleSet,RewardActivity,RuleEngine,MiniJson,GuruProgram,GuruTier,GuruEngine,RegState,RewardMax,RewardProgress,ImportParser}.java \
  test/*.java
java -cp build/test-classes LogicTest        # 56  2026 回归基线
java -cp build/test-classes WelcomeTest      # 24
java -cp build/test-classes ExportTest       # 31
java -cp build/test-classes RuleEngineTest   # 50
java -cp build/test-classes RulesFileTest    # 92  rules.json 与内置一致
java -cp build/test-classes ImportTest       # 38
java -cp build/test-classes Rule2027Test     # 82  2027 新规则 / Guru / 最高优惠
java -cp build/test-classes ProgressTest     # 57  我的进度（门槛/上限/额度/Guru）
```

## 返现规则

规则源：`rules.json`（本仓库根目录），客户端通过 HTTPS 拉取并校验后生效，格式见
[`docs/rules-schema.md`](docs/rules-schema.md)。

- 活动支持 `startsOn` / `endsOn`（可提前下发、到期自动失效）、`regions`、`offlineOnly`、`thresholdBasis`（ALL/ELIGIBLE/REGION）、`thresholdTiming`（MONTH_TOTAL/AFTER）、`optInRule`（LEGACY/REGISTER_DAY/PLUS_3_WORKDAYS）
- `programs` 承载 Travel Guru：登记期、地区/渠道资格、等级要求与上限、GO 解锁条件
- 保留 2026 三项活动用于历史账单按旧规则回算
- 校验不通过或网络失败时，继续使用上次缓存的规则或内置规则（`BuiltinRules`），不影响记账

改规则的流程：编辑 `rules.json` → 提升 `version` → 运行 `RulesFileTest` → 提交推送。客户端启动时（距上次同步超过 12 小时）
自动拉取，也可在「设置 → 返现规则 → 检查更新」手动触发。

## 免责声明

返现金额为估算值，以银行实际入账为准。本工具与汇丰银行无关联。活动条款以汇丰官方公布为准。
