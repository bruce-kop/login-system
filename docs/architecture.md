# 总体技术架构设计 — 登录页面系统

> 依据 `docs/prd.md` 撰写；技术栈锁定 Spring Boot 3.x + MySQL 8 + Redis + React 18 + Docker Compose。
> 本文档是 T4（后端）、T5（前端）、T6（运维）并行开发的唯一契约依据，接口、字段、状态码、错误码均已定稿，前后端不得再各自新增约定。

## 1. 架构总览与部署拓扑

### 1.1 部署拓扑（Docker Compose，单机）

```
                       ┌──────────────────────────────────────────────┐
                       │               Docker Compose                  │
                       │                                               │
  Browser ──HTTPS──▶   │  frontend (nginx)      :80                    │
                       │   ├─ 静态资源：React 构建产物 (frontend/dist)   │
                       │   ├─ SPA 回退：未知路由 → index.html           │
                       │   └─ 反向代理 /api → backend:8080             │
                       │          │                                    │
                       │          ▼                                    │
                       │  backend (Spring Boot 3) :8080（仅内网）       │
                       │   ├─ MySQL:3306（用户/审计，数据卷持久化）      │
                       │   └─ Redis:6379（验证码/失败计数/令牌，数据卷） │
                       └──────────────────────────────────────────────┘
```

| 服务 | 镜像/技术 | 对外端口 | 内部端口 | 说明 |
| --- | --- | --- | --- | --- |
| `frontend` | nginx（多阶段构建，含 React 产物） | `80:80`（主机可用 `8080:80` 便于无 root 调试） | 80 | 静态站点 + `/api` 反代 |
| `backend` | Spring Boot 3 / Java 17 | 不对外发布（调试可 `127.0.0.1:8080`） | 8080 | 全部 `/api/**` 接口 |
| `mysql` | MySQL 8 | 不对外发布 | 3306 | 用户、审计数据；named volume 持久化 |
| `redis` | Redis 7（官方镜像） | 不对外发布 | 6379 | 验证码、失败计数、令牌；named volume 持久化 |

**关键拓扑决策**：
- 前后端同源：浏览器只访问 `frontend` 一个源，Nginx 将 `/api` 反代到 `backend`，因此**生产环境无 CORS 问题**，Cookie 天然同源。
- 开发环境同样同源：Vite dev server（`5173`）通过 `server.proxy` 将 `/api` 代理到 `http://localhost:8080`，保证开发/生产行为一致（Cookie、相对路径无差异）。
- `mysql`/`redis` 仅在内网 Compose 网络可达，不暴露到宿主机公网；凭据全部由环境变量注入。

### 1.2 组件职责

| 组件 | 职责 |
| --- | --- |
| Nginx（frontend） | 静态资源、SPA 回退、`/api` 反向代理、安全响应头、TLS 终结（生产） |
| Spring Boot（backend） | 认证/授权、验证码、登录限流、忘记/重置密码、审计日志、业务接口 |
| MySQL 8 | 持久化用户账号与登录审计 |
| Redis | 有状态短期数据：图形验证码、登录失败计数、记住我刷新令牌、JWT 黑名单、邮箱验证码 |

## 2. 技术选型与版本

| 层 | 技术 | 版本 | 说明 |
| --- | --- | --- | --- |
| 后端 | Spring Boot | 3.x | Java 17+ |
| 安全 | Spring Security + JWT | 与 Boot 3 配套 | 无状态 Bearer 鉴权；`jjwt` 库签名 HS256 |
| 密码 | BCrypt（Spring `BCryptPasswordEncoder`） | strength=10 | 加盐单向哈希，禁明文/可逆 |
| 数据存储 | MySQL | 8.x | `utf8mb4`；Flyway 管理迁移脚本 |
| 缓存/状态 | Redis | 7.x | 验证码、失败计数、刷新令牌、黑名单 |
| 邮件 | Spring Mail（JavaMailSender） | — | 发送找回密码验证码（SMTP） |
| 前端 | React + TypeScript + Vite | React 18 / TS 5 / Vite 5 | SPA；Axios 请求层；React Router 路由守卫 |
| 部署 | Docker + Docker Compose + Nginx | — | `mysql` / `redis` / `backend` / `frontend` 四服务 |

> 技术栈为 AGENTS.md 锁定项，本设计不得替换，仅锁定版本与用法。

## 3. 认证与令牌方案（核心设计决策）

