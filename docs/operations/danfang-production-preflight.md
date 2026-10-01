# 蛋房正式内容平台上线前审计与基础设施记录

- 初始审计时间：2026-10-01 09:10–09:16（Asia/Tokyo）
- 基础设施复核时间：2026-10-01 18:11（Asia/Tokyo）
- 当前性质：阶段 A 基础资源已按逐项确认实施；专用发布身份隔离仍待完成；未上传正式媒体、未切换 release、未构建或安装 Release APK
- 结论：**不复用现有 BSL 主机；已建立独立 CVM、独立内容域名和独立 COS bucket**

## 1. 现有候选主机的实时证据

候选主机是腾讯云 `ins-pkyrfeff`，公网 IP `62.234.79.188`，地域 `ap-beijing`、可用区 `ap-beijing-6`。该主机当前承担 BSL、球手预发布及其他生产服务。

| 检查项 | 只读结果 | 判断 |
| --- | --- | --- |
| CPU / 负载 | 4 vCPU；load average `0.98 / 0.85 / 0.77` | 即时负载正常 |
| 内存 | 7.5 GiB；available 4.6 GiB | 即时余量尚可 |
| Swap | 1.9 GiB；已用 1.3 GiB | 有持续压力信号 |
| 系统盘 | 178 GiB；已用 159 GiB；可用 12 GiB；**94%** | 不满足新增正式服务的健康容量门槛 |
| 日志 | `/var/log` 约 968 MiB；PM2 logs 约 82 MiB | 当前不大，但无法解释其余 159 GiB 占用；不得依赖临时余量 |
| PM2 | 14 个 online 进程，包括 `basketball-coach`、`basketball-coach-staging`、`sports-venue-video-pipeline`、`zhaozhouqiao-content` 等 | 服务密度高，不适合继续耦合 |
| 监听端口 | 22/80/443 外，还有 3000、3011、3789、4001、4002、4377、5678、8789、8790、8794、8796 等 | 端口和故障域已复杂 |
| Nginx | `nginx -t` 成功，但有协议选项重复与默认 server name 冲突警告 | 可运行，不代表适合新增服务 |
| BSL 健康 | `https://bsl.xn--fiqs8s/api/health` 返回 HTTP 200 | 仅证明 BSL API 当时可用 |
| BSL 证书 | 仅覆盖 `bsl.xn--fiqs8s`、`www.bsl.xn--fiqs8s`；2026-11-04 到期 | 不覆盖蛋房域名 |
| 球手证书 | 仅覆盖 `qiushou.bsl.xn--fiqs8s`；2026-12-18 到期 | 不覆盖蛋房域名 |
| 蛋房目录/配置 | `/srv`、`/var/www`、`/etc/nginx` 和 `/var/log` 未发现蛋房资源 | 尚未部署 |

因此拒绝复用 `62.234.79.188`。这个判断来自容量与隔离证据，不等同于现有 BSL/球手服务故障。

## 2. 精确的独立目标与实施状态

### 2.1 CVM 与网络

| 字段 | 已实施值 / 当前状态 |
| --- | --- |
| 腾讯地域 / 可用区 | `ap-beijing` / `ap-beijing-6` |
| 实例 ID | `ins-5ykxbfs5` |
| 实例名 | `danfang-content-prod-01` |
| 计费方式 | 按量计费；不购买包年包月承诺 |
| 规格 | 2 vCPU / 4 GiB RAM |
| 系统与系统盘 | Ubuntu 24.04 LTS；50 GiB 高性能云硬盘 |
| 网络 | 公网 IPv4 `62.234.3.215`；内网 IPv4 `172.21.0.14`；5 Mbps；实例运行中 |
| 安全组 | `sg-8h1xog57`；80/443 对公网；22 仅允许维护出口 `207.174.5.149/32` |
| SSH | 密钥登录已验证；主机名 `VM-0-14-ubuntu`；ED25519 host key `SHA256:cGjb/JjmxGJYDO3OcLkAFlGb+hW6ZUtYvltxUNnlHUY` |
| 服务用户 | `danfang`，无交互式应用密钥写入仓库 |
| 发布根目录 | `/srv/danfang-content` |
| Nginx 日志 | `/var/log/nginx/danfang-content.access.log`、`/var/log/nginx/danfang-content.error.log` |
| 日志策略 | daily、20 MiB、保留 14 份、压缩；使用仓库内 `ops/content-platform/logrotate/danfang-content` |
| 实时容量 | Linux `6.8.0-124-generic`；根盘 50 GiB、已用 5.3 GiB、可用 42 GiB（12%）；内存 available 3.1 GiB；swap 未使用 |
| 服务状态 | Nginx enabled/active；`nginx -t` 成功；发布目录由 `danfang:danfang` 持有，权限 `755` |

