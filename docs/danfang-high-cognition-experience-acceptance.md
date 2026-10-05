# 蛋房高认知内容与程序化体验：验收交接

日期：2026-10-06

分支：`codex/danfang-content-v2`

性质：隔离候选审阅版，不是正式发布版

## 交付结果

- 候选源：`content-source/high-cognition-experience-pilot/`
- 人工审核包：`content-source/high-cognition-experience-pilot/review-packet.md`
- 人工审核登记：`content-source/high-cognition-experience-pilot/review-register.json`
- 隔离 v4 资产：`android-app/app/src/experienceReview/assets/high-cognition-experience.v4.json`
- 审阅 APK：`android-app/app/build/outputs/apk/experienceReview/app-experienceReview.apk`

候选共 20 条：佛学观照 5、认知解粘 5、现象学 4、系统思维 3、程序化非语言体验 3。格式固定为 10 条 `text` 和 10 条 `experience`。全部保持 `editorial_review`，人工决定字段为空。

## 证据阶梯

| 证明层级 | 结果 | 已证明 | 未证明 |
| --- | --- | --- | --- |
| 代码与合同 | 通过 | schema v4、五种受限体验、精确权重键、20–120 秒边界、正式池隔离 | 内容对真实用户有效 |
| Python 全量测试 | 191 passed | 内容源、编译、合同、审核包与发布隔离规则通过 | 人工编辑与来源批准 |
| Android JVM | 五个变体各 145 tests，0 failure | debug、pilotReview、experienceReview、formalDelivery、release 均可运行单元合同；候选专属断言只在 experienceReview 执行 | Compose 在物理设备上的实际表现 |
| Android Lint | 四个被要求的变体均 0 issue | Debug、pilotReview、experienceReview、formalDelivery 静态检查通过 | 商店审核 |
| 静态 APK | 通过 | 包名、标签、版本、签名、资产数量与内容分布符合审阅版要求 | 安装、启动、滑动、触觉与大字体体验 |
| 连接设备 | 部分通过 | `TAS-AN00`，Android 12，API 31 已安装并启动上一构建的审阅 APK，文字内容 `10 / 20` 正常渲染 | 最新呼吸恢复构建未安装；呼吸、滑动、触觉、大字体与 TalkBack 未做真机验收 |
| 云端 | 未执行 | 无 | COS 上传、服务端下发、生产 manifest 更新与手机公网拉取 |
| 正式发布 | 未执行 | 正式 v3 未改变 | 候选晋升、生产激活、商店签名、审核与发布 |

## 自动验证结果

### Python

```text
PYTHONPATH=content-service/src python3 -m pytest -q content-service/tests
191 passed in 16.92s
```

### Android

执行：

```text
:app:testDebugUnitTest
:app:testPilotReviewUnitTest
:app:testExperienceReviewUnitTest
:app:testFormalDeliveryUnitTest
:app:testReleaseUnitTest
:app:lintDebug
:app:lintPilotReview
:app:lintExperienceReview
:app:lintFormalDelivery
:app:assembleExperienceReview
:app:mergeFormalDeliveryAssets
:app:mergeReleaseAssets
```

结果：`BUILD SUCCESSFUL`，191 个 Gradle task 中 42 个执行、149 个复用缓存。

单元测试统计：

```text
testDebugUnitTest            tests=145 failures=0 skipped=1
testPilotReviewUnitTest      tests=145 failures=0 skipped=1
testExperienceReviewUnitTest tests=145 failures=0 skipped=0
testFormalDeliveryUnitTest   tests=145 failures=0 skipped=1
testReleaseUnitTest          tests=145 failures=0 skipped=1
```

四份 Lint XML 均没有 `<issue>`。构建日志仍显示两类非阻断警告：Manifest 中动态接收器权限的 `tools:node="remove"` 没有可移除声明，以及 `ContentValidator.kt` 一处不必要的非空断言；两者未导致 Lint 或构建失败。

## APK 静态验收

```text
package        com.example.calmmoment.experience
application    蛋房 高认知体验审阅
versionCode    4
versionName    0.4.0-high-cognition-review
minSdk         26
targetSdk      36
size           20,107,577 bytes
SHA-256        a0d7beeffe2e62971ccac2d40c71a9bcd45348ffc26205433adefdaebd6b81ef
signature      APK Signature Scheme v2, Android Debug, 1 signer
```

APK 资产检查：

- `high-cognition-experience.v4.json`：恰好 1 份；
- `content-v2-pilot.v3.json`：0 份；
- 候选内容：20 条，`text=10`、`experience=10`；
- formalDelivery 与 release 的合并资产：0 份该 v4 候选。

审阅 APK 仍包含主应用的正式内置 v3 作为主 source set 资源，但启动策略的默认审阅资产固定为 v4 候选；本点已有 JVM 测试，没有用真机启动来冒充验收。

最终分支自审还修正了体验页面的 Compose 语义标签覆盖：页面身份标签与 TalkBack/状态标签现在位于不同节点，相关 Kotlin 与 AndroidTest 源码重新编译通过。该结果仍只是编译证据，不代替真机上的 TalkBack 与交互验收。

## 正式内容完整性

`contracts/bundled/initial-pack.v3.json`：

```text
6750ddfb2df0d68c718b2a17d47ab796bce49b3b4c2135229fddb869671d5cfe
```

该值与实施前基线一致。候选没有进入 `main`、formalDelivery 或 release 资产，也没有上传云端。

## 2026-10-06 呼吸体验恢复补充验证

- 恢复旧版“主句—正圆呼吸引导—阶段文字—说明—安全提示”层次；仍只显示“吸气 / 屏息 / 呼气”，不显示秒数。
- 保留多种呼吸模型、翻页预加载时的圆圈比例、防闪、离页暂停和后台暂停。
- 模拟器 TDD：新断言先稳定失败于 `breathing-main` 缺失；实现后单项通过，随后 `BreathingMomentTest` 7 项全部通过。
- Android 五个变体 JVM 测试均为 145 项、0 failure；Debug、experienceReview、formalDelivery Lint 与两个 APK 构建通过。
- 当前 formalDelivery APK：`d6339ac965ae39497a392ef053fc2f6a573c10edfbc88623ff8a4b07f77d08f0`，16,226,279 bytes，包名 `com.example.calmmoment`，版本 `0.4.0`。
- 当前 experienceReview APK：`a0d7beeffe2e62971ccac2d40c71a9bcd45348ffc26205433adefdaebd6b81ef`，20,107,577 bytes。
- 真机已安装并启动的是本次呼吸恢复之前的 experienceReview 构建；最新两个 APK 均未覆盖安装，因此不能宣称呼吸真机体验已通过。

## 人工审核清单

在任何候选晋升前，仍需逐条完成：

1. 产品负责人判断是否确有普通安慰之外的认知增量；
2. 安全审核人检查随机出现时的羞耻、虚无、解离、精神绕行与现实风险；
3. 来源审核人核对五条佛学原典的版本、行号、上下文与现代解释边界；
4. 真机检查渐显节奏、两种静默视觉、触觉启动/停止、后台停止、大字体、TalkBack 与降低动态；
5. 只为明确通过的子集补齐具名审核证据，并另行确认是否晋升正式池。

本阶段没有安装最新呼吸恢复构建、没有云端上传、没有 manifest 更新、没有正式内容晋升、没有商店发布。