采用「**短期 JWT 访问令牌 + 长期记住我刷新令牌**」双令牌模型：

| 令牌 | 形态 | 有效期 | 存储位置 | 用途 |
| --- | --- | --- | --- | --- |
| 访问令牌 accessToken（登录态） | JWT（HS256 签名） | 15 分钟（`JWT_ACCESS_TTL`，可配置） | 仅前端内存（React state），不落 localStorage/sessionStorage | 调用受保护接口，`Authorization: Bearer <token>` |
| 记住我令牌 refreshToken（记住我凭证） | 不透明随机串（256-bit） | 7 天（`REMEMBER_ME_TTL`，可配置） | 服务端 Redis `refresh:{tokenId}`；客户端 `HttpOnly + Secure + SameSite=Strict` Cookie（`Path=/api/auth`） | 仅用于换发新 accessToken，浏览器关闭后仍有效 |

**规则**：
1. 勾选「记住我」登录成功时：签发 accessToken（内存）+ refreshToken（Set-Cookie）。
2. 未勾选「记住我」：只签发 accessToken（内存），不写 Cookie；浏览器会话结束即需重新登录。
3. 应用启动/刷新页面时，前端调用 `POST /api/auth/refresh`（自动携带 Cookie）尝试恢复会话；成功拿到新 accessToken，失败（无 Cookie / 过期 / 已撤销）则跳转登录页。
4. 刷新令牌**一次性轮换**：每次 refresh 成功签发新 refreshToken 并删除旧键；检测到重放（旧键已不存在）视为未登录。
5. 退出登录：撤销 accessToken（jti 入 Redis 黑名单，TTL=剩余有效期）、删除 refreshToken、清除 Cookie。
6. 重置密码成功：删除该用户所有 refreshToken（强制重新登录）。

**JWT 载荷（accessToken）**：
```json
{ "sub": "<username>", "iat": 1700000000, "exp": 1700000900, "jti": "<uuid>", "type": "access" }
```

**鉴权判定顺序**（后端过滤器）：请求携带 `Authorization: Bearer <token>` → 验签 → 校验 `type=access` → 校验未过期 → 校验 `jti` 不在黑名单 → 通过则注入 `username`，否则返回 `401 UNAUTHORIZED`。

## 4. 数据模型

### 4.1 MySQL（Flyway 迁移脚本，位于 `backend/src/main/resources/db/migration/`）

```sql
-- V1__init.sql
CREATE TABLE user_account (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username      VARCHAR(64)     NOT NULL,
  password_hash VARCHAR(100)    NOT NULL,
  email         VARCHAR(128)    NOT NULL,
  enabled       TINYINT(1)      NOT NULL DEFAULT 1,
  created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  UNIQUE KEY uk_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE login_audit (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username   VARCHAR(64)     NOT NULL,
  success    TINYINT(1)      NOT NULL,
  ip         VARCHAR(45)     NULL,
  user_agent VARCHAR(255)    NULL,
  created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_username_time (username, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

**字段约束与策略**：
| 字段 | 规则 |
| --- | --- |
| `username` | 3–32 字符，`[a-zA-Z0-9_.-]`，**区分大小写**，前后端按原样传递 |
| `password_hash` | BCrypt（strength=10）；新密码策略：8–64 字符、至少含一个字母与一个数字 |
| `email` | 合法邮箱格式，≤128 字符，唯一 |

**初始账号供给**（无注册流程）：后端提供启动引导器，`user_account` 为空时从环境变量 `ADMIN_USERNAME` / `ADMIN_EMAIL` / `ADMIN_PASSWORD` 创建初始账号（BCrypt 哈希后入库），不将明文或哈希写入仓库。

### 4.2 Redis 键设计

| Key | 类型 | 值 | TTL | 说明 |
| --- | --- | --- | --- | --- |
| `captcha:{captchaId}` | string | 小写验证码 | 300s（`CAPTCHA_TTL`） | 一次性，校验即删（无论对错） |
| `login:fail:{username}` | string(int) | 失败次数 | 900s（`LOGIN_LOCK_SECONDS`） | 达 `LOGIN_MAX_FAILS`(5) 即锁定；每次失败刷新 TTL；成功即删 |
| `pwd:reset:{username}` | string | 6 位数字验证码 | 600s（`RESET_CODE_TTL`） | 一次性，成功即删 |
| `pwd:reset:attempts:{username}` | string(int) | 校验尝试次数 | 600s | 达 `RESET_MAX_ATTEMPTS`(5) 拒绝并提示 |
| `refresh:{tokenId}` | string | `{username, createdAt}` JSON | 604800s（`REMEMBER_ME_TTL`） | 记住我令牌；登出/重置即删；refresh 轮换 |
| `jwt:blacklist:{jti}` | string | `1` | = 剩余有效期 | 登出后拉黑 accessToken |

**锁定逻辑（精确）**：凭据失败时 `INCR login:fail:{username}` 并 `EXPIRE 900`；当值 ≥5 时视为锁定，`TTL` 即剩余锁定秒数，锁定期间继续失败**不再递增/不续期**；登录成功 `DEL`。账号不存在时不写该键（但仍返回统一错误，防枚举由统一文案保证）。

## 5. API 契约（前后端共同遵守，已定稿）

- 基路径：`/api`。Nginx 将 `/api` 反代到 `backend:8080`。
- 统一响应信封：
  - 成功：`{ "code": "OK", "message": "ok", "data": <payload> }`
  - 失败：`{ "code": "<ERROR_CODE>", "message": "<中文提示>", "data": null, "details": <可选附加字段> }`
- 鉴权：受保护接口必须携带 `Authorization: Bearer <accessToken>`；缺失/无效/过期/已拉黑一律 `401 UNAUTHORIZED`。
- 敏感信息（密码、验证码、令牌）不得出现在 URL 查询参数、浏览器历史或日志中。

### 5.1 公开接口（无需登录）

#### 1) 获取图形验证码
`GET /api/auth/captcha`

响应 `200`：
```json
{ "code": "OK", "message": "ok",
  "data": { "captchaId": "550e8400-e29b-41d4-a716-446655440000",
            "image": "data:image/png;base64,iVBORw0KGgo...",
            "expiresIn": 300 } }
