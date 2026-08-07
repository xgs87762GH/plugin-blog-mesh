# Blog Mesh（plugin-blog-mesh）设计文档

**日期：** 2026-08-07  
**状态：** 已确认  
**形态：** Halo 插件（每站既是服务端也是客户端）  
**仓库路径：** `D:\loongair\project\myself\plugin-blog-mesh`

## 1. 目标

让安装同一插件的 Halo 博客组成去中心化「网格」：

1. 开放可索引地址，供其他站点发现与连接。
2. 通过 Gossip 发现「我连过的站点的邻居」，进入检索列表；显式连接后同步文章元数据。
3. 本站聚合展示远程文章卡片，点击跳转原文（流量部分外溢，实现成本低）。
4. 启用前必须签署知识共享协议，降低版权争议。

## 2. 已确认决策


| 议题        | 决策                                                   |
| --------- | ---------------------------------------------------- |
| 发现模型      | 纯 Gossip，无中心目录；冷启动手动填写第一个对端地址                        |
| 连接模型      | 单向关注；发现 ≠ 连接                                         |
| 文章落地      | 本站缓存列表元数据；点开跳转原站（不存全文）                               |
| 展示位置      | Console + 主题前台；MVP 可先 Console，再补 `/mesh`             |
| 暴露范围      | 可配置：`PUBLIC_ONLY` / `ALL_PUBLISHED`                  |
| Gossip 结果 | 只进发现列表，不自动连接                                         |
| 架构        | 单插件内嵌迷你网格（无独立网关）                                     |
| 许可        | 启用前签署协议；默认许可证 **CC BY 4.0**（可在设置中更换常见 CC 或自定义声明 URL） |
| Feed      | JSON 网格协议 + Atom/RSS 镜像（与 `posts` 同源）                |


## 3. 非目标（MVP 不做）

- 全文缓存或本站渲染远程正文
- 双向审批 / 邀请令牌
- 中心注册目录或强制种子节点
- 评论/互动联邦、私信
- 劫持或替换 Halo 核心 RSS（仅提供插件自己的 `/mesh/feed.xml`）

## 4. 系统架构

```text
┌──────────────────────── My Halo ────────────────────────┐
│  Console: 协议门禁 / 发现 / 我的网格                      │
│  Theme: /mesh 聚合列表 → 原文链接                         │
│  Local: MeshPeer / Connection / RemotePostCard / Inbound │
│  Public APIs: node, health, posts, peers, connections    │
│  Feed mirror: /mesh/feed.xml (Atom or RSS)               │
└─────────────┬──────────────────────────────▲─────────────┘
              │ connect / sync / gossip        │ inbound register
              ▼                                │
┌──────────────────────── Peer Halo ──────────────────────┐
│  同一套 Public APIs + 本地缓存                            │
└─────────────────────────────────────────────────────────┘
```

**类比 Redis：**

- `node` ≈ 节点名片（不是 RSS）
- `health` ≈ PING
- `peers` ≈ 集群节点表片段（Gossip）
- `posts` ≈ 只读数据视图的索引；`feed.xml` 为其订阅器友好镜像

## 5. 公开 API

基础路径（实现时可定为）：  
`/apis/anonymous.blogmesh.halo.run/v1alpha1/`


| 方法   | 路径                   | 说明                                                                                                                       |
| ---- | -------------------- | ------------------------------------------------------------------------------------------------------------------------ |
| GET  | `/node`              | 站点名片：siteName、baseUrl、nodeId、pluginVersion、protocolVersion、exposeMode、license、agreementAccepted、meshEnabled、postCount 摘要 |
| GET  | `/health`            | `UP`/`DOWN` 语义、protocolVersion、agreementAccepted、meshEnabled、serverTime                                                  |
| GET  | `/posts?page=&size=` | 文章索引：title、summary、cover、permalink、publishedAt、updatedAt；**无正文**                                                         |
| GET  | `/peers`             | 我**已连接**邻居的名片列表（供 Gossip）                                                                                                |
| POST | `/connections`       | 对端登记「谁连过我」；同 nodeId 合并更新                                                                                                 |


