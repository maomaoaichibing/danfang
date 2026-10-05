# 蛋房呼吸审阅版验收记录

日期：2026-10-06

## 用途与边界

- 独立应用名：`蛋房 呼吸审阅`
- 独立包名：`com.example.calmmoment.breathing`
- 用于连续上下滑动审阅 10 条既有呼吸内容，不启用每日随机池。
- 内容由当前正式 v3 候选池中的呼吸项目抽取后冻结为独立审阅快照；候选资产仅进入 `breathingReview` 构建变体。
- 不覆盖正式版 `com.example.calmmoment`，也不覆盖高认知体验审阅版 `com.example.calmmoment.experience`。
- 这是设备审阅包，不是正式发布包；当前使用 Android Debug 证书签名。

## 构建产物

- APK：`android-app/app/build/outputs/apk/breathingReview/app-breathingReview.apk`
- 版本：`4 / 0.4.0-breathing-review`
- 大小：`20,043,634 bytes`
- SHA-256：`40514bbec518c5419e447356769f9e7209b26bc390819109f45753614fef2275`
- 签名校验：APK Signature Scheme v2 通过。

## 自动验证

- 内容服务测试：192 项通过。
- Android 单元测试：debug、pilotReview、experienceReview、breathingReview、formalDelivery、release 各 146 项，零失败、零错误。
- `lintBreathingReview` 通过。
- `assembleBreathingReview` 通过。
- APK 内含 10 条 `breathing` 内容，ID 唯一，内容校验通过。
- `breathing-review.v3.json` 未进入 `formalDelivery` 与 `release` 合并资产。

## 尚未完成的证据层级

- 尚未安装到真机。
- 尚未完成真机冷启动、连续滑动、圆形提示、阶段切换与退后台暂停验收。
- 安装与真机验收需单独确认后执行。
