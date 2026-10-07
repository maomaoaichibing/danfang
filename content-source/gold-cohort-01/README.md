# 蛋房金标准内容候选组 01

这里保存 30 条待人工审阅的高认知文字候选。六个 JSON 源文件是内容事实来源；`review-register.json` 是唯一的人工决定登记表。

当前边界：自动校验已经检查数量、ID、格式、基础安全文案和来源字段，但没有替代人工编辑、安全审核或佛典来源审核。登记表中的决定、审核角色和日期保持为空，直到真实审核发生。

在仓库根目录重新生成两份只读审阅稿：

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli review-packet \
  content-source/gold-cohort-01 \
  --output content-source/gold-cohort-01/review-packet.md

PYTHONPATH=content-service/src python3 -m calm_content.cli reader-review \
  content-source/gold-cohort-01 \
  --register content-source/gold-cohort-01/review-register.json \
  --output content-source/gold-cohort-01/reader-review.md

PYTHONPATH=content-service/src python3 -m calm_content.cli compile-gold-review \
  content-source/gold-cohort-01 \
  --register content-source/gold-cohort-01/review-register.json \
  --output build/content-review/gold-cohort-01.v4.json \
  --content-version 2026.10.07.9001 \
  --pack-id danfang-gold-cohort-01 \
  --generated-at 2026-10-07T12:00:00+08:00
```

不要手工编辑生成的 Markdown；修改源 JSON 或登记表后重新生成。候选内容不会由这些命令进入 Android 资产、正式内容包、云端或发布流程。

审阅包仍使用客户端既有的数字版本合同；`9001` 仅是本地审阅序号，隔离身份由 `packId` 和输出目录共同表达。
