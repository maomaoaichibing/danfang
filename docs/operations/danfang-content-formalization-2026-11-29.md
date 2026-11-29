# 蛋房内容正式化记录（2026-11-29）

本文只记录仓库与生产内容的核对结果、已纳入仓库的文件，以及仍须人工决定的事项。不改变生产 manifest，不上传媒体，不创建云端账号。

## 1. 生产现状（2026-11-29 实测）

- 生产 manifest：`https://content.danfang.bsl.xn--fiqs8s/v1/manifest.json`
- `contentVersion`：`2026.10.03.1`
- `minAppVersion`：3
- `packUrl`：`https://content.danfang.bsl.xn--fiqs8s/v1/packs/2026.10.03.1.json`
- `sha256`：`6750ddfb2df0d68c718b2a17d47ab796bce49b3b4c2135229fddb869671d5cfe`
- `publishedAt`：`2026-10-02T22:33:00.013776+00:00`（UTC）
- 正式包：`packId=danfang-cn-2026-10-03-01`，schema 3，256 条全部 enabled 且 randomSafe：呼吸 10、文字 50、音频 196、视频 0
- 每日池：3–7 条，`formatWeights` 呼吸 25 / 文字 45 / 音频 15 / 视频 0，呼吸最多 1 条
- 上述 sha256 与公网 pack 字节、仓库内现已提交的 `contracts/bundled/initial-pack.v3.json` 三者一致

### 媒体主机与 HTTP Range

- 正式包 196 条音频、13 个独立 m4a，全部为  
  `https://danfang-media-1392341443.cos.ap-beijing.myqcloud.com/production/audio/<sha256>.m4a`
- 2026-11-29 对这 13 个对象做 HEAD：均为 HTTP 200、`Content-Type: audio/mp4`、`Accept-Ranges: bytes`
- 对 COS 抽样 Range 请求返回 HTTP 206，AVPlayer 可按 clipStartMs 起播
- 旧内置包曾使用 `https://bsl.xn--fiqs8s/gongzhen-content/audio/...`。该主机忽略 Range，把完整对象以 HTTP 200 返回。AVPlayer 会失败（CoreMedia -12939 / AVFoundation -11850）。**当前生产 pack 已不再使用这条媒体路径。**
- 内容域名 `content.danfang.bsl.xn--fiqs8s` 只提供 manifest/pack JSON，不承担媒体 Range。本次未改 nginx，也未上传 COS。

### 与两条工作树的对照（纳入本分支之前）

| 副本 | 版本 / packId | 条目 | 音频 URL |
| --- | --- | --- | --- |
| 已提交主线 `codex/danfang-content-v2` @ `fdb233b` 的内置包 | `2026.09.29.2` / `danfang-cn-2026-09-29-02` | 199（呼吸 1、文字 1、占位视频 1、音频 196） | 旧 `bsl.../gongzhen-content/audio/`，不支持 Range |
| Android 诊断工作树中**未提交**的 `contracts/bundled/initial-pack.v3.json` | `2026.10.03.1` / `danfang-cn-2026-10-03-01` | 256 | COS；与生产 pack **字节级相同** |
| iOS PR `cursor/ios-app-ee3d` @ `8cce5a3` 的内置包 | 仍为 `2026.09.29.2` / 199 条（含 `cdn.example.com` 占位视频） | 199 | 仅把 196 条音频改写到 COS；**不是**正式 256 条包 |
| 生产 manifest 指向的 pack | `2026.10.03.1` | 256 | COS |

因此：Android 诊断树里那份未提交内置包是已经对好的正式包，可以安全纳入主线合约；但诊断树里还有大量客户端改动（字体、界面、真实域名默认值等），本分支**只吸收这份与生产一致的内置包**，不搬运、不覆盖其他未提交文件。iOS PR 未合并，也未在本分支改动。

仓库里已有测试 `test_production_audit_is_bound_to_exact_formal_pack_and_regenerates`，要求内置包 sha256 正是 `6750ddfb...`、256 条、版本 `2026.10.03.1`。在本次替换之前，主线内置包仍是旧的 `2026.09.29.2`，该测试在 `fdb233b` 上本来就会失败。把正式包纳入内置文件，是在补上早已写进测试与审计目录的正式状态。

## 2. 正式包审计分类（针对生产 `2026.10.03.1`，inputSha256 同上）

记录见 `content-source/catalog-audits/production-2026.10.03.1/`（toolVersion `catalog-audit/1`）：**1018 个 blocker，43 个 warning**。不是 256 条都不可用，而是同一类问题在 196 条音频上重复出现。

### Blocker（1018）

| 代码 | 条数 | 范围 | 说明 | 本轮是否改生产/内置正文 |
| --- | ---: | --- | --- | --- |
| `internal_term_visible` | 588 | 全部 196 条音频 | 命中内部用语：`content.lead` 均为同一句「北小河 · 佛经解释」（196）；`content.modernNote` 均为同一句「解释音频来自北小河同版本内容目录。」（其中「北小河」196 + 「同版本内容目录」196）。标题、正文、逐字稿未命中。 | 未改已发布包。见第 3 节候选清理 |
| `source_missing_citation` | 196 | 全部音频 | `source.citation` 缺失 | 否。不能编造出处 |
| `source_missing_original_text` | 196 | 全部音频 | `source.originalText` 缺失 | 否。不能编造原文 |
| `source_missing_https_url` | 38 | 38 条文字（conditions / emptiness / grasping / impermanence / nonself） | `source.url` 为 null；title、citation、originalText 已有 | 否。不能代填来源 URL |

