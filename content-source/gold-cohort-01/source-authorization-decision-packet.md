# 蛋房黄金内容一期：佛学来源授权路径决定包

> 核查日期：2026-10-11
>
> 范围：`01-buddhist-analysis.json` 中 5 条 `source_check` 候选。
>
> 边界：本文是机器辅助的来源与许可研究，不是法律意见，不是来源审核批准，也不修改 `review-register.json`。在人工确认路径、完成重新校录与复核前，5 条 `sourceDecision` 必须保持 `null`。

## 当前结论

当前 CBETA 路径不能直接用于可能商业化的蛋房正式内容包。CBETA 官方声明把数据库限定为个人或团体非营利用途；营利用途须事先取得 CBETA 与相应底本权利人的同意。默认许可是 CC BY-NC-SA 3.0 台湾，并要求节录、再传播或再加工时保留使用说明与版本信息。

推荐改走 **Wikisource 固定版本 + 明确许可履约 + 人工复核** 路线：5 段古代汉译文本可在中文维基文库找到对应页面；Wikimedia 使用条款允许合规的商业复用，但要求署名，并对修改或新增的复用文本适用 CC BY-SA 4.0 或兼容许可。公有领域原典与站点贡献/排版层应分开记录，不能只把 `rights` 写成 `public_domain` 就视为全部义务已经消失。

## 可选路径

| 路径 | 可执行性 | 主要义务与风险 | 建议 |
| --- | --- | --- | --- |
| A. 继续使用 CBETA | 需要外部授权 | 取得 CBETA 与相应底本权利人对蛋房发布方式的书面许可；保留版本和使用说明 | 不作为当前首选；未授权前不得批准 |
| B. 改用 Wikisource 固定版本 | 当前最可执行 | 固定 `oldid`；保留页面、贡献者历史、访问日期和许可；将复用原文与蛋房现代解释清楚分层；确认 CC BY-SA 义务的适用边界 | **推荐** |
| C. 依据公有领域影印本独立校录 | 可行但成本高 | 保存影印本馆藏、卷页/叶码和文件哈希；双人校勘；不得沿用 CBETA 行号、标点或校订成果 | 作为不采用 CC BY-SA 路线时的备选 |

## 推荐路线的逐条替代底本

以下链接固定到本次核查所见版本，避免后续页面改动悄然改变底本。

