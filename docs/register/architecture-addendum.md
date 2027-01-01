# 注册功能架构增量与 API 契约 — 用户注册

> 依据 `docs/register/prd-addendum.md`、`docs/architecture.md`（首版登录架构，已定稿）、`docs/templates/03-architecture.md` 撰写。
> 本文档是 `docs/architecture.md` 的**增量补充**，只定义「用户注册」相关架构与契约，**不重复、不覆盖、不回退**首版登录架构。
> 首版契约（登录/验证码/记住我/忘记密码/鉴权守卫）一律以 `docs/architecture.md` 为准；本文档仅追加注册增量。

## 0. 阅读约定与增量边界

- **继承关系**：首版 `docs/architecture.md` 是唯一既定契约依据。本文档在其基础上追加「注册」增量，凡未在本文档重新定义的技术栈、令牌模型、部署拓扑、安全基线、错误码信封，均沿用首版。
- **范围**：注册入口/注册页、`POST /api/auth/register`、数据模型迁移、Redis 注册限流键、注册审计、注册相关的安全策略。
- **不改动**：`docs/architecture.md`、既有登录/验证码/忘记密码接口契约、既有 `V1__init.sql`、既有 Redis 键语义、既有 `login_audit` 表语义。
- **新增错误码**：本轮仅新增 `USERNAME_TAKEN`（HTTP 409）；其余错误码全部复用首版 §5.3 总表。
- **定稿效力**：本文档第 2~10 节是 R4（后端）、R5（前端）并行开发的唯一注册契约，字段名、路径、状态码、错误码、Redis 键均已定稿，前后端不得再各自新增约定。契约如需变更，必须经协调者确认。

## 1. 架构影响总览（对首版的影响矩阵）

| 首版模块 | 影响 | 说明 |
| --- | --- | --- |
| `user_account` 表 | **变更（增量迁移 V2）** | `email` 由 `NOT NULL` 改为可空，注册用户 `email = NULL`；`uk_email` 唯一索引保留（MySQL 唯一索引允许多个 NULL） |
| `UserAccount` 实体 | 变更 | `email` 列 `nullable=true`（须与 V2 迁移一致，`ddl-auto=validate`） |
| `UserView` / `/api/auth/me` | 语义扩展 | 新注册用户 `email` 为 `null`，JSON 序列化为 `"email": null` |
| 错误码 `ErrorCode` | 新增一项 | `USERNAME_TAKEN` → 409 |
| `SecurityConfig` | 新增放行 | permitAll 增加 `/api/auth/register` |
| 忘记密码 `PasswordResetService` | 最小防御性修改 | 对 `email == null` 的用户静默返回通用话术，不发送、不抛异常 |
| Redis | 新增一个键 | `register:rl:{ip}`（注册限流）；验证码复用既有 `captcha:{captchaId}` |
| JWT / 令牌模型 | 无变更 | 注册**不签发任何令牌、不写 Cookie**（不自动登录） |
| 部署拓扑 / Dockerfile / Compose / Nginx | 无变更 | 四服务拓扑不变；`/register` 前端路由由既有 SPA 回退（`try_files ... /index.html`）覆盖，无需改 Nginx |
| `.env.example` / `application.yml` | 新增两个配置项 | `REGISTER_MAX_PER_IP`、`REGISTER_WINDOW_SECONDS` |

**结论**：注册增量**不需要运维任务**（无新服务、无部署文件变更）；仅涉及后端（含一个 Flyway 迁移）与前端（新增一个页面与少量类型/路由改动）。

## 2. 数据模型变更与迁移（V2）

### 2.1 迁移脚本 `V2__registration.sql`（新增，位于 `backend/src/main/resources/db/migration/`）

