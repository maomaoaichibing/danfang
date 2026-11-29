# 蛋房 iOS

原生 SwiftUI 应用。它和 Android 共用 `contracts/` 里的内容协议、内置内容包，以及同一套正式内容服务。Android 仍是 Kotlin + Jetpack Compose，这里没有改成 KMP，也没有重写 Android。

每次有意义的打开只呈现一件内容。主界面没有「换一个」、收藏、分享、设置或主动关闭。今天的 3–7 条内容可以上下滑动查看；滑动不是换一批，只是在当天已经抽好的池子里移动。

## 和 Android 对齐的规则

- 正式每日池：每台安装、每个本地日、同一内容版本稳定抽出 3–7 条。权重来自内容包。呼吸最多 1 条。视频权重为 0 时不会进入当天的池子；播放器仍能解码协议里的视频，不另造正式视频内容。
- 离开不足 10 分钟，回到同一条。满 10 分钟后，在当天的池子里选下一条，而不是重新抽一整池。
- 内容加载：先用本地有效包，再后台拉 manifest、校验版本和 SHA-256，原子切换。失败时按 `active → previous → bundled` 回退。
- 正式 manifest：`https://content.danfang.bsl.xn--fiqs8s/v1/manifest.json`。远程媒体只接受 `danfang-media-1392341443.cos.ap-beijing.myqcloud.com`。
- 当前内置包是正式包 `2026.10.03.1`（packId `danfang-cn-2026-10-03-01`，256 条：呼吸 10 / 文字 50 / 音频 196 / 视频 0）。全部音频在 `danfang-media-1392341443.cos.ap-beijing.myqcloud.com`，没有占位视频。离线校验与远程激活都只接受这个 COS 媒体主机。若仍遇到旧的 `bsl.xn--fiqs8s/gongzhen-content/audio/` 地址，运行时会改写到同一 COS 前缀。
- 模板：呼吸圆、感官聚焦、身体松弛、认知反思、东方智慧。只有智慧模板且来源字段完整、又不含不应出现的署名时，才显示轻量「查看原文」。
- 呼吸页只有圆形动画，没有可见文字。减少动态效果时圆圈静止，VoiceOver 仍能读到吸气 / 屏息 / 呼气。
- 音频页只有播放按钮和标题。不自动播放，离开页面或进入后台会停下。来源材料可以复用，但界面不出现「北小河」或「解释推荐」。
- 无障碍：动态字体、48pt 触控、语义顺序，以及「需要更多帮助」（心理援助热线 12356）。呼吸页和音频页不把帮助做成可见文字，仍可通过辅助功能操作打开。

应用标识是 `com.danfang.app`，显示名是蛋房，版本 `0.4.0`（build 6）。Build 从 5 升到 6 是为了和新的 App Store / TestFlight 归档区分，手机上已装的仍是 Development Build 5；营销版本号未改。Android 的 `com.example.calmmoment` 和 `versionCode` 没有在这次改动里替换。工程里 Release 使用团队 `C4NA4FS2D7` 和已有的 iPhone Distribution 证书做 App Store 签名；开发者后台的 App ID 名称因接口不接受「蛋房」写成了 `Danfang`，对外显示名仍是蛋房。

## 源码布局

- `Package.swift` 与 `Sources/DanfangCore/`：协议解码、校验、每日池、10 分钟会话、更新与回退。可在 Linux 上用 Swift 工具链测试。
- `Danfang/`：SwiftUI 界面。
- `Danfang.xcodeproj`：iOS 应用工程，本地依赖上面的 Swift package。
- 内置包通过符号链接指向 `contracts/bundled/initial-pack.v3.json`，避免再复制一份合同。
- 衬线字体沿用 Android 的 Source Han Serif SC，工程直接引用 `android-app` 里的字体文件和 OFL 文本，不把 24MB 字体再提交一遍。

## 在 Mac 上构建

这台环境没有 Xcode，不能生成模拟器或归档包。在 macOS 上需要：

1. Xcode 16 或更新版本，iOS 17 SDK。
2. 打开 `ios-app/Danfang.xcodeproj`，scheme 选择 Danfang。
3. 模拟器可以直接运行。签名团队留空；模拟器使用本地临时签名。
4. 命令行示例：

```bash
cd ios-app
xcodebuild -project Danfang.xcodeproj -scheme Danfang \
  -destination 'platform=iOS Simulator,name=iPhone 16' \
  -configuration Debug build
```

核心逻辑不依赖模拟器：

```bash
cd ios-app
swift test
```

## 还不能称为双端可上架

这次把工程签到团队 `C4NA4FS2D7`，并加入了 `PrivacyInfo.xcprivacy`。仓库里仍然不会放证书、描述文件或签名密钥。上架前仍然缺：

- App Store Connect 应用记录（若尚未创建）、副标题、截图、隐私政策 URL、隐私标签、年龄分级和审核备注。
- 在真机上核对呼吸节奏、音频切片、后台暂停、动态字体和减少动态效果。
- Android 仍使用占位 `applicationId`。两端一起提交商店前要分别完成包名和签名，不能互相替代。
