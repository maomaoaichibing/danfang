# 蛋房内容系统 v2 本地验收记录

- 验收时间：2026-09-28 16:29（Asia/Shanghai）
- 工作目录：`/Users/zhangxiaohei/Documents/Codex/2026-09-27/new-chat/.worktrees/danfang-content-v2-diagnostic`
- 起始提交：`76add7fad58aabfccb627e41164d9b4937fa9289`
- 已验收实现提交：`cf7e1222fa0c6e51485676fbf5b8715b3ac3db9e`

## 内容与服务

- `contracts/bundled/initial-pack.v2.json`：`2026.09.28.1`，60 条内容，`minAppVersion=2`。
- 内容包 SHA-256：`1a7fa8423f5951ebabbb9215b7eef958cf8939464cfd2f596495fb19423054a2`。
- 完整服务测试：`PYTHONPATH=content-service/src python3 -m pytest -q content-service/tests`
- 结果：68 passed，0 failed，耗时 8.83 秒。
- 本地发布：版本命名包先写入，随后原子替换 manifest。
- 本地运行：`http://127.0.0.1:18088`。
- `/healthz`：`{"ok":true}`。
- `/readyz`：`{"ready":true,"contentVersion":"2026.09.28.1","itemCount":60}`。
- `self-check`：`ok contentVersion=2026.09.28.1 itemCount=60`。

## Android 构建与静态检查

- 命令：`ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk ./gradlew --no-daemon -Pkotlin.compiler.execution.strategy=in-process :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`
- 结果：BUILD SUCCESSFUL，56 个任务，0 失败。
- APK：`android-app/app/build/outputs/apk/debug/app-debug.apk`。
- APK SHA-256：`82cdab043e9e89c57102af4e779e3c7d1e07cb82843623f61470b35b7b335d2e`。

## Android 模拟器

- AVD：`CalmMomentApi35`。
- 设备：`emulator-5554`，`sdk_gphone64_arm64`。
- Android API：35。
- 命令：`ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk ./gradlew --no-daemon -Pkotlin.compiler.execution.strategy=in-process :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.localContentBaseUrl=http://10.0.2.2:18088`
- 结果：29 tests，0 skipped，0 failed；BUILD SUCCESSFUL，耗时 44 秒。
- 覆盖：v2 manifest/pack 拉取、60 条解析、当前会话稳定、10 分钟更新边界、同一内容重组时原文和求助面板保持打开。

## 证据边界

本记录证明代码、自动化测试、Lint、Debug 构建、本地内容服务和 Android API 35 模拟器链路。未进行实体 Android 手机安装与人工视觉验收，未配置生产域名或云端服务，未生成正式签名包，未提交 Google Play，也未证明商店审核或线上发布。