### Warning（43）

- `near_duplicate_copy` 27
- `absolute_language` 9（如逐字稿中的「必须」）
- `duplicate_action_copy` 2（审计条目里按组列出）
- `copy_too_short` 1
- 供给集中度 4：`format_concentration`（音频 196/256）、`method_concentration`（eastern_thought 234/256）、`state_concentration`（rumination 221/256）、`theme_concentration`（audio_player 196/256）

主界面产品规则是音频只展示播放和标题。iOS 已按标题过滤内部用语，且不渲染 lead。Android 已提交的 `AudioMoment` 仍会在主界面渲染 `lead`，打开「文字稿与出处」还会渲染 `modernNote`；诊断树里未提交的界面改动已改为主界面只保留标题和播放。这些客户端改动不在本分支。

## 3. 已在本分支落地的仓库变更

- 将 `contracts/bundled/initial-pack.v3.json` 替换为生产正式包，sha256 `6750ddfb2df0d68c718b2a17d47ab796bce49b3b4c2135229fddb869671d5cfe`，与线上一致。
- 新增**未发布**候选 `contracts/candidates/danfang-2026.11.29.1.internal-terms-cleared.v3.json`：在正式包副本上删除 196 条音频的 `content.lead` 与 `content.modernNote`，并改用候选版本号 `2026.11.29.1` / `packId=danfang-cn-2026-11-29-01-candidate`，避免和线上包混淆。
- 对该候选重跑 `catalog-audit`（`--fail-on never`），结果在 `content-source/catalog-audits/candidate-2026.11.29.1-internal-terms-cleared/`：`internal_term_visible` 降为 0；blocker 剩 430（196 citation + 196 originalText + 38 https url）；同时出现 196 条 warning `missing_risk_boundary`（媒体项需要 modernNote/风险边界，但不能再用内部用语填充）。**候选不得发布，除非产品负责人批准文案并走既有发布流程。**
- 补充测试：正式内置包音频 URL 必须落在 COS `production/audio/`，且不得再使用 `gongzhen-content`。

## 4. 金样本现状（未改登记表）

路径：`content-source/gold-cohort-01/review-register.json`

- `gateStatus=in_review`，30 条 `primaryDecision=keep`，审核角色均为「产品负责人」
- 全部 30 条的 `sourceDecision`、`safetyDecision` 仍为 `null`；本轮**没有填写、也没有把 gate 标成通过**
- `source_check` 且 `sourceReviewRequired=true`（5 条，均在 `01-buddhist-analysis.json`）：
  - `gold-dependent-second-order-001`
  - `gold-nonself-process-001`（同时带 `safety_check`）
  - `gold-emptiness-naming-001`
  - `gold-impermanence-maintenance-001`
  - `gold-second-arrow-001`
- 仅 `safety_check`（2 条）：
  - `gold-safety-evidence-001`（`02-epistemic-calibration.json`）
  - `gold-before-naming-001`（`03-phenomenology-attention.json`）
- 其余 23 条无 flags，但来源/安全决定同样为空，按 README：不能用自动校验替代人工编辑、安全审核或佛典来源审核

## 5. 云端发布身份隔离（只记录，未操作）

`docs/operations/danfang-production-preflight.md` 仍写明：独立 CVM、独立内容域名、独立 COS bucket 已建立，但**专用发布身份隔离未完成**；控制台曾见既有子账号携带全局 `QCloudResourceFullAccess`，不能声称写权限已与其他业务隔离。正式上传前需要蛋房专用发布身份，并在本桶对跨业务身份做桶级显式拒绝。本轮没有创建账号、没有写入凭据、没有改生产 manifest、没有上传对象。

说明：preflight 中部分较早期的「COS 尚无这些对象 / 未做 Range 读回」记录，已被 2026-11-29 的公网读回证据更新（见第 1 节）。历史文档未在本轮整篇改写。

## 6. 必须由用户决定的事项

1. 是否批准将带内部用语的正式包 `2026.10.03.1` 继续作为线上内容（客户端过滤），或批准发布清理后的新版本；若发布，风险边界 `modernNote` 要用哪句**不含内部用语**的核定文案。
2. 196 条音频是否补 `source.citation` 与 `source.originalText`，以及如何分层标注原典 / 释义 / 编辑解释。
3. 38 条文字的 `source.url` 补成哪条权威 HTTPS 链接（例如固定版 Wikisource / CBETA 页）。
4. 金样本 30 条的 `sourceDecision`、`safetyDecision`，以及 `gateStatus` 是否仍保持 `in_review`。
5. 审计 warning（近重复、绝对化措辞、供给集中度）是否要在后续内容版本处理。
6. iOS PR #1 是否在合并前把内置包从旧的 `2026.09.29.2` 对齐到正式 `2026.10.03.1`（远程刷新已能拉到正式包；内置包仍是 199 条旧目录）。
7. 专用发布身份与桶级隔离何时做；在此之前不要把新包推到生产。

## 7. 建议的下一步

先不要上新功能。在用户完成第 6 节中与文案、出处、金样本有关的决定后，再考虑：补双端上架缺口，然后真机收口。若批准发布清理包，必须使用已授权的正式发布流程，并先完成发布身份隔离。
