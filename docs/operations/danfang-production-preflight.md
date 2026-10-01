# 蛋房正式内容平台上线前审计

- 审计时间：2026-10-01 09:10–09:16（Asia/Tokyo）
- 审计性质：只读；未创建云资源，未上传对象，未修改 DNS/Nginx/证书，未切换版本
- 结论：**不复用现有 BSL 主机；采用独立 CVM、独立内容域名和独立 COS bucket**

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

## 2. 精确的独立目标提案

### 2.1 CVM 与网络

| 字段 | 提案值 |
| --- | --- |
| 腾讯地域 / 可用区 | `ap-beijing` / `ap-beijing-6` |
| 实例名 | `danfang-content-prod-01` |
| 计费方式 | 按量计费；不购买包年包月承诺 |
| 规格 | 2 vCPU / 4 GiB RAM |
| 系统与系统盘 | Ubuntu 24.04 LTS；50 GiB 高性能云硬盘 |
| 公网 | 独立公网 IPv4；带宽 5 Mbps 起，后续按真实流量调整 |
| 入站规则 | 80/443 对公网；22 仅允许维护端来源，不与 BSL 安全组混用 |
| 服务用户 | `danfang`，无交互式应用密钥写入仓库 |
| 发布根目录 | `/srv/danfang-content` |
| Nginx 日志 | `/var/log/nginx/danfang-content.access.log`、`/var/log/nginx/danfang-content.error.log` |
| 日志策略 | daily、20 MiB、保留 14 份、压缩；使用仓库内 `ops/content-platform/logrotate/danfang-content` |

新 CVM 创建前没有可分配的实例 ID 和公网 IP。实例创建后必须把它们回填到本记录并重新执行磁盘、端口和 SSH host-key 审计；在此之前不得把任何发布声称为“已绑定精确主机”。

### 2.2 内容域名与 TLS

| 字段 | 提案值 / 当前状态 |
| --- | --- |
| 内容主机 | `content.danfang.bsl.xn--fiqs8s`（显示形式：`content.danfang.bsl.中国`） |
| Manifest URL | `https://content.danfang.bsl.xn--fiqs8s/v1/manifest.json` |
| DNS | 当前 `NXDOMAIN`；拟新增 A 记录指向新 CVM 公网 IP |
| 证书 | 当前未签发，现有 BSL/球手证书均不覆盖该主机 |
| 证书路径 | `/etc/letsencrypt/live/content.danfang.bsl.xn--fiqs8s/fullchain.pem` |
| 私钥路径 | `/etc/letsencrypt/live/content.danfang.bsl.xn--fiqs8s/privkey.pem` |
| Nginx 配置 | 独立 server block；使用 `ops/content-platform/nginx/danfang-content.conf.template` |
| 健康检查 | `/healthz` 与 `/readyz`；只有 `current/public/v1/manifest.json` 存在时 ready |

DNS、证书和 Nginx 三者必须按“新主机准备完成 → DNS 生效 → 签发证书 → `nginx -t` → reload”的顺序执行。不得扩展或复用 BSL 的证书私钥。

### 2.3 COS 媒体边界

| 字段 | 提案值 / 当前状态 |
| --- | --- |
| Bucket | `danfang-media-1392341443` |
| 地域 | `ap-beijing` |
| 对象前缀 | `production/` |
| 媒体基址 | `https://danfang-media-1392341443.cos.ap-beijing.myqcloud.com/production` |
| 当前探测 | COS 返回 `NoSuchBucket`，尚未创建 |
| 对象命名 | `production/<format>/<sha256>.<ext>`，内容寻址且禁止同名覆写 |
| 读取策略 | 仅已发布的 `production/` 对象允许匿名 GET/HEAD；写权限仅限发布身份 |
| 生命周期 | 已发布媒体不自动过期；未完成上传和临时对象单独清理 |
| CORS | 不是 Android 原生播放的前置条件；默认不扩大跨域权限 |

该 bucket 与现有 `bsl-media-1392341443` 完全分离，不复用 BSL 对象前缀、生命周期或写权限。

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

### 阶段 A：基础设施准备

需要一次与本提案逐项绑定的确认，才可执行：

1. 创建 `danfang-content-prod-01`（上述地域、规格、系统盘和安全组）。
2. 创建 `danfang-media-1392341443`，建立独立发布权限和生命周期。
3. 新增 `content.danfang.bsl.xn--fiqs8s` A 记录到新 CVM。
4. 在新 CVM 创建 `/srv/danfang-content`、独立 Nginx server block 和日志轮转，签发仅覆盖该内容主机的证书。

阶段 A 不授权上传正式媒体、切换 release、构建或安装 Release APK。

### 阶段 B：正式内容发布

阶段 A 读回验证、生产候选生成并记录两个摘要后，另行请求一次精确确认，绑定：实例 ID/IP、DNS、证书指纹/有效期、bucket/prefix、Release ID、content version、manifest SHA-256、pack SHA-256 和上述切换命令。确认前不得上传、切换或更新 Android Release 配置。

## 6. 证明边界

- 已证明：候选 BSL 主机的实时资源与服务密度；现有 DNS/证书覆盖；拟用内容域名当前不存在；拟用 COS bucket 当前不存在；本地部署/回滚脚本通过此前的代码测试。
- 未证明：新 CVM 可用性、COS 账号侧创建权限、DNS 写权限、证书签发、真实媒体上传、公网媒体 Range、生产切换、Android Release 构建、真机正式包播放。
- 本次没有读取或记录任何 SecretId、SecretKey、私钥、Cookie 或 token。
