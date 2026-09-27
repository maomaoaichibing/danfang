# 一刻 Android 设备验收记录

记录日期：2026-09-27（Asia/Shanghai）

## 自动化与模拟器记录

测试环境：`CalmMomentApi35`，型号 `sdk_gphone64_arm64`，Android 15 / API 35，目标序列号 `emulator-5554`。

| 检查项 | 结果 | 当前证据 | 边界 |
|---|---|---|---|
| 冷启动 | 通过 | `am start -W` 返回 `LaunchState: COLD`、`TotalTime: 1474 ms`；首屏可访问性树含“听”认知内容 | 单次模拟器测量，不是性能基准 |
| 9:59 返回 | 通过 | `SessionGateTest` 与 `MomentCoordinatorTest` 注入时钟，在 599 秒恢复同一内容 | JVM 规则证明 |
| 10:00 返回 | 通过 | 同组测试在 600 秒触发重新选择；本地服务集成测试以 602 秒验证新版本内容仅在下一次打开生效 | JVM + 模拟器集成证明 |
| 离线首次启动 | 通过 | 清空模拟器应用数据并关闭 Wi-Fi/移动数据后冷启动，`TotalTime: 1388 ms`，仍显示内置“过”认知内容 | 仅模拟器离线 |
| 损坏候选回退 | 通过 | `ContentUpdaterTest` 校验摘要不匹配不激活；`ContentRepositoryTest` 校验 active/previous/bundled 回退链 | 自动化故障注入 |
| 原文打开/关闭/返回 | 通过 | `ReflectionMomentTest` 4 项 UI 测试覆盖无来源不显示、48dp 入口、关闭与系统返回、原文滚动 | 模拟器 UI 自动化 |
| 减少动态效果 | 通过 | `BreathingMomentTest` 验证圆圈不缩放但吸/呼阶段文字继续变化 | Compose UI 自动化 |
| TalkBack | 结构通过 | 模拟器启用 `TalkBackService` 后应用首屏仍可读取；自动化验证单一“呼吸练习”公告与认知阅读顺序 | 未做人耳语音质量审听 |
| 1.3 倍大字号 | 通过 | `MomentAppTest.largeTextKeepsReflectionContentVisible` 注入 `fontScale=1.3`，主文与落地提示均保持可见 | Compose 布局证明 |
| 启动底色连续 | 通过 | 应用级测试比较 window background 与 Compose 首像素，均为 `#F4EFE5`；冷启动静态截图同色 | 未做高速视频逐帧分析 |
| 本地服务更新 | 通过 | 模拟器经 `10.0.2.2:18088` 拉取 manifest 与 24 条 pack，校验 SHA-256、激活并延迟到下次打开 | debug-only HTTP，本地服务，不是云证明 |
| 权限 | 通过 | APK 权限转储只有 `android.permission.INTERNET` | 调试 APK |

模拟器验收后已恢复：`font_scale=1.0`、TalkBack 关闭、TalkBack 通知权限撤销、Wi-Fi/移动数据开启。

## APK 记录

- 路径：`android-app/app/build/outputs/apk/debug/app-debug.apk`
- 类型：debug，非发布签名
- 大小：31 MB（`ls -lh` 显示值）
- SHA-256：`9994f727ba2eb2af3fdc11d85482bb9f7b441e1d7bbaa8f00ef9eeca69f7ee38`
- applicationId：`com.example.calmmoment`（占位符）

## 实体设备检查表（未执行）

只有在明确选择设备并授权安装后才填写本节。连接设备本身不等于授权安装；当前没有对实体手机安装 APK，也不声称实体设备验收通过。

| 字段 | 记录 |
|---|---|
| 设备型号 | 未执行 |
| Android 版本 / API | 未执行 |
| 设备序列号末四位 | 未执行 |
| APK SHA-256 | 未执行 |
| 安装命令 | `adb -s <明确设备序列号> install -r app/build/outputs/apk/debug/app-debug.apk` |
| 冷启动底色与首屏 | 未执行 |
| 后台 9:59 返回 | 未执行 |
| 后台 10:00 返回 | 未执行 |
| 飞行模式首次启动 | 未执行 |
| 4/6 呼吸节奏体感 | 未执行 |
| 原文入口与底部页 | 未执行 |
| TalkBack 朗读顺序 | 未执行 |
| 大字号排版 | 未执行 |
| 最终结果 / 测试人 / 时间 | 未执行 |

## 不在本轮证明范围

生产内容域名、云服务部署、发布包名、发布签名、Play Console 上传、商店审核与正式发布均未执行。
