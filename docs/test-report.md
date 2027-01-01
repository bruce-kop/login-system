# 测试报告 — 登录页面系统

> 由测试工程师（T7）执行联调与测试并填写。
> 初测结论：**不允许提交 GitHub**（D1 高危 + D2 中危）。
> 复测结论（T4 修复 D1/D2 并合入 main 后）：**允许提交 GitHub**（原失败用例全部复测通过，见第 2.4 节）。

## 1. 测试范围与环境

| 项 | 内容 |
| --- | --- |
| 被测对象 | `backend/`（Spring Boot 3.3.5 / Java 17）、`frontend/`（React 18 + TS + Vite 5）、Docker Compose 四服务（mysql / redis / backend / frontend-nginx） |
| 测试类型 | 后端单元与接口测试、前端交互测试与构建、Compose 端到端联调、安全测试（暴力破解/限流、SQL 注入、XSS、密码存储、日志脱敏、CORS） |
| 环境 | macOS（Apple Silicon），Docker Desktop 27.3.1 + Compose v2.29.7；宿主机无本地 Java/Maven/Node，后端测试在 `maven:3.9.9-eclipse-temurin-17` 容器内、前端测试在 `node:20-alpine` 容器内执行 |
| 镜像说明 | Docker Hub（registry-1.docker.io）在本机不可达，基础镜像经 `docker.m.daocloud.io` 拉取后打回原标签（`maven:…`、`eclipse-temurin:…`、`node:20-alpine`、`nginxinc/nginx-unprivileged:1.27-alpine`、`mysql:8.4`、`redis:7.4-alpine`、`docker/dockerfile:1.7`），未修改任何业务/部署文件 |
| 配置 | 由 `.env.example` 生成本地 `.env`（已 `chmod 600`、不入库），`FRONTEND_HTTP_PORT=18080`、`MAIL_DEV_MODE=true` |
| 复测基线 | `git merge main`（快进至 `7c59e7a Merge T4 修复 D1/D2`，含修复提交 `c27a248`）；`docker compose build backend && docker compose up -d` 后 4 服务 `healthy` |

## 2. 测试用例与结果

> 结论取值：PASS / FAIL / PARTIAL（部分通过但有缺陷影响）。

