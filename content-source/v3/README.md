# v3 北小河解释音频导入

`import_yijuan_interpretation.py` 把北小河目录中每个 `interpretationAudio.segments` 章节转换为蛋房的一条独立 audio item。章节共享整部经的 URL、SHA-256 与缓存键，通过 `clipStartMs` / `clipEndMs` 只播放自己的区间。

导入要求同时提供北小河 `catalog.json` 与包含以 SHA-256 命名的 `.m4a` 文件目录。脚本会校验本地文件摘要，只生成合同文件，不上传或发布任何内容。

当前正式生成命令记录在 Git 历史中；重新生成时必须显式提供新的 `--content-version`、`--pack-id` 和 `--generated-at`，然后运行服务端与 Android 合同测试。
