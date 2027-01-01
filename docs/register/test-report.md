# 测试报告 — 用户注册功能（增量，R6 联调与回归）

> 由测试工程师（R6）执行。范围：注册功能单元/接口/联调/安全测试 + 首版登录 26 项回归。
> 依据：`docs/register/prd-addendum.md`、`docs/register/architecture-addendum.md`、`docs/architecture.md`（首版契约）、`docs/test-report.md`（首版门禁证据）。

## 1. 测试范围与环境

| 项 | 内容 |
| --- | --- |
| 被测对象 | `backend/`（Spring Boot 3.3.5 / Java 17）+ `frontend/`（React 18 + TS + Vite 5），Compose 四服务（mysql / redis / backend / frontend-nginx） |
| 测试类型 | 后端单元/接口测试、前端交互测试与构建、Compose 端到端联调、注册安全测试（重复注册、弱密码、验证码错误与过期、限流、枚举防护、密码不回显）、首版登录 26 项回归 |
| 环境 | macOS（Apple Silicon），Docker Desktop 27.3.1 + Compose v2.29.7；宿主机无本地 Maven/Node |
| 后端测试执行 | `maven:3.9.9-eclipse-temurin-17` 容器内 `mvn -B test`（依赖缓存于 `maven-repo-qa` 卷） |
| 前端测试执行 | `node:20-alpine` 容器内 `npm ci && npm test && npm run build` |
| 联调环境 | 由 `.env.example` 生成本地 `.env`（chmod 600、已 gitignore），`FRONTEND_HTTP_PORT=18081`、`MAIL_DEV_MODE=true`、`REGISTER_MAX_PER_IP=10`、`REGISTER_WINDOW_SECONDS=600`；`docker compose build backend frontend && docker compose up -d` 后四服务 `healthy` |
| 被测代码基线 | 分支 `register-qa`（基于 `register`，含 R4 后端注册接口 + R5 前端注册页，HEAD `cf7ead9`） |

## 2. 测试用例与结果

> 结论取值：PASS / FAIL。以下所有用例均在本轮真实执行（curl 端到端 + 容器内单测/构建 + MySQL/Redis 白盒核对）。

### 2.1 注册功能用例（新增）

| 编号 | 类型 | 用例 | 预期 | 实际 | 结论 |
| --- | --- | --- | --- | --- | --- |
| R-TC-01 | 单元 | 后端 `mvn test`（含新增 `RegisterServiceTest` 6 项 + `RegisterApiContractTest` 3 项） | 全绿 | 34 run / 0 fail / 0 error，BUILD SUCCESS | PASS |
| R-TC-02 | 前端 | `npm ci && npm test && npm run build`（含 `RegisterPage.test.tsx` 9 项） | 全绿且可构建 | 3 文件 17 tests 全过；`tsc --noEmit` + vite 构建成功 | PASS |
| R-TC-03 | 接口 | 注册成功（合法用户名/密码/一致确认密码/正确验证码） | 200 `code=OK`「注册成功，请登录」`data=null`，无 Set-Cookie；DB `email=NULL`、`enabled=1`、`password_hash` BCrypt | 符合；DB 行 `qa_user_01\|NULL\|1\|$2a$10$…` | PASS |
| R-TC-04 | 接口/安全 | 重复注册同名 | 409 `USERNAME_TAKEN`「用户名已被使用」 | 符合 | PASS |
| R-TC-05 | 接口/安全 | 弱密码（无数字 / 过短） | 400 `VALIDATION_ERROR` + `fieldErrors.password` | 无数字→「密码须同时包含字母和数字」；过短→「密码须为8至64个字符」 | PASS |
| R-TC-06 | 接口 | 确认密码不一致 | 400 `VALIDATION_ERROR` + `fieldErrors.confirmPassword`「两次输入的密码不一致」 | 符合 | PASS |
| R-TC-07 | 接口/安全 | 验证码错误 + 一次性 | 400 `CAPTCHA_INVALID`；校验即删，复用→`CAPTCHA_EXPIRED` | 错→`CAPTCHA_INVALID`；复用→`CAPTCHA_EXPIRED` | PASS |
| R-TC-08 | 接口/安全 | 验证码过期/未知 id | 400 `CAPTCHA_EXPIRED` | 未知 captchaId→`CAPTCHA_EXPIRED` | PASS |
| R-TC-09 | 接口/安全 | 枚举防护（校验顺序） | 已存在用户名 + **错误验证码** → `CAPTCHA_INVALID`（不泄露存在性）；已存在用户名 + 正确验证码 → 409 | 符合（先验证码后唯一性，见 §2.3 风险备注） | PASS |
| R-TC-10 | 接口/安全 | 注册限流（IP 维度） | 10 次内放行、第 11 次 429 `TOO_MANY_REQUESTS`；**无论验证码/用户名对错均计数** | 前 10 次（错验证码）计数，第 11 次 429；`register:rl:{ip}` 生效 | PASS |
| R-TC-11 | 安全 | 密码不回显/不落日志/不落库 | 响应无密码字段；后端日志 0 命中；`confirmPassword` 不落库；`register_audit` 无密码列 | 响应 `data=null`；`grep` 日志密码 0 处；审计仅 username/outcome/ip/ua/时间 | PASS |
| R-TC-12 | 联调 | 注册→登录→`/me` 全链路 | 注册账号立即可登录；`/me` 对注册用户返回 `"email":null` | 新用户 `qa_user_chain` 注册→登录 200 accessToken→`/me` 返回 `email:null` | PASS |
| R-TC-13 | 联调 | `/register` 路由与前端交互 | SPA 回退返回 index.html；注册页渲染、已登录引导首页、错误分支（前端测试覆盖） | `/register` 200 + app root；前端 9 项注册交互用例全过 | PASS |
| R-TC-14 | 接口 | 注册审计（FR-R09） | `register_audit` 记录 SUCCESS/VALIDATION_FAILED/USERNAME_TAKEN/CAPTCHA_INVALID/CAPTCHA_EXPIRED/RATE_LIMITED | 白盒查询各 outcome 均落表（6 类齐全） | PASS |
| R-TC-15 | 接口 | V2 迁移 | `email` 可空、`uk_email` 保留、`register_audit` 表创建 | `SHOW COLUMNS` email=`varchar(128) YES UNI NULL`；`register_audit` 存在 | PASS |

