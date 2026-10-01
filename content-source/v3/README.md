# v3 北小河解释音频导入

`import_yijuan_interpretation.py` 把北小河目录中每个 `interpretationAudio.segments` 章节转换为蛋房的一条独立 audio item。章节共享整部经的 URL、SHA-256 与缓存键，通过 `clipStartMs` / `clipEndMs` 只播放自己的区间。

导入要求同时提供北小河 `catalog.json` 与包含以 SHA-256 命名的 `.m4a` 文件目录。脚本会校验本地文件摘要，只生成合同文件，不上传或发布任何内容。

当前正式生成命令记录在 Git 历史中；重新生成时必须显式提供新的 `--content-version`、`--pack-id` 和 `--generated-at`，然后运行服务端与 Android 合同测试。

## 正式候选组装

`compose_production_candidate.py` 将已经审核通过的 v2 内容库（10 条呼吸、50 条高认知文字）与北小河解释音频片段合并为 schema v3。它会把北小河旧地址替换成蛋房 COS 的内容寻址地址，并再次核对 13 个本地音频源文件的 SHA-256。

默认模式必须显式提供一条已经审核且具有完整媒体元数据的 `--video-item`；缺少视频时拒绝生成正式候选。`--allow-missing-video` 只用于生成本地“待视频版”审计候选，此时视频权重固定为 0，不能进入正式发布。

临时视频联调必须同时传入 `--test-video`。输出会携带 `candidateStatus: test_only`，正式发布器会在媒体探测和 manifest 变更之前拒绝该候选。

当前待视频候选的生成方式：

```bash
PYTHONPATH=content-service/src python3 content-source/v3/compose_production_candidate.py \
  --v2-pack contracts/bundled/initial-pack.v2.json \
  --catalog /absolute/path/to/YiJuan/App/Resources/catalog.json \
  --audio-root /absolute/path/to/reviewed/audio \
  --media-base-url https://danfang-media-1392341443.cos.ap-beijing.myqcloud.com/production \
  --allow-missing-video \
  --output contracts/candidates/danfang-production-2026.10.01.1.pre-video.v3.json \
  --content-version 2026.10.01.1 \
  --pack-id danfang-cn-2026-10-01-01 \
  --generated-at 2026-10-01T20:00:00+09:00
```

输出中的 COS URL 只是待上传对象的确定性目标，不代表对象已经存在或已通过公网读回。