该主机只完成了内容平台基础设施准备。`/srv/danfang-content/releases` 为空，尚无 `current` release，因此不能把主机可达性描述成正式内容已经上线。

### 2.2 内容域名与 TLS

| 字段 | 提案值 / 当前状态 |
| --- | --- |
| 内容主机 | `content.danfang.bsl.xn--fiqs8s`（显示形式：`content.danfang.bsl.中国`） |
| Manifest URL | `https://content.danfang.bsl.xn--fiqs8s/v1/manifest.json` |
| DNS | A 记录已生效并由 `119.29.29.29`、`8.8.8.8` 解析到 `62.234.3.215`；TTL 600 |
| 证书 | Let's Encrypt 已签发，仅覆盖内容主机；到期时间 `2026-12-30 07:13:32 UTC` |
| 证书 SHA-256 | `63:34:64:99:AD:55:B7:6A:09:F1:64:AB:03:6C:1F:B6:E9:4E:F0:7F:29:B4:18:B0:E0:E9:2B:19:38:B5:96:FF` |
| 证书路径 | `/etc/letsencrypt/live/content.danfang.bsl.xn--fiqs8s/fullchain.pem` |
| 私钥路径 | `/etc/letsencrypt/live/content.danfang.bsl.xn--fiqs8s/privkey.pem` |
| Nginx 配置 | 独立 server block 已启用；HTTP 301 跳转 HTTPS；使用 `ops/content-platform/nginx/danfang-content.conf.template` |
| 续期 | Certbot renewal dry-run 成功；已安装停启 Nginx 的 pre/post renewal hooks |
| 健康检查 | 公网 `/healthz` 返回 `200 {"ok":true}`；`/readyz` 返回 `503`，符合尚无 `current/public/v1/manifest.json` 的预期 |

DNS、证书和 Nginx 已按“新主机准备完成 → DNS 生效 → 签发证书 → `nginx -t` → reload”的顺序实施。未扩展或复用 BSL 的证书私钥。

### 2.3 COS 媒体边界

| 字段 | 提案值 / 当前状态 |
| --- | --- |
| Bucket | `danfang-media-1392341443` |
| 地域 | `ap-beijing` |
| 对象前缀 | `production/` |
| 媒体基址 | `https://danfang-media-1392341443.cos.ap-beijing.myqcloud.com/production` |
| 当前状态 | 已创建；单 AZ；桶级私有读写；未启用版本控制、服务端加密、日志存储或额外图像服务 |
| 对象命名 | `production/<format>/<sha256>.<ext>`，内容寻址且禁止同名覆写 |
| 读取策略 | `AllowPublicReadProduction`：仅 `production/*` 对所有用户允许 `HeadBucket`、`GetObject`、`HeadObject`、`OptionsObject`；不允许列目录、上传、覆盖或删除 |
| 发布身份 | 尚未创建蛋房专用发布身份；控制台显示既有子账号 `sports-video-pipeline-cos` 关联 `QCloudResourceFullAccess`，因此目前不能声称写权限已与其他业务隔离 |
| 生命周期 | 已发布媒体不自动过期；未完成上传和临时对象单独清理 |
| CORS | 不是 Android 原生播放的前置条件；默认不扩大跨域权限 |

该 bucket 与现有 `bsl-media-1392341443` 完全分离，不复用 BSL 对象前缀或生命周期。匿名 HEAD 对桶根目录返回 `403`，对不存在的 `production/__danfang_permission_probe_missing__` 返回 `404`，证明匿名读取的策略前缀边界生效；当前没有上传任何对象，尚未证明真实媒体 GET、MIME、摘要或 Range。