### 2.2 验收标准逐条核对（PRD §8 / user-story AC-R01~AC-R07）

| 验收标准 | 优先级 | 结论 | 说明 |
| --- | --- | --- | --- |
| AC-R01 注册入口与注册页 | P0 | PASS | 登录页「注册账号」入口、`/register` 路由、注册页四字段+验证码+返回登录；已登录访问注册页引导首页（前端测试覆盖） |
| AC-R02 用户名+密码注册 | P0 | PASS | 合法输入创建成功且立即可用；用户名 3~32 `[A-Za-z0-9_.-]` 区分大小写；防重复提交（前端禁用按钮 + `uk_username` 兜底） |
| AC-R03 密码规则与二次确认 | P0 | PASS | 8~64 且含字母+数字；不一致提示「两次输入的密码不一致」；掩码显示；密码不入 URL/历史/日志 |
| AC-R04 图形验证码 | P0 | PASS | 展示/错误拒绝+自动刷新/「换一张」/一次性/不区分大小写/服务端校验 |
| AC-R05 用户名唯一性 | P0 | PASS | 已存在→409「用户名已被使用」；服务端 `uk_username` 强制 + `DataIntegrityViolationException` 兜底（单元测试覆盖并发） |
| AC-R06 注册成功直接可登录 | P0 | PASS | 注册后立即生效（`enabled=1`、无激活）；跳登录页提示「注册成功，请登录」；不自动登录（无 Set-Cookie） |
| AC-R07 限流与防重复提交 | P0 | PASS | 10 次/600s/IP；重复提交不产生重复账号；限流超时后恢复（固定窗口 TTL） |

### 2.3 首版登录 26 项回归（无退化）

> 回归口径：首版 `docs/test-report.md` 的 TC-01~TC-26 全部复验，结论均 PASS；注册增量未回退既有登录行为。

