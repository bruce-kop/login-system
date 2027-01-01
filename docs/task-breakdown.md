# 开发任务分配 — 登录页面系统

> 由协调者依据 `docs/architecture.md` 派发；T4/T5/T6 **并行**开工，三者全部完成后再派 T7 联调与测试。
> 每个 worker 只能写自己的文件作用域，禁止跨角色修改；接口字段有歧义时向协调者提问，不得私自新增约定。

## 后端开发（T4，codex）

- **目标**：按 `docs/architecture.md` 的 API 契约与数据模型，实现全部后端能力。
- **目录作用域**：`backend/**`（Maven 工程；不得修改 `frontend/`、部署文件、`docs/` 他人产物）。
- **输入**：`docs/prd.md`、`docs/architecture.md`。
- **交付物**：
  - 可编译可运行的 Spring Boot 3 工程；`mvn test` 通过。
  - Flyway 迁移脚本（`V1__init.sql`：`user_account`、`login_audit`；`backend/src/main/resources/db/migration/`）。
  - 启动引导器：`user_account` 为空时从 `ADMIN_USERNAME/ADMIN_EMAIL/ADMIN_PASSWORD` 创建初始账号（BCrypt）。
  - 接口实现（严格对齐契约）：`GET /api/auth/captcha`、`POST /api/auth/login`、`POST /api/auth/refresh`、`POST /api/auth/logout`、`POST /api/password/forgot`、`POST /api/password/reset`、`GET /api/auth/me`、`GET /api/health`。
  - 安全组件：Spring Security 配置、JWT 过滤器（验签/过期/`type=access`/黑名单）、BCrypt、验证码生成器、邮件发送（`MAIL_DEV_MODE=true` 时打印验证码到日志）、登录失败锁定、统一响应/错误码/全局异常处理。
  - Redis 键实现：`captcha:*`、`login:fail:*`、`pwd:reset:*`、`pwd:reset:attempts:*`、`refresh:*`、`jwt:blacklist:*`（键名与 TTL 严格按架构 4.2）。
  - `application.yml` + 环境变量占位（见架构第 8 节），真实凭据从环境变量注入。
  - 单元测试 + MockMvc 接口测试（覆盖登录成功/失败/锁定、验证码、忘记/重置密码、鉴权守卫）。
  - `backend/README.md`：启动与验证说明。
- **完成判据**：`mvn test` 全绿；接口路径/字段/状态码/错误码与 `docs/architecture.md` 第 5 章逐条一致；构建产物固定为 `backend/target/login-system.jar`。
- **停止条件**：不得替换锁定技术栈；不得修改 API 契约或新增未定义字段（需变更先经协调者通知前端）。

## 前端开发（T5，claude）

- **目标**：按 `docs/prd.md` 与 `docs/architecture.md` 契约，实现 React 登录页面系统。
- **目录作用域**：`frontend/**`（React 18 + TS + Vite；不得修改 `backend/`、部署文件、`docs/` 他人产物）。
- **输入**：`docs/prd.md`、`docs/architecture.md`。
- **交付物**：
  - Vite React 18 + TS 工程；`npm install && npm run build` 通过；`frontend/dist/` 为构建产物。
  - 页面：登录页（账号/密码/图形验证码/记住我/忘记密码/登录）、找回密码页（用户名 → 邮箱验证码 → 新密码+确认）、首页占位欢迎页（展示 `/api/auth/me` 返回的用户名 + 欢迎语 + 退出入口）。
  - 交互：表单即时校验与后端错误提示（按错误码表分支）、密码掩码、提交防重复、验证码「换一张」局部刷新、错误时自动刷新验证码、锁定倒计时提示。
  - 请求层：Axios 封装，`baseURL` 取 `VITE_API_BASE_URL`（默认 `/api`）；请求拦截器附 `Authorization: Bearer`；响应拦截器统一处理信封与 401。
  - 认证状态：accessToken 仅存内存（React context/模块变量，**不落 localStorage/sessionStorage**）；应用启动调 `/api/auth/refresh` 恢复会话；路由守卫（React Router）未登录跳 `/login?redirect=<当前路径>`。
  - 回跳：登录成功跳 `redirect`（仅当以 `/` 开头且不以 `//` 开头）否则 `/`；退出登录调 `/api/auth/logout` 后清内存并跳登录页。
  - 响应式适配桌面/移动端；label 关联、键盘可操作、错误提示可读。
  - 基础组件/交互测试 + `frontend/README.md`。
- **完成判据**：`npm run build` 通过；页面元素与交互覆盖 PRD 第 2、3 章；接口调用字段/错误码处理与 `docs/architecture.md` 第 5 章一致。
- **停止条件**：不得替换锁定技术栈；不得把 accessToken 写入 localStorage 等非内存存储；接口字段有歧义时向协调者提问。

## 运维工程师（T6，codex）

- **目标**：按 `docs/architecture.md` 拓扑完成容器化与部署配置。
- **目录作用域**：`backend/Dockerfile`、`frontend/Dockerfile`、`nginx/default.conf`、`docker-compose.yml`、`.env.example`、`.dockerignore`（不得修改业务代码与 `docs/` 他人产物）。
- **输入**：`docs/architecture.md`（拓扑、端口、环境变量清单）、T4/T5 构建产物约定。
- **交付物**：
  - `backend/Dockerfile`（多阶段：Maven 构建 → JRE 运行，非 root，产物 `login-system.jar`）。
  - `frontend/Dockerfile`（多阶段：Node 构建 → nginx，产物 `frontend/dist`）。
  - `nginx/default.conf`：静态资源、SPA 回退（`try_files ... /index.html`）、`/api` 反代 `backend:8080`、安全响应头。
  - `docker-compose.yml`：`mysql` / `redis` / `backend` / `frontend` 四服务；健康检查与依赖顺序；named volume 持久化；仅 `frontend` 发布 80。
  - `.env.example`（占位值，对应架构第 8 节全量变量）；`.dockerignore`。
  - `docker-compose` 启动说明。
- **完成判据**：`docker compose config` 校验通过；镜像可构建（本机无 Docker 守护进程时明确说明未验证项并列出）。
- **停止条件**：不得提交真实密钥/密码；`.env.example` 只放占位值；不得修改业务代码。

## 依赖关系与合并顺序

1. **并行**：T4、T5、T6 在 T3 架构定稿后同时开工。
   - 解耦契约：T6 无需等待 T4/T5 代码，按「后端产物 `backend/target/login-system.jar`、前端产物 `frontend/dist/`、Nginx 反代 `/api` → `backend:8080`」即可并行编写。
2. **合并顺序**：三个 worker 各自在独立 worktree 完成并 `worker_done` → 协调者逐一评审合并到 `main`。
3. **后续**：三者全部完成且合并后，派发 T7 联调与测试（`docker compose up` 全链路验证），测试门禁通过后 T8 提交 GitHub。
4. **接口变更流程**：任何一方发现契约歧义/需变更，不得私自修改 `docs/architecture.md`，必须先 `orca orchestration ask` 协调者，由协调者统一定稿并同步其余方。
