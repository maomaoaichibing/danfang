# 蛋房内容源 v2

这里保存首批 60 条编辑源记录。它们是待审核内容，不是已发布运行时包。

## 文件与配额

| 文件 | 方法 | 数量 |
|---|---|---:|
| 01-breathing.json | breathing | 10 |
| 02-sensory-grounding.json | sensory_grounding | 10 |
| 03-body-release.json | body_release | 8 |
| 04-emotion-labeling.json | emotion_labeling | 8 |
| 05-cognitive-calibration.json | cognitive_calibration | 8 |
| 06-self-compassion.json | self_compassion | 6 |
| 07-micro-action-connection.json | micro_action_connection | 6 |
| 08-eastern-thought.json | eastern_thought | 4 |

## 编辑边界

- 一条内容只承担一个目的，并只邀请一个动作或一段连续引导。
- 所有条目都必须能脱离上下文随机出现；不能诊断、治疗、承诺效果或责怪用户。
- 呼吸条目不屏息、不快速深呼吸，并明确写出不舒服时停止或回到自然呼吸。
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

当前登记表的 `gateStatus` 是 `pending_named_human_review`，因此禁止生成或提交 `contracts/bundled/initial-pack.v2.json`。

## 自动检查

从仓库根目录运行：

```bash
cd content-service
PYTHONPATH=src python3 -m pytest tests/test_editorial.py tests/test_initial_pack_v2.py -q
cd ..
PYTHONPATH=content-service/src python3 -m calm_content.cli review-packet content-source/v2 --output content-source/v2/review-packet.md
```

在人工审核完成前，下面的命令应以 `non_ready_record` 失败：

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli compile content-source/v2 --output contracts/bundled/initial-pack.v2.json --content-version 2026.09.28.1
```

## 东方思想候选来源核对

访问日期均为 2026-09-28。以下只证明候选原文已做机器辅助交叉核对，不代表指定来源审核人已签字。

| 条目 | 原典定位 | 数字核对来源 | 当前结论 |
|---|---|---|---|
| wisdom-001 | 《大正新脩大藏經》T08 no.235，p.749c22–23 | CBETA 行号 `T08n0235_p0749c22–23` | “應無所住，而生其心”字句定位明确；数字底本条款待人工确认 |
| wisdom-002 | 《老子》第二十三章 | [中国哲学书电子化计划《道德经》](https://ctext.org/dao-de-jing/zh) | “飄風不終朝，驟雨不終日”与章节对应；版本与标点待人工确认 |
| wisdom-003 | 《论语·子罕》第十七章 | [中国哲学书电子化计划《论语·子罕》](https://ctext.org/analects/zi-han/zh) | 原句与篇章对应；标点与繁简体呈现待人工确认 |
| wisdom-004 | 《庄子·人间世》 | [中国哲学书电子化计划《人间世》](https://ctext.org/zhuangzi/man-in-the-world-associated-with/zh) | 原句存在，但“止止”有校勘讨论；必须由来源审核人决定是否保留及采用何种底本 |

## 人工审核操作

1. 逐条阅读 `review-packet.md`，对照源 JSON。
2. 在 `review-register.json` 填写真实审核角色、决定、日期与说明；不得用自动化角色代替。
3. 如修改任何文案或来源，提升该条 revision，并使旧决定失效。
4. 只有 60 条全部获得合法证据后，才把源记录状态改为 `ready` 并运行编译。

