# 未发布候选：2026.11.29.1 internal-terms-cleared

这是正式包 `2026.10.03.1` 的本地清理副本，只删除了 196 条音频中含内部用语的 `content.lead` 和 `content.modernNote`。版本号和 packId 已改为候选值，避免与线上包混淆。

不要把本文件发布到生产 content 服务，也不要改生产 manifest。若要上线，须由产品负责人核定风险边界文案（删除 modernNote 后审计会出现 `missing_risk_boundary` warning），并走已授权的正式发布流程。详见 `docs/operations/danfang-content-formalization-2026-11-29.md`。
