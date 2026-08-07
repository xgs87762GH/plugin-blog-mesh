# Blog Mesh（plugin-blog-mesh）Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 交付 Halo 插件 `plugin-blog-mesh`：纯 Gossip 网格、协议门禁、公开 API + feed、连接/同步/发现、Console（MVP）与主题 `/mesh`。

**Architecture:** 单插件内嵌迷你网格。本站用 Halo Extension CR 持久化 `MeshPeer` / `MeshConnection` / `RemotePostCard` / `InboundConnection`；匿名 `CustomEndpoint` 暴露 `node/health/posts/peers/connections`；定时任务同步已连接对端 posts 并 Gossip peers 进发现列表；Console Vue 管理签署/发现/我的网格；主题路由 `/mesh` 展示 `displayEnabled` 连接下的卡片并跳原站。

**Tech Stack:** Java 21、Gradle、Halo Plugin DevTools `0.8.0`、Halo API `>=2.25`、Spring WebFlux、Lombok、JUnit 5 + Mockito + Reactor Test、Vue 3 + `@halo-dev/ui-shared` + Rsbuild（对齐 `plugin-restricted-reading`）。

## Global Constraints

- 作者 / 包名：Gordon / `com.gordon.blogmesh`（对齐参考插件风格）
- Halo：`requires: ">=2.25.0"`；`implementation platform('run.halo.tools.platform:plugin:2.25.0')`
- 匿名 API group：`anonymous.blogmesh.halo.run` / `v1alpha1`
- Console API group：`console.api.blogmesh.halo.run` / `v1alpha1`
- Extension group：`blogmesh.halo.run` / `v1alpha1`
- 网格协议版本常量：`protocolVersion = "1"`（不兼容则拒绝连接）
- 默认许可证：`CC-BY-4.0`；启用前必须 `agreementAccepted=true`
- 未签署：`posts` / `peers` / `connections` / `feed.xml` → `403`；`node` / `health` 仍可访问
- 发现 ≠ 连接；Gossip 只写发现列表；仅显式连接后同步 posts
- 只缓存元数据卡片，不存全文；点击跳原站
- SSRF：仅 http/https；默认禁私网/回环；限制重定向次数
- 参考实现：`D:\loongair\project\myself\plugin-restricted-reading`（脚手架、限流、CustomEndpoint、settings、UI 构建）
- 设计文档：`docs/superpowers/specs/2026-08-07-blog-mesh-design.md`
- 代码规范（§14）：高内聚低耦合（endpoint 薄、service 厚、PeerHttpClient 唯一出站）；高扩展但 YAGNI；发现路径不得创建 Connection；Java 21 + Reactor 不阻塞；单测覆盖门禁/SSRF/同步边界；Commit 按可审查切片

---

## File Structure

```text
plugin-blog-mesh/
├── build.gradle
├── settings.gradle
├── gradle.properties
├── gradlew / gradlew.bat / gradle/wrapper/
├── .gitignore
├── LICENSE                    # GPL-3.0（与参考插件一致）
├── README.md
├── src/main/java/com/gordon/blogmesh/
│   ├── PluginBlogMeshPlugin.java
│   ├── constant/MeshConstants.java
│   ├── config/MeshSettings.java
│   ├── config/PluginSettingsService.java
│   ├── extension/
│   │   ├── MeshPeer.java
│   │   ├── MeshConnection.java
│   │   ├── RemotePostCard.java
│   │   └── InboundConnection.java
│   ├── dto/
│   │   ├── NodeInfo.java
│   │   ├── HealthInfo.java
│   │   ├── PostCardDto.java
│   │   ├── PeerCardDto.java
│   │   ├── ConnectionRegisterRequest.java
│   │   └── PageResult.java
│   ├── endpoint/
│   │   ├── MeshAnonymousEndpoint.java
│   │   ├── MeshConsoleEndpoint.java
│   │   └── MeshFeedRouter.java          # GET /mesh/feed.xml
│   ├── theme/MeshThemeRouter.java       # GET /mesh
│   ├── client/PeerHttpClient.java
│   ├── service/
│   │   ├── AgreementGate.java
│   │   ├── NodeIdentityService.java
│   │   ├── LocalPostIndexService.java
│   │   ├── SsrfGuard.java
│   │   ├── MeshRateLimiterSupport.java
│   │   ├── PeerConnectService.java
│   │   ├── PostSyncService.java
│   │   ├── GossipDiscoveryService.java
│   │   ├── PeerHealthService.java
│   │   └── InboundConnectionService.java
│   └── scheduler/MeshScheduler.java
├── src/main/resources/
│   ├── plugin.yaml
│   ├── logo.png
│   ├── extensions/
│   │   ├── settings.yaml
│   │   ├── role-template-anonymous.yaml
│   │   └── role-template-console.yaml
│   └── templates/mesh.html
├── src/test/java/com/gordon/blogmesh/...
└── ui/                                  # Console Vue
    ├── package.json / rsbuild.config.ts / ...
    └── src/
        ├── index.ts
        ├── views/
        │   ├── MeshLayout.vue
        │   ├── SettingsView.vue
        │   ├── DiscoveryView.vue
        │   └── MyMeshView.vue
        └── api/mesh-console.ts
```

