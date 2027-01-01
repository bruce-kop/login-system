# 部署说明

本文说明如何使用 Docker Compose 部署登录页面系统。部署拓扑由 `frontend`、`backend`、`mysql` 和 `redis` 四个服务组成：只有前端向宿主机发布端口；Nginx 提供 React 静态资源和 SPA 路由回退，并把 `/api` 原样代理到后端；MySQL 和 Redis 仅连接内部数据网络。

## 1. 前提与交付物

需要 Docker Engine 24+（或 Docker Desktop 4.x）和 Docker Compose v2。后端构建要求仓库提供固定产物 `backend/target/login-system.jar`，构建输入为 `backend/pom.xml` 与 `backend/src/`；前端要求 `frontend/package.json`、`frontend/package-lock.json`、源码及 `npm run build`，产物必须包含 `frontend/dist/index.html`。

部署文件如下：

| 文件 | 作用 |
| --- | --- |
| `backend/Dockerfile` | Maven 多阶段构建；JRE 阶段安装健康检查客户端，并以 UID/GID `10001` 启动 |
| `frontend/Dockerfile` | Node 多阶段构建；使用只读静态资源和非特权 Nginx 镜像，以 UID/GID `101` 运行 |
| `nginx/default.conf` | 监听容器内 `8080`，配置 SPA 回退、`/api` 反向代理、健康检查、压缩、缓存和安全响应头 |
| `docker-compose.yml` | 编排四个服务、健康依赖、内部网络、命名卷和只读根文件系统 |
| `.env.example` | 非敏感部署变量名与占位值；不包含可直接用于生产的凭据 |
| `.dockerignore` | 避免 Git 数据、环境文件、依赖目录和业务无关内容进入构建上下文 |

两个镜像都以仓库根目录为构建上下文，因此前端镜像能复制根目录下的 `nginx/default.conf`。

## 2. 配置环境

复制示例文件并收紧权限：

```sh
cp .env.example .env
chmod 600 .env
```

逐项替换 `.env` 中所有 `CHANGE_ME` 值。`MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD`、`REDIS_PASSWORD`、`JWT_SECRET` 和 `ADMIN_PASSWORD` 是必填项；未设置时 Compose 会直接拒绝解析。JWT 密钥至少需要 256 bit 随机数据，可以用 `openssl rand -base64 48` 生成后写入本地 `.env`，不要把命令输出或 `.env` 提交到版本库。

`SPRING_DATASOURCE_URL` 中的数据库名必须与 `MYSQL_DATABASE` 一致。若修改 `MYSQL_DATABASE`，同步修改 URL；用户名和密码由 Compose 从同一组变量传给 MySQL 与后端，不需要重复填写。后端内部连接 Redis 时使用 `REDIS_PASSWORD`，并映射为 Spring 的 `SPRING_DATA_REDIS_PASSWORD`。

联调时可保留 `MAIL_DEV_MODE=true`，由后端把重置验证码写入受控日志。启用真实邮件前，将其改为 `false`，并填写可用的 SMTP 参数。生产环境应对 `.env` 使用受限文件权限或由部署平台的 secret 管理能力注入，环境变量和 Compose 展开后的配置都不得进入日志或工单。

`FRONTEND_HTTP_PORT` 默认是 `80`。非 root 宿主机环境或端口已被占用时，可以在 `.env` 中改成 `8080`。生产环境只应允许受信任入口访问该端口。

## 3. 构建与启动

先只检查配置和变量展开，再构建并启动：

```sh
docker compose config --quiet
docker compose build --pull
docker compose up -d
docker compose ps
```

首次启动时 MySQL 初始化数据库和 `MYSQL_USER`，后端等待 MySQL、Redis 均通过健康检查后启动，前端再等待后端健康后启动。初始管理员只会在用户表为空时创建；修改 `ADMIN_PASSWORD` 不会覆盖已经存在的账号。

查看后端和入口状态：

```sh
docker compose logs --tail=100 backend frontend
curl --fail --silent --show-error http://127.0.0.1:80/api/health
```

如果修改了 `FRONTEND_HTTP_PORT`，把上面的访问端口一并替换。后端健康接口应返回 `{"status":"UP"}`。`docker compose ps` 中四个服务最终都应显示健康；后端首次启动包含数据库迁移和初始账号写入，因此设置较长的启动观察期。完整登录流程还应通过实际前端入口验证验证码加载、登录、刷新、退出及找回密码；“记住我”使用 `Secure` Cookie，其刷新流程应在受信任的 HTTPS 入口验证。