另：`GET /mesh/feed.xml`（或等价路由）输出与当前 `posts` 暴露策略一致的 Atom/RSS。

**协议门禁：**

- 未签署协议：`posts` / `peers` / `connections` / `feed.xml` → `403`，body 说明需签署。
- `node` / `health` 仍可访问，并标明 `meshEnabled=false` / `agreementAccepted=false`，便于发现「站点存在」但不能拉文。

**限流：** 匿名接口按 IP 限流；`connections` 防刷（按 nodeId upsert）。

## 6. 连接与同步生命周期

1. 用户签署协议并启用 `meshEnabled`。
2. 在发现页手动输入对端 baseUrl，或从 Gossip 列表点「连接」。
3. 请求对端 `node` + `health`；校验 protocolVersion；规范化 URL；拒绝连自己；SSRF 校验（仅 http/https，默认禁私网/回环）。
4. 写入本地 `MeshConnection`；`POST` 对端 `/connections`（失败不阻断，标记未回执）。
5. 拉取 `/posts` 写入 `RemotePostCard`（主键：`peerNodeId + permalink`）。
6. 定时：同步已连接站点的 posts；拉取其 `/peers` 仅写入发现列表。
7. `displayEnabled` 控制是否出现在主题 `/mesh`；与连接本身独立。

## 7. 数据模型

### 7.1 插件设置

- `agreementAccepted`、`acceptedAt`、`agreementVersion`
- `license`：默认 `CC-BY-4.0`；可选其他 CC 或 `custom` + `licenseUrl`
- `exposeMode`：`PUBLIC_ONLY` | `ALL_PUBLISHED`
- `meshEnabled`：总开关（签署后方可开启）
- `syncIntervalMinutes`、`healthIntervalMinutes`、`discoveryMaxPeers`

### 7.2 持久化实体（Halo Extension CR 或插件约定存储）


| 实体                  | 用途                                                                                                                         |
| ------------------- | -------------------------------------------------------------------------------------------------------------------------- |
| `MeshPeer`          | 已知站点：baseUrl、nodeId、displayName、status（discovered/connected/offline/degraded）、source（manual/gossip）、lastHealthAt、lastError |
| `MeshConnection`    | 我发起的连接：peer 引用、displayEnabled、lastSyncAt、inboundAck                                                                        |
| `RemotePostCard`    | 远程文章卡片缓存（无正文）                                                                                                              |
| `InboundConnection` | 谁连过我：对方 node、首次/最近时间、userAgent                                                                                             |


发现未连接与已连接可通过 `MeshPeer.status` 区分，避免双表漂移；`MeshConnection` 存连接专属字段。

## 8. Console 页面

1. **协议与设置（首次门禁）**
  展示知识共享协议正文摘要与完整链接；勾选同意；选择 license 与 exposeMode；启用网格后展示本站开放地址（node/posts/peers/health/feed）一键复制。
2. **发现 / 检索**
  手动添加；Gossip 发现列表 + 健康状态；「连接」操作；未签署时引导签署。
3. **我的网格**
  已连接站点：状态、显示开关、立即同步、断开；Inbound 列表；开放地址与协议信息入口。

## 9. 主题前台

- 路由：`/mesh`（需主题模板或插件提供默认模板策略，实现阶段选定）。
- 数据：所有 `displayEnabled=true` 的连接下的 `RemotePostCard`，按时间排序。
- UI：标题、摘要、封面、来源站名、license 标识、「查看原文」。
- MVP 顺序：可先 Console 可用，再补此前台页。

## 10. 健康检查与错误处理

- 对外 `health` + 对内定时探测（已连接 + 发现列表）。
- 连续失败 N 次 → `offline`；恢复后自动 `UP`，无需重连。
- 同步失败保留旧缓存；标记 `degraded`。
- 非本插件或协议不兼容 → 连接失败并提示。
- 暴露策略变更 → 下次同步对齐；多余卡片可标记过期并清理。

## 11. 安全

- SSRF 防护与重定向次数限制。
- 匿名 API 限流；connections upsert。
- 只暴露元数据 + 原文链接。
- 聚合页标明来源与许可；插件 README 声明：使用者须对分享内容拥有权利并自行承担合规责任。