---

### Task 1: 插件脚手架（Gradle + plugin.yaml + 空 UI）

**Files:**
- Create: 从 `plugin-restricted-reading` 复制并改名的根工程与 `ui/` 脚手架（见步骤）
- Create: `src/main/java/com/gordon/blogmesh/PluginBlogMeshPlugin.java`
- Create: `src/main/resources/plugin.yaml`
- Create: `src/test/java/com/gordon/blogmesh/PluginBlogMeshPluginTest.java`
- Test: `PluginBlogMeshPluginTest`

**Interfaces:**
- Consumes: 无
- Produces: 可编译的空插件；主类 `PluginBlogMeshPlugin extends BasePlugin`

- [ ] **Step 1: 复制脚手架并改名**

在仓库根目录执行（PowerShell）：

```powershell
$ref = "D:\loongair\project\myself\plugin-restricted-reading"
$dst = "D:\loongair\project\myself\plugin-blog-mesh"

# 保留已有 docs/
Copy-Item "$ref\build.gradle","$ref\settings.gradle","$ref\gradle.properties","$ref\.gitignore","$ref\.editorconfig","$ref\LICENSE","$ref\gradlew","$ref\gradlew.bat" $dst -Force
Copy-Item "$ref\gradle" $dst\gradle -Recurse -Force
Copy-Item "$ref\ui" $dst\ui -Recurse -Force
# 删除 ui/node_modules、ui/build、参考业务源码痕迹
Remove-Item -Recurse -Force "$dst\ui\node_modules","$dst\ui\build" -ErrorAction SilentlyContinue
Get-ChildItem "$dst\ui\src" -Recurse -File | Remove-Item -Force
```

编辑 `settings.gradle`：

```gradle
pluginManagement {
    repositories {
        gradlePluginPortal()
    }
}

plugins {
    id 'org.gradle.toolchains.foojay-resolver-convention' version '0.9.0'
}

rootProject.name = 'plugin-blog-mesh'
include 'ui'
```

编辑根 `build.gradle`：将 `group` 改为 `com.gordon.blogmesh`；其余保持与参考一致（devtools 0.8.0、platform 2.25.0、processUiResources、halo.version=2.25）。

编辑 `ui/build.gradle`：`group 'com.gordon.blogmesh.ui'`。

编辑 `ui/package.json`：去掉 richtext-editor / tipTap 依赖（本插件无编辑器扩展）；保留 `@halo-dev/components`、`@halo-dev/ui-shared`、vue、rsbuild 等。

- [ ] **Step 2: 写入 plugin.yaml 与主类**

`src/main/resources/plugin.yaml`：

```yaml
apiVersion: plugin.halo.run/v1alpha1
kind: Plugin
metadata:
  name: plugin-blog-mesh
spec:
  enabled: true
  requires: ">=2.25.0"
  author:
    name: Gordon
    website: https://github.com/myselfe
  logo: logo.png
  homepage: https://github.com/myselfe/plugin-blog-mesh#readme
  repo: https://github.com/myselfe/plugin-blog-mesh
  issues: https://github.com/myselfe/plugin-blog-mesh/issues
  displayName: "Blog Mesh"
  description: "去中心化博客网格：Gossip 发现、元数据同步、协议门禁"
  settingName: plugin-blog-mesh-settings
  configMapName: plugin-blog-mesh-configmap
  license:
    - name: "GPL-3.0"
      url: "https://github.com/myselfe/plugin-blog-mesh/blob/main/LICENSE"
```

复制参考插件 `logo.png` 到 `src/main/resources/logo.png`（后续可换）。

`PluginBlogMeshPlugin.java`：

