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

## Debug 四格式真机夹具

`prepare_test_candidate_fixture.py` 只接受根节点为 `candidateStatus: test_only` 的候选。它会核对视频、封面和北小河音频的真实 SHA-256/文件大小，将媒体以内容摘要命名写入本地 public 目录，并把候选中的媒体地址改写为 Debug loopback HTTP 地址。它不会上传 COS、切换线上 manifest，也不能把测试视频提升为正式内容。

示例：

```bash
PYTHONPATH=content-service/src python3 content-source/v3/prepare_test_candidate_fixture.py \
  --candidate contracts/candidates/danfang-production-2026.10.01.1.test-video.v3.json \
  --audio-root /absolute/path/to/reviewed/audio \
  --video-file /absolute/path/to/android-compatible-test.mp4 \
  --poster-file /absolute/path/to/test-poster.webp \
  --public-dir build/danfang-test-video-fixture/public \
  --base-url http://127.0.0.1:18088

PYTHONPATH=content-service/src python3 -m calm_content.cli serve \
  --public-dir build/danfang-test-video-fixture/public \
  --host 127.0.0.1 \
  --port 18088
```

本夹具故意使用只在 Debug 版允许的 loopback HTTP。服务端的生产 `/readyz` 会按 HTTPS 合同返回 `503 invalid_pack_url`，不能把它当作生产就绪；本地验收应分别核对 manifest/pack 摘要闭环、媒体 `200/206`、Debug App 拉取和真机播放。