**协议说明（产品文案原则）：**  
签署表示站长同意将「按 exposeMode 选出的文章元数据与链接」按所选许可提供给其他 Blog Mesh 节点索引与展示卡片；全文仍在原站，版权与授权以原站与所选 license 为准。插件作者不提供法律意见。

## 12. MVP 交付切片

1. 插件骨架 + 设置 + 协议门禁
2. 开放 API：node / health / posts / peers / connections
3. feed.xml 镜像
4. 连接、同步、Gossip 发现、本地缓存
5. Console：发现页 + 我的网格
6. 主题 `/mesh` 列表
7. 限流、SSRF、健康巡检打磨

## 13. 成功标准

- 两台装有插件且已签署协议的站点：A 手动连接 B 后，A 的 Console 与 `/mesh` 能看到 B 的文章卡片并跳转原文。
- B 的「谁连过我」能看到 A。
- A 能从 B 的 peers Gossip 到 C（若 B 已连 C），C 仅出现在发现列表。
- 未签署时无法拉 posts，但 health/node 可探测。
- `feed.xml` 与 posts 暴露集合一致。

## 14. 代码与工程规范

对齐参考插件 `plugin-restricted-reading`（作者 Gordon，`com.gordon.*`，Halo ≥ 2.25），并遵守以下约束。

### 14.1 设计原则

- **高内聚、低耦合：** 按职责分包（`endpoint` / `service` / `client` / `extension` / `config` / `scheduler`）；Endpoint 只做路由与 I/O 适配，业务在 Service；对端 HTTP 只经 `PeerHttpClient`。
- **高扩展、先稳后炫：** 协议字段与 `protocolVersion` 显式版本化；新增能力优先加可选字段或新 Console 路由，不破坏已有公开 JSON 契约。MVP 不做抽象工厂/插件 SPI 等过度设计。
- **YAGNI / DRY：** 只实现设计文档与实现计划中的切片；重复逻辑抽到小函数或 Support 类，禁止为「将来可能」预埋空壳。
- **发现 ≠ 连接：** Gossip 写入发现列表的路径不得顺带创建 `MeshConnection` 或拉 posts。

### 14.2 命名与包结构

- Java 包根：`com.gordon.blogmesh`
- 插件名 / artifact：`plugin-blog-mesh`
- Extension group：`blogmesh.halo.run`；匿名 API：`anonymous.blogmesh.halo.run`；Console API：`console.api.blogmesh.halo.run`
- 常量集中在 `MeshConstants`；设置 DTO 为 `MeshSettings`；CR 类名与 kind 一致（`MeshPeer` 等）
- UI 路由与文案使用「Blog Mesh」；文件与标识符用 `blogmesh` / `blog-mesh` 保持一致

### 14.3 实现约定

- Java 21、Reactor（`Mono`/`Flux`），禁止在 WebFlux 链上阻塞 I/O
- 自定义模型用 Halo Extension + `SchemeManager` 注册；查询优先用已声明索引
- 匿名接口必须过协议门禁（除 `node`/`health`）；写路径（connect / inbound）做 SSRF 与限流
- 持久化主键约定见实现计划（`peerNodeId + permalink` 等）；upsert，避免重复卡片
- Console UI 使用 `@halo-dev/components`，与 Halo Console 视觉一致，不做独立营销页风格
- 测试：JUnit 5 + Mockito + Reactor Test；核心门禁、SSRF、同步/Gossip 边界必须有单测；提交前相关测试通过

### 14.4 提交与文档

- Commit 信息简洁说明意图（`feat`/`fix`/`chore`/`docs`）；一次提交对应一个可审查切片
- README 须含协议/合规免责声明（见 §11）；不在代码注释里写长篇法律文案
- 不提交密钥、本地 Halo 数据目录、`node_modules`、构建产物

## 15. 后续演进（非 MVP）

以下不阻塞 MVP，仅作扩展方向备忘：

- 主题模板美化与分页体验
- 协议版本协商与多版本共存
- 更细的暴露策略（按分类/标签）
- 可选的出站签名或共享密钥（仍保持无中心）