```java
package com.gordon.blogmesh;

import org.springframework.stereotype.Component;
import run.halo.app.plugin.BasePlugin;
import run.halo.app.plugin.PluginContext;

@Component
public class PluginBlogMeshPlugin extends BasePlugin {

    public PluginBlogMeshPlugin(PluginContext pluginContext) {
        super(pluginContext);
    }

    @Override
    public void start() {
        // schemes registered in later tasks
    }

    @Override
    public void stop() {
        // cleanup in later tasks
    }
}
```

`ui/src/index.ts`：

```ts
import { definePlugin } from '@halo-dev/ui-shared'

export default definePlugin({
  components: {},
  routes: [],
})
```

- [ ] **Step 3: 写失败可复现的冒烟测试，再实现最小主类（已实现）并跑通**

```java
package com.gordon.blogmesh;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import run.halo.app.plugin.PluginContext;

@ExtendWith(MockitoExtension.class)
class PluginBlogMeshPluginTest {

    @Mock
    PluginContext context;

    @InjectMocks
    PluginBlogMeshPlugin plugin;

    @Test
    void contextLoads() {
        plugin.start();
        plugin.stop();
    }
}
```

- [ ] **Step 4: 运行测试**

```powershell
.\gradlew.bat test --tests com.gordon.blogmesh.PluginBlogMeshPluginTest
```

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "$(cat <<'EOF'
chore: scaffold plugin-blog-mesh from restricted-reading

EOF
)"
```

（Windows 若无 bash HEREDOC，用：`git commit -m "chore: scaffold plugin-blog-mesh from restricted-reading"`）

---

### Task 2: 常量、设置模型、协议门禁

**Files:**
- Create: `src/main/java/com/gordon/blogmesh/constant/MeshConstants.java`
- Create: `src/main/java/com/gordon/blogmesh/config/MeshSettings.java`
- Create: `src/main/java/com/gordon/blogmesh/config/PluginSettingsService.java`
- Create: `src/main/java/com/gordon/blogmesh/service/AgreementGate.java`
- Create: `src/main/resources/extensions/settings.yaml`
- Test: `src/test/java/com/gordon/blogmesh/service/AgreementGateTest.java`

**Interfaces:**
- Consumes: `ReactiveSettingFetcher`
- Produces:
  - `MeshConstants.PROTOCOL_VERSION = "1"`
  - `MeshConstants.ANONYMOUS_API_GROUP = "anonymous.blogmesh.halo.run"`
  - `MeshConstants.CONSOLE_API_GROUP = "console.api.blogmesh.halo.run"`
  - `MeshConstants.EXTENSION_GROUP = "blogmesh.halo.run"`
  - `PluginSettingsService.basic(): Mono<MeshSettings>`
  - `AgreementGate.requireMeshOpen(MeshSettings): void` — 未签署或未启用则抛 `ResponseStatusException(403)`
  - `AgreementGate.isOpen(MeshSettings): boolean`

- [ ] **Step 1: 写失败测试**

```java
package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.gordon.blogmesh.config.MeshSettings;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AgreementGateTest {

    private final AgreementGate gate = new AgreementGate();

    @Test
    void requireMeshOpen_rejectsWhenNotAccepted() {
        MeshSettings s = new MeshSettings();
        s.setAgreementAccepted(false);
        s.setMeshEnabled(true);
        assertThrows(ResponseStatusException.class, () -> gate.requireMeshOpen(s));
    }

    @Test
    void requireMeshOpen_rejectsWhenDisabled() {
        MeshSettings s = new MeshSettings();
        s.setAgreementAccepted(true);
        s.setMeshEnabled(false);
        assertThrows(ResponseStatusException.class, () -> gate.requireMeshOpen(s));
    }

    @Test
    void requireMeshOpen_allowsWhenAcceptedAndEnabled() {
        MeshSettings s = new MeshSettings();
        s.setAgreementAccepted(true);
        s.setMeshEnabled(true);
        assertDoesNotThrow(() -> gate.requireMeshOpen(s));
    }
}
```

- [ ] **Step 2: 运行确认失败**

```powershell
.\gradlew.bat test --tests com.gordon.blogmesh.service.AgreementGateTest
```

Expected: FAIL（类不存在）

- [ ] **Step 3: 实现常量、设置、门禁与 settings.yaml**

`MeshConstants.java`：

```java
package com.gordon.blogmesh.constant;