```
- `image` 为 base64 编码 PNG（4 字符，去除易混淆字符，带干扰线/扭曲）；不区分大小写；一次性。
- 前端登录页加载与「换一张」均调用此接口。

#### 2) 登录
`POST /api/auth/login`

请求：
```json
{ "username": "alice", "password": "S3cret!Pass",
  "captchaId": "550e8400-e29b-41d4-a716-446655440000",
  "captchaCode": "a3f9", "rememberMe": true }
```

成功 `200`：
```json
{ "code": "OK", "message": "ok",
  "data": { "accessToken": "<JWT>", "tokenType": "Bearer", "expiresIn": 900,
            "user": { "username": "alice", "email": "alice@example.com" } } }
```
- `rememberMe=true` 时，响应同时 `Set-Cookie: refresh_token=<opaque>; HttpOnly; Secure; SameSite=Strict; Path=/api/auth; Max-Age=604800`。
- 服务端校验顺序（定稿，解决 PRD 2.3 与 FR-01 的表述差异）：**验证码 → 锁定状态 → 账号密码**。验证码错不触发失败计数；锁定中直接拒绝；账号不存在与密码错误返回同一 `INVALID_CREDENTIALS`。

失败（`data=null`，`details` 按需携带）：
| code | HTTP | message | details |
| --- | --- | --- | --- |
| `VALIDATION_ERROR` | 400 | 参数校验失败 | `fieldErrors`（字段级错误） |
| `CAPTCHA_INVALID` | 400 | 验证码错误 | —（前端收到后重新调用 captcha 刷新） |
| `CAPTCHA_EXPIRED` | 400 | 验证码已过期 | —（同上） |
| `ACCOUNT_LOCKED` | 403 | 账号已锁定，请稍后再试 | `lockRemainingSeconds` |
| `INVALID_CREDENTIALS` | 401 | 用户名或密码错误 | — |

#### 3) 刷新会话（恢复登录态）
`POST /api/auth/refresh`（无请求体；凭据为 `refresh_token` Cookie）

成功 `200`：
```json
{ "code": "OK", "message": "ok",
  "data": { "accessToken": "<新JWT>", "tokenType": "Bearer", "expiresIn": 900,
            "user": { "username": "alice", "email": "alice@example.com" } } }
