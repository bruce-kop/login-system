# 测试报告 — 登录页面系统

> 由测试工程师（T7）在 `main` 合并 T4/T5/T6 之后执行联调与测试并填写。
> 结论：**不允许提交 GitHub**（存在 1 个高危缺陷 + 1 个中危缺陷，见第 3 节）。

## 1. 测试范围与环境

| 项 | 内容 |
| --- | --- |
| 被测对象 | `backend/`（Spring Boot 3.3.5 / Java 17）、`frontend/`（React 18 + TS + Vite 5）、Docker Compose 四服务（mysql / redis / backend / frontend-nginx） |
| 测试类型 | 后端单元与接口测试、前端交互测试与构建、Compose 端到端联调、安全测试（暴力破解/限流、SQL 注入、XSS、密码存储、日志脱敏、CORS） |
| 环境 | macOS（Apple Silicon），Docker Desktop 27.3.1 + Compose v2.29.7；宿主机无本地 Java/Maven/Node，后端测试在 `maven:3.9.9-eclipse-temurin-17` 容器内、前端测试在 `node:20-alpine` 容器内执行 |
| 镜像说明 | Docker Hub（registry-1.docker.io）在本机不可达，基础镜像改经 `docker.m.daocloud.io` 拉取后打回原标签（`maven:…`、`eclipse-temurin:…`、`node:20-alpine`、`nginxinc/nginx-unprivileged:1.27-alpine`、`mysql:8.4`、`redis:7.4-alpine`、`docker/dockerfile:1.7`），未修改任何业务/部署文件 |
| 配置 | 由 `.env.example` 生成本地 `.env`（已 `chmod 600`、不入库），`FRONTEND_HTTP_PORT=18080`、`MAIL_DEV_MODE=true`、初始账号 `admin / Admin12345` |
| 前置结论 | `docker compose config --quiet` 通过；`docker compose build` 成功；`docker compose up -d` 后 4 个服务均 `healthy`；`GET /api/health` 经 nginx 反代返回 `{"status":"UP"}` |

## 2. 测试用例与结果

> 结论取值：PASS / FAIL / PARTIAL（部分通过但有缺陷影响）。