public final class MeshConstants {
    public static final String PROTOCOL_VERSION = "1";
    public static final String ANONYMOUS_API_GROUP = "anonymous.blogmesh.halo.run";
    public static final String CONSOLE_API_GROUP = "console.api.blogmesh.halo.run";
    public static final String EXTENSION_GROUP = "blogmesh.halo.run";
    public static final String API_VERSION = "v1alpha1";
    public static final String SETTINGS_GROUP = "basic";
    public static final String DEFAULT_LICENSE = "CC-BY-4.0";
    public static final String AGREEMENT_VERSION = "1";

    private MeshConstants() {}
}
```

`MeshSettings.java`：

```java
package com.gordon.blogmesh.config;

import com.gordon.blogmesh.constant.MeshConstants;
import java.time.Instant;
import lombok.Data;

@Data
public class MeshSettings {
    public static final String GROUP = MeshConstants.SETTINGS_GROUP;

    private Boolean agreementAccepted = false;
    private Instant acceptedAt;
    private String agreementVersion;
    private String license = MeshConstants.DEFAULT_LICENSE;
    private String licenseUrl;
    private String exposeMode = "PUBLIC_ONLY"; // PUBLIC_ONLY | ALL_PUBLISHED
    private Boolean meshEnabled = false;
    private Integer syncIntervalMinutes = 30;
    private Integer healthIntervalMinutes = 10;
    private Integer discoveryMaxPeers = 200;

    public boolean isAgreementAccepted() {
        return Boolean.TRUE.equals(agreementAccepted);
    }

    public boolean isMeshEnabled() {
        return Boolean.TRUE.equals(meshEnabled);
    }

    public int safeSyncIntervalMinutes() {
        return syncIntervalMinutes == null || syncIntervalMinutes < 1 ? 30 : syncIntervalMinutes;
    }

    public int safeHealthIntervalMinutes() {
        return healthIntervalMinutes == null || healthIntervalMinutes < 1 ? 10 : healthIntervalMinutes;
    }

    public int safeDiscoveryMaxPeers() {
        return discoveryMaxPeers == null || discoveryMaxPeers < 1 ? 200 : discoveryMaxPeers;
    }
}
```

`PluginSettingsService`：与参考插件相同模式，`fetch(GROUP, MeshSettings.class).defaultIfEmpty(new MeshSettings())`。

`AgreementGate`：

```java
package com.gordon.blogmesh.service;

import com.gordon.blogmesh.config.MeshSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AgreementGate {

    public boolean isOpen(MeshSettings settings) {
        return settings != null && settings.isAgreementAccepted() && settings.isMeshEnabled();
    }

    public void requireMeshOpen(MeshSettings settings) {
        if (!isOpen(settings)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Blog Mesh requires agreement acceptance and meshEnabled=true");
        }
    }
}
```

`extensions/settings.yaml`：FormKit 表单，字段对齐 `MeshSettings`（checkbox 同意、license select、exposeMode select、meshEnabled、三个 interval/max）。**注意：** 签署语义以后续 Console 专用 API 为准时，settings 表单可先做管理员可读配置；首次门禁勾选写入由 Task 8 Console API 负责（避免仅改 ConfigMap 绕过文案确认——Console「签署」接口必须写入 `agreementAccepted/acceptedAt/agreementVersion`）。

- [ ] **Step 4: 跑测试 PASS**

```powershell
.\gradlew.bat test --tests com.gordon.blogmesh.service.AgreementGateTest
```

- [ ] **Step 5: Commit**

```bash
git commit -m "feat: add mesh settings and agreement gate"
```

---

### Task 3: Extension 模型注册（MeshPeer / Connection / RemotePostCard / Inbound）

**Files:**
- Create: `extension/MeshPeer.java`、`MeshConnection.java`、`RemotePostCard.java`、`InboundConnection.java`
- Modify: `PluginBlogMeshPlugin.java`（`SchemeManager.register` / `unregister`）
- Test: `src/test/java/com/gordon/blogmesh/extension/ExtensionGvkTest.java`

**Interfaces:**
- Consumes: `SchemeManager`
- Produces: 四类 CR，group=`blogmesh.halo.run`，version=`v1alpha1`

字段（spec）：

| Kind | 关键字段 |
|------|----------|
| MeshPeer | baseUrl, nodeId, displayName, status(`discovered`/`connected`/`offline`/`degraded`), source(`manual`/`gossip`), lastHealthAt, lastError, protocolVersion |
| MeshConnection | peerName（MeshPeer metadata.name）, peerNodeId, displayEnabled, lastSyncAt, inboundAck |
| RemotePostCard | peerNodeId, peerDisplayName, title, summary, cover, permalink, publishedAt, updatedAt, license, stale |
| InboundConnection | remoteNodeId, remoteBaseUrl, remoteSiteName, firstSeenAt, lastSeenAt, userAgent |

索引建议：
- MeshPeer: `spec.nodeId`, `spec.status`, `spec.source`
- MeshConnection: `spec.peerNodeId`, `spec.displayEnabled`
- RemotePostCard: `spec.peerNodeId`, `spec.permalink`, `spec.publishedAt`
- InboundConnection: `spec.remoteNodeId`

`metadata.name` 约定：
- MeshPeer: 稳定 slug，例如 `peer-<sha1(nodeId或规范化baseUrl)前12位>`
- MeshConnection: 与 peerName 相同或 `conn-<peerName>`
- RemotePostCard: `card-<sha1(peerNodeId + '\n' + permalink)前16位>`
- InboundConnection: `in-<sha1(remoteNodeId)前12位>`

- [ ] **Step 1: 写 GVK 断言测试**

```java
@Test
void meshPeerGvk() {
    var gvk = Scheme.getGvkFromType(MeshPeer.class);
    assertEquals("blogmesh.halo.run", gvk.group());
    assertEquals("v1alpha1", gvk.version());
    assertEquals("MeshPeer", gvk.kind());
}
```

对其余三个 kind 同样断言。

- [ ] **Step 2: 运行确认失败 → Step 3: 实现四类 Extension + Plugin start/stop 注册**

`MeshPeer` 示例骨架：

```java
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(group = MeshConstants.EXTENSION_GROUP, version = MeshConstants.API_VERSION,
    kind = "MeshPeer", plural = "meshpeers", singular = "meshpeer")