| 内容 ID | 原典与固定版本 | 对应证据 | 迁移时必须删除的 CBETA 依赖 |
| --- | --- | --- | --- |
| `gold-dependent-second-order-001` | [《緣起經》 oldid=2541193](https://zh.wikisource.org/w/index.php?title=%E7%B7%A3%E8%B5%B7%E7%B6%93&oldid=2541193) | “依此有故彼有，此生故彼生”；页面明确标示唐代作品属公有领域 | `CBETA 2026.R2`、T 册经号页行、CBETA URL |
| `gold-nonself-process-001` | [《雜阿含經（五十卷）》卷第 13 oldid=1517347](https://zh.wikisource.org/w/index.php?title=%E9%9B%9C%E9%98%BF%E5%90%AB%E7%B6%93%EF%BC%88%E4%BA%94%E5%8D%81%E5%8D%B7%EF%BC%89/%E5%8D%B7%E7%AC%AC_13&oldid=1517347) | 第三〇四經含“眼非我”及触缘生受的非我观察 | `CBETA 2026.R2`、T 册经号页行、CBETA URL |
| `gold-emptiness-naming-001` | [《中論》〈觀四諦品〉 oldid=1486397](https://zh.wikisource.org/w/index.php?title=%E4%B8%AD%E8%AB%96_(%E4%BD%9B%E6%95%99)/24&oldid=1486397) | 偈颂作“眾因緣生法，我說即是無……”，后续释文以“空”说明 | `CBETA 2026.R2`、T 册经号页行、CBETA URL，以及只由 CBETA 校注支持的“无＝空”表述 |
| `gold-impermanence-maintenance-001` | [《雜阿含經》卷第 11 oldid=38984](https://zh.wikisource.org/w/index.php?title=%E9%9B%9C%E9%98%BF%E5%90%AB%E7%B6%93/%E5%8D%B7%E7%AC%AC11&oldid=38984) | 第二七六經含油、炷、火、器与灯明的譬喻 | `CBETA 2026.R2`、T 册经号页行、CBETA URL |
| `gold-second-arrow-001` | [《雜阿含經》卷第 17 oldid=38972](https://zh.wikisource.org/w/index.php?title=%E9%9B%9C%E9%98%BF%E5%90%AB%E7%B6%93/%E5%8D%B7%E7%AC%AC17&oldid=38972) | 第四七〇經含“一毒箭，不被第二毒箭”与身受/心受区分 | `CBETA 2026.R2`、T 册经号页行、CBETA URL |

## 采用路径 B 时的实施合同

1. **固定来源**：每条 `url` 指向 `oldid`，`citation` 改为作品、卷/品、经号（如页面可核）和固定版本，不再出现 CBETA 册页行号。
2. **原文重录与校勘**：从固定页面重新录入原文；由另一人逐字复核繁简、异体字、标点和省略号位置。既有 CBETA 文本只能作差异提示，不能继续充当发布底本。
3. **分层权利说明**：原典年代、公有领域判断、Wikisource 页面版本、站点 CC BY-SA 4.0、贡献者历史链接和访问日期分别记录。不要用一个 `public_domain` 值概括所有层次。
4. **区分原文与产品解释**：`originalText` 只放固定底本可核文本；`modernNote`、主文、动作和支持文仍明确标为蛋房现代应用，避免让用户误以为产品判断是经文直述。
5. **提供归属入口**：正式包或应用内的轻量来源层应能打开完整来源、固定版本、页面历史与许可说明。若法律复核认为改编文本触发相同方式共享，应对相应文本提供 CC BY-SA 4.0 声明和可获取副本。
6. **人工决定**：完成文本差异报告、署名/许可清单和法律或来源审核后，才允许逐条填写 `sourceDecision`。路径选择本身不等于批准。

## 仍需人工确认的问题

1. 蛋房未来是否存在付费、广告、企业采购或其他商业发布可能；若不能排除，CBETA 非商业路径不能作为默认方案。
2. 产品准备如何展示 Wikisource 贡献者归属、固定版本与 CC BY-SA 4.0 许可文本。
3. 现代解释与引用原文在产品数据和界面中是否能构成清楚分离的集合；这一点需要针对实际发布形态做法律复核。
4. 《中論》“无＝空”的说明若不再引用 CBETA 校注，是否改写成仅依据 Wikisource 固定页面上下文可支持的表述，或另找可商用的校注依据。

## 本阶段门禁

- 5 条 `primaryDecision` 可继续保持 `keep`，但 5 条 `sourceDecision` 均保持 `null`。
- `gateStatus` 继续保持 `in_review`。
- 本文不授权编译进正式内容池、复制到 Android 资产、上传云端、联系权利方或发布。
- 向 CBETA 或其他机构发出授权询问属于外部行动，必须另行绑定收件方、询问内容和发送渠道后确认。

## 权威依据

- [CBETA 版权声明](https://archive2.cbeta.org/copyright.php)
- [中文维基文库版权方针](https://zh.wikisource.org/zh-hant/Wikisource:%E7%89%88%E6%AC%8A%E6%96%B9%E9%92%88)
- [中文维基文库版权信息全文](https://zh.wikisource.org/zh-hant/Wikisource:%E7%89%88%E6%AC%8A%E4%BF%A1%E6%81%AF/%E5%85%A8%E6%96%87)
- [Wikimedia Foundation 使用条款](https://foundation.wikimedia.org/wiki/Terms_of_Use)

## 下一步（需明确确认路径 B 后）

1. 只修改这 5 条 `source` 字段，生成 CBETA → Wikisource 的逐字差异报告。
2. 新增可机读的来源归属与许可清单，并补充校验测试，防止固定版本、许可或历史链接遗漏。
3. 重新生成审阅包；保持 `sourceDecision=null`，交给人工来源/法律审核。
4. 人工决定完成后，再单独评估是否移除 `source_check` 和推进门状态。
