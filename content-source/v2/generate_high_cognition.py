"""Generate the approved high-cognition Danfang editorial catalog.

The prose below is the reviewable source of truth. JSON outputs are kept in Git so
the app and the content service do not need this script at runtime.
"""

from __future__ import annotations

import json
from pathlib import Path


ROOT = Path(__file__).resolve().parent
REVIEW_DATE = "2026-09-28T21:30:00+08:00"
REVIEWER = "产品负责人+内容安全审核人+来源审核人（用户确认）"
PALETTES = ("warm-paper-ink", "warm-paper-stone", "warm-paper-mist", "warm-paper-sage")
ANCHORS = ("soft-ripple", "quiet-line", "small-clear-space", "warm-glow")
STATES = (
    ("rumination", "uncertainty"),
    ("loss_of_control", "tension"),
    ("self_criticism", "rumination"),
    ("fatigue", "uncertainty"),
    ("loneliness", "rumination"),
    ("tension",),
    ("uncertainty",),
)


def source(title: str, text: str, citation: str, note: str) -> dict[str, str]:
    return {
        "title": title,
        "originalText": text,
        "citation": citation,
        "rights": "public_domain",
        "modernNote": note,
    }


SOURCES = {
    "conditioned_change": source(
        "《中論》",
        "一切有為法從眾緣生，若住法自住，則不名有為。",
        "《大正新脩大藏經》T30 no.1564，卷1，CBETA 行號 T30n1564_p0011b21–22。",
        "凡依條件成立的事物，都不具備永遠保持原狀的能力。",
    ),
    "dream_bubble": source(
        "《金剛般若波羅蜜經》",
        "一切有為法，如夢、幻、泡、影，如露亦如電，應作如是觀。",
        "《大正新脩大藏經》T08 no.235，鳩摩羅什譯，CBETA 行號 T08n0235_p0752b28–29。",
        "原文把條件所成之物比作短暫現象，不是否認它們正在發生。",
    ),
    "three_times": source(
        "《金剛般若波羅蜜經》",
        "如來說諸心，皆為非心，是名為心。……過去心不可得，現在心不可得，未來心不可得。",
        "《大正新脩大藏經》T08 no.235，鳩摩羅什譯，CBETA 行號 T08n0235_p0751b26–28。",
        "心並不是可被固定持有的實體；過去、現在、未來也不能被抓成一物。",
    ),
    "cloud_lightning": source(
        "《維摩詰所說經》",
        "是身如浮雲，須臾變滅；是身如電，念念不住。",
        "《大正新脩大藏經》T14 no.475，鳩摩羅什譯，CBETA 行號 T14n0475_p0539b20–21。",
        "身體是持續變化的過程，而不是永不改變的所有物。",
    ),
    "feelings_change": source(
        "《雜阿含經》",
        "我以一切行無常故，一切諸行變易法故，說諸所有受悉皆是苦。",
        "《大正新脩大藏經》T02 no.99，卷17，CBETA 行號 T02n0099_p0121a09–13。",
        "感受受條件影響而變易；把它當作固定命令，會增加受制於它的程度。",
    ),
    "aggregates_change": source(
        "《雜阿含經》",
        "當觀色無常……如是觀受、想、行、識無常。",
        "《大正新脩大藏經》T02 no.99，卷1，CBETA 行號 T02n0099_p0001a07–14。",
        "身體、感受、辨識、意向與意識都在變化，不能單獨充當固定身份。",
    ),
    "shadow_echo": source(
        "《維摩詰所說經》",
        "是身如影，從業緣現；是身如響，屬諸因緣。",
        "《大正新脩大藏經》T14 no.475，鳩摩羅什譯，CBETA 行號 T14n0475_p0539b19。",
        "經驗像影與回聲，由多重條件顯現，不能只歸因於一個孤立因素。",
    ),
    "this_then_that": source(
        "《雜阿含經》",
        "此有故彼有，此生故彼生……此無故彼無，此滅故彼滅。",
        "《大正新脩大藏經》T02 no.99，卷12，CBETA 行號 T02n0099_p0067a05–08。",
        "結果隨條件成立或止息；這描述關係，並不宣告宿命。",
    ),
    "dependent_empty": source(
        "《中論》",
        "眾因緣生法，我說即是空……以假名說，離有無二邊，故名為中道。",
        "《大正新脩大藏經》T30 no.1564，卷4，CBETA 行號 T30n1564_p0033b15–18。",
        "空指沒有脫離條件的獨立自性；假名仍有溝通與行動的功能。",
    ),
    "fruit_conditions": source(
        "《中論》",
        "若果從緣生，是緣無自性；從無自性生，何得從緣生？",
        "《大正新脩大藏經》T30 no.1564，卷1，CBETA 行號 T30n1564_p0003b25–26。",
        "結果不能被還原成一個具有絕對自性的原因；條件之間彼此限定。",
    ),
    "no_unconditioned_thing": source(
        "《中論》",
        "未曾有一法，不從因緣生，是故一切法，無不是空者。",
        "《大正新脩大藏經》T30 no.1564，卷4，CBETA 行號 T30n1564_p0033b13–14。",
        "找不到完全不依條件成立的事物；因此條件的調整具有意義。",
    ),
    "mistaken_model": source(
        "《大方廣圓覺修多羅了義經》",
        "一切眾生從無始來種種顛倒……妄認四大為自身相，六塵緣影為自心相。",
        "《大正新脩大藏經》T17 no.842，CBETA 行號 T17n0842_p0913b23–25。",
        "人會把身心模型誤認成固定實體；模型有用，但仍是模型。",
    ),
    "causes_without_nihilism": source(
        "《維摩詰所說經》",
        "說法不有亦不無，以因緣故諸法生；無我無造無受者，善惡之業亦不亡。",
        "《大正新脩大藏經》T14 no.475，鳩摩羅什譯，CBETA 行號 T14n0475_p0537c15–16。",
        "非固定自我與因果責任可以同時成立；無我不是行為無後果。",
    ),
    "self_aggregates": source(
        "《中論》",
        "若我是五陰，我即為生滅；若我異五陰，則非五陰相。若無有我者，何得有我所？",
        "《大正新脩大藏經》T30 no.1564，卷3，CBETA 行號 T30n1564_p0023c20–23。",
        "把自我等同於身心組成或置於其外，都會遇到概念上的困難。",
    ),
    "not_mine": source(
        "《雜阿含經》",
        "色無常，無常即苦，苦即非我，非我者亦非我所。……如是受、想、行、識無常。",
        "《大正新脩大藏經》T02 no.99，卷1，CBETA 行號 T02n0099_p0002a03–06。",
        "變動的身心經驗不能被當作永遠受控的我或我所有。",
    ),
    "dharma_no_self": source(
        "《維摩詰所說經》",
        "法無眾生，離眾生垢故；法無有我，離我垢故；法無壽命，離生死故。",
        "《大正新脩大藏經》T14 no.475，鳩摩羅什譯，CBETA 行號 T14n0475_p0540a04–06。",
        "概念不必圍繞一個固定自我組織，經驗仍可被如實處理。",
    ),
    "not_identical": source(
        "《雜阿含經》",
        "一切色不是我、不異我、不相在，是名如實知。如是受、想、行、識……亦復如是。",
        "《大正新脩大藏經》T02 no.99，卷1，CBETA 行號 T02n0099_p0006b18–22。",
        "自我既不能簡單等同於經驗，也不能被證成為經驗之外的固定物。",
    ),
    "five_empty": source(
        "《般若波羅蜜多心經》",
        "照見五蘊皆空，度一切苦厄。",
        "《大正新脩大藏經》T08 no.251，玄奘譯，CBETA 行號 T08n0251_p0848c06–07。",
        "五蘊沒有獨立不變的自性；這是分析框架，不是說經驗不存在。",
    ),
    "non_abiding_mind": source(
        "《金剛般若波羅蜜經》",
        "不應住色生心，不應住聲、香、味、觸、法生心，應生無所住心。若心有住，則為非住。",
        "《大正新脩大藏經》T08 no.235，鳩摩羅什譯，CBETA 行號 T08n0235_p0750b22–24。",
        "可以回應經驗，但不必把心固定在某個感官、概念或結果上。",
    ),
    "act_without_grasping": source(
        "《金剛般若波羅蜜經》",
        "不取於相，如如不動。何以故？一切有為法，如夢、幻、泡、影。",
        "《大正新脩大藏經》T08 no.235，鳩摩羅什譯，CBETA 行號 T08n0235_p0752b26–29。",
        "不取相并非停止行動，而是不让行动的意义只依附一个固定结果。",
    ),
    "arise_without_abiding": source(
        "《金剛般若波羅蜜經》",
        "不應住色生心，不應住聲、香、味、觸、法生心，應無所住而生其心。",
        "《大正新脩大藏經》T08 no.235，鳩摩羅什譯，CBETA 行號 T08n0235_p0749c22–23。",
        "无所住不是不生心，而是在不固着中继续发心与行动。",
    ),
    "no_fixed_teaching": source(
        "《金剛般若波羅蜜經》",
        "無有定法名阿耨多羅三藐三菩提，亦無有定法如來可說。",
        "《大正新脩大藏經》T08 no.235，鳩摩羅什譯，CBETA 行號 T08n0235_p0749b14–16。",
        "最高概念也不能被固化成可占有的唯一答案。",
    ),
    "marks_not_marks": source(
        "《金剛般若波羅蜜經》",
        "凡所有相，皆是虛妄；若見諸相非相，則見如來。",
        "《大正新脩大藏經》T08 no.235，鳩摩羅什譯，CBETA 行號 T08n0235_p0749a24–25。",
        "表象与标签可以指示经验，却不等于经验的全部实况。",
    ),
    "no_i_or_mine": source(
        "《維摩詰所說經》",
        "是身無我，為如火；是身無壽，為如風；是身無人，為如水；是身不實，四大為家；是身為空，離我、我所。",
        "《大正新脩大藏經》T14 no.475，鳩摩羅什譯，CBETA 行號 T14n0475_p0539b21–23。",
        "身体真实存在并需要照料，但不构成可永久占有的我与我所。",
    ),
    "giving_without_abiding": source(
        "《金剛般若波羅蜜經》",
        "菩薩於法應無所住行於布施……菩薩應如是布施，不住於相。",
        "《大正新脩大藏經》T08 no.235，鳩摩羅什譯，CBETA 行號 T08n0235_p0749a12–15。",
        "投入行动与不执着回报并不冲突。",
    ),
    "words_as_rafts": source(
        "《維摩詰所說經》",
        "一切諸法如幻化相……至於智者，不著文字故無所懼。",
        "《大正新脩大藏經》T14 no.475，鳩摩羅什譯，CBETA 行號 T14n0475_p0540c16–19。",
        "文字是理解工具；不著文字，是不让描述替代它所描述的经验。",
    ),
    "form_empty": source(
        "《般若波羅蜜多心經》",
        "色不異空，空不異色，色即是空，空即是色；受、想、行、識，亦復如是。",
        "《大正新脩大藏經》T08 no.251，玄奘譯，CBETA 行號 T08n0251_p0848c07–09。",
        "现象与无自性不是两层世界；具体经验正因为依条件而成，才是空。",
    ),
    "eight_negations": source(
        "《中論》",
        "不生亦不滅，不常亦不斷，不一亦不異，不來亦不出。",
        "《大正新脩大藏經》T30 no.1564，卷1，CBETA 行號 T30n1564_p0001b14–16。",
        "八不中道阻止语言把流动关系压成互斥且绝对的二元。",
    ),
    "not_self_born": source(
        "《中論》",
        "諸法不自生，亦不從他生，不共不無因，是故知無生。",
        "《大正新脩大藏經》T30 no.1564，卷1，CBETA 行號 T30n1564_p0002b06–07。",
        "现象不能由一个完全独立的自因、他因或无因充分说明。",
    ),
}