public class MeshPeer extends AbstractExtension {
    private Spec spec;

    @Data
    public static class Spec {
        private String baseUrl;
        private String nodeId;
        private String displayName;
        private String status;   // discovered|connected|offline|degraded
        private String source;   // manual|gossip
        private Instant lastHealthAt;
        private String lastError;
        private String protocolVersion;
    }
}
```

`PluginBlogMeshPlugin.start()`：依次 `schemeManager.register(... , indexSpecs -> ...)`；`stop()`：`unregister(Scheme.buildFromType(...))`。

- [ ] **Step 4: 测试 PASS → Step 5: Commit**

```bash
git commit -m "feat: register mesh extension schemes"
```

---

### Task 4: SSRF 防护与对端 HTTP 客户端

**Files:**
- Create: `service/SsrfGuard.java`、`client/PeerHttpClient.java`
- Test: `service/SsrfGuardTest.java`

**Interfaces:**
- Consumes: 无（纯工具）/ `WebClient.Builder`（插件内 `@Bean` 或构造注入）
- Produces:
  - `SsrfGuard.normalizeAndValidate(String rawUrl): URI` — 规范化去尾斜杠；仅 http/https；拒绝 localhost、`127.0.0.0/8`、`10/8`、`172.16/12`、`192.168/16`、link-local、IPv6 回环；拒绝 userinfo
  - `PeerHttpClient.getJson(URI base, String path, Class<T> type): Mono<T>`
  - `PeerHttpClient.postJson(URI base, String path, Object body): Mono<Void>`
  - 超时：连接 5s / 读 15s；最大跟随重定向 3；每次跳转再过 `SsrfGuard`

- [ ] **Step 1: 写 SsrfGuard 测试**

覆盖：`https://blog.example.com/` → `https://blog.example.com`；拒绝 `http://127.0.0.1`、`http://192.168.1.1`、`file:///etc/passwd`、带 userinfo。

- [ ] **Step 2: FAIL → Step 3: 实现 SsrfGuard + PeerHttpClient → Step 4: PASS → Step 5: Commit**

```bash
git commit -m "feat: add SSRF guard and peer HTTP client"
```

---

### Task 5: 本站身份与本地 posts 索引

**Files:**
- Create: `service/NodeIdentityService.java`、`service/LocalPostIndexService.java`、`dto/*.java`（NodeInfo, HealthInfo, PostCardDto, PageResult）
- Test: `service/LocalPostIndexServiceTest.java`（Mock `ReactiveExtensionClient` / Post 列表）