| 编号 | 类型 | 用例 | 预期 | 实际 | 结论 |
| --- | --- | --- | --- | --- | --- |
| TC-01 | 单元 | 后端 `mvn test`（21 例：JWT 签发/篡改/短密钥、验证码、登录成功/不存在账号/锁定、会话轮换、登录失败锁定、密码重置、API 契约/MockMvc） | 全绿 | 21 run / 0 fail / 0 error，BUILD SUCCESS | PASS |
| TC-02 | 前端 | `npm ci && npm test && npm run build`（8 例组件/交互 + tsc 类型检查 + vite 构建） | 全绿且可构建 | 2 文件 8 tests 全过；`tsc --noEmit && vite build` 成功，产出 `dist/` | PASS |
| TC-03 | 接口 | `GET /api/auth/captcha` 响应形状 | 200 信封含 `captchaId`/`image`(PNG base64)/`expiresIn` | 符合 | PASS |
| TC-04 | 接口 | 登录空请求体参数校验 | 400 `VALIDATION_ERROR` + `fieldErrors`（username/password/captchaId/captchaCode） | 符合 | PASS |
| TC-05 | 接口 | 正确账号+正确密码+正确验证码登录（rememberMe=true） | 200，返回 accessToken/user，`Set-Cookie` refresh_token（HttpOnly/Secure/SameSite=Strict/Path=/api/auth/Max-Age=604800） | 符合 | PASS |
| TC-06 | 接口 | `GET /api/auth/me` 携带有效 Bearer | 200 返回当前用户 | 符合 | PASS |
| TC-07 | 接口 | `/api/auth/me` 无令牌 / 伪造令牌 | 401 `UNAUTHORIZED` | 符合 | PASS |
| TC-08 | 接口 | refresh 轮换 + 旧 Cookie 重放 + 无 Cookie | 新 accessToken + 新 Cookie；重放/缺失 → 401 | 符合（一次性轮换生效） | PASS |
| TC-09 | 接口 | logout（幂等）+ 退出后 refresh | 200 清除 Cookie（Max-Age=0）；退出后 refresh → 401 | 符合 | PASS |
| TC-10 | 接口 | 验证码错误 / 复用已消费验证码 | 400 `CAPTCHA_INVALID` / 400 `CAPTCHA_EXPIRED` | 符合 | PASS |
| TC-11 | 接口 | 验证码不区分大小写 | 小写存储、大写提交可登录 | 符合 | PASS |
| TC-12 | 接口 | 重置密码参数校验（新密码过短 / 两次不一致） | 400 `VALIDATION_ERROR` + `fieldErrors` | 符合 | PASS |
| TC-13 | 接口 | 重置密码（有效验证码）→ 新密码登录 | 200「密码已重置」；新密码可登录 | 符合（验证码由 Redis 预置完成白盒验证） | PASS |
| TC-14 | 接口 | 首页/静态资源与 SPA 回退 | nginx 返回 index.html；未知路由回退 index.html | 符合 | PASS |
| TC-15 | 安全 | **登录失败锁定（连续 5 次失败锁 15 分钟）** | 第 5 次失败后锁定，第 6 次正确密码 → 403 `ACCOUNT_LOCKED` | 错误密码 → **500**；计数器未写入 Redis；锁定永不触发 | **FAIL** |
| TC-16 | 安全 | **防账号枚举（账号不存在与密码错误同一语义）** | 两者均返回 401 `INVALID_CREDENTIALS` | 不存在账号 → 401；**已存在账号+错误密码 → 500**（可据此枚举账号） | **FAIL** |
| TC-17 | 安全 | **忘记密码发送验证码（含 IP/用户名限流）** | 200 通用话术；超限 → 429 | 直接 **500**（限流脚本异常），流程不可用 | **FAIL** |
| TC-18 | 安全 | **重置密码验证码错误重试限次（5 次）** | 错误 → 400 `PASSWORD_RESET_CODE_INVALID`；第 5 次 → 429 | 错误验证码 → **500**；重试限次失效 | **FAIL** |
| TC-19 | 安全 | SQL 注入（`admin' OR '1'='1` 等） | 被参数校验/参数化查询拦截 | 400 `VALIDATION_ERROR`（用户名正则拒绝引号），JPA 参数化查询 | PASS |
| TC-20 | 安全 | XSS（`<script>…` 用户名） | 被拒绝且前端 React 转义 | 400 `VALIDATION_ERROR`；前端 React 自动转义 + CSP | PASS |
| TC-21 | 安全 | 密码存储 | BCrypt strength=10 加盐，无明文 | `password_hash` 前缀 `$2a$10$`、长度 60，非明文 | PASS |
| TC-22 | 安全 | 日志脱敏（密码/令牌/JWT_SECRET 不入日志） | 日志不含敏感信息 | 后端日志 grep 到 0 处；审计表仅 username/success/ip/ua/created_at | PASS |
| TC-23 | 安全 | CORS | 生产同源，跨域请求无 `Access-Control-Allow-Origin` | 无 ACAO 头；安全响应头（CSP/`X-Frame-Options: DENY`/`nosniff`/`Referrer-Policy`/`Permissions-Policy`）存在 | PASS |
| TC-24 | 安全 | **X-Forwarded-For 伪造（IP 限流与审计 IP 抗伪造）** | IP 来自可信反代（`X-Real-IP`），不可被客户端伪造 | 携带 `X-Forwarded-For: 6.6.6.6` 登录后审计 `ip=6.6.6.6`，客户端可控 | **FAIL（中危）** |
| TC-25 | 联调 | Compose 四服务健康与 `/api` 反代 | 4 服务 healthy；经 nginx 访问 `/api/health` 200 | 符合 | PASS |
| TC-26 | 联调 | 登录成功→`/me`→refresh→logout 全链路（API 层） | 全链路契约一致 | 除失败/限流路径外全部一致 | PARTIAL |

### 验收标准逐条核对

| 验收标准 | 优先级 | 结论 | 说明 |
| --- | --- | --- | --- |
| AC-01 账号密码登录 | P0 | **FAIL** | 成功路径正常；但「账号不存在/密码错误统一语义」被破坏（401 vs 500），存在账号枚举 |
| AC-02 图形验证码 | P0 | PASS | 展示/错误拒绝/一次性/过期/不区分大小写/服务端校验均验证通过 |
| AC-03 记住我 | P1 | PASS（API 契约） | Cookie 标志正确、refresh 轮换与退出撤销验证通过；`Secure` Cookie 在真实浏览器需 HTTPS（见风险备注） |
| AC-04 忘记密码 | P1 | **FAIL** | `forgot` 接口 500，发送/限流不可用；`reset` 错误码路径 500 |
| AC-05 登录成功进入首页 | P0 | PASS | `/me` 正常、首页展示用户名、路由守卫 + 后端强制鉴权 |
| AC-06 未登录访问控制 | P0 | PASS | 无/伪令牌访问受保护接口一律 401；后端强制 |
| AC-07 登录失败防护 | P0 | **FAIL** | 锁定永不触发（失败计数未写入 Redis） |

## 3. 缺陷清单与处理

### D1（高危，阻塞门禁）Redis 计数脚本参数类型错误，登录锁定/限流/防枚举全面失效