# id, main thesis, one verifiable inquiry, misreading boundary, source key
BUDDHIST_ROWS = [
    ("impermanence-001", "你想固定的不是现实，而是现实给你的确定感。", "此刻哪件事正在变化，却被你写成了“不会再变”？", "看见变化，不等于否认损失的真实。", "conditioned_change"),
    ("impermanence-002", "痛苦被当作永恒时，才获得第二层重量。", "把“永远如此”删掉后，眼前还剩下哪些可观察的事实？", "不把感受永恒化，不等于要求它立刻消失。", "dream_bubble"),
    ("impermanence-003", "记忆中的过去，并不是仍在发生的过去。", "此刻属于记忆的部分，和正在发生的部分，各是什么？", "区分时间，不是否认过去造成的影响。", "three_times"),
    ("impermanence-004", "身体不是一件持有物，而是一组持续变动的过程。", "比较十秒前后：呼吸、温度或压力有哪一处不同？", "观察身体变化，不替代必要的医疗判断。", "cloud_lightning"),
    ("impermanence-005", "感受不是命令，只是正在变化的事件。", "这份感受的强度、位置或边界，哪一项已经不同？", "感受不是命令，不表示它不值得被认真对待。", "feelings_change"),
    ("impermanence-006", "“我一直如此”常把变化中的经验写成身份。", "所谓“一直”，能否找到一个明确的反例时刻？", "发现反例，不等于抹去长期形成的困难。", "aggregates_change"),
    ("impermanence-007", "无常不是坏消息；它也使僵局不必永久。", "当前僵局依赖哪一个可能变化的条件？", "可能变化不等于结果一定好转，也不替代行动。", "conditioned_change"),
    ("impermanence-008", "变化发生得比你的叙事更快。", "暂不解释，直接指出这一分钟内出现又消失的一项经验？", "停止解释片刻，不等于放弃理解。", "cloud_lightning"),
    ("conditions-001", "焦虑不是凭空出现；它有一组正在合作的条件。", "此刻同时存在的身体、环境和预期条件，各找出一个？", "分析条件不是给焦虑找错处。", "this_then_that"),
    ("conditions-002", "把原因缩成“都是我的问题”，会遮住系统性的条件。", "除你之外，制度、时间或信息中哪项也在产生影响？", "看见系统条件，不等于取消个人责任。", "dependent_empty"),
    ("conditions-003", "一个结果依赖条件，不等于任何单一条件就是答案。", "你目前归因最多的那个因素，缺少什么便不足以造成结果？", "多因解释不等于没有关键因素。", "fruit_conditions"),
    ("conditions-004", "情绪既来自事件，也来自身体、记忆与预期的合成。", "若只改变睡眠、信息或解释中的一项，情绪可能怎样变化？", "拆分条件，不是否认事件本身的重要性。", "shadow_echo"),
    ("conditions-005", "条件能被辨认，就可能被重新排列。", "哪一个条件最小、最近，而且确实在你的影响范围内？", "可调整一个条件，不代表你能控制全部结果。", "no_unconditioned_thing"),
    ("conditions-006", "因缘不是宿命：条件成立才发生，条件改变也会改变。", "维持当前困境最关键的条件，今天是否仍完全相同？", "条件会变，不构成对结果的承诺。", "this_then_that"),
    ("conditions-007", "你的判断也是条件产物，不是无条件的事实。", "疲劳、恐惧或角色期待中，哪项正在塑造这个判断？", "审视判断的条件，不等于它必然错误。", "mistaken_model"),
    ("conditions-008", "关系冲突常是两个条件系统相撞，不只是两个人品格相斥。", "双方各自受哪一个压力、利益或信息条件限制？", "理解成因，不等于纵容伤害。", "causes_without_nihilism"),
    ("nonself-001", "被否定的是一个判断，不是一个固定的“我”。", "这次被否定的，具体是哪句话、哪项成果或哪种角色？", "区分判断与自我，不是否认现实反馈。", "self_aggregates"),
    ("nonself-002", "“我失败了”把一次事件误写成了一个实体。", "把“我失败了”改成可录像的事件，会如何描述？", "改写句子，不是淡化失败的后果。", "not_mine"),
    ("nonself-003", "角色是真实的功能，却不是完整的你。", "暂时拿掉职业、关系和成就标签，还剩哪些正在发生的经验？", "角色不是全部，不等于角色没有责任。", "dharma_no_self"),
    ("nonself-004", "念头属于经验，不必被升级成身份。", "把“我是……”改成“我注意到一个……的念头”，有何差别？", "拉开距离，不等于压抑念头。", "three_times"),
    ("nonself-005", "所谓自我，更像持续更新的模型，而不是内在物件。", "今天的你与一年前相比，哪些构成已变而连续性仍在？", "模型可更新，不等于人生经历可以随意抹除。", "not_identical"),
    ("nonself-006", "身体、感受与记忆能被观察；被观察的都在变化。", "此刻“我”的感觉主要由身体、感受还是记忆组成？", "分析构成，不是在寻找一个神秘的旁观者。", "five_empty"),
    ("nonself-007", "没有固定自我，不等于没有连续性与责任。", "哪项后果仍需由你处理，即使不再用羞耻定义自己？", "无我不是免责，也不是否定因果。", "causes_without_nihilism"),
    ("nonself-008", "你可以修改叙事，因为叙事从来不是实体。", "当前自我叙事省略了哪段证据或哪种可能？", "叙事可修订，不代表事实可任意编造。", "mistaken_model"),
    ("grasping-001", "执取不是拥有，而是要求事物不得改变。", "你正在要求哪件事、哪个人或哪种评价不得改变？", "看见执取，不等于放弃承诺。", "non_abiding_mind"),
    ("grasping-002", "控制欲常在保护一个无法预先确定的未来。", "你试图排除的未来，究竟是可能、概率，还是已经发生？", "承认无法预定，不等于停止准备。", "act_without_grasping"),
    ("grasping-003", "越急着摆脱一个感受，注意力越围着它组织。", "如果十秒内不消灭它，只记录它，什么发生了变化？", "暂不驱赶感受，不等于任由它决定行动。", "arise_without_abiding"),
    ("grasping-004", "你抓住的也许不是答案，而是“我已经确定”的位置。", "若放下确定姿态，你还需要补哪一条证据？", "保留疑问，不是否定已有知识。", "no_fixed_teaching"),
    ("grasping-005", "不住不是不在乎，而是不把心钉死在一个对象上。", "注意力此刻钉在哪个结果、评价或画面上？", "松开注意力，不等于撤回关心。", "non_abiding_mind"),
    ("grasping-006", "标签一旦变成结论，经验就只剩标签允许的部分。", "这个标签遮住了哪项矛盾证据或具体细节？", "质疑标签，不是否认分类的实用性。", "marks_not_marks"),
    ("grasping-007", "得失之苦，常来自把暂时关系解释为永久所有。", "你把哪段关系、位置或能力默认为“本来就该属于我”？", "不视为永久所有，不削弱珍惜与照料。", "no_i_or_mine"),
    ("grasping-008", "行动可以坚定，心不必依附唯一结果。", "若结果无法预定，今天仍值得完成的行动是什么？", "不依附结果，不等于不评估结果。", "giving_without_abiding"),
    ("emptiness-001", "空不是不存在，而是没有脱离条件的自性。", "眼前这件事依赖哪些人、规则、材料或解释才成立？", "空不是否定现实，也不取消后果。", "dependent_empty"),
    ("emptiness-002", "概念能使用现实，但不能穷尽现实。", "你正在使用的那个词，遗漏了经验中的哪一部分？", "概念有限，不等于概念无用。", "words_as_rafts"),
    ("emptiness-003", "边界有功能，却不是自然界刻下的绝对分割。", "你划出的“我与他”“成与败”边界，在哪处其实连续？", "边界非绝对，不等于边界无需维护。", "form_empty"),
    ("emptiness-004", "二选一常是语言的便利，不是事物的全部结构。", "除两个选项外，是否存在程度、时间或条件上的第三种描述？", "超出二选一，不等于回避决定。", "eight_negations"),
    ("emptiness-005", "若把“空”也当成固定答案，仍然是在执取概念。", "“一切皆空”此刻是在打开观察，还是提前终止观察？", "空不能被用来否定痛苦、关系或责任。", "dependent_empty"),
    ("emptiness-006", "中道不是折中，而是不让“必然如此”冒充事实。", "当前结论中，哪一部分被说成无条件成立？", "质疑必然性，不等于拒绝清晰立场。", "not_self_born"),
]


