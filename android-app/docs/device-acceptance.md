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
| Android 12 日期兼容 | 通过 | `ContentDecoderDeviceCompatibilityTest` 在华为 API 31 实机验证内置包的 `+00:00` UTC 时间可解析，24 条内容完整载入 | 单项实体机自动化回归 |
| 权限 | 通过 | APK 权限转储只有 `android.permission.INTERNET` | 调试 APK |

模拟器验收后已恢复：`font_scale=1.0`、TalkBack 关闭、TalkBack 通知权限撤销、Wi-Fi/移动数据开启。

## APK 记录

- 交付路径：`outputs/yike-android-mvp-debug.apk`（仓库根目录相对路径）
- 类型：debug，非发布签名
- 大小：31 MB（`ls -lh` 显示值）
- SHA-256：`aa3bb58a98efdb1f9dbfea839792475a6ac8699b84b9b55cf8ae689e64bec58b`
- applicationId：`com.example.calmmoment`（占位符）

## 实体设备检查表（部分执行）

用户已明确授权安装到当前连接设备。本节只记录实际完成项；未执行项不推定通过。

| 字段 | 记录 |
|---|---|
| 设备型号 | HUAWEI TAS-AN00 |
| Android 版本 / API | Android 12 / API 31 |
| 设备序列号末四位 | 1318 |
| APK SHA-256 | `aa3bb58a98efdb1f9dbfea839792475a6ac8699b84b9b55cf8ae689e64bec58b` |
| 安装命令 | `adb -s FEC5T19A15021318 install -r outputs/yike-android-mvp-debug.apk`，成功 |
| 冷启动底色与首屏 | 通过；暖纸底色，呼吸与认知内容均实际显示；最终恢复正常设置后的冷启动 `TotalTime: 982 ms` |
| 后台 9:59 返回 | 未执行精确 9:59；实体机后台 5 秒后返回，DataStore 内容 ID 保持 `breathing-long-exhale-47` |
| 后台 10:00 返回 | 通过；实体机真实后台 614 秒后，内容 ID 从 `breathing-long-exhale-47` 变为 `reflection-no-picking` |
| 飞行模式首次启动 | 未执行 |
| 4/6 呼吸节奏体感 | 呼吸圆动画与吸/呼阶段切换已显示；未做人手秒表计时与体感签字 |
| 原文入口与底部页 | 通过；点击 `原文` 后显示“信心铭 / 至道无难，唯嫌拣择。/《信心铭》僧璨”，系统返回关闭后主内容不变 |
| 减少动态效果 | 通过；临时设 `animator_duration_scale=0`，间隔 2 秒的主体截图完全一致，随后阶段文字切换；已恢复为 `1.0` |
| TalkBack 朗读顺序 | 未执行 |
| 大字号排版 | 通过；临时设 `font_scale=1.3`，呼吸页及认知页主文、落地提示、原文入口均完整可见；已恢复为 `1.0` |
| 最终结果 / 测试人 / 时间 | 部分通过：安装、冷启动、短返回、10 分钟换内容、呼吸与认知显示、原文交互、减少动态、大字号；Codex 辅助验证；2026-09-27 20:16 Asia/Shanghai |

## 不在本轮证明范围

生产内容域名、云服务部署、发布包名、发布签名、Play Console 上传、商店审核与正式发布均未执行。
