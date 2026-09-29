# 蛋房北小河短音频与滑动体验设计

## 已确认目标

- 语音直接复用北小河当前内容目录里的佛经解释音频，不重新生成声音。
- 每个佛经章节成为一条独立短音频内容，点击后只播放该章节时间段。
- 视频播放能力保留，但当前每日随机池的视频权重为 `0`。
- 上下滑动只使用一层纵向分页器；非当前页不得持续运行呼吸动画或媒体播放。
- 呼吸视觉必须是严格正圆，缩放时横纵比例始终一致。

## 数据与播放设计

蛋房 v3 媒体资产增加可选的 `clipStartMs` 与 `clipEndMs`。两个字段同时存在时，内容条目的 `durationSeconds` 表示章节片段时长，而媒体资产的 `durationSeconds` 仍表示整条北小河音频时长。相同佛经的不同章节共享同一个 HTTPS URL、SHA-256、字节数和缓存键，播放器用 Media3 clipping configuration 限制播放区间。

内容导入脚本从北小河 `catalog.json` 读取 13 部经文的 `interpretationAudio.segments`，把每个 section 的标题、解释文本、源文链接和音频时间片转换成一条蛋房 audio item。生成结果进入 `contracts/bundled/initial-pack.v3.json`，作为当前 App 内置包和服务端后续更新的同一合同格式。

## 交互设计

调试内容浏览页直接渲染单个 `MomentPage`，不再在外层 `VerticalPager` 中嵌套 `MomentScreen` 的每日牌组分页。`MomentPage` 接收 `isActive`，仅当前稳定页运行呼吸动画；离页媒体继续沿用暂停/解绑逻辑。

呼吸锚点 `breath-orb` 使用 `drawCircle` 绘制，容器保持方形，动画仅使用相同的 `scaleX` 与 `scaleY`。

## 验收边界

- 单元测试覆盖 clipping 解码、校验、时间片生成、视频零权重和圆形几何。
- Android 仪器测试覆盖内容浏览页单层分页、正圆尺寸、章节音频渲染与滑动。
- 构建与真机滑动/播放分别报告；本地构建不等于真机体验已通过。
- 本次不上传、不发布北小河或蛋房的服务端内容，也不启用视频随机分发。