```
- 成功即轮换：签发新 accessToken + 新 refreshToken（Set-Cookie，删除旧键）。
- 无 Cookie / 无效 / 过期 / 已撤销 → `401 UNAUTHORIZED`（前端跳转登录页）。

#### 4) 退出登录
`POST /api/auth/logout`（公开、幂等、尽力而为）

- 请求体可选；有 Bearer 时拉黑其 `jti`，有 Cookie 时删除对应 refresh 键，并 `Set-Cookie` 清除 refresh_token。
- 响应 `200`：`{ "code": "OK", "message": "ok", "data": null }`（无论是否携带凭证均返回 200）。

#### 5) 发送找回密码验证码
`POST /api/password/forgot`

请求：`{ "username": "alice" }`

响应 `200`（**恒为通用话术，防枚举**）：
```json
{ "code": "OK", "message": "如该账号存在，验证码已发送", "data": null }
```
- 后端：账号存在才生成 6 位数字验证码（Redis `pwd:reset:{username}`，600s）并邮件发送；不存在则静默返回相同话术，不发送。
- 限流（**无论账号是否存在都按 IP 生效**，避免以 429/耗时差异枚举）：每用户名 1 次/分钟、每 IP 10 次/小时；超限 → `429 TOO_MANY_REQUESTS`。

#### 6) 重置密码
`POST /api/password/reset`

请求：
```json
{ "username": "alice", "code": "123456",
  "newPassword": "NewPass123", "confirmPassword": "NewPass123" }
```

成功 `200`：`{ "code": "OK", "message": "密码已重置", "data": null }`
- 成功副作用：删除验证码键、清除该用户所有 refresh 令牌（强制重登）、记录审计。

失败：
| code | HTTP | message |
| --- | --- | --- |
| `VALIDATION_ERROR` | 400 | 新密码不合法或两次输入不一致（`fieldErrors`） |
| `PASSWORD_RESET_CODE_INVALID` | 400 | 验证码错误 |
| `PASSWORD_RESET_CODE_EXPIRED` | 400 | 验证码已过期 |
| `PASSWORD_RESET_ATTEMPTS_EXCEEDED` | 429 | 验证码校验次数超限，请重新获取 |

#### 7) 健康检查
`GET /api/health` → `200 {"status":"UP"}`（纯 JSON，供 Docker healthcheck，无鉴权）。

### 5.2 受保护接口（需 Bearer accessToken）

#### 8) 当前用户信息（首页占位展示）
`GET /api/auth/me` → `200`：
```json
{ "code": "OK", "message": "ok", "data": { "username": "alice", "email": "alice@example.com" } }
```
- 未认证 → `401 UNAUTHORIZED`。前端据此在路由守卫中判定登录态，也用于首页欢迎语展示。

> 首页为占位页，其「欢迎语 + 当前用户名」完全由 `/api/auth/me` 提供，无需额外「首页数据」接口。后续业务页面接口统一纳入受保护路径，由后端过滤器强制鉴权。

### 5.3 错误码总表（前端据此分支）

| code | HTTP | 触发场景 |
| --- | --- | --- |
| `OK` | 200 | 成功 |
| `VALIDATION_ERROR` | 400 | 字段缺失/格式/密码策略不符（`details.fieldErrors`） |
| `CAPTCHA_INVALID` | 400 | 图形验证码错误 |
| `CAPTCHA_EXPIRED` | 400 | 图形验证码过期 |
| `INVALID_CREDENTIALS` | 401 | 用户名或密码错误（统一语义） |
| `ACCOUNT_LOCKED` | 403 | 账号锁定（`details.lockRemainingSeconds`） |
| `UNAUTHORIZED` | 401 | 未认证/令牌无效/过期/已拉黑 |
| `PASSWORD_RESET_CODE_INVALID` | 400 | 邮箱验证码错误 |
| `PASSWORD_RESET_CODE_EXPIRED` | 400 | 邮箱验证码过期 |
| `PASSWORD_RESET_ATTEMPTS_EXCEEDED` | 429 | 邮箱验证码重试超限 |
| `TOO_MANY_REQUESTS` | 429 | 接口限流 |
| `INTERNAL_ERROR` | 500 | 未预期异常（不含内部细节） |

### 5.4 回跳目标（redirect）约定

- 回跳是**前端路由职责**，后端不参与：受保护路由被守卫拦截时跳转 `/login?redirect=<当前路径>`；登录成功后跳转到 `redirect` 当且仅当其以 `/` 开头且不以 `//` 开头（同源相对路径），否则回 `/`。
- 登录接口响应**不返回** redirect 字段（与 PRD 草案差异，此为定稿）。

## 6. 认证与授权时序

### 6.1 登录时序（含验证码与记住我）