- **责任角色**：后端开发（T4）。
- **根因**：`RedisSecurityStateStore.incrementAndExpire()`（`RedisSecurityStateStore.java:50`）与 `incrementFixedWindow()`（`:55`）将 TTL 秒数（`long`）作为 Lua 脚本 `ARGV` 传给 `StringRedisTemplate.execute(...)`；`StringRedisTemplate` 的脚本参数序列化器是 `StringRedisSerializer`，内部执行 `(String) arg` 强转，抛 `java.lang.ClassCastException: class java.lang.Long cannot be cast to class java.lang.String`。异常发生在参数序列化阶段，Lua 脚本未执行、Redis 键未写入。
- **证据（真实 Redis 复现）**：`StringRedisSerializer.serialize → DefaultScriptExecutor.keysAndArgs → RedisSecurityStateStore.incrementAndExpire → LoginAttemptService.recordFailure → AuthService.login`。
- **影响**：
  1. 已存在账号 + 错误密码 → 500（非 401），`login:fail:{username}` 永不递增 → **连续 5 次失败锁定 15 分钟永不生效**（FR-10 / AC-07 失败）。
  2. **账号枚举侧信道**：账号不存在 → 401 `INVALID_CREDENTIALS`，账号存在 → 500（FR-01 / AC-01 防枚举失败）。
  3. 失败登录审计丢失：`recordFailure` 抛异常，后续 `auditService.record(失败)` 不执行，`login_audit` 缺失败记录。
  4. `POST /api/password/forgot` → 500，找回密码与限流不可用（FR-05 失败）。
  5. `POST /api/password/reset` 验证码错误 → 500（非 400），5 次重试限次失效（FR-06 失败）。
- **未在单元测试发现的原因**：`LoginAttemptServiceTest`/`PasswordResetServiceTest` 使用 `InMemorySecurityStateStore`；`CaptchaServiceTest` 仅覆盖无参数的 `CONSUME_SCRIPT` 并 mock 了 `redis.execute` 返回 String，均未覆盖真实 Redis 的 `incrementAndExpire/incrementFixedWindow` 参数序列化路径。
- **修复建议**（供后端参考，本任务不改业务代码）：将脚本参数改为字符串传入（如 `String.valueOf(seconds(ttl))` 或在 Lua 内用 `tonumber(ARGV[1])`），并补充一条「真实 Redis 或忠实 mock 参数序列化器」的回归测试覆盖两个计数脚本。

### D2（中危）信任客户端可伪造的 `X-Forwarded-For` 首值

- **责任角色**：后端开发（T4）为主，运维（T6）配合。
- **现象**：`RequestInfo.from()` 取 `X-Forwarded-For` 首值；nginx 用 `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for`（追加而非覆盖），客户端可自带头部使首值完全可控。实测带 `X-Forwarded-For: 6.6.6.6` 登录后 `login_audit.ip=6.6.6.6`。
- **影响**：审计 IP 可伪造；修复 D1 后，`POST /api/password/forgot` 的「每 IP 10 次/小时」防枚举限流可被轮换首值绕过（`X-Real-IP` 由 nginx 覆盖为 `$remote_addr`，本应使用它）。
- **修复建议**：后端改用 `X-Real-IP`（nginx 已覆盖写入真实对端地址），或 nginx 对 `X-Forwarded-For` 覆盖为 `$remote_addr` / 使用 `real_ip` 模块，并只信任受控反代。

### D3（低）`/api/*` 响应安全头重复

- **责任角色**：运维（T6）或后端（T4）。
- **现象**：经 nginx 反代的 API 响应同时携带 Spring Security 默认头与 nginx `add_header`，`X-Content-Type-Options`、`X-Frame-Options` 各出现两次（值一致，浏览器可容忍，但属配置冗余）。
- **建议**：任一侧关闭重复项（例如后端关闭默认安全头或 nginx 不重复添加），非阻塞。

### 备注（非缺陷，记录在案）

1. `COOKIE_SECURE` 未在 `docker-compose.yml` 传递，默认恒为 `true`：refresh Cookie 带 `Secure`，真实浏览器仅在 HTTPS 下持久化。与架构「生产 HTTPS」一致，但本机纯 HTTP 浏览器联调时「记住我」不会生效（curl 不受限，故 API 层已验证）。
2. `MAIL_DEV_MODE=true` 时后端将重置验证码与收件邮箱写入日志，属架构第 10 节已确认的开发模式豁免；生产必须 `MAIL_DEV_MODE=false`。
3. 前端对 `ACCOUNT_LOCKED` 倒计时分支已实现，但前端测试未覆盖该分支，且因 D1 后端无法返回 `ACCOUNT_LOCKED`，E2E 无法验证该交互。

## 4. 门禁结论

- [ ] 全部关键用例通过 —— **否**：TC-15/16/17/18（登录锁定、防枚举、忘记密码、重置重试限次）失败。
- [ ] 无高危安全缺陷 —— **否**：D1 为高危（暴力破解锁定与防枚举失效，含账号枚举侧信道）。
- [x] 允许提交 GitHub —— **不允许**。

**门禁结论：不允许提交 GitHub。** 需将 D1（必须）、D2（建议）派回后端开发（T4）修复，运维（T6）配合 D2/D3，修复后由测试工程师复测，复测重点为：连续 5 次失败锁定与解锁、账号不存在/密码错误统一 401 语义、忘记密码限流 429、重置验证码错误 400 与 5 次限次、真实 Redis 计数脚本回归。

---

**复现要点（供复测）**：`docker compose up -d` 后，取验证码并从 Redis `GET captcha:{id}` 读明文（白盒），对 `admin` 提交错误密码即复现 500；`POST /api/password/forgot {"username":"admin"}` 直接复现 500；`POST /api/password/reset` 提交错误验证码复现 500。
