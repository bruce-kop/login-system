# 登录页面系统 — Orca 项目约定

本项目由 Orca 编排的多角色团队交付，所有 Agent 与 Bot 必须遵守以下约定。

## 固定技术栈（不得擅自替换）
- 后端：Spring Boot 3.x（Java 17+）、Spring Security、JWT、MySQL 8、Redis、Maven
- 前端：React 18 + TypeScript + Vite
- 部署：Docker + Docker Compose（mysql / redis / backend / frontend-nginx）
- 代码托管：GitHub，分支 `main`，变更经 PR 合并

## 阶段流水线与门禁（严格串行/并行规则）
1. 用户输入基本需求 → **用户故事**（产品经理）
2. 用户故事 → **PRD**（产品经理）
3. PRD → **总体技术架构设计**（协调者牵头，后端 + 运维参与评审）
4. 架构定稿后**并行**派发：
   - 后端开发任务（Spring Boot / MySQL / Redis / 登录接口）
   - 前端开发任务（React 登录页与交互）
   - 运维任务（Dockerfile / docker-compose / nginx / .env.example）
5. 前后端与运维全部完成 → **联调与测试**（测试工程师）
6. 测试通过 → **提交 GitHub 并验收**（项目经理/协调者）

每个阶段产物必须写入 `docs/` 对应目录，并在完成消息中包含产物路径、验证方式与未决风险。
任何阶段出现需求歧义或阻塞，必须通过 `orca orchestration ask` 或决策门向协调者提问，不得自行假设后继续。

## 角色与底层 Agent 映射
| 角色 | Bot 名称 | Agent | 职责边界 |
| --- | --- | --- | --- |
| 项目经理/协调者 | 项目经理/协调者 | claude | 拆解、派活、门禁、验收、GitHub 交付 |
| 产品经理 | 产品经理 | claude | 用户故事、PRD、验收标准 |
| 后端开发 | 后端开发 | codex | Spring Boot / MySQL / Redis / API |
| 前端开发 | 前端开发 | claude | React 登录页、表单与状态 |
| 运维工程师 | 运维工程师 | codex | Docker、Compose、环境与部署 |
| 测试工程师 | 测试工程师 | claude | 单元/接口/联调/安全测试与报告 |

## 工作边界
- 一人一任务一 worktree，禁止跨作用域修改其他角色的文件。
- 仅协调者可合并分支、打标签、推送 GitHub。
- 禁止提交任何密钥、真实密码、生产配置；示例配置统一放 `.env.example`。
- Worker 完成后必须发送 `worker_done`，并同时携带 `taskId` 与 `dispatchId`。

## 增量功能分支策略（当前迭代：用户注册）
- 本轮在分支 `register` 上进行，基分支为 `main`（`bcf5e1d`）；项目路径 `/Users/kop/orca/projects/user-register`，与 `login-system` 同属 Orca 项目 `github:bruce-kop/login-system`。
- 只实现用户注册相关增量，**不得回退或重写既有登录功能**；文件作用域沿用各角色规范。
- 增量阶段产物统一写入 `docs/register/`，**不要覆盖** `docs/prd.md`、`docs/architecture.md`、`docs/test-report.md`（首版门禁证据）。
- 本轮编排 Run ID 见 `orca/.run-env.register`，任务编号 `R1..R7`，勿与首版 `T1..T8` 混淆。
- 交付方式为向 `main` 开 PR（`git push -u origin register` 后建 PR），禁止直接推送 `main`；推送前确认 `docs/register/test-report.md` 门禁结论为通过。
- 需求歧义与安全边界（验证码、密码策略、限流、枚举防护、唯一性校验）必须先经 `ask` 或决策门确认，不得自行假设。

详细流程、角色提示词与阶段模板见 `docs/workflow.md`、`orca/roles/` 与 `docs/templates/`；增量流程见 `docs/register/README.md`。