| 首版用例 | 回归方式 | 结果 |
| --- | --- | --- |
| TC-01 后端单元/接口 | `mvn test` 全量重跑 | PASS（34/34，含首版全部用例） |
| TC-02 前端测试+构建 | `npm test` + `npm run build` | PASS（17/17 + 构建成功） |
| TC-03 验证码响应形状 | `GET /api/auth/captcha` | PASS |
| TC-04 登录空请求体 | 400 `VALIDATION_ERROR` + fieldErrors | PASS |
| TC-05 登录成功 rememberMe | 200 accessToken + refresh Cookie（HttpOnly/SameSite=Strict） | PASS |
| TC-06 `/me` 有效 Bearer | 200 当前用户 | PASS |
| TC-07 `/me` 无/伪令牌 | 401 `UNAUTHORIZED` | PASS |
| TC-08 refresh 轮换 + 旧 Cookie 重放 | 新令牌+新 Cookie；重放→401 | PASS |
| TC-09 logout 幂等 + 退出后 refresh | 200 清 Cookie；退出后 refresh→401 | PASS |
| TC-10 验证码错误/复用 | 400 `CAPTCHA_INVALID` / `CAPTCHA_EXPIRED` | PASS |
| TC-11 验证码不区分大小写 | 大写提交可登录 | PASS |
| TC-12 重置密码参数校验 | 400 `VALIDATION_ERROR` + fieldErrors | PASS |
| TC-13 重置密码（有效验证码） | 200「密码已重置」；新密码可登录 | PASS |
| TC-14 SPA 回退 | 未知路由回退 index.html | PASS |
| TC-15 登录失败锁定 | 5 次失败后第 6 次→403 `ACCOUNT_LOCKED`（`lockRemainingSeconds:900`） | PASS |
| TC-16 防账号枚举 | 不存在/密码错均 401 `INVALID_CREDENTIALS` | PASS |
| TC-17 忘记密码通用话术+限流 | 200 通用话术；同名 1/分超限→429；**新增校验：null-email 用户静默 200 不报错** | PASS |
| TC-18 重置码错误重试限次 | 4×400 `PASSWORD_RESET_CODE_INVALID`；第 5 次 429 `PASSWORD_RESET_ATTEMPTS_EXCEEDED` | PASS |
| TC-19 SQL 注入 | 400 `VALIDATION_ERROR`（正则拦截） | PASS |
| TC-20 XSS | 400 `VALIDATION_ERROR`（正则拦截） | PASS |
| TC-21 密码存储 | BCrypt `$2a$10$` | PASS |
| TC-22 日志脱敏 | 日志无密码/令牌/JWT_SECRET | PASS |
| TC-23 CORS | 生产同源，无 `Access-Control-Allow-Origin` | PASS |
| TC-24 X-Forwarded-For 伪造 | 审计 IP 来自 `X-Real-IP`（真实对端 `172.22.0.1`），伪造 6.6.6.6/9.9.9.9 不生效 | PASS |
| TC-25 Compose 四服务健康 + `/api` 反代 | 4 服务 healthy；`/api/health` 200 | PASS |
| TC-26 登录→`/me`→refresh→logout 全链路 | 全链路契约一致 | PASS |

## 3. 缺陷清单与处理

> 注册功能**未发现阻断缺陷**；以下为低危遗留/依赖卫生项，不阻塞门禁。

### D-R1（低危，遗留非阻塞）react-router-dom 生产依赖存在已知安全公告

- **现象**：`npm audit --omit=dev` 报 `react-router-dom` 6.28.1 依赖的 `react-router` 6.x 存在 1 个 high + 1 个 moderate 公告（`<Link>`/`useNavigate` 反斜杠 open-redirect 绕过 CVE-2025-68470、SSR 构造器注入等）。
- **评估**：属**首版既有依赖**，非注册增量引入。注册页使用固定跳转目标（`navigate('/login')`、`navigate('/')`），登录回跳已用 `safeRedirect` 白名单校验，注册功能路径不直接可被利用。
- **建议**：后续迭代升级至 `react-router-dom@7.x`（需一次性兼容升级，属破坏性变更），本轮不做。
- **备注**：`npm audit`（含 dev）另报 8 项构建期依赖公告（vite/esbuild 等），不影响生产产物，一并归入后续依赖升级。

### D-R2（低危，遗留非阻塞，首版 D3 沿袭）`/api/*` 响应安全头重复

- **现象**：Spring Security 默认头与 nginx `add_header` 重复输出 `X-Content-Type-Options`、`X-Frame-Options`（值一致，浏览器可容忍）；注册接口经同一链路，同样复现。
- **状态**：首版已记录（D3），非注册增量引入，本轮沿袭为遗留项，不阻塞门禁；建议运维/后端任一侧关闭重复项。

## 4. 门禁结论

- [x] 注册 P0 全部通过（AC-R01~AC-R07 全 PASS）
- [x] 首版登录 26 项回归无退化（TC-01~TC-26 全 PASS）
- [x] 无高危/阻断安全缺陷（D-R1、D-R2 为低危遗留非阻塞）
- [x] **允许合并**

**门禁结论：允许合并。** 注册新增用例 15/15 PASS（R-TC-01~15），首版登录回归 26/26 PASS，后端 34/34、前端 17/17 单测全绿。遗留项仅 D-R1（react-router 依赖升级建议）与 D-R2（重复安全头，首版 D3 沿袭），均为低危非阻塞，可在后续迭代处理，不影响本轮 `register` 分支交付。

---

**复现要点（供记录）**：`docker compose up -d`（端口 18081）后，取验证码并从 Redis `GET captcha:{id}` 读明文（白盒）；`POST /api/auth/register` 正确提交→200「注册成功，请登录」、无 Set-Cookie；同名重提→409 `USERNAME_TAKEN`；`register:rl:{ip}` 计数达 10 后第 11 次→429；`register_audit` 各 outcome 齐全；`user_account.email` 对注册用户为 `NULL`、`/api/auth/me` 返回 `"email":null`；`POST /api/password/forgot` 对 null-email 用户静默 200（不 500）。