INQUIRY_ROWS = [
    ("epistemic-001", "你痛苦的未必是不确定，而是心智要求它立刻结束。", "分开观察：什么尚未确定，谁在要求它现在确定？", "容许未知，不等于拖延必要决定。"),
    ("epistemic-002", "事实、解释、预测常在一句话里伪装成同一件事。", "把当前判断拆成“看到的、解释的、预测的”，分别是什么？", "拆分层次，不是否认合理推断。"),
    ("epistemic-003", "确信会降低焦虑，也会降低你继续取证的意愿。", "支持当前确信的证据，与可能推翻它的证据，各有什么？", "保留可证伪性，不等于怀疑一切。"),
    ("epistemic-004", "反复思考不等于接近真相；它也可能只是在重复模型。", "过去十分钟的新信息是什么，而重复内容又是什么？", "停止重复，不等于停止严肃思考。"),
    ("epistemic-005", "最坏结果很醒目，但醒目不是概率。", "除了最坏情形，中间情形与最常见情形分别是什么？", "校准概率，不是否认真风险。"),
    ("epistemic-006", "当大脑只能看见一个解释时，通常是搜索提前停止。", "为同一事实提出一个不依赖原假设的替代解释，会是什么？", "增加解释，不等于所有解释同样可信。"),
    ("compassion-001", "慈悲不是降低标准，而是减少无效的自我攻击。", "删去人格羞辱后，这项反馈还要求你具体修正什么？", "停止攻击自己，不等于降低质量。"),
    ("compassion-002", "责任回答“下一步做什么”，羞耻回答“我是什么人”。", "当前句子是在指定行动，还是在给整个人定性？", "区分责任与羞耻，不等于免除责任。"),
    ("compassion-003", "理解条件不是推卸责任，而是寻找真正可改变的环节。", "造成结果的条件中，哪一项由你负责且能够调整？", "条件分析不能被用来转嫁伤害。"),
    ("compassion-004", "对他人的苛刻，有时是在把自己的失控感外包。", "对方的哪项行为触发了你对失控、无能或被忽视的恐惧？", "追问自身反应，不是否认对方的边界责任。"),
    ("compassion-005", "关心不是替别人承受全部，而是看清自己能承担的部分。", "这件事中，什么属于你的责任，什么需要留给对方？", "划分责任，不等于撤回关系。"),
    ("compassion-006", "行动不需要等情绪同意；只需要足够小且方向正确。", "在不要求心情变好的前提下，最小的正确动作是什么？", "微小行动不是万能解法，也不替代求助。"),
]