| 编号 | 类型 | 用例 | 预期 | 实际 | 结论 |
| --- | --- | --- | --- | --- | --- |
| TC-01 | 单元 | 后端 `mvn test`（JWT 签发/篡改/短密钥、验证码、登录成功/不存在账号/锁定、会话轮换、登录失败锁定、密码重置、API 契约、Redis 计数脚本、RequestInfo） | 全绿 | 24 run / 0 fail / 0 error，BUILD SUCCESS（含新增 `RedisSecurityStateStoreTest`、`RequestInfoTest`） | PASS |
| TC-02 | 前端 | `npm ci && npm test && npm run build`（组件/交互 + tsc + vite） | 全绿且可构建 | 2 文件 8 tests 全过；构建成功 | PASS |
| TC-03 | 接口 | `GET /api/auth/captcha` 响应形状 | 200 信封含 `captchaId`/`image`/`expiresIn` | 符合 | PASS |
| TC-04 | 接口 | 登录空请求体参数校验 | 400 `VALIDATION_ERROR` + `fieldErrors` | 符合 | PASS |
| TC-05 | 接口 | 正确账号密码+验证码登录（rememberMe=true） | 200 + accessToken/user + refresh Cookie（HttpOnly/Secure/SameSite=Strict/Path=/api/auth/Max-Age=604800） | 符合 | PASS |
| TC-06 | 接口 | `/api/auth/me` 有效 Bearer | 200 当前用户 | 符合 | PASS |
| TC-07 | 接口 | `/api/auth/me` 无/伪造令牌 | 401 `UNAUTHORIZED` | 符合 | PASS |
| TC-08 | 接口 | refresh 轮换 + 旧 Cookie 重放 + 无 Cookie | 新令牌+新 Cookie；重放/缺失 → 401 | 符合 | PASS |
| TC-09 | 接口 | logout 幂等 + 退出后 refresh | 200 清 Cookie；退出后 refresh → 401 | 符合 | PASS |
| TC-10 | 接口 | 验证码错误 / 复用已消费验证码 | 400 `CAPTCHA_INVALID` / 400 `CAPTCHA_EXPIRED` | 符合 | PASS |
| TC-11 | 接口 | 验证码不区分大小写 | 小写存储、大写提交可登录 | 符合 | PASS |
| TC-12 | 接口 | 重置密码参数校验（过短 / 不一致） | 400 `VALIDATION_ERROR` + `fieldErrors` | 符合 | PASS |
| TC-13 | 接口 | 重置密码（有效验证码）→ 新密码登录 | 200「密码已重置」；新密码可登录 | 符合 | PASS |
| TC-14 | 接口 | 首页/静态资源与 SPA 回退 | index.html；未知路由回退 index.html | 符合 | PASS |
| TC-15 | 安全 | 登录失败锁定（连续 5 次锁 15 分钟） | 5 次失败后锁定，第 6 次正确密码 → 403 `ACCOUNT_LOCKED` | 5 次失败均 401；第 6 次 → 403 + `lockRemainingSeconds:900`；TTL 到期自动解锁 | PASS |
| TC-16 | 安全 | 防账号枚举（不存在 与 密码错 统一语义） | 两者均 401 `INVALID_CREDENTIALS` | 不存在账号 → 401，已存在+错密码 → 401（一致） | PASS |
| TC-17 | 安全 | 忘记密码发送验证码（含限流） | 200 通用话术；用户名 1/分、IP 10/时超限 → 429 | 200「如该账号存在，验证码已发送」；第 2 次同名 → 429；第 11 次（IP）→ 429 | PASS |
| TC-18 | 安全 | 重置密码验证码错误重试限次（5 次） | 错误 → 400 `PASSWORD_RESET_CODE_INVALID`；第 5 次 → 429 | 4×400 `PASSWORD_RESET_CODE_INVALID`；第 5 次 → 429 `PASSWORD_RESET_ATTEMPTS_EXCEEDED` | PASS |
| TC-19 | 安全 | SQL 注入 | 被校验/参数化查询拦截 | 400 `VALIDATION_ERROR`；JPA 参数化查询 | PASS |
| TC-20 | 安全 | XSS | 被拒绝且 React 转义 | 400 `VALIDATION_ERROR`；React 转义 + CSP | PASS |
| TC-21 | 安全 | 密码存储 | BCrypt strength=10 | `$2a$10$`、长度 60，非明文 | PASS |
| TC-22 | 安全 | 日志脱敏 | 日志无密码/令牌/JWT_SECRET | 后端日志 grep 0 处；审计表仅 username/success/ip/ua/created_at | PASS |
| TC-23 | 安全 | CORS | 生产同源，无 `Access-Control-Allow-Origin` | 无 ACAO；安全响应头存在 | PASS |
| TC-24 | 安全 | X-Forwarded-For 伪造（审计 IP / IP 限流抗伪造） | IP 来自 `X-Real-IP`，不可伪造 | 带 `X-Forwarded-For: 6.6.6.6`、`X-Real-IP: 9.9.9.9` 登录后审计 `ip=172.20.0.1`（真实对端） | PASS |
| TC-25 | 联调 | Compose 四服务健康与 `/api` 反代 | 4 服务 healthy；`/api/health` 200 | 符合 | PASS |
| TC-26 | 联调 | 登录成功→`/me`→refresh→logout 全链路 | 全链路契约一致 | 初测 PARTIAL（失败/限流路径 500）；复测全链路一致 | PASS |

### 2.1 验收标准逐条核对（复测后）

| 验收标准 | 优先级 | 结论 | 说明 |
| --- | --- | --- | --- |
| AC-01 账号密码登录 | P0 | PASS | 成功路径正常；账号不存在/密码错误统一 401 `INVALID_CREDENTIALS`（枚举侧信道已消除） |
| AC-02 图形验证码 | P0 | PASS | 展示/错误拒绝/一次性/过期/不区分大小写/服务端校验均通过 |
| AC-03 记住我 | P1 | PASS | Cookie 标志正确、refresh 轮换与退出撤销通过；`Secure` Cookie 真实浏览器需 HTTPS（风险备注） |
| AC-04 忘记密码 | P1 | PASS | `forgot` 200 通用话术 + 限流 429；`reset` 错误码 400/429 与成功路径通过 |
| AC-05 登录成功进入首页 | P0 | PASS | `/me` 正常、首页展示用户名、后端强制鉴权 |
| AC-06 未登录访问控制 | P0 | PASS | 无/伪令牌访问受保护接口一律 401 |
| AC-07 登录失败防护 | P0 | PASS | 连续 5 次失败锁定、剩余时间、TTL 到期自动解锁均验证通过 |

### 2.2 复测结果摘要（原失败用例）