```sql
-- 注册不收集邮箱：email 改为可空，注册用户 email 为 NULL
-- uk_email 唯一索引保留；MySQL InnoDB 唯一索引对 NULL 不去重（允许多个 NULL）
ALTER TABLE user_account MODIFY email VARCHAR(128) NULL;

-- 注册审计（新增表，不沿用 login_audit，避免污染登录审计语义）
CREATE TABLE register_audit (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username   VARCHAR(64)     NULL,
  outcome    VARCHAR(32)     NOT NULL,
  ip         VARCHAR(45)     NULL,
  user_agent VARCHAR(255)    NULL,
  created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_username_time (username, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

**要点**：
- **只加不改**：V2 只做 `ALTER ... MODIFY email NULL` + 新增 `register_audit`，不动既有表结构语义（`uk_username` 大小写敏感 `utf8mb4_0900_as_cs` 保持，与 PRD「用户名区分大小写」一致）。
- **`email` 可空而非合成占位邮箱**：注册用户 `email = NULL`，`/api/auth/me` 对这类用户返回 `"email": null`，不伪造 `{username}@users.invalid` 之类假数据（避免污染、避免误导忘记密码流程）。这是对 PRD §9 未决风险 #1 的定稿。
- **`enabled`**：注册创建账号时 `enabled = 1`（立即可用，无需激活）。

### 2.2 实体同步（`UserAccount`）

`backend/src/main/java/com/example/loginsystem/domain/UserAccount.java` 的 `email` 字段须由：

```java
@Column(nullable = false, unique = true, length = 128)
private String email;
```

改为：

```java
@Column(unique = true, length = 128)   // nullable 默认 true，与 V2 迁移一致
private String email;
```

> ⚠️ `application.yml` 中 `ddl-auto: validate`，实体可空性必须与 V2 迁移严格一致，否则应用启动校验失败。

### 2.3 `UserView` 与前端 `User` 类型

- 后端 `UserView(String username, String email)` 记录不变；`email` 为 `null` 时序列化为 `"email": null`。
- 前端 `frontend/src/api/types.ts` 中 `User.email` 由 `string` 改为 `string | null`，并确保首页等展示处（当前首页仅展示用户名）不假定 email 非空。

## 3. Redis 键设计（新增）

| Key | 类型 | 值 | TTL | 说明 |
| --- | --- | --- | --- | --- |
| `register:rl:{ip}` | string(int) | 该 IP 在窗口内的注册请求计数 | `REGISTER_WINDOW_SECONDS`（默认 600s） | 注册限流，固定窗口（复用 `SecurityStateStore.incrementFixedWindow` / `RateLimitService.allow`）；**任何注册请求都计数**（无论验证码/用户名是否正确），计数达上限即 429，TTL 到期自动清零 |
| `captcha:{captchaId}` | string | 小写验证码 | `CAPTCHA_TTL`（300s） | **复用既有键**，注册页与登录页共用同一验证码接口，无需新键 |

- 注册**不引入**新的验证码键、不引入幂等键（防重复提交见 §6.2）、不引入新的令牌/黑名单键。

## 4. 注册接口契约（新增）

### 4.1 `POST /api/auth/register`

基路径 `/api`，Nginx 反代 `/api` → `backend:8080`，与首版同源。

请求体（JSON，字段名定稿）：
```json
{
  "username": "alice",
  "password": "S3cret123",
  "confirmPassword": "S3cret123",
  "captchaId": "550e8400-e29b-41d4-a716-446655440000",
  "captchaCode": "a3f9"
}
```

| 字段 | 校验（Bean Validation，复用首版约束） |
| --- | --- |
| `username` | `@NotBlank` + `@Pattern(UsernameRules.REGEX)`（3~32 字符 `[A-Za-z0-9_.-]`，区分大小写） |
| `password` | `@NotBlank` + `@Size(min=8, max=64)` + `@Pattern("^(?=.*[A-Za-z])(?=.*\\d).+$")`（与重置密码策略一致） |
| `confirmPassword` | `@NotBlank`；服务端校验 `confirmPassword.equals(password)`，不一致返回 `VALIDATION_ERROR` 并定位 `confirmPassword` |
| `captchaId` | `@NotBlank` + `@Size(max=64)` |
| `captchaCode` | `@NotBlank` + `@Size(max=8)` |

成功 `200`（**不签发令牌、不 Set-Cookie、不做自动登录**）：
```json
{ "code": "OK", "message": "注册成功，请登录", "data": null }
```

失败（`data=null`，`details` 按需携带）：
| code | HTTP | message | details |
| --- | --- | --- | --- |
| `VALIDATION_ERROR` | 400 | 参数校验失败 | `fieldErrors`（字段级错误；确认密码不一致定位 `confirmPassword`，提示「两次输入的密码不一致」） |
| `CAPTCHA_INVALID` | 400 | 验证码错误 | —（前端收到后自动刷新验证码） |
| `CAPTCHA_EXPIRED` | 400 | 验证码已过期 | —（同上） |
| `USERNAME_TAKEN` | 409 | 用户名已被使用 | — |
| `TOO_MANY_REQUESTS` | 429 | 请求过于频繁，请稍后再试 | — |
| `INTERNAL_ERROR` | 500 | 服务暂时不可用，请稍后再试 | — |

**定稿说明**：
- **成功用 200 而非 201**：与首版统一信封（成功一律 `code=OK` + HTTP 200）保持一致，避免前端为注册单独分支成功状态码。
- **`USERNAME_TAKEN` 用 HTTP 409（Conflict）**：唯一性冲突的标准语义；这是本轮唯一新增的 HTTP 状态，其余错误码复用首版 400/401/403/429/500。对应 PRD §5 的「409 由 R3 确认」，此处定稿为 409。
- 注册成功响应**不返回** accessToken、`user`、`redirect` 字段（与首版 §5.4 一致，跳转是前端路由职责）。

### 4.2 校验顺序（定稿，解决 PRD §4「建议顺序」与 §6.2「无论用户名是否存在都限流」）

`POST /api/auth/register` 服务端处理顺序，**前一步失败即返回，不执行后续步骤**：

1. **注册限流（IP 维度，前置）**：`RateLimitService.allow("register:rl:" + ip, REGISTER_MAX_PER_IP, REGISTER_WINDOW_SECONDS)`；超限 → `429 TOO_MANY_REQUESTS`。放在最前，使 429 响应与验证码、用户名完全无关（防以 429 差异枚举）。
2. **图形验证码**：`CaptchaService.verify(captchaId, captchaCode)`（`GET/DEL captcha:{captchaId}`，不区分大小写，一次性，校验即删无论对错）；错 → `CAPTCHA_INVALID`，过期 → `CAPTCHA_EXPIRED`。**验证码必须先于唯一性校验**（防枚举第一道闸，见 PRD §4）。
3. **字段/密码策略/确认密码**：Bean Validation（controller 层 `@Valid`）+ 服务层确认密码一致性。失败 → `VALIDATION_ERROR`。
4. **用户名唯一性**：先 `userRepository.findByUsername(username)` 查库，已存在 → `USERNAME_TAKEN`；不存在则创建。并发同名由 `uk_username` 唯一约束兜底（捕获 `DataIntegrityViolationException` → 转 `USERNAME_TAKEN`）。
5. **创建账号 + 审计**：`BCrypt(password)`（strength=10，复用既有 `PasswordEncoder`）→ `insert user_account(username, password_hash, email=NULL, enabled=1)` → 写 `register_audit(SUCCESS)` → 返回 200。

## 5. 错误码变更

`backend/src/main/java/com/example/loginsystem/api/ErrorCode.java` 新增一项（其余不变）：

```java
USERNAME_TAKEN(HttpStatus.CONFLICT, "用户名已被使用"),
```

## 6. 注册防护策略

### 6.1 限流（防批量注册，参数定稿）

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `REGISTER_MAX_PER_IP` | `10` | 每个 IP 在窗口内最多注册请求数（含成功与失败） |
| `REGISTER_WINDOW_SECONDS` | `600` | 固定窗口时长（10 分钟） |

- **粒度：IP**。与忘记密码「每 IP 10 次/小时」防护思路对齐，是本迭代最小可用且可配置的粒度；每用户名/设备维度的叠加计数列为可选增强，本轮不做。
- **一致性**：限流在前置统一计数，**无论用户名是否存在**都返回同一 429，不产生枚举信号。
- **可恢复**：固定窗口 TTL 到期即清零，正常用户稍后仍可注册（不永久封禁）。
- **NAT 误伤**：共享出口 IP（NAT/办公网）可能触发，阈值通过环境变量可调；R6 测试须覆盖限流触发与恢复。

### 6.2 防重复提交（幂等，定稿，回应 PRD §9 未决项 #6）

- **前端**：注册页提交期间 `submitting` 状态下禁用提交按钮（与登录页同款模式），拦截双击/连点。
- **后端**：**不引入幂等键**，由 `uk_username` 唯一约束兜底。同一请求的网络重试在账号已创建后再次提交，会命中「用户名已被使用」（409），**不会产生重复账号**，满足 AC-R02/AC-R07。
- **取舍说明**：网络重试后用户看到「用户名已被使用」而非「已注册成功」属可接受的边缘体验；首版架构无幂等键基础设施，为本迭代引入幂等键收益不成比例。该取舍交协调者备案。

### 6.3 防账号枚举（与唯一性提示的取舍）

- 注册**必须**在用户名占用时提示「用户名已被使用」（US-05 已确认），这必然泄露存在性；与登录/找回密码的「统一话术」策略不同，属 PRD §6.1 已备案的取舍。
- 缓解由三件事承担：**验证码强制且一次性**（枚举成本高）、**前置 IP 限流**（限制探测速率）、**校验顺序先验证码后唯一性**（探测用户名须先过验证码）。
- 是否进一步收紧（统一话术/延迟响应）为后续决策，本轮不做。

### 6.4 密码与敏感信息

- 密码 BCrypt（strength=10）加盐哈希存储，与首版一致；`confirmPassword` 仅用于一致性校验，**不落库、不进日志**。
- 密码/确认密码/验证码不得出现在 URL 查询参数、浏览器历史、日志或 `register_audit` 中（审计只记 username + outcome + ip + ua + 时间）。

## 7. JWT 与既有登录链路的关系

| 问题 | 定稿 |
| --- | --- |
| 注册是否签发 accessToken/refreshToken？ | **否**。注册成功不签发任何令牌、不写 Cookie，响应仅 `data=null` + 提示文案。 |
| 注册是否自动登录？ | **否**（US-06/AC-R06）。前端收到成功后跳转登录页并提示「注册成功，请登录」。 |
| 注册接口鉴权 | **公开**（`SecurityConfig` permitAll 增加 `/api/auth/register`），即便已登录调用也允许（唯一性约束保证无副作用）。 |
| 已登录用户访问注册页 | **前端职责**：注册页沿用登录页的「已登录重定向」模式（见 `LoginPage.tsx` 中 `isRestoring`/`user` 的 `useEffect` 重定向），已登录则 `navigate('/', { replace: true })` 引导至首页（FR-R07/AC-R01，P1）。后端不参与。 |
| 注册用户与 refresh/记住我 | 注册账号后续登录与首版用户完全一致，复用既有登录/记住我链路，无差异。 |
| 注册用户与忘记密码 | 新注册用户 `email=null`，无法邮件找回密码（PRD §9 未决项 #3，范围外/待后续）。**后端防御性处理**：`PasswordResetService.requestCode` 需对 `email==null` 的用户不发送并静默返回通用话术（现有 `ifPresent` 需加 `email != null` 过滤或等价守卫），避免 `MailService` 收到 null 收件人。 |

## 8. 注册前后端交互时序

```mermaid
sequenceDiagram
  participant U as 用户/浏览器
  participant F as 前端(SPA)
  participant B as 后端
  participant R as Redis
  participant M as MySQL

  F->>B: GET /api/auth/captcha（复用登录验证码接口）
  B->>R: SET captcha:{id} (TTL 300s)
  B-->>F: captchaId + image(base64)
  U->>F: 输入用户名/密码/确认密码/验证码
  F->>B: POST /api/auth/register
  B->>R: INCR register:rl:{ip}（固定窗口）
  alt 超限(>=10/10min)
    B->>M: 写 register_audit(RATE_LIMITED)
    B-->>F: 429 TOO_MANY_REQUESTS
  else 未超限
    B->>R: GET/DEL captcha:{id} 校验验证码(一次性,不区分大小写)
    alt 验证码错误/过期
      B->>M: 写 register_audit(CAPTCHA_INVALID/EXPIRED)
      B-->>F: 400 CAPTCHA_INVALID/EXPIRED（前端自动刷新验证码）
    else 验证码通过
      alt 字段/密码策略/确认密码不合法
        B-->>F: 400 VALIDATION_ERROR (fieldErrors)
      else 用户名已存在
        B->>M: 写 register_audit(USERNAME_TAKEN)
        B-->>F: 409 USERNAME_TAKEN
      else 通过
        B->>M: insert user_account(username, BCrypt(password), email=NULL, enabled=1)
        Note over B,M: 并发同名由 uk_username 唯一约束兜底 → 409
        B->>M: 写 register_audit(SUCCESS)
        B-->>F: 200 { code:OK, message:"注册成功，请登录", data:null }
        F->>F: 跳转 /login 并提示「注册成功，请登录」
      end
    end
  end
