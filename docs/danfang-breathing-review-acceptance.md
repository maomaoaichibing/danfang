# 蛋房呼吸审阅记录（已归并）

状态：2026-10-06 已归并主版，不再维护独立呼吸审阅构建。

## 已完成的真机审阅

- 历史审阅包名：`com.example.calmmoment.breathing`
- 历史版本：`4 / 0.4.0-breathing-review`
- 华为 TAS-AN00 真机确认圆形呼吸提示、阶段文字和上下滑动可用，未观察到崩溃日志。
- 该应用仍可能保留在审阅手机上，但不再代表当前交付版本。

## 当前主版边界

- 呼吸控件位于主源码 `src/main`，与文字、语音、视频共用同一个应用和页面调度链路。
- `breathingReview` 构建类型、专属资产和专属测试已经移除。
- 后续功能验收统一使用完整应用构建；不再为单项功能建立独立 APK。
- 正式内容池当前发布呼吸、文字和语音；视频权重仍为 0，等待正式视频内容。视频播放器能力通过同一应用的测试夹具验证。
- 每日内容池保持 3–7 条，呼吸最多 1 条。

## 证据边界

- 内容服务测试：191 项通过。
- Android 单元测试：debug、pilotReview、experienceReview、formalDelivery、release 各 145 项，零失败、零错误。
- Android API 35 模拟器完整设备测试：52/52 通过；本地内容更新测试使用显式启动的临时服务。
- Debug 与 formalDelivery lint 通过，formalDelivery APK 构建通过。
- formalDelivery APK：`android-app/app/build/outputs/apk/formalDelivery/app-formalDelivery.apk`
- 包名/版本：`com.example.calmmoment`，`4 / 0.4.0`
- SHA-256：`5c1185cd6963ef9da17e844fc15839bdc5a4ec1c39a47f19af2280ed227701e5`
- APK 只包含正式 `initial-pack.v1/v2/v3.json`，不含呼吸审阅资产或测试夹具。
- 完整应用的代码、测试、模拟器和构建通过，不等同于新的主版真机验收。
- 安装主版会覆盖同包名的现有主应用，仍需操作时单独确认。
