# 蛋房多媒体与每日内容池：本地验收

本说明只覆盖本地服务、Android 构建和模拟器验收。它不代表真机安装、云端部署、版权审批、应用商店审核或正式发布。

## 1. 服务端合同与 Range

```bash
cd content-service
python3.14 -m pytest -q
```

从仓库根目录生成可播放的 4 秒视频、音频、封面和字幕，并生成本地 manifest：

```bash
python3.14 android-app/scripts/prepare-local-content-fixture.py \
  --pack contracts/bundled/initial-pack.v3.json \
  --public-dir build/local-content-fixture \
  --base-url http://10.0.2.2:18088 \
  --content-version 2026.09.29.99

PYTHONPATH=content-service/src python3.14 -m calm_content.cli serve \
  --public-dir build/local-content-fixture \
  --host 0.0.0.0 \
  --port 18088
```

另开终端验证服务和 Range：

```bash
curl -fsS http://127.0.0.1:18088/healthz
curl -i -H 'Range: bytes=0-0' http://127.0.0.1:18088/media/sample-video.mp4
```

第二条应返回 `206`，并包含精确的 `Content-Range: bytes 0-0/<总字节数>` 与 `Content-Length: 1`。

## 2. Android 静态验证

```bash
cd android-app
ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew testDebugUnitTest lintDebug assembleDebug
ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew compileDebugAndroidTestKotlin
```

这些命令证明单元测试、lint、APK 构建和设备测试源码可编译；不会证明媒体在设备上实际播放。

## 3. 模拟器集成与人工检查

启动 Android 模拟器后，在本地服务仍运行时执行：

```bash
cd android-app
ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.localContentBaseUrl=http://10.0.2.2:18088
```

人工检查清单：

先让调试 App 使用上面生成的 v3 本地内容池（这会停止并重新启动应用，不会清除数据）：

```bash
adb shell am force-stop com.example.calmmoment
adb shell am start -n com.example.calmmoment/.MainActivity \
  --es localContentBaseUrl http://10.0.2.2:18088
```

- 每日出现 3–7 条内容，可上下刷，重开后同日顺序和页码不漂移。
- 呼吸、文字、视频、音频四种内容都能打开；没有收藏、分享、推荐、下一条或“换一个”。
- 视频初始只显示完整适配的封面；点击后才播放；暂停、继续、拖动、结束后重播可用。
- 有字幕时字幕入口能真实开关字幕轨；文字稿、现代释义和出处入口保持低强调；“查看原文”可点击。
- 音频初始不播放；点击后呼吸环有轻微进度/动效；关闭系统动画后保持静态。
- 快速上下刷、旋转屏幕、退后台再回来时不会有旧页面继续发声，也不会自动续播。
- 关闭本地服务后，已经完整缓存并通过摘要校验的媒体仍可播放；未缓存媒体保留原内容并显示“暂时无法播放/重试”。
- 模拟跨日或切换时区后生成新池；同日普通内容更新不会强插，紧急禁用项会移除并稳定补位。

若要重置模拟器里的媒体缓存，可在 Android 系统“应用信息 → 存储与缓存”中清除；自动化验收也可使用：

```bash
adb shell pm clear com.example.calmmoment
```

这会清除蛋房的全部本地数据和匿名安装标识。不要直接删除模拟器或主机上的宽泛目录。

## 4. 证据层级

- 服务测试通过：证明合同、发布门槛和 Range 行为。
- Android 单元测试/lint/APK 构建通过：证明代码与本地构建。
- 设备测试通过：证明指定模拟器/API 上的自动交互。
- 人工模拟器检查：证明当次画面、音视频和生命周期体验。
- 真机安装、云端部署、版权审批、商店审核和发布：均需分别执行并记录，不能由上述结果推定。

本轮尚未执行真机安装或外部部署；模拟器型号、API 级别、观察结果和截图应在实际人工验收时补录。

## 5. 2026-09-29 北小河短音频与滑动修复验收

本轮内置内容包为 `2026.09.29.2`，共 199 条内容：1 条呼吸、1 条文字、1 条暂不进入每日随机池的视频，以及从北小河佛经解释内容导入的 196 条独立短音频。196 条音频覆盖 13 部经文；每条短内容使用原音频中的独立时间段，完整音频文件按 URL 和 SHA-256 复用缓存。

已执行的证据：

- 内容服务完整测试：115 项通过。
- Android 最终干净验证：单元测试、lint、APK 构建和模拟器设备测试一次执行通过，共执行 85 个 Gradle 任务。
- Android 模拟器自动化：API 35 的 `CalmMomentApi35` 上 43/43 项通过；其中滑动、单层分页和呼吸圆形的聚焦测试为 7/7 项通过。
- 本地媒体服务：`http://127.0.0.1:18088/healthz` 返回健康状态，媒体 Range 请求返回 `206`，样例资源总长 49,878 字节。
- 模拟器人工检查：首屏显示 `1 / 199`；呼吸视觉引导的语义边界为 411 × 411，保持正圆；连续向上滑动三次后进入 `4 / 199` 的 `《心经》· 照见五蕴`，来源显示“北小河 · 佛经解释”。点击“播放音频”后界面进入“暂停”状态，并显示“剩余 0:16”；当次日志未出现播放器或应用崩溃错误。

边界说明：上述结果证明本地代码、服务、模拟器构建、自动交互和当次真实网络音频播放。华为 `TAS-AN00` 虽在本轮末尾重新连上，但本轮没有把新 APK 安装到该真机；也没有执行云端部署、应用商店审核或发布。视频播放能力保留，但当前权重为 0，不会进入每日随机池，待正式视频内容确定后再启用。
