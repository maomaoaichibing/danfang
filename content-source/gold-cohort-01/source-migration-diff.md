# 蛋房黄金内容一期：CBETA → Wikisource 来源迁移差异

> 迁移日期：2026-10-11
>
> 范围：`01-buddhist-analysis.json` 中 5 条 `source_check` 候选。
>
> 结果边界：本报告证明字段迁移和逐字复核已执行，不代表人工来源审核批准。`sourceDecision` 仍为 `null`，`gateStatus` 仍为 `in_review`。

## 共同变更

| 字段 | 迁移前 | 迁移后 |
| --- | --- | --- |
| 数字底本 | CBETA 2026.R2 | 中文维基文库固定 `oldid` |
| `rights` | `public_domain`，未区分原典和数字文本 | `licensed`；原典公有领域与数字文本 CC BY-SA 4.0 分层记录在 `source-attribution.json` |
| `citation` | CBETA 册、经号、页栏行 | 中文维基文库作品/卷/经号与固定 `oldid` |
| `url` | CBETA 可变阅读页 | Wikisource 固定版本 URL |
| 归属证据 | 分散在说明文档 | 固定版本、历史链接、译者、许可、访问日期、原文 SHA-256 集中在 `source-attribution.json` |

## `gold-dependent-second-order-001`

- 原文逐字结果：未变化。
- 当前原文：`謂依此有故彼有，此生故彼生。`
- 旧出处：`CBETA 2026.R2, T02, no. 124, p. 547b17–18`
- 新出处：`中文維基文庫《緣起經》，oldid=2541193`
- 旧链接：`https://cbetaonline.dila.edu.tw/T02n0124`
- 新固定版本：`https://zh.wikisource.org/w/index.php?title=%E7%B7%A3%E8%B5%B7%E7%B6%93&oldid=2541193`
- 现代应用边界：未变化；“解释进入反应链”继续明确为蛋房现代应用。

## `gold-nonself-process-001`

- 原文逐字结果：把 CBETA 节录中的省略号展开为固定页面可直接核对的连续句，并补回“若色、眼識、眼觸”。
- 旧原文：`眼非我……眼觸因緣生受，內覺若苦、若樂、不苦不樂，彼亦觀察非我。`
- 当前原文：`眼非我，若色、眼識、眼觸、眼觸因緣生受，內覺若苦、若樂、不苦不樂，彼亦觀察非我。`
- 旧出处：`CBETA 2026.R2, T02, no. 99, p. 87a21–23`
- 新出处：`中文維基文庫《雜阿含經（五十卷）》卷第十三，第三〇四經，oldid=1517347`
- 新固定版本：`https://zh.wikisource.org/w/index.php?title=%E9%9B%9C%E9%98%BF%E5%90%AB%E7%B6%93%EF%BC%88%E4%BA%94%E5%8D%81%E5%8D%B7%EF%BC%89/%E5%8D%B7%E7%AC%AC_13&oldid=1517347`
- 现代应用边界：未变化；身体、感受、记忆与冲动的拆分仍属于产品框架。

## `gold-emptiness-naming-001`

- 原文逐字结果：未变化。
- 当前原文：`眾因緣生法，我說即是無，亦為是假名，亦是中道義。`
- 旧出处：`CBETA 2026.R2, T30, no. 1564, p. 33b11–18`
- 新出处：`中文維基文庫《中論》卷四〈觀四諦品第二十四〉，oldid=1486397`
- 新固定版本：`https://zh.wikisource.org/w/index.php?title=%E4%B8%AD%E8%AB%96_(%E4%BD%9B%E6%95%99)/24&oldid=1486397`
- 现代应用边界：固定页面的偈颂用“無”，后续释文使用“空”；不再依赖 CBETA 校注证明“无＝空”。

## `gold-impermanence-maintenance-001`

- 原文逐字结果：按固定页面恢复间隔号和句号，不沿用 CBETA 现代标点。
- 旧原文：`譬因膏油、因炷，燈明得然。彼油無常，炷亦無常，火亦無常，器亦無常。`
- 当前原文：`譬因膏油．因炷。燈明得然。彼油無常。炷亦無常。火亦無常。器亦無常。`
- 旧出处：`CBETA 2026.R2, T02, no. 99, p. 74c28–75a1`
- 新出处：`中文維基文庫《雜阿含經》卷第十一，第二七六經，oldid=38984`
- 新固定版本：`https://zh.wikisource.org/w/index.php?title=%E9%9B%9C%E9%98%BF%E5%90%AB%E7%B6%93/%E5%8D%B7%E7%AC%AC11&oldid=38984`
- 现代应用边界：未变化；“稳定来自维护”继续明确为蛋房引申。

## `gold-second-arrow-001`

- 原文逐字结果：按固定页面恢复句号，不沿用 CBETA 现代标点。
- 旧原文：`譬如士夫被一毒箭，不被第二毒箭。當於爾時，唯生一受，所謂身受，不生心受。`
- 当前原文：`譬如士夫被一毒箭。不被第二毒箭。當於爾時。唯生一受。所謂身受。不生心受。`
- 旧出处：`CBETA 2026.R2, T02, no. 99, p. 120a25–27`
- 新出处：`中文維基文庫《雜阿含經》卷第十七，第四七〇經，oldid=38972`
- 新固定版本：`https://zh.wikisource.org/w/index.php?title=%E9%9B%9C%E9%98%BF%E5%90%AB%E7%B6%93/%E5%8D%B7%E7%AC%AC17&oldid=38972`
- 现代应用边界：未变化；羞耻、抵抗与自罚仍明确为蛋房现代应用。

## 复核结果

- 5 个内容 ID、标题、固定版本和归属清单一一对应。
- `source-attribution.json` 中每条 `sourceTextSha256` 均由当前 `originalText` 的 UTF-8 字节计算。
- 5 条运行时来源及重新生成的两份审阅稿不再依赖 CBETA 版本、行号或 URL。
- `review-register.json` 未因迁移而修改；5 条仍带 `source_check`，来源决定仍待人工审核。