**Interfaces:**
- Produces:
  - `NodeIdentityService.nodeId(): Mono<String>` — 稳定 ID：优先读/写插件 ConfigMap 或 Extension 注解；MVP 可用 `sha256(externalUrl)` 持久化到 settings 旁路存储；推荐在首次启动写入 `MeshNodeState` 单例 CR 或 ConfigMap key `nodeId`
  - `NodeIdentityService.buildNodeInfo(): Mono<NodeInfo>`
  - `NodeIdentityService.buildHealthInfo(): Mono<HealthInfo>`
  - `LocalPostIndexService.listExposedPosts(MeshSettings, page, size): Mono<PageResult<PostCardDto>>`
  - exposeMode：`PUBLIC_ONLY` → 仅 `Post.Visible.PUBLIC` 且已发布；`ALL_PUBLISHED` → 所有已发布（含内部可见若 Halo 模型支持则按「已发布」过滤，不含草稿）

`NodeInfo` 字段：siteName, baseUrl, nodeId, pluginVersion, protocolVersion, exposeMode, license, licenseUrl, agreementAccepted, meshEnabled, postCount。

`HealthInfo`：status(`UP`/`DOWN`), protocolVersion, agreementAccepted, meshEnabled, serverTime。

- [ ] **Step 1–5: TDD 实现 LocalPostIndex 过滤逻辑 + Commit**

```bash
git commit -m "feat: add node identity and local post index"
```

---

### Task 6: 匿名公开 API（node / health / posts / peers / connections）

**Files:**
- Create: `endpoint/MeshAnonymousEndpoint.java`
- Create: `service/InboundConnectionService.java`
- Create: `service/MeshRateLimiterSupport.java`（复制参考 `UnlockRateLimiterSupport` 模式，前缀 `bm-`）
- Create: `src/main/resources/extensions/role-template-anonymous.yaml`
- Create: `support/ClientIpResolver.java`（可直接改编自参考插件）
- Test: `endpoint/MeshAnonymousEndpointTest.java`（用 mock 测门禁分支；或纯服务层测）

**Interfaces:**
- GroupVersion: `anonymous.blogmesh.halo.run/v1alpha1`
- Routes:
  - `GET /node` → NodeInfo（始终 200）
  - `GET /health` → HealthInfo（网格关闭时仍 200，`status` 可为 `UP` 但 `meshEnabled=false`）
  - `GET /posts?page=&size=` → 需门禁；默认 page=1 size=20 size≤100
  - `GET /peers` → 需门禁；返回**已连接**邻居的 PeerCardDto 列表（从 status=connected 的 MeshPeer + Connection）
  - `POST /connections` → 需门禁；body `ConnectionRegisterRequest{nodeId,baseUrl,siteName,pluginVersion,protocolVersion}`；按 nodeId upsert `InboundConnection`；限流按 IP

RBAC：

```yaml
apiVersion: v1alpha1
kind: Role
metadata:
  name: role-template-blog-mesh-anonymous
  labels:
    halo.run/role-template: "true"
    halo.run/hidden: "true"
    rbac.authorization.halo.run/aggregate-to-anonymous: "true"
rules:
  - apiGroups: ["anonymous.blogmesh.halo.run"]
    resources: ["node", "health", "posts", "peers", "connections"]
    verbs: ["get", "list", "create"]
```

（若 Halo 对 CustomEndpoint 资源名按路径末段映射，按实际 OpenAPI/运行结果微调 resources。）

- [ ] **Step 1: 门禁单测** — 未签署时 `AgreementGate` + posts handler 返回 403
- [ ] **Step 2–4: 实现 Endpoint + Inbound upsert + 限流 → PASS**
- [ ] **Step 5: Commit**

```bash
git commit -m "feat: expose anonymous mesh APIs with agreement gate"
```

---

### Task 7: feed.xml 镜像

**Files:**
- Create: `endpoint/MeshFeedRouter.java`（`@Bean RouterFunction`，路径 `GET /mesh/feed.xml`）
- Test: `endpoint/MeshFeedRouterTest.java`（断言未签署 403；签署后 content-type 含 xml，且条目与 LocalPostIndex 同源）

**Interfaces:**
- Consumes: `AgreementGate`, `PluginSettingsService`, `LocalPostIndexService`, `NodeIdentityService`
- Produces: RSS 2.0 或 Atom 1.0（二选一，推荐 **RSS 2.0**）；`<item>` 用 title/link/description/pubDate/guid=permalink；channel 用站点名与 baseUrl

实现要点：先 `settings` → `requireMeshOpen`；再 `listExposedPosts(1, 50)` 渲染 XML 字符串。

- [ ] **Step 1–5: TDD → Commit**

```bash
git commit -m "feat: add /mesh/feed.xml mirror of posts index"
```

---

### Task 8: 连接、同步、Gossip、Console API