## 4. 网络、端口与持久化

| 服务 | 容器端口 | 宿主机发布方式 | 网络 | 持久化 |
| --- | --- | --- | --- | --- |
| `frontend` | `8080` | `${FRONTEND_HTTP_PORT:-80}:8080` | `edge` | 镜像内静态资源 |
| `backend` | `8080` | 不发布 | `edge`、`data` | 无状态；`/tmp` 使用内存盘 |
| `mysql` | `3306` | 不发布 | 仅 `data` | `mysql_data:/var/lib/mysql` |
| `redis` | `6379` | 不发布 | 仅 `data` | `redis_data:/data` |

`data` 网络设置了 `internal: true`，数据库和 Redis 不能直接访问外网或从宿主机绕过 Nginx 访问。Redis 开启 AOF（`appendonly yes`），密码由环境变量在容器运行时注入。MySQL 启动入口按上游镜像机制切换到 `mysql` 用户；后端固定以 `10001:10001` 运行，前端固定以 `101:101` 运行，二者根文件系统均为只读。

`docker compose down` 会停止并删除容器和网络，但保留 `mysql_data`、`redis_data`，再次启动后数据仍在。只有明确需要清空全部业务数据时才使用 `docker compose down --volumes`；该命令会永久删除两个命名卷。

备份时应使用 MySQL 一致性导出，并把备份文件存放在受控位置。恢复前应先停止写入流量，并在独立环境演练恢复；不要用直接替换数据目录替代数据库备份。

## 5. 健康检查与依赖顺序

MySQL 通过带认证的 `mysqladmin ping` 检查，Redis 通过认证后的 `redis-cli ping` 检查；后端通过无鉴权的 `/api/health` 检查；Nginx 通过仅监听容器内部的 `/nginx-health` 检查。Nginx 的入口健康检查只表示静态服务与 Nginx 已启动，后端可用性由 `backend` 自身健康状态和经前端代理的 `/api/health` 验证。

后端健康后前端才启动；如果 MySQL 或 Redis 长时间不健康，`docker compose ps` 会保留各自状态，后端不会进入启动流程。定位时先查看依赖服务日志，再查看后端是否因数据库迁移、数据源或邮件配置失败而退出。

## 6. 传输安全与生产边界

Compose 的前端入口提供 HTTP，适合本机联调和位于受信任 TLS 终止器之后的内网部署。浏览器的刷新 Cookie 按架构固定为 `Secure`，因此生产登录必须经 HTTPS 访问；不要在公网直接暴露 `${FRONTEND_HTTP_PORT}`。将 TLS 终止器或反向代理放在前端之前，转发到 Compose 前端端口，并清除客户端伪造的转发头后再设置 `X-Forwarded-Proto: https`。Nginx 只接受 `http`/`https` 的该头值，其他值会回落到当前连接协议。

当前单机 Compose 没有高可用、自动故障转移或自动备份。生产需要数据库备份与恢复演练、日志和指标采集；多副本部署则应将 MySQL、Redis 和入口代理外置，并确保所有后端实例使用同一 `JWT_SECRET` 与 Redis 数据。

## 7. 常见问题

- `docker compose config` 提示变量必填：确认命令在仓库根目录执行、`.env` 存在且必填变量非空；容器运行身份不要用系统级 `env -i` 清掉部署变量。
- 端口不可用：调整 `FRONTEND_HTTP_PORT`，再执行 `docker compose up -d`；不要为 MySQL、Redis 或后端新增公网端口来规避代理问题。
- 后端启动失败：检查 `SPRING_DATASOURCE_URL` 与数据库变量是否一致，以及 32 字节以上 JWT 密钥和 Redis 密码是否已设置。不要从异常日志中复制或提交完整环境值。
- 前端可访问但 API 返回 502：先确认 `docker compose ps` 中后端健康，再检查前端与后端是否都连接 `edge` 网络以及 Nginx 上游名称是否为 `backend:8080`。
- 修改管理密码后没有生效：初始管理员只在空表时引导创建；已有账号应通过应用支持的密码流程管理，不能依赖重启覆盖密码。
