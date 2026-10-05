# 蛋房：高认知内容与程序化体验候选

这是一组与正式内容池完全隔离的本地审阅候选，不参与每日随机抽取，不上传服务端，也不代表已经通过编辑、安全或来源审核。

## 这批内容要验证什么

它面向能够识别普通安慰、却仍会被反刍与不确定困住的用户。每条内容只做一个动作：改变用户与念头、身体感受或决策结构之间的关系。概念密度服务于观察，不用于显示高深。

## 固定构成

| 文件 | 主题 | 数量 | 形式 |
| --- | --- | ---: | --- |
| `01-buddhist-observation.json` | 缘起、二谛、非我、不住、双箭 | 5 | 5 text |
| `02-cognitive-unhooking.json` | 事实分层、可证伪、证据更新、时间距离、观察语言 | 5 | 3 text + 2 experience |
| `03-phenomenology.json` | 边界、命名前、前景背景、时刻变化 | 4 | 4 experience |
| `04-systems.json` | 反馈回路、可逆决策、控制边界 | 3 | 2 text + 1 experience |
| `05-procedural.json` | 触觉支点、波纹衰减、静默光域 | 3 | 3 experience |

合计 20 条，固定为 10 条 `text` 与 10 条 `experience`。不含音频、视频、图片或外部资产 URL。

## 边界

- 全部记录保持 `editorial_review`，人工决定字段均为空。
- 五条佛学内容将产品文案、原典、具体 CBETA 行号与现代解释分开保存；机器核对不等于来源审核通过。
- `experience` 只能调用客户端内置的五类受限体验，不能下发脚本、任意振动波形或任意动画。
- 自动检查只证明结构、配额、基础语言和隔离规则通过，不证明内容有效、准确或适合正式用户。
- 候选若让用户感到解离、羞耻、虚无，或削弱现实风险判断，应在人工审核中拒绝或重写。

## 本地复核

```bash
PYTHONPATH=content-service/src python3 -m pytest -q \
  content-service/tests/test_high_cognition_experience_pilot.py

PYTHONPATH=content-service/src python3 -m calm_content.cli review-packet \
  content-source/high-cognition-experience-pilot \
  --output content-source/high-cognition-experience-pilot/review-packet.md
```

正式晋升、服务端上传与真机安装都需要后续单独确认。