**Files:**
- Create: `service/PeerConnectService.java`、`PostSyncService.java`、`GossipDiscoveryService.java`、`PeerHealthService.java`
- Create: `endpoint/MeshConsoleEndpoint.java`
- Create: `scheduler/MeshScheduler.java`
- Create: `extensions/role-template-console.yaml`
- Test: `service/PeerConnectServiceTest.java`、`PostSyncServiceTest.java`、`GossipDiscoveryServiceTest.java`

**Interfaces:**
- `PeerConnectService.connect(String rawBaseUrl): Mono<MeshConnection>`  
  流程：SSRF 规范化 → 拒绝连自己（nodeId/baseUrl）→ GET node+health → 校验 protocolVersion==`1` 且对端 agreement/mesh 开放 → upsert MeshPeer(status=connected,source=manual|keep) → upsert MeshConnection(displayEnabled=true,inboundAck=false) → 异步 POST 对端 `/connections`（失败仅标记 ack=false）→ 触发一次 `PostSyncService.syncPeer`
- `PeerConnectService.disconnect(String peerName): Mono<Void>` — 删 Connection；Peer 回 `discovered` 或删除；清该 peer 的 RemotePostCard
- `PostSyncService.syncPeer(MeshPeer): Mono<Void>` — 拉 `/posts` 全部分页；upsert RemotePostCard；主键 `peerNodeId+permalink`；本次未出现的标记 `stale=true` 并可删除
- `GossipDiscoveryService.discoverFrom(MeshPeer): Mono<Integer>` — GET `/peers`；对每个名片若本地不存在则建 MeshPeer(status=discovered,source=gossip)；受 `discoveryMaxPeers` 限制；**不**创建 Connection
- `PeerHealthService.probe(MeshPeer): Mono<MeshPeer>` — 连续失败 N=3 → offline；成功恢复 connected/discovered；同步失败可 degraded
- `MeshScheduler`：按 settings 间隔调度 sync / gossip / health（`@Scheduled` 或 Halo `ReactiveScheduler`；插件内用 `Schedulers` + `Disposable` 在 start/stop 管理亦可）

Console routes（`console.api.blogmesh.halo.run/v1alpha1`）：
- `POST /agreement/accept` — body `{license, licenseUrl?, exposeMode}` → 写 settings：accepted=true, acceptedAt=now, agreementVersion=`1`
- `PUT /settings/mesh` — 更新 meshEnabled/exposeMode/intervals（meshEnabled 仅当已签署）
- `GET /overview` — 本站 node 摘要 + 开放 URL 列表
- `GET /peers` — 发现+连接列表
- `POST /peers/connect` — `{baseUrl}`
- `POST /peers/{name}/sync`
- `POST /peers/{name}/disconnect`
- `PATCH /connections/{name}` — `{displayEnabled}`
- `GET /inbounds`
- `GET /remote-posts`

- [ ] **Step 1: PeerConnectService 单测** — mock PeerHttpClient 返回兼容 node；断言创建 Peer+Connection；protocol 不匹配失败
- [ ] **Step 2: Gossip 单测** — peers 响应写入 discovered，不创建 Connection
- [ ] **Step 3: PostSync 单测** — upsert + stale 清理
- [ ] **Step 4: 实现服务 + ConsoleEndpoint + Scheduler + RBAC**
- [ ] **Step 5: 测试 PASS + Commit**

```bash
git commit -m "feat: connect, sync, gossip, and console APIs"
```

---

### Task 9: Console UI（设置门禁 / 发现 / 我的网格）

**Files:**
- Create: `ui/src/views/MeshLayout.vue`、`SettingsView.vue`、`DiscoveryView.vue`、`MyMeshView.vue`
- Create: `ui/src/api/mesh-console.ts`
- Modify: `ui/src/index.ts`

**Interfaces:**
- Consumes: Console API paths under `/apis/console.api.blogmesh.halo.run/v1alpha1`
- Produces: Console 侧栏路由 `/blog-mesh`（名称可调）

`index.ts` 路由结构：

```ts
import { definePlugin } from '@halo-dev/ui-shared'
import MeshLayout from './views/MeshLayout.vue'
import SettingsView from './views/SettingsView.vue'
import DiscoveryView from './views/DiscoveryView.vue'
import MyMeshView from './views/MyMeshView.vue'

export default definePlugin({
  components: {},
  routes: [
    {
      parentName: 'Root',
      route: {
        path: '/blog-mesh',
        name: 'BlogMesh',
        component: MeshLayout,
        meta: { title: 'Blog Mesh', searchable: true, permissions: ['*'] },
        children: [
          { path: '', name: 'BlogMeshMy', component: MyMeshView, meta: { title: '我的网格' } },
          { path: 'discovery', name: 'BlogMeshDiscovery', component: DiscoveryView, meta: { title: '发现' } },
          { path: 'settings', name: 'BlogMeshSettings', component: SettingsView, meta: { title: '协议与设置' } },
        ],
      },
    },
  ],
})
```