| 原用例 | 初测 | 复测 | 复测关键证据 |
| --- | --- | --- | --- |
| TC-15 登录锁定 | FAIL（500） | **PASS** | 5 次失败→`login:fail:admin=5`；第 6 次 403 `ACCOUNT_LOCKED` `lockRemainingSeconds:900`；锁定中不递增/不续期；`EXPIRE` 到期后自动解锁 |
| TC-16 防枚举 | FAIL（401/500） | **PASS** | 不存在账号与已存在+错密码均 401 `INVALID_CREDENTIALS` |
| TC-17 忘记密码 | FAIL（500） | **PASS** | 200 通用话术；同名 1/分→429；IP 10/时→429；`rate:forgot:ip:172.20.0.1` 写入真实 IP |
| TC-18 重置码错误 | FAIL（500） | **PASS** | 4×400 `PASSWORD_RESET_CODE_INVALID`；第 5 次 429 |
| TC-24 XFF 伪造 | FAIL（可伪造） | **PASS** | 审计 `ip=172.20.0.1`（`X-Real-IP`），伪造的 6.6.6.6/9.9.9.9 不生效 |

## 3. 缺陷清单与处理

### D1（高危，已修复并复测通过）Redis 计数脚本参数类型错误

- **状态**：T4 已修复（`c27a248`），复测通过。
- **根因**：`RedisSecurityStateStore.incrementAndExpire()/incrementFixedWindow()` 把 `long` 秒数作为 Lua `ARGV` 传给 `StringRedisTemplate.execute(...)`，`StringRedisSerializer` 强转 String 抛 `ClassCastException`。
- **修复**：改为 `String.valueOf(seconds(ttl))` 传字符串参数；新增 `RedisSecurityStateStoreTest` 覆盖两个计数脚本。
- **复测结论**：真实 Redis 下 `login:fail:{username}`、`rate:forgot:*` 键正常写入；锁定、限流、防枚举、审计失败记录全部恢复正常。

### D2（中危，已修复并复测通过）信任可伪造的 `X-Forwarded-For` 首值

- **状态**：T4 已修复（`c27a248`），复测通过。
- **根因**：`RequestInfo.from()` 取 `X-Forwarded-For` 首值，nginx 追加而非覆盖，首值可被客户端伪造。
- **修复**：改用 `X-Real-IP`（nginx `proxy_set_header X-Real-IP $remote_addr` 覆盖写入真实对端地址）；新增 `RequestInfoTest`。
- **复测结论**：带伪造 `X-Forwarded-For`/`X-Real-IP` 登录后审计 `ip=172.20.0.1`（真实对端），不可伪造。

### D3（低，遗留非阻塞）`/api/*` 响应安全头重复

- **状态**：未修复，不阻塞门禁。
- **现象**：Spring Security 默认头与 nginx `add_header` 重复输出 `X-Content-Type-Options`、`X-Frame-Options`（值一致，浏览器可容忍）。
- **建议**：由运维（T6）或后端（T4）任一侧关闭重复项，可后续迭代处理。

### 备注（非缺陷，记录在案）

1. `COOKIE_SECURE` 未在 `docker-compose.yml` 传递，默认恒为 `true`：refresh Cookie 带 `Secure`，真实浏览器仅 HTTPS 持久化；本机纯 HTTP 浏览器联调时「记住我」不生效（curl 不受限，API 层已验证）。
2. `MAIL_DEV_MODE=true` 时后端将重置验证码与收件邮箱写入日志，属架构第 10 节已确认的开发模式豁免；生产必须 `MAIL_DEV_MODE=false`。
3. 前端 `ACCOUNT_LOCKED` 倒计时分支已实现，但前端测试未覆盖该分支；后端锁定已复测通过，倒计时为纯前端展示逻辑。

## 4. 门禁结论

- [x] 全部关键用例通过 —— 是（26/26 用例 PASS，含初测失败的全部用例）
- [x] 无高危安全缺陷 —— 是（D1、D2 已修复并复测通过；D3 为低危非阻塞）
- [x] 允许提交 GitHub —— **允许**

**门禁结论：允许提交 GitHub。** 复测通过率 26/26（100%）。遗留项仅 D3（重复安全响应头，低危非阻塞）与两条开发/生产配置备注，可由运维在后续迭代处理，不影响交付。

---

**复现要点（供记录）**：`docker compose up -d` 后取验证码并从 Redis `GET captcha:{id}` 读明文（白盒）；连续 5 次错误密码触发锁定（`login:fail:{username}=5`），第 6 次返回 403 `ACCOUNT_LOCKED`；`POST /api/password/forgot` 同名 1 次/分、同 IP 10 次/时超限返回 429；`POST /api/password/reset` 错误验证码 4 次 400 后第 5 次 429。
