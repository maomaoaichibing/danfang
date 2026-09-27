# 一刻 Android

一个只呈现“一件事”的原生 Android 应用。每次有意义的打开随机选择一个呼吸引导或认知片段；同一会话离开不足 10 分钟时保持原内容，达到 10 分钟后才重新选择。主界面没有换一个、收藏、分享、设置或主动关闭入口。

## 当前能力

- 呼吸内容：圆形随吸气扩张、随呼气收缩；默认 4 秒吸气、6 秒呼气，无屏息阶段。
- 认知内容：暖纸色单页；只有内容包含可靠来源时才以轻量“原文”入口打开可滚动底部页。
- 内容更新：先显示本地有效内容，再后台读取 manifest、校验版本与 SHA-256，并原子激活新内容。更新不会替换当前页面，只影响下一次有意义的打开。
- 故障回退：`active -> previous -> bundled`，所以首次离线也能使用。
- 无障碍：提供稳定的语义顺序、最小 48dp 原文触点、减少动态效果下的静止圆圈与可读阶段提示。

## 构建

要求 JDK 17 与 Android SDK 36。当前依赖固定在与 `compileSdk 36` / AGP 8.12 兼容的版本；不要直接升级到要求 SDK 37 或 AGP 9.1 的新版 Compose/Lifecycle 组合。

```bash
cd android-app
ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

调试 APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。应用标识 `com.example.calmmoment` 仍是调试占位符，正式发布前必须确定包名、签名与生产内容域名。

## 本地内容服务联调

下面的 HTTP 配置只存在于 `debug` source set，且仅允许 Android 模拟器访问宿主机地址 `10.0.2.2`。release 构建仍由 `ManifestClient` 强制 HTTPS 与主机白名单。

从仓库根目录准备显式的调试 fixture：

```bash
python3 android-app/scripts/prepare-local-content-fixture.py \
  --pack contracts/bundled/initial-pack.v1.json \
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

测试会证明 manifest 拉取、24 条内容下载、SHA-256 匹配、原子激活、当前内容不变，以及新内容只在下一次有意义的打开时进入选择池。

## 字体与许可

当前 APK 内置 Source Han Serif SC Regular，并在 `third_party/SourceHanSerif-OFL.txt` 保存 OFL 文本。它替代了方案阶段计划的 Noto Serif SC variable：当前环境无法可靠取得完整的官方变量字体文件，因此使用已有、可核验的简体中文衬线字体资产；这不是变量字体，后续若替换必须重新检查 APK 体积与中文排版。

## 验收与证明边界

模拟器和实体设备检查表见 [docs/device-acceptance.md](docs/device-acceptance.md)。自动化测试、APK 构建、模拟器运行、本地服务联调、实体设备、云部署、发布签名、Play Console 审核与正式发布是不同证明层级；当前结果不代表后五项已经完成。