```

## 9. 部署配置是否需要变更

- **服务拓扑 / Dockerfile / docker-compose / nginx**：**无变更**。注册能力完全落在既有 backend/frontend 四服务内；`/register` 前端路由由既有 Nginx SPA 回退（`try_files ... /index.html`）覆盖，无需新增 Nginx 规则。
- **新增配置项**（`backend/src/main/resources/application.yml` 的 `app` 段新增，含默认值）：
```yaml
  register:
    max-per-ip: ${REGISTER_MAX_PER_IP:10}
    window-seconds: ${REGISTER_WINDOW_SECONDS:600}
```
- **`AppProperties` 新增**：
```java
public record Register(int maxPerIp, long windowSeconds) {}
```
- **`.env.example` 新增两行**（占位值）：
```
REGISTER_MAX_PER_IP=10
REGISTER_WINDOW_SECONDS=600
```
- **作用域说明**：`.env.example` 位于仓库根，首版归运维角色；本轮**无运维任务**。该文件仅新增上述两行占位值，建议由协调者在合并时补齐；如协调者决定交 R4 一并处理，需在派发时显式放宽 R4 对 `.env.example` 的写入权限（仅限该文件、仅限这两行）。

## 10. R4 / R5 文件作用域与接口边界

> 一人一任务一 worktree，禁止跨作用域修改。R4、R5 在本文档通过架构评审决策门后**并行**开工。

### 10.1 R4 后端（codex，作用域 `backend/**`）

| 文件 | 动作 | 内容 |
| --- | --- | --- |
| `backend/src/main/resources/db/migration/V2__registration.sql` | 新增 | §2.1 迁移（email 可空 + `register_audit`） |
| `backend/src/main/java/com/example/loginsystem/api/RegisterController.java` | 新增 | `@PostMapping("/api/auth/register")`，`@Valid` 入参 |
| `backend/src/main/java/com/example/loginsystem/api/dto/RegisterRequest.java` | 新增 | §4.1 五个字段 + Bean Validation |
| `backend/src/main/java/com/example/loginsystem/service/RegisterService.java` | 新增 | §4.2 校验顺序：限流→验证码→确认密码→唯一性→创建+审计；捕获唯一约束冲突转 `USERNAME_TAKEN` |
| `backend/src/main/java/com/example/loginsystem/domain/RegisterAudit.java` + `repository/RegisterAuditRepository.java` | 新增 | 注册审计实体与仓储 |
| `backend/src/main/java/com/example/loginsystem/api/ErrorCode.java` | 修改 | 新增 `USERNAME_TAKEN(HttpStatus.CONFLICT, ...)` |
| `backend/src/main/java/com/example/loginsystem/security/SecurityConfig.java` | 修改 | permitAll 增加 `/api/auth/register` |
| `backend/src/main/java/com/example/loginsystem/config/AppProperties.java` | 修改 | 新增 `Register` record |
| `backend/src/main/java/com/example/loginsystem/domain/UserAccount.java` | 修改 | email 列 `nullable=true`（与 V2 一致） |
| `backend/src/main/java/com/example/loginsystem/service/PasswordResetService.java` | 修改 | 忘记密码对 `email==null` 用户静默（§7 防御性守卫） |
| `backend/src/main/resources/application.yml` | 修改 | `app.register.*` 两个配置项 |
| 测试 | 新增/修改 | `RegisterServiceTest` + `ApiContractTest` 增补注册用例（成功/验证码错/用户名占用/并发占用/限流/字段校验） |
| `backend/README.md` | 修改 | 注册接口与迁移说明 |

**R4 边界**：不得修改 `frontend/**`、根 `docker-compose.yml`、`nginx/**`、根 `.env.example`（除非协调者显式放宽）、`docs/**` 他人产物；不得改动既有登录/验证码/忘记密码接口的字段与状态码。

### 10.2 R5 前端（claude，作用域 `frontend/**`）

| 文件 | 动作 | 内容 |
| --- | --- | --- |
| `frontend/src/pages/RegisterPage.tsx` | 新增 | 用户名/密码/确认密码/验证码/提交/返回登录；复用 `fetchCaptcha` 与验证码组件交互；提交防重复；错误分支（`USERNAME_TAKEN`/`CAPTCHA_*`/`VALIDATION_ERROR`/`TOO_MANY_REQUESTS`）；成功后跳 `/login` 并提示「注册成功，请登录」；已登录重定向首页 |
| `frontend/src/api/types.ts` | 修改 | `User.email` → `string \| null`；新增 `RegisterParams` |
| `frontend/src/api/auth.ts`（或新增 `register.ts`） | 修改 | 新增 `register(params)` 调 `/auth/register` |
| `frontend/src/App.tsx` | 修改 | 新增 `/register` 路由 |
| `frontend/src/pages/LoginPage.tsx` | 修改 | 登录页新增「注册」入口（`Link to="/register"`） |
| `frontend/src/utils/validation.ts` | 修改 | 复用 `validatePassword`，新增用户名与确认密码即时校验 |
| 测试 | 新增/修改 | `RegisterPage.test.tsx` 等 |
| `frontend/README.md` | 修改 | 注册页说明 |

**R5 边界**：不得修改 `backend/**`、部署文件、`docs/**` 他人产物；accessToken 仍只存内存；注册接口字段/错误码严格按 §4 分支，不私自新增字段。

### 10.3 接口边界（前后端契约冻结点）

- 注册唯一新接口 `POST /api/auth/register`；字段名与错误码以 §4 为准。
- 前端不得新增任何后端未定义的字段（如 `rememberMe`、`email`、`redirect` 等）；后端不得改请求字段名。
- 契约歧义时先 `orca orchestration ask` 协调者，不得自行假设。

## 11. 决策记录（Decision Log）

| 编号 | 决策 | 结论 | 依据 |
| --- | --- | --- | --- |
| D1 | email 字段处理 | `email` 改可空，注册用户 `NULL`；不用合成占位邮箱 | PRD §9 风险 #1 定稿；不伪造数据、不误导忘记密码 |
| D2 | `USERNAME_TAKEN` HTTP 状态 | 409 Conflict | PRD §5 委托 R3；冲突语义标准 |
| D3 | 注册成功响应 | 200 + `code=OK` + `data=null`，message「注册成功，请登录」；不 201、不签发令牌 | 与首版统一信封一致；US-06 不自动登录 |
| D4 | 校验顺序 | 限流(IP)→验证码→字段→唯一性→创建 | PRD §4 + §6.2 一致化 |
| D5 | 注册限流 | IP 维度，10 次/600s，可配置 | PRD §9 风险 #4 定稿；对齐忘记密码 IP 限流 |
| D6 | 防重复提交 | 前端禁用按钮 + `uk_username` 兜底，不引入幂等键 | PRD §9 未决项 #6 定稿 |
| D7 | 注册审计 | 新增 `register_audit` 表（P1） | FR-R09；不污染 `login_audit` |

## 12. 未决风险与待评审项（交决策门/协调者）

1. **【需评审·中】email 可空对既有功能的影响面**：`/api/auth/me` 对新注册用户返回 `"email": null`；忘记密码对这类用户静默返回通用话术（R4 需加守卫）。若评审要求更强兼容（如 `email` 返回空串而非 null），需回传，本文档再改。
2. **【已定稿·可复议】HTTP 409**：`USERNAME_TAKEN` 用 409，是唯一新增 HTTP 状态。若团队偏好统一 400 系（`VALIDATION_ERROR` + fieldErrors 定位 username），需协调者在决策门拍板后回传改本文档 §4.1/§5。
3. **【范围外·标注】新注册用户无法忘记密码**：不收集邮箱导致无找回渠道，PRD §9 #3 已备案为范围外/待后续，本轮不臆造方案。
4. **【残余风险·低】注册枚举**：唯一性提示必然泄露存在性，靠验证码 + 前置限流缓解；是否进一步收紧（统一话术/延迟响应）留后续。
5. **【操作项·低】`.env.example` 两行新增**：本轮无运维任务，建议协调者合并时补齐（§9 已注明）。
6. **【边界提醒】不回退既有登录**：R4 修改 `SecurityConfig`/`ErrorCode`/`PasswordResetService` 时仅做增量（新增放行、新增错误码、null-email 守卫），禁止改动既有登录接口行为。

---

**并行派发建议**：架构评审决策门通过后，R4（后端，codex）与 R5（前端，claude）可**并行**开工——两者契约已被本文档 §4 冻结，后端改 `UserView.email` 可空与前端改 `User.email: string | null` 互不阻塞。无 R-运维任务；R6 联调测试待 R4/R5 完成后派发。**派发前需协调者确认的决策门项**：#2（409 复议，如需）、§9（`.env.example` 由谁补齐）、以及 §6.2 幂等取舍备案。
