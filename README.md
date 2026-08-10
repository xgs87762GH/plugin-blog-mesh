# Blog Mesh

Halo 插件：让安装同一插件的博客组成**去中心化网格**。通过 Gossip **发现**邻居，经手动**连接**后同步对方文章**元数据卡片**，点击跳转原文。

仓库：<https://github.com/xgs87762GH/plugin-blog-mesh>

## 要求

- Halo `>= 2.25.0`
- 构建：JDK 21、Node（UI 子工程由 Gradle 调 pnpm）

## 核心思路

- **发现 ≠ 连接**：Gossip 只会创建 `discovered` 节点，不会自动建连、不会拉文章。
- **单向出站边**：A 连接 B 后，A 本地有 `MeshPeer` + `MeshConnection` 并同步 B 的文章；B 只登记 `InboundConnection`，不会自动回连 A。
- **只缓存元数据**：标题 / 摘要 / 封面 / 链接 / 时间等，不存全文。
- **拉黑纯本地**：屏蔽不传播到其他站点；被屏蔽节点不占连接名额，且不可再连。

### 节点生命周期状态

| 状态 | 含义 |
|------|------|
| `discovered` | 仅发现（Gossip / 断开后），不占连接名额，不同步文章 |
| `connected` | 已连接，定时同步 + Gossip + 探活；占用 `maxConnectPeers` |
| `blocked` | 已屏蔽，删连接与缓存卡片，保留节点记录，禁止再连 |

探活失败次数记在注解 `fail-count` 上，状态仍为 `connected`（UI 显示「亚健康」）；连续失败达到阈值后**软降级**为 `discovered`（断开并清卡片，保留节点），并写入**本地墓碑**。因探活降级且超过保留天数（默认 30）会硬删；也可在 Console 手动删除。亚健康出站边**不会**出现在 `/peers` 广告中；墓碑期内 Gossip 不会再收录该站（默认 90 天，手动连接成功会清除）。

### 拓扑示例

1. A 手动连接 B → A 同步 B 的文章；B 记 A 的入站。
2. B 已连接 C → A 通过 Gossip 从 B 的 `/peers` **发现** C（`discovered`）。
3. A 要展示 C 的文章 → 必须再对 C **手动连接**。

## 功能概览

- 启用前签署知识共享协议（默认 CC BY 4.0）与暴露范围
- 匿名 API：`node` / `health` / `posts` / `peers` / `connections`
- RSS：`/mesh/feed.xml`（与 posts 暴露集合一致）
- Console：我的网格、发现、远程卡片、**介绍**、协议与设置
- 主题前台：`/mesh`（仅 `displayEnabled=true` 的连接下非 stale 卡片）
- 连接上限、发现上限、探活失败软降级与逾期硬删、本地屏蔽

## 主要设置

| 项 | 默认 | 说明 |
|----|------|------|
| `maxConnectPeers` | 200 | 最大已连接数（discovered / blocked 不计） |
| `discoveryMaxPeers` | 200 | 发现列表上限 |
| `syncIntervalMinutes` | 30 | 同步 + Gossip 间隔 |
| `healthIntervalMinutes` | 10 | 探活间隔 |
| `peerHealthFailDeleteThreshold` | 3 | 连续探活失败 N 次后软降级为 discovered |
| `peerUnhealthyRetainDays` | 30 | 软降级后保留天数，超时硬删；0=不自动硬删 |
| `peerGravestoneRetainDays` | 90 | 本地墓碑天数，期内 Gossip 跳过该站 |
| `allowPrivateNetwork` | false | 联调私网；生产务必关闭 |
| `publicBaseUrl` | 空 | 对外宣告 baseUrl（Docker 可填服务名） |

## Console 能力

- **我的网格**：连接概况、同步 / 断开 / 屏蔽、前台显示开关、入站列表
- **发现**：手动添加对端、发现列表、屏蔽列表、删除节点、连接配额展示
- **远程卡片**：本地缓存的远程元数据分页
- **介绍**：状态与配额说明
- **协议与设置**：签署、暴露策略、私网与 publicBaseUrl 等

## 构建

```powershell
# JDK 21
.\gradlew.bat build
```

产物：`build/libs/plugin-blog-mesh-*.jar`

## 开放地址

插件启用且协议门禁打开后：

- `/apis/anonymous.blogmesh.halo.run/v1alpha1/node`
- `/apis/anonymous.blogmesh.halo.run/v1alpha1/health`
- `/apis/anonymous.blogmesh.halo.run/v1alpha1/posts`
- `/apis/anonymous.blogmesh.halo.run/v1alpha1/peers`（广告本站 **已连接** 邻居）
- `/apis/anonymous.blogmesh.halo.run/v1alpha1/connections`
- `/mesh/feed.xml`
- 前台：`/mesh`

未签署或未启用网格时：`posts` / `peers` / `connections` / `feed.xml` → 403；`node` / `health` 仍可探活。

### Docker 多站联调

仓库提供默认 **4** 节点（可扩到 6）的 Compose lab（`docker/docker-compose.yml`），每站独立 PostgreSQL。详见 [`docker/README.md`](docker/README.md)。

要点：开启「允许私网」；连接与 `publicBaseUrl` 使用服务名（如 `http://halo-b:8090`），不要用容器内 `localhost`。换包示例：

```powershell
.\gradlew.bat build -x test
Copy-Item -Force (Get-ChildItem .\build\libs\plugin-blog-mesh-*.jar | Select-Object -First 1).FullName .\docker\plugins\plugin-blog-mesh.jar
cd docker
docker compose up -d --force-recreate halo-a halo-b halo-c halo-d
```

本地可另存 `docker/deploy-plugin.ps1` 一键构建换包（已在 `.gitignore`，**不提交**）。

更多：[`docs/复盘.md`](docs/复盘.md)（验收清单）、[`docs/架构.md`](docs/架构.md)（包职责）。

## 合规声明

使用者须对分享内容拥有相应权利，并自行承担合规责任。签署表示同意将按暴露范围选出的文章元数据与原文链接，按所选许可提供给其他 Blog Mesh 节点索引与展示卡片；全文仍在原站，版权与授权以原站与所选 license 为准。插件作者不提供法律意见。

## License

GPL-3.0
