# Blog Mesh

Halo 插件：让安装同一插件的博客组成去中心化网格，通过 Gossip 发现邻居，显式连接后同步文章元数据卡片，点击跳转原文。

## 要求

- Halo `>= 2.25.0`
- Java 21（构建）

## 功能概览

- 启用前签署知识共享协议（默认 CC BY 4.0）
- 公开 API：`node` / `health` / `posts` / `peers` / `connections`
- RSS 镜像：`/mesh/feed.xml`
- Console：协议与设置、发现、我的网格
- 主题前台：`/mesh` 聚合列表（仅 `displayEnabled` 连接）

## 构建

```powershell
# 需要 JDK 21
.\gradlew.bat build
```

产物：`build/libs/plugin-blog-mesh-*.jar`

## 开放地址（插件启用且签署后）

- `/apis/anonymous.blogmesh.halo.run/v1alpha1/node`
- `/apis/anonymous.blogmesh.halo.run/v1alpha1/health`
- `/apis/anonymous.blogmesh.halo.run/v1alpha1/posts`
- `/apis/anonymous.blogmesh.halo.run/v1alpha1/peers`
- `/apis/anonymous.blogmesh.halo.run/v1alpha1/connections`
- `/mesh/feed.xml`
- 前台：`/mesh`

未签署时：`posts` / `peers` / `connections` / `feed.xml` 返回 403；`node` / `health` 仍可探活。

## 合规声明

使用者须对分享内容拥有相应权利，并自行承担合规责任。签署表示同意将按暴露范围选出的文章元数据与原文链接，按所选许可提供给其他 Blog Mesh 节点索引与展示卡片；全文仍在原站，版权与授权以原站与所选 license 为准。插件作者不提供法律意见。

## License

GPL-3.0
