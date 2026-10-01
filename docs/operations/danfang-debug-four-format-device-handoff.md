# 蛋房 Debug 四格式真机测试交接

- 记录时间：2026-10-01 19:27（Asia/Tokyo）
- 性质：仅用于本地 Debug 真机验收；不是正式内容发布或 Release 验收
- 当前动作边界：已生成本地内容夹具并构建 APK；尚未安装、未启动真机 App、未上传 COS、未切换线上 manifest

## 内容夹具

- 候选：`contracts/candidates/danfang-production-2026.10.01.1.test-video.v3.json`
- 候选 SHA-256：`396cd9404c044124178680ddd5929329676a62cd851c7b769ca11b13a014d5b1`
- 本地 public：`build/danfang-test-video-fixture/public`
- 内容版本：`2026.10.01.1`
- 候选状态：`test_only`
- 总计 257 条：呼吸 10、文字 50、音频 196、视频 1
- 真实媒体：15 个文件，共 88,323,202 bytes；13 个北小河音频、1 个测试视频、1 张测试封面
- 本地 manifest 声明的 pack SHA-256：`8dd0620f265578837fedabe1e159f9854ae708cec79c4d20d09f14d2ed90ddd8`
- 测试视频 SHA-256：`7e9d4826ee1cb29f5029ee32bc9f739c92b8815dd2c8089b222a3cc6dcca64d0`
- 测试封面 SHA-256：`1b9ad89661aa239466633ac46b60ea53c8da292afcf7a15480e750b966c1fd4a`

本地服务 `http://127.0.0.1:18088` 的 `/healthz` 返回 200；视频和抽样音频的 Range 请求均返回 206，封面返回 200。manifest 与 pack 摘要闭环成立。`/readyz` 返回 `503 invalid_pack_url` 是预期的生产合同边界，因为该夹具故意使用只允许在 Debug 版中的 loopback HTTP；这不构成生产就绪证明。

## Debug APK

- 路径：`android-app/app/build/outputs/apk/debug/app-debug.apk`
- 包名：`com.example.calmmoment`
- 版本：`0.3.0`（versionCode 3）
- 文件大小：20,983,028 bytes
- SHA-256：`86b9c49a90c4081d4c6b4fc3bdca7e7dff75096a5879a451e869fced585c5092`
- 强制重跑的 JVM 单元测试：111/111 通过
- Debug Lint：成功
- Debug APK 构建：成功

该 APK 根据当前工作区构建，包含用户仍在修改中的极简视觉、落霞文楷字体和媒体样式文件；这些 Android 改动没有在本次内容夹具提交中被重置、覆盖或纳入提交。APK 摘要是本次拟安装对象的唯一绑定值。

## 待确认的真机动作

当前只读发现一台已授权设备：华为 `TAS-AN00`，ADB 序列号 `FEC5T19A15021318`。

若得到与本记录绑定的行动时确认，只执行以下 Debug 验收动作：

1. `adb reverse tcp:18088 tcp:18088`，让手机通过 USB 访问本机测试服务；
2. 覆盖安装上述 SHA-256 的 Debug APK，并保留 App 数据；
3. 强制停止后，以 `localContentBaseUrl=http://127.0.0.1:18088` 启动 `com.example.calmmoment/.MainActivity`；
4. 只验证每日 3–7 条池的四种格式、上下滑动、圆形呼吸、点击播放音频/视频和视频中心控件；不上传媒体、不发布、不切换正式内容。

安装成功只证明 APK 写入和启动；仍需在真机上实际查看、点击播放，并逐项记录结果后，才能形成真机体验证明。