写权限隔离仍有一个明确缺口：腾讯云将 `QCloudResourceFullAccess` 定义为可管理账号内全部云服务资源的全局策略，而 COS 的鉴权会合并 CAM 用户策略与存储桶策略，且显式拒绝优先于允许。因此，在不改变投篮系统其他资源权限的前提下，正式上传前需要另行创建蛋房专用发布身份，并在本桶对既有 `sports-video-pipeline-cos` 身份设置桶级显式拒绝；该动作属于新的账号/权限变更，不在本次已完成动作内。参考：[全局预设策略](https://cloud.tencent.com/document/product/598/105584)、[COS 访问策略评估流程](https://cloud.tencent.com/document/product/436/41516)。

## 3. 首个正式发布的绑定值

| 字段 | 绑定值 / 状态 |
| --- | --- |
| Release ID | `danfang-20261001-01` |
| Content version | `2026.10.01.1` |
| 当前线上版本 | 无；新环境尚未部署 |
| Release root | `/srv/danfang-content` |
| Content base URL | `https://content.danfang.bsl.xn--fiqs8s` |
| Media base URL | `https://danfang-media-1392341443.cos.ap-beijing.myqcloud.com/production` |
| Android content allowlist | `content.danfang.bsl.xn--fiqs8s` |
| Android media allowlist | `danfang-media-1392341443.cos.ap-beijing.myqcloud.com` |

当前 `contracts/bundled/initial-pack.v3.json` 不能直接作为正式候选：它虽然有 199 条内容，但视频权重为 0，示例视频仍指向占位 CDN；本地 7 条 fixture 只证明协议、Range 和四种格式，不是正式内容质量验收。因此本记录**没有伪造候选 hash**。正式候选必须另行生成并满足：

1. 至少 7 条可抽取内容，覆盖呼吸、文字、音频、视频；四类权重均为正数。
2. 每个媒体 URL 都是上述 COS 的不可变摘要路径，且 MIME、长度、SHA-256 与远端读回一致。
3. 视频通过 HTTP 206 Range；原文来源、权利字段和内容审核均通过。
4. 生成 `release.json` 后，将 manifest/pack SHA-256 回填到发布记录，再进行一次与精确 hash 绑定的发布确认。

### 3.1 本地待视频候选（不是可发布版本）

已使用审核通过的 v2 内容库和北小河解释音频生成：

- 路径：`contracts/candidates/danfang-production-2026.10.01.1.pre-video.v3.json`
- SHA-256：`5ce6a7f71e25aa4e70f030c344448b8109c8c7597fe252fc810a064cbb7107b6`
- 总计 256 条：呼吸 10、文字 50、音频片段 196、视频 0；ID 256/256 唯一；
- 音频片段复用 13 个北小河源音频，本地文件摘要均与 catalog 声明一致；
- 格式权重：呼吸 25、文字 45、音频 15、视频 0；
- 音频 URL 已按 `production/audio/<sha256>.m4a` 生成，但 COS 尚无这些对象，未做公网 MIME、长度、摘要或 Range 读回。

该文件只用于内容结构、数量、来源与待上传对象清单审计。正式组装器在缺少经审核的视频条目时会拒绝正式模式；测试用 `IMG_7201.MOV` 不会被自动提升为正式内容。待用户确定正式视频后，需生成带正视频权重的新候选，并以新候选 SHA-256 重新绑定阶段 B 确认。

### 3.2 使用 `IMG_7201.MOV` 的四格式测试候选

按用户指示，暂时复用之前已经过 Android 兼容转码与真机试播的附件视频：

- 原始 MOV SHA-256：`2e05a73933cdff003685137f9e02518414a33e5a3c5039822223a82eb0a8e050`；原文件保持不变；
- 测试 MP4：1920×1080、约 8.24 秒、8,261,304 bytes，SHA-256 `7e9d4826ee1cb29f5029ee32bc9f739c92b8815dd2c8089b222a3cc6dcca64d0`；
- 测试封面 SHA-256：`1b9ad89661aa239466633ac46b60ea53c8da292afcf7a15480e750b966c1fd4a`；
- 候选路径：`contracts/candidates/danfang-production-2026.10.01.1.test-video.v3.json`；
- 候选 SHA-256：`396cd9404c044124178680ddd5929329676a62cd851c7b769ca11b13a014d5b1`；
- 总计 257 条：呼吸 10、文字 50、音频 196、视频 1；四类权重分别为 25、45、15、15。

候选根节点明确带有 `candidateStatus: test_only`，视频说明也标记“仅用于播放器、横屏比例与上下滑动体验测试”。发布器新增强制门槛：任何 `test_only` 候选都返回 `test_only_candidate`，不得写入版本目录或替换 manifest。该候选仍只引用预期 COS 摘要路径；媒体尚未上传，不能据此声称云端或手机独立播放已通过。

## 4. 已固定的切换与回滚命令

候选 bundle 生成后，切换命令固定为：

```bash
DANFANG_RELEASE_ID=danfang-20261001-01 \
DANFANG_SERVER=ubuntu@content.danfang.bsl.xn--fiqs8s \
DANFANG_RELEASE_ROOT=/srv/danfang-content \
DANFANG_PUBLIC_BASE_URL=https://content.danfang.bsl.xn--fiqs8s \
DANFANG_BUNDLE_DIR="$PWD/build/releases/danfang-20261001-01" \
./ops/content-platform/deploy-release.sh
```

对应回滚命令固定为：

```bash
DANFANG_RELEASE_ID=danfang-20261001-01 \
DANFANG_SERVER=ubuntu@content.danfang.bsl.xn--fiqs8s \
DANFANG_RELEASE_ROOT=/srv/danfang-content \
DANFANG_PUBLIC_BASE_URL=https://content.danfang.bsl.xn--fiqs8s \
./ops/content-platform/rollback-release.sh
```

切换脚本只允许原子更新 `current`/`previous` 软链接；公开校验失败时自动恢复先前版本。首发没有先前版本，因此首发前必须额外验证 `/readyz`、manifest、pack 与四类媒体，不能把“无 previous 可回滚”描述成已具备回滚证明。

## 5. 分阶段受保护动作

### 阶段 A：基础设施准备（基础资源完成；发布身份隔离待完成）

以下基础资源动作均已在与精确目标绑定的行动时确认后完成：

1. 创建 `danfang-content-prod-01`（上述地域、规格、系统盘和安全组）。
2. 创建 `danfang-media-1392341443`，保持桶级私有，并为 `production/*` 建立匿名只读策略。
3. 新增 `content.danfang.bsl.xn--fiqs8s` A 记录到新 CVM。
4. 在新 CVM 创建 `/srv/danfang-content`、独立 Nginx server block 和日志轮转，签发仅覆盖该内容主机的证书。

阶段 A 仍需在单独行动时确认后完成专用发布身份与既有跨业务子账号的桶级隔离。当前未上传正式媒体、未切换 release、未构建或安装 Release APK。

### 阶段 B：正式内容发布

阶段 A 读回验证、生产候选生成并记录两个摘要后，另行请求一次精确确认，绑定：实例 ID/IP、DNS、证书指纹/有效期、bucket/prefix、Release ID、content version、manifest SHA-256、pack SHA-256 和上述切换命令。确认前不得上传、切换或更新 Android Release 配置。

## 6. 证明边界

- 已证明：拒绝复用旧 BSL 主机的容量与隔离依据；独立 CVM SSH/容量/Nginx；DNS 双解析器生效；HTTPS 证书、续期 dry-run、HTTP 跳转；公网 health/ready 边界；独立 COS bucket 与 `production/*` 匿名只读策略边界。
- 未证明：专用发布身份与跨业务写权限隔离；正式媒体上传与公开读回、正确 MIME/长度/摘要、视频 `206 Range`、生产候选内容质量、manifest/pack 摘要、release 切换与回滚、Android Release 构建、正式包真机播放。
- 本阶段没有读取或记录任何 SecretId、SecretKey、私钥、Cookie 或 token。