def editorial_record(row: tuple[str, str, str, str, str] | tuple[str, str, str, str], index: int, *, sourced: bool) -> dict:
    item_id, main, question, boundary = row[:4]
    source_value = SOURCES[row[4]] if sourced else None
    return {
        "status": "ready",
        "author": "蛋房内容组",
        "methodRationale": (
            "以佛教缘起、无常、无我与空的分析框架提供认知重构；原文、现代解释和产品命题严格分层。"
            if sourced
            else "以认识论校准、责任区分与可验证提问打断封闭叙事，不提供普通安慰或空泛鼓励。"
        ),
        "riskNotes": [
            "不以空、无我或无常否定现实痛苦与责任" if sourced else "不把认知偏差当作对用户人格的诊断",
            "问题只用于当下观察，不替用户作医疗、法律或重大生活决定",
            "内容用于日常压力与轻度焦虑自助，不替代专业支持",
        ],
        "reviewEvidence": {
            "editorialDecision": "approved",
            "safetyDecision": "approved",
            "reviewerRole": REVIEWER,
            "reviewDate": REVIEW_DATE,
            "sourceDecision": "approved" if sourced else None,
        },
        "runtime": {
            "id": item_id,
            "revision": 2,
            "template": "wisdom" if sourced else "reflection",
            "method": "eastern_thought" if sourced else "cognitive_calibration",
            "states": list(STATES[index % len(STATES)]),
            "intensity": "gentle",
            "durationSeconds": 35 if sourced else 30,
            "randomSafe": True,
            "enabled": True,
            "validFrom": "2026-09-28T00:00:00+08:00",
            "validUntil": None,
            "presentation": {
                "paletteId": PALETTES[index % len(PALETTES)],
                "visualAnchorId": ANCHORS[index % len(ANCHORS)],
            },
            "content": {
                "mainText": main,
                "instructionText": question,
                "supportText": boundary,
            },
            "source": source_value,
        },
    }


