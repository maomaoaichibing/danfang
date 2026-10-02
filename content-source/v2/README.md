# 蛋房内容源 v2

这里保存首批 60 条编辑源记录。它们是待审核内容，不是已发布运行时包。

## 文件与配额

| 文件 | 方法 | 数量 |
|---|---|---:|
| 01-breathing.json | breathing | 10 |
| 02-buddhist-insight.json | eastern_thought | 38 |
| 03-epistemic-inquiry.json | cognitive_calibration | 12 |

## 编辑边界

- 一条内容只承担一个目的，并只邀请一个动作或一段连续引导。
- 所有条目都必须能脱离上下文随机出现；不能诊断、治疗、承诺效果或责怪用户。
- 呼吸条目允许 0–2 秒的可选短屏息，但不做长时间屏息或快速深呼吸；不舒服时应停止并回到自然呼吸。
- 东方思想不能用“空”“无我”“放下”否定现实处境；编辑主句、现代解释、古籍原文分别存储。
- 严重困扰和现实危险不进入随机内容池，由客户端“需要更多帮助”入口承接。
- `public_domain` 仅描述古籍原文本身；所采用数字底本的使用条款仍需来源审核人确认。

## 状态机

`draft -> editorial_review -> safety_review -> ready -> published`

`withdrawn` 可从审核或发布阶段进入。自动检查只能把记录推进到待人工安全审核状态，不能代替具名审核人把记录标为 `ready`。

每条 `ready` 记录必须在记录本身和 `review-register.json` 中留下：

- 条目 ID 与 revision；
- 编辑决定、安全决定；
- 具名审核角色；
- 带时区的审核日期；
- 审核说明；
- 有原文时还要有来源决定。

当前登记表的 `gateStatus` 是 `approved`。用户在当前会话确认了高知人群、佛学骨架、现代克制表达、可展开原文与认知探问的 revision 2 整批方向；具体呈现仍需在 Debug 逐条审阅，任何正文、出处或 revision 变化都会使对应决定失效。

## 自动检查

从仓库根目录运行：

```bash
cd content-service
PYTHONPATH=src python3 -m pytest tests/test_editorial.py tests/test_initial_pack_v2.py -q
cd ..
PYTHONPATH=content-service/src python3 -m calm_content.cli review-packet content-source/v2 --output content-source/v2/review-packet.md
```

人工审核完成后，用下面的命令生成正式运行时包：

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli compile content-source/v2 --output contracts/bundled/initial-pack.v2.json --content-version 2026.10.02.1
```

## 佛学原典来源核对

访问日期均为 2026-09-28。38 条原文使用 CBETA XML P5 官方数据中的《杂阿含经》T02 no.99、《金刚般若波罗蜜经》T08 no.235、《般若波罗蜜多心经》T08 no.251、《维摩诘所说经》T14 no.475、《大方广圆觉修多罗了义经》T17 no.842 与《中论》T30 no.1564。每条在源 JSON 内保存经名、大正藏编号、CBETA 行号、公版状态与独立的现代说明。

数字底本说明与下载入口：

- [CBETA Data 全文下载说明](https://cbdata.dila.edu.tw/static_pages/download_fulltext)
- [CBETA XML P5 官方仓库](https://github.com/cbeta-org/xml-p5)

## 人工审核操作

1. 逐条阅读 `review-packet.md`，对照源 JSON。
2. 在 `review-register.json` 填写真实审核角色、决定、日期与说明；不得用自动化角色代替。
3. 如修改任何文案或来源，提升该条 revision，并使旧决定失效。
4. 只有 60 条全部获得合法证据后，才把源记录状态改为 `ready` 并运行编译。
