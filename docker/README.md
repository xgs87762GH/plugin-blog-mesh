# Docker 多站联调

默认 4 节点 Compose lab（可开 `extra` profile 到 6）。每站独立 PostgreSQL，插件 jar 挂载自 `plugins/`。

## 启动

```powershell
# 先把构建产物放到 plugins/
Copy-Item -Force ..\build\libs\plugin-blog-mesh-*.jar .\plugins\plugin-blog-mesh.jar
docker compose up -d
```

浏览器：`http://localhost:8091`～`8094`（A～D）。

容器互连 / `publicBaseUrl` 用服务名，例如 `http://halo-b:8090`，不要用 `localhost:809x`。

## 换包

```powershell
..\gradlew.bat build -x test
Copy-Item -Force (Get-ChildItem ..\build\libs\plugin-blog-mesh-*.jar | Select-Object -First 1).FullName .\plugins\plugin-blog-mesh.jar
docker compose up -d --force-recreate halo-a halo-b halo-c halo-d
```

本地可另写 `deploy-plugin.ps1` 做一键构建换包；该脚本在仓库 `.gitignore` 中，**不要提交**。

## 注意

- Halo Console 中开启「允许私网」以便容器网互通。
- `data/` 与 `plugins/*.jar` 均不入库。