页面行为：
1. **SettingsView**：协议摘要 + CC BY 4.0 链接；勾选同意；选 license / exposeMode；按钮「签署并启用」→ `POST /agreement/accept` + 开 mesh；展示可复制的 node/posts/peers/health/feed URL
2. **DiscoveryView**：输入 baseUrl「添加并连接」；列表展示 discovered/connected/offline；按钮「连接」；未签署时引导去 settings
3. **MyMeshView**：已连接表（状态、displayEnabled 开关、立即同步、断开）；Inbound 列表

UI 风格：使用 `@halo-dev/components`（VButton、VCard、VEntity 等），与 Halo Console 一致；**不**另起营销落地页视觉。

- [ ] **Step 1: 实现 api client + 三页 + 路由**
- [ ] **Step 2: `pnpm --dir ui build` 与 `.\gradlew.bat classes` 成功**
- [ ] **Step 3: Commit**

```bash
git commit -m "feat: add Blog Mesh console pages"
```

---

### Task 10: 主题前台 `/mesh`

**Files:**
- Create: `theme/MeshThemeRouter.java`
- Create: `src/main/resources/templates/mesh.html`
- Test: 可选 `MeshThemeRouterTest`（mock 列表非空时 model 含 posts）

**Interfaces:**
- `GET /mesh`（及可选 `/mesh/page/{page}`）
- 数据：所有 `displayEnabled=true` 的连接下、`stale!=true` 的 RemotePostCard，按 `publishedAt` 降序
- 模板变量：`posts`、`title`（如「网格文章」）
- 卡片展示：title、summary、cover、来源站名、license、「查看原文」→ `permalink` 外链

`mesh.html` 使用 Halo Thymeleaf 基础布局约定（参考 moments 插件模板风格）；主题可覆盖同名模板。

- [ ] **Step 1–4: 实现路由 + 默认模板 → 本地 Halo 手工点验 → Commit**

```bash
git commit -m "feat: add theme /mesh aggregate list"
```

---

### Task 11: 限流打磨、健康巡检默认值、README

**Files:**
- Modify: `MeshRateLimiterSupport`（posts/peers/connections 分层限额，connections 更严）
- Modify: `PeerHealthService` / Scheduler 确保发现列表也巡检
- Create: `README.md`（安装、开放 URL、协议免责声明、合规责任）
- Modify: 设计文档无需再改

README 必须包含设计文档第 11 节产品文案原则：签署表示同意按 exposeMode 提供元数据与链接；全文在原站；插件作者不提供法律意见。

- [ ] **Step 1: 补充限流单测（超限 429）**
- [ ] **Step 2: README**
- [ ] **Step 3: 全量 `.\gradlew.bat test` PASS**
- [ ] **Step 4: Commit**

```bash
git commit -m "docs: README and harden rate limits and health probes"
```

---

### Task 12: 双站点验收清单（手工）

不写代码。在两台（或两个 Halo 实例 + 两个插件 jar）上验证成功标准：

- [ ] A、B 均签署并启用
- [ ] A 手动连接 B → A Console / `/mesh` 见 B 卡片，点击跳 B 原文
- [ ] B「谁连过我」见 A
- [ ] B 已连 C 时，A Gossip 后 C 仅在发现列表
- [ ] 未签署时 posts/feed 403，node/health 200
- [ ] feed.xml 条目与 posts 暴露集合一致
- [ ] 记录结果到 PR/提交说明；若有缺陷回对应 Task 修

---

## Self-Review

1. **Spec coverage:**  
   协议门禁(T2/T6)、公开 API(T6)、feed(T7)、连接/同步/Gossip(T8)、Console(T9)、主题/mesh(T10)、SSRF/限流/健康(T4/T11)、MVP 切片与成功标准(T12) 均有对应任务。全文缓存/中心目录等非目标未列入。

2. **Placeholder scan:** 无 TBD；关键类型与路径已写明。

3. **Type consistency:** `protocolVersion="1"`、API groups、`MeshSettings` 字段、Extension kind 名在全文统一。

---