```mermaid
sequenceDiagram
  participant U as 用户/浏览器
  participant F as 前端(SPA)
  participant B as 后端
  participant R as Redis
  participant M as MySQL

  F->>B: GET /api/auth/captcha
  B->>R: SET captcha:{id} (TTL 300s)
  B-->>F: captchaId + image(base64)
  U->>F: 输入账号/密码/验证码(可勾选记住我)
  F->>B: POST /api/auth/login
  B->>R: GET/DEL captcha:{id} 校验验证码(不区分大小写,一次性)
  alt 验证码错误/过期
    B-->>F: 400 CAPTCHA_INVALID/EXPIRED
  else 验证码通过
    B->>R: GET login:fail:{username}
    alt 已锁定(>=5)
      B-->>F: 403 ACCOUNT_LOCKED (剩余秒数)
    else 未锁定
      B->>M: 按 username 查用户
      alt 用户不存在或密码错误
        B->>R: INCR login:fail:{username} EXPIRE 900
        B->>M: 写 login_audit(失败)
        B-->>F: 401 INVALID_CREDENTIALS
      else 成功
        B->>R: DEL login:fail:{username}
        B->>B: 签发 accessToken(JWT)
        alt 记住我勾选
          B->>R: SET refresh:{tokenId} (TTL 7d)
          B-->>F: 200 accessToken + Set-Cookie refresh_token
        else 未勾选
          B-->>F: 200 accessToken
        end
        B->>M: 写 login_audit(成功)
      end
    end
  end
  F->>F: 跳转 redirect(安全校验) 或 /
```

### 6.2 会话恢复（刷新页面/重新打开浏览器，勾选过记住我）

```mermaid
sequenceDiagram
  participant F as 前端
  participant B as 后端
  participant R as Redis

  F->>B: POST /api/auth/refresh (自动携带 refresh_token Cookie)
  B->>R: GET refresh:{tokenId}
  alt 存在且有效
    B->>R: DEL 旧键, SET 新键(轮换)
    B-->>F: 200 新 accessToken + Set-Cookie 新 refresh_token
    F->>F: 进入受保护页面
  else 不存在/过期/重放
    B-->>F: 401 UNAUTHORIZED
    F->>F: 清除本地状态, 跳转 /login
  end
```

### 6.3 受保护接口鉴权时序（过滤器，无状态）

```
请求携带 Authorization: Bearer <JWT>
 → 验签失败/载荷缺失 → 401 UNAUTHORIZED
 → type != "access"  → 401 UNAUTHORIZED
 → exp 已过期        → 401 UNAUTHORIZED
 → jti 在黑名单       → 401 UNAUTHORIZED
 → 通过：SecurityContext 注入 username，放行
```

## 7. 安全设计

| 领域 | 设计 |
| --- | --- |
| 密码存储 | BCrypt strength=10 加盐哈希；禁止明文、可逆加密、日志/URL 明文 |
| 密码策略 | 新密码 8–64 字符，至少一个字母一个数字；前端即时校验 + 后端强制校验 |
| 令牌安全 | JWT HS256，密钥 `JWT_SECRET`（≥256-bit，环境变量注入，不入库不入仓库）；accessToken 仅存前端内存；refreshToken 仅 `HttpOnly + Secure + SameSite=Strict` Cookie |
| 登录防护 | 图形验证码（一次性/过期/不区分大小写/抗机器识别）+ 连续 5 次失败锁定 15 分钟 |
| 找回密码防护 | 6 位邮箱验证码一次性/600s 过期/限 5 次重试；防枚举话术 + IP 限流（无论账号是否存在） |
| 防账号枚举 | 登录「账号不存在/密码错误」统一 `INVALID_CREDENTIALS`；找回密码统一话术与限流行为 |
| 退出/失效 | accessToken 黑名单（jti，TTL=剩余）、refreshToken 删除；重置密码撤销全部 refreshToken |
| CORS/CSRF | 生产/开发均同源（Nginx/Vite 代理），无需开启 CORS；API 用 Bearer 头（非 Cookie 鉴权），refresh Cookie 以 `SameSite=Strict` 防 CSRF |
| XSS | React 自动转义；accessToken 不入 localStorage；CSP 由 Nginx 配置 |
| 注入/输入 | JPA 参数化查询；Bean Validation 强校验用户名/密码/邮箱格式 |
| 传输 | 生产 TLS 由 Nginx/LB 终结，Cookie 标 `Secure`；HTTP 到 HTTPS 跳转 |
| 安全响应头 | Nginx 设置 `X-Content-Type-Options: nosniff`、`X-Frame-Options: DENY`、`Referrer-Policy`、基础 CSP |
| 审计 | `login_audit` 记录登录成功/失败（用户名、IP、UA、时间），日志不落密码/验证码/令牌 |
| 最小权限 | MySQL 使用应用专用账号（非 root），仅授权登录系统库；Redis 内网绑定、可选密码 |
| 密钥管理 | 所有密钥/密码经 `.env` 注入（`.env.example` 只放占位值）；`.env` 不入库 |

