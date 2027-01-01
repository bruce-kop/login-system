# 登录系统后端

Spring Boot 3.3（Java 17）认证服务，实现 `docs/architecture.md` 定稿的登录、会话恢复、退出、找回密码、重置密码和当前用户接口，以及 `docs/register/architecture-addendum.md` 定稿的用户注册接口。用户、登录审计与注册审计保存在 MySQL 8，验证码、失败计数、限流、刷新令牌和 JWT 黑名单保存在 Redis。

## 本地验证

要求 Java 17 和 Maven 3.9+：

```bash
mvn test
mvn package
```

注册增量测试覆盖字段与密码策略、确认密码、BCrypt 存储、唯一用户名及并发冲突转换、限流、图形验证码一次性消费、审计、统一错误信封和 `email=null` 账号的找回密码防御分支。测试不依赖外部 MySQL、Redis 或 SMTP；接口测试通过 MockMvc 验证响应信封、校验错误、鉴权、Cookie 和状态码。可执行包构建在 `target/login-system.jar`，与部署端约定一致。

## 启动

先启动 MySQL 8 与 Redis，数据库需预先创建，然后设置必要环境变量：

```bash
export SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/login_system?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC'
export SPRING_DATASOURCE_USERNAME='app'
export SPRING_DATASOURCE_PASSWORD='replace-with-local-database-password'
export SPRING_DATA_REDIS_HOST='localhost'
export JWT_SECRET="$(openssl rand -base64 48)"
java -jar target/login-system.jar
```

Flyway 启动时依次执行 `V1__init.sql` 和增量 `V2__registration.sql`，创建 `user_account`、`login_audit`，随后将 `user_account.email` 改为可空并创建 `register_audit`。首次空库启动时，可按需同时设置以下三项创建初始账号；密码须为 8–64 位且同时包含字母和数字：

```bash
export ADMIN_USERNAME='admin'
export ADMIN_EMAIL='admin@example.com'
export ADMIN_PASSWORD='replace-with-admin-password'
```

三项只设置一部分会让启动失败。数据库已有任意用户时不会创建或覆盖账号。

## 配置

| 环境变量 | 默认值 | 用途 |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL` | 本机 `login_system` | MySQL JDBC URL |
| `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` | `app` / 空 | MySQL 应用账号 |
| `SPRING_DATA_REDIS_HOST` / `PORT` / `PASSWORD` | `localhost` / `6379` / 空 | Redis |
| `JWT_SECRET` | 无默认 | HS256 密钥，至少 32 字节；未设置时启动失败 |
| `JWT_ACCESS_TTL` | `900` | accessToken 秒数 |
| `REMEMBER_ME_TTL` | `604800` | 刷新令牌和 Cookie 秒数 |
| `CAPTCHA_TTL` | `300` | 图形验证码秒数 |
| `LOGIN_MAX_FAILS` / `LOGIN_LOCK_SECONDS` | `5` / `900` | 登录失败阈值与锁定时长 |
| `RESET_CODE_TTL` / `RESET_MAX_ATTEMPTS` | `600` / `5` | 重置验证码时效与重试上限 |
| `REGISTER_MAX_PER_IP` / `REGISTER_WINDOW_SECONDS` | `10` / `600` | 每个 IP 在固定窗口内的注册请求上限与窗口秒数 |
| `MAIL_HOST` / `PORT` / `USERNAME` / `PASSWORD` / `FROM` | 空 / `587` / 空 / 空 / `no-reply@example.com` | SMTP |
| `MAIL_DEV_MODE` | `false` | `true` 时把重置验证码写入应用日志，供本地联调 |
| `COOKIE_SECURE` | `true` | 刷新 Cookie 的 `Secure` 标记；仅本机 HTTP 联调时设为 `false` |

生产环境必须使用真实 SMTP，并保持 `MAIL_DEV_MODE=false` 与 `COOKIE_SECURE=true`。不要提交环境变量中的密码或密钥。

## 接口

除 `/api/health` 外均使用统一响应信封；失败时 `data` 固定为 `null`，`details` 按错误类型出现。

| 方法与路径 | 鉴权 | 说明 |
| --- | --- | --- |
| `GET /api/health` | 公开 | Docker 健康检查，返回 `{"status":"UP"}` |
| `GET /api/auth/captcha` | 公开 | 创建 4 位 PNG 图形验证码 |
| `POST /api/auth/register` | 公开 | 校验限流、图形验证码、用户名/密码和确认密码；创建启用账号，不登录 |
| `POST /api/auth/login` | 公开 | 图形验证码、锁定状态、账号密码依次校验；可签发刷新 Cookie |
| `POST /api/auth/refresh` | 刷新 Cookie | 一次性轮换 refreshToken，返回新 accessToken |
| `POST /api/auth/logout` | 公开、幂等 | 尽力拉黑 accessToken 并撤销刷新令牌，始终清理 Cookie |
| `POST /api/password/forgot` | 公开 | 按用户名和 IP 限流；响应不区分账号是否存在 |
| `POST /api/password/reset` | 公开 | 校验一次性邮箱验证码并更新 BCrypt 密码、撤销全部会话 |
| `GET /api/auth/me` | Bearer | 返回当前启用账号的用户名和邮箱 |

访问令牌为 HS256 JWT，只放在 `Authorization: Bearer <token>`。刷新令牌为 256-bit 随机串，仅通过 `HttpOnly; Secure; SameSite=Strict; Path=/api/auth` Cookie 传递。密码只保存 BCrypt strength 10 哈希。应用日志不会输出密码、访问令牌、刷新令牌或生产验证码。

`POST /api/auth/register` 接收 `username`、`password`、`confirmPassword`、`captchaId`、`captchaCode`。成功返回 HTTP 200、`code=OK`、`message=注册成功，请登录` 和 `data=null`，不签发令牌或 Cookie。用户名已存在返回 HTTP 409 / `USERNAME_TAKEN`；限流返回 HTTP 429 / `TOO_MANY_REQUESTS`。注册用户不收集邮箱，数据库写入 `email=NULL`，启用后可直接登录；相应账号不提供邮件找回密码。

注册处理顺序固定为 IP 限流、图形验证码、字段与密码策略、用户名唯一性、创建账号与审计。图形验证码复用 `GET /api/auth/captcha` 的 `captcha:{captchaId}`；注册限流使用固定窗口键 `register:rl:{ip}`。审计表 `register_audit` 只记录用户名（可为空）、结果、IP、User-Agent 和时间，不记录密码、确认密码或验证码。

## 代码入口

- `src/main/java/com/example/loginsystem/api`：控制器、请求校验、统一响应和错误码。
- `src/main/java/com/example/loginsystem/security`：JWT、无状态安全过滤链和黑名单。
- `src/main/java/com/example/loginsystem/service`：登录、验证码、会话、锁定、限流、审计和密码重置。
- `src/main/java/com/example/loginsystem/state`：Redis 原子消费、计数、扫描与集合操作。
- `src/main/resources/db/migration`：MySQL DDL。