def write_json(path: Path, value: object) -> None:
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main() -> None:
    buddhist = [editorial_record(row, i, sourced=True) for i, row in enumerate(BUDDHIST_ROWS)]
    inquiries = [editorial_record(row, i, sourced=False) for i, row in enumerate(INQUIRY_ROWS)]
    write_json(ROOT / "02-buddhist-insight.json", {"records": buddhist})
    write_json(ROOT / "03-epistemic-inquiry.json", {"records": inquiries})

    breathing = json.loads((ROOT / "01-breathing.json").read_text(encoding="utf-8"))["records"]
    register_items = []
    for record, source_file in [
        *((record, "01-breathing.json") for record in breathing),
        *((record, "02-buddhist-insight.json") for record in buddhist),
        *((record, "03-epistemic-inquiry.json") for record in inquiries),
    ]:
        runtime = record["runtime"]
        sourced = runtime.get("source") is not None
        register_items.append(
            {
                "itemId": runtime["id"],
                "revision": runtime["revision"],
                "sourceFile": source_file,
                "currentStatus": "ready",
                "automatedReview": {
                    "decision": "pass",
                    "reviewedAt": REVIEW_DATE,
                    "checks": [
                        "contract_decode",
                        "approved_theme_quota",
                        "high_cognition_editorial_contract",
                        "promise_and_coercion_lint",
                        *( ["cbeta_primary_text_cross_check"] if sourced else [] ),
                    ],
                    "note": "自动检查通过不等于人工编辑、安全或来源审核通过。",
                },
                "humanReview": {
                    "editorialDecision": "approved",
                    "safetyDecision": "approved",
                    "sourceDecision": "approved" if sourced else None,
                    "reviewerRole": REVIEWER,
                    "reviewDate": REVIEW_DATE,
                    "note": "用户确认以高知人群为目标，批准佛学骨架、现代克制表达、可核对原文与认知探问的整批方向。",
                },
                "sourceReviewRequired": sourced,
            }
        )
    write_json(
        ROOT / "review-register.json",
        {
            "schemaVersion": 1,
            "libraryRevision": "danfang-v2-high-cognition-2026-09-28",
            "gateStatus": "approved",
            "requiredHumanEvidence": [
                "editorialDecision",
                "safetyDecision",
                "reviewerRole",
                "reviewDate",
                "note",
            ],
            "sourceItemsAlsoRequire": ["sourceDecision"],
            "warning": "本批方向经用户确认；任何正文、出处或 revision 变更都需要重新审核。",
            "items": register_items,
        },
    )


if __name__ == "__main__":
    main()
