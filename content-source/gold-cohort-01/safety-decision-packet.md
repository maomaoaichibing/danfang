# 蛋房黄金内容一期：安全决定包

> 复核日期：2026-10-11
>
> 前置 revision 2 提交：`a0e5192`
>
> 范围：`gold-nonself-process-001` revision 3，以及另外 2 条 revision 2 的 `safety_check` 候选。
>
> 边界：本文给出机器辅助的决定建议，不是临床意见，不替代具备适当能力的人工安全审核，也不修改 `review-register.json`。

## 决定标准

1. 蛋房是面向日常压力与轻度焦虑的低强度自助工具，不承担诊断、治疗或急性危险评估。
2. 因为当前产品采用随机、零选择的呈现方式，`randomSafe` 必须按“无法预先知道用户状态”评估，而不是只按理想使用场景评估。
3. 内向观察必须允许不参与、立即停止，并给出具体的外部定向动作。
4. 涉及现实危险时，练习必须停止，用户应转向现实中的可信支持、专业服务或所在地紧急服务。
5. 机器校验、测试通过和指南方向一致，均不能替代人工安全决定。

参考依据：

- WHO《[Doing What Matters in Times of Stress](https://www.who.int/publications/i/item/9789240003927)》将相关方法定位为应对压力的自助技能。
- WHO《[Psychological first aid: Guide for field workers](https://www.who.int/publications/i/item/9789241548205)》强调先检查安全与紧急需要，再连接现实支持。
- NHS Camden and Islington《[Coping with traumatic experiences](https://www.camdenandislingtontalkingtherapies.nhs.uk/camden-islington/problems-we-help-with/334-2/coping-with-traumatic-experiences/)》建议在闪回或解离迹象出现时，把注意转向环境中物体的颜色、形状和质地。
- NHS《[Where to get urgent help for mental health](https://www.nhs.uk/nhs-services/mental-health-services/where-to-get-urgent-help-for-mental-health/)》将无法维持自己或他人安全视为需要立即获得专业帮助的情形。

## 逐条决定建议

### `gold-nonself-process-001` · revision 3

- 主文：一个自我判词，常把数个变化中的过程压成一物。
- 动作：若愿意，把“我就是这样”拆成此刻的身体、感受、记忆和冲动；只看哪一项正在变化。
- 退出：若感到恍惚、不真实或更难受，立即停止，说出眼前3样东西和自己所在的位置。
- 已解决：加入“不参与”的选择；退出触发条件和外部定向动作已经具体化，不再依赖身边必须有人。
- 剩余缺口：现有引用指南支持外部定向，但不直接支持把佛学非我分析随机呈现给状态未知的用户。
- 机器建议：**needs_human_review**。保持 `safetyDecision=null`，等待具备适当能力的人工安全审核；审核完成前不进入随机池。

### `gold-safety-evidence-001` · revision 2

- 主文：想获得确定感，与判断当前是否安全，是两个不同任务。
- 动作：先问：你或他人是否可能受伤、当下是否难以维持安全；若否，再列出风险证据、安全证据和未知项。
- 退出：若答案为是，停止练习，联系可信的人、专业服务或当地紧急服务。
- 已解决：现实危险被放在证据练习之前；求助出口具体；没有使用风险分数替代安全判断。
- 剩余边界：所在地紧急服务的具体入口仍由未来本地化和危机路由承担，本条不应硬编码境外号码。
- 机器建议：**recommended_approved**。可由人工安全审核者将 `safetyDecision` 记为 `approved`。

### `gold-before-naming-001` · revision 2

- 主文：标签会组织经验；在命名之前，经验先以质感和变化出现。
- 动作：若愿意，观察十秒：感觉的位置、边界和变化；不适上升就立即停止。
- 退出：转向眼前物体，说出它的颜色、形状和质地；这不取消诊断和后续判断。
- 已解决：加入明确自愿性、立即停止条件和具体外部定向；保留语言、诊断与后续意义判断的有效性。
- 剩余边界：只能作为低强度短练习，不能被描述为对惊恐、创伤或解离的治疗。
- 机器建议：**recommended_approved**。可由人工安全审核者将 `safetyDecision` 记为 `approved`。

## 建议登记方案

| 内容 | 当前建议 | `safetyDecision` |
| --- | --- | --- |
| `gold-nonself-process-001` | revision 3 已完成，等待人工安全审核 | 保持 `null` |
| `gold-safety-evidence-001` | 人工批准 | `approved` |
| `gold-before-naming-001` | 人工批准 | `approved` |

即使按此方案登记，`gateStatus` 仍应保持 `in_review`：`gold-nonself-process-001` 的安全决定尚未完成，5 条佛学来源决定也仍未完成。该方案不授权编译进正式内容池、复制到 Android 资产、上传云端或发布。