## 8. 配置项与环境变量清单（`.env.example`）

| 变量 | 默认 | 说明 |
| --- | --- | --- |
| `MYSQL_DATABASE` | `login_system` | 数据库名 |
| `MYSQL_USER` | `app` | 应用数据库账号 |
| `MYSQL_PASSWORD` | `<placeholder>` | 应用数据库密码 |
| `MYSQL_ROOT_PASSWORD` | `<placeholder>` | root 密码 |
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://mysql:3306/login_system?...` | 后端数据源 |
| `SPRING_DATA_REDIS_HOST` / `PORT` / `PASSWORD` | `redis` / `6379` / 空 | Redis 连接 |
| `JWT_SECRET` | `<placeholder>` | JWT 签名密钥（≥256-bit） |
| `JWT_ACCESS_TTL` | `900` | accessToken 秒 |
| `REMEMBER_ME_TTL` | `604800` | 记住我秒（7 天） |
| `CAPTCHA_TTL` | `300` | 图形验证码秒 |
| `LOGIN_MAX_FAILS` | `5` | 锁定阈值 |
| `LOGIN_LOCK_SECONDS` | `900` | 锁定时长秒（15 分钟） |
| `RESET_CODE_TTL` | `600` | 邮箱验证码秒 |
| `RESET_MAX_ATTEMPTS` | `5` | 邮箱验证码重试上限 |
| `MAIL_HOST` / `PORT` / `USERNAME` / `PASSWORD` / `FROM` | `<placeholder>` | SMTP 发信 |
| `ADMIN_USERNAME` / `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `<placeholder>` | 初始账号引导 |
| `VITE_API_BASE_URL` | `/api` | 前端构建期 API 基地址（同源默认） |

## 9. 任务拆分与文件作用域（摘要）

详见 `docs/task-breakdown.md`。核心边界：

| 任务 | 角色 | 目录/文件作用域 |
| --- | --- | --- |
| T4 后端 | 后端开发（codex） | `backend/**` |
| T5 前端 | 前端开发（claude） | `frontend/**` |
| T6 运维 | 运维工程师（codex） | `backend/Dockerfile`、`frontend/Dockerfile`、`nginx/default.conf`、`docker-compose.yml`、`.env.example`、`.dockerignore` |

**并行开发契约（消除 T6 对 T4/T5 的阻塞）**：T4 构建产物固定为 `backend/target/login-system.jar`；T5 构建产物固定为 `frontend/dist/`；T6 按「Nginx 服务 `frontend/dist` 静态资源 + 反代 `/api` 到 `backend:8080`」编写配置，无需等待代码完成即可并行开工。

## 10. 未决风险与待评审项

1. **邮件发送依赖 SMTP**：找回密码验证码依赖可用的 SMTP 账号；无真实 SMTP 时，T4 需提供「日志输出验证码」的开发模式（`MAIL_DEV_MODE=true` 时验证码打印到日志而非真实发送），以便联调与测试。
2. **图形验证码抗机器识别强度**：以「4 字符 + 干扰线 + 扭曲」为基线实现，不做 OCR 专项对抗；如需更强风控属范围外。
3. **登录失败计数按用户名**：账号不存在不计数，防枚举靠统一文案 + IP 限流；如需更强防枚举可按 IP 叠加计数，属可选增强。
4. **JWT 黑名单仅在退出登录时写入**：accessToken 本身短时效（15 分钟），退出后 15 分钟内仍有效令牌仅在其过期前被黑名单拦截，属预期行为。
5. **单机 Compose 拓扑**：无高可用/多副本；生产多实例需外置 Redis/MySQL 与共享 JWT 密钥，属后续演进项。

以上风险均不影响 T4/T5/T6 并行开工；除「SMTP 开发模式」外无需新增决策，若评审另有要求请经决策门回传。
