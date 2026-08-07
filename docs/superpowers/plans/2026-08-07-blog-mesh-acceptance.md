# Blog Mesh 双站验收清单（Task 12）

在两台（或两个）已安装本插件的 Halo 实例上手工验证：

- [ ] A、B 均签署协议并启用 `meshEnabled`
- [ ] A 手动连接 B 后，A 的 Console「我的网格」与前台 `/mesh` 能看到 B 的文章卡片，点击跳转 B 原文
- [ ] B 的「谁连过我」能看到 A
- [ ] 若 B 已连接 C，A 从 B Gossip 后，C 仅出现在「发现」列表（未自动连接）
- [ ] 未签署时 `posts` / `feed.xml` 返回 403，`node` / `health` 返回 200
- [ ] `/mesh/feed.xml` 条目与 `posts` 暴露集合一致

记录环境、插件版本与结果；缺陷回对应 Task 修复。
