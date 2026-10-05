# 蛋房 Android

一个只呈现“一件事”的原生 Android 应用。每次有意义的打开先随机选择一种方法，再从该方法中随机选择一条内容；同一会话离开不足 10 分钟时保持原内容，达到 10 分钟后才重新选择。主界面没有换一个、收藏、分享、设置或主动关闭入口。

## 当前能力

- 呼吸内容：圆形随吸气扩张、随呼气收缩；默认 4 秒吸气、6 秒呼气，无屏息阶段。
- 五种模板：呼吸圆、感官聚焦、身体松弛、认知反思与东方智慧。
- 东方智慧：只有来源字段完整时才以轻量“查看原文”入口打开可滚动底部页，并分别显示原文、出处与现代解释。
- 内容更新：先显示本地有效内容，再后台读取 manifest、校验版本与 SHA-256，并原子激活新内容。更新不会替换当前页面，只影响下一次有意义的打开。
- 故障回退：`active -> previous -> bundled`，所以首次离线也能使用。
- 无障碍：提供稳定的语义顺序、最小 48dp 原文触点、减少动态效果下的静止圆圈与可读阶段提示。

## 品牌图标

启动器图标使用暖米色背景上的灰绿色蛋形小屋，并提供普通、圆形和 Android 13 单色主题图标。可编辑源文件保存在 `brand/danfang-launcher-icon.svg`；Android 运行资源由 `res/drawable/ic_launcher_*` 与 `res/mipmap-anydpi-v*/ic_launcher*` 提供。

## 构建

要求 JDK 17 与 Android SDK 36。当前依赖固定在与 `compileSdk 36` / AGP 8.12 兼容的版本；不要直接升级到要求 SDK 37 或 AGP 9.1 的新版 Compose/Lifecycle 组合。

```bash
cd android-app
ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

调试 APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。应用标识 `com.example.calmmoment` 仍是调试占位符，正式发布前必须确定包名、签名与生产内容域名。

### 正式逻辑侧载版

`formalDelivery` 构建类型用于向非开发设备交付当前正式产品逻辑：读取正式内置内容包、使用生产内容配置和每日 3–7 条随机池，不合并 Debug 候选资源，也不能进入候选审阅模式。它沿用当前应用标识并使用 Android Debug 签名，便于直接侧载验证；它不是应用商店发布包，不能替代正式包名和发布签名。

```bash
cd android-app
ANDROID_HOME="$HOME/Library/Android/sdk" \
  ./gradlew :app:testFormalDeliveryUnitTest :app:lintFormalDelivery :app:assembleFormalDelivery
```

APK 输出到 `app/build/outputs/apk/formalDelivery/app-formalDelivery.apk`。

### Debug 内容审阅模式

Debug 构建在显式请求全部内容审阅后，会加载正式内置包：向上滑看下一条，向下滑看上一条，首尾停止且不循环；右上角以轻量 `当前位置 / 总数` 标记进度。此模式仅用于逐条审阅内容，Release 构建仍保持每次有意义的打开只随机呈现一件事，也没有“换一个”入口。

内容 2.0 的 12 条候选稿使用独立 Debug 资源 `content-v2-pilot.v3.json`，不会替换正式内置包。安装 Debug APK 后可用下面的命令进入候选审阅页：

```bash
adb shell am force-stop com.example.calmmoment
adb shell am start \
  -n com.example.calmmoment/.MainActivity \
  --ez reviewAllContent true \
  --ez reviewContentV2Pilot true
```

候选模式显示 `1 / 12` 至 `12 / 12`；缺少任一显式参数时都不会加载候选包。Release 构建和携带 `localContentBaseUrl` 的本地服务联调也不能进入候选模式。

### 无数据线的独立候选审阅版

`pilotReview` 构建类型生成独立包名 `com.example.calmmoment.pilot`，可以与普通蛋房同时安装。点击图标“蛋房 内容2.0审阅”后会直接进入 12 条候选内容，不需要 ADB 参数，也不会访问正式随机池：

```bash
cd android-app
ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk \
  ./gradlew :app:testPilotReviewUnitTest :app:lintPilotReview :app:assemblePilotReview
```

APK 输出到 `app/build/outputs/apk/pilotReview/app-pilotReview.apk`。该包使用 Android Debug 签名，只用于内容审阅，不是正式发布包。

### 高认知体验独立审阅版

`experienceReview` 构建类型生成独立包名 `com.example.calmmoment.experience`，可与普通蛋房及内容 2.0 审阅版同时安装。点击图标“蛋房 高认知体验审阅”后直接进入隔离的 20 条候选：10 条文字、10 条受限程序化体验，不需要 ADB 参数，也不访问正式每日随机池。

```bash
cd android-app
ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk \
  ./gradlew :app:testExperienceReviewUnitTest \
  :app:lintExperienceReview \
  :app:assembleExperienceReview
```

APK 输出到 `app/build/outputs/apk/experienceReview/app-experienceReview.apk`。候选资产只存在于 `src/experienceReview/assets`；`formalDelivery` 与 `release` 不合并它。本包使用 Android Debug 签名，仅用于内容、节奏、无障碍与真机体验审核，不是正式发布包。

若用 `MainActivity` 的 `localContentBaseUrl` intent extra 启动调试 App，它会退出静态审阅模式，直接走与正式版相同的远端 manifest、每日 3–7 条内容池和多媒体播放路径，便于验证真实 App，而不只是测试进程。

## 本地内容服务联调

下面的 HTTP 配置只存在于 `debug` source set，且仅允许 Android 模拟器访问宿主机地址 `10.0.2.2`。release 构建仍由 `ManifestClient` 强制 HTTPS 与主机白名单。

从仓库根目录准备显式的调试 fixture：

```bash
python3 android-app/scripts/prepare-local-content-fixture.py \
  --pack contracts/bundled/initial-pack.v2.json \
  --public-dir /tmp/calm-moment-content-integration \
  --base-url http://10.0.2.2:18088
```

启动内容服务：

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli serve \
  --public-dir /tmp/calm-moment-content-integration \
  --host 0.0.0.0 \
  --port 18088
```

在另一个终端运行集成测试：

```bash
cd android-app
ANDROID_SERIAL=emulator-5554 ANDROID_HOME="$HOME/Library/Android/sdk" \
  ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.ContentUpdateIntegrationTest \
  -Pandroid.testInstrumentationRunnerArguments.localContentBaseUrl=http://10.0.2.2:18088
```

测试会证明 manifest 拉取、60 条 schema-v2 内容下载、SHA-256 匹配、原子激活、当前内容与已打开的帮助/原文页不被后台刷新替换，以及新内容只在下一次有意义的打开时进入选择池。

## 字体与许可

当前 APK 内置 Source Han Serif SC Regular，并在 `third_party/SourceHanSerif-OFL.txt` 保存 OFL 文本。它替代了方案阶段计划的 Noto Serif SC variable：当前环境无法可靠取得完整的官方变量字体文件，因此使用已有、可核验的简体中文衬线字体资产；这不是变量字体，后续若替换必须重新检查 APK 体积与中文排版。

## 验收与证明边界

模拟器和实体设备检查表见 [docs/device-acceptance.md](docs/device-acceptance.md)。自动化测试、APK 构建、模拟器运行、本地服务联调、实体设备、云部署、发布签名、Play Console 审核与正式发布是不同证明层级；当前结果不代表后五项已经完成。
