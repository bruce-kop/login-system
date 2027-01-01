# 用户注册功能（增量迭代）

本目录存放 `register` 分支上「用户注册」增量功能的阶段产物，**不覆盖首版** `docs/*.md`。

## 分支与项目
- 分支：`register`，基于 `main`（`bcf5e1d`），工作区 `/Users/kop/orca/projects/user-register`
- Orca 项目：`github:bruce-kop/login-system`（与 login-system 主工作区同项目，repoId `776159e7-f76f-4112-af84-e86fa63db255`）
- 远端：`git@github.com:bruce-kop/login-system.git`（SSH over 443）
- 编排 Run ID：`orca/.run-env.register`（首版 ID 在 `orca/.run-env`，勿混用）

## 阶段与产物
| 任务 | 角色 | 产物 |
| --- | --- | --- |
| R1 用户故事 | 产品经理 | `docs/register/user-story.md` |
| R2 PRD 补充 | 产品经理 | `docs/register/prd-addendum.md` |
| R3 架构增量与 API 契约 | 协调者 + 后端 | `docs/register/architecture-addendum.md` |
| R4 后端注册接口 | 后端开发 | `backend/` |
| R5 前端注册页 | 前端开发 | `frontend/` |
| R6 联调与回归测试 | 测试工程师 | `docs/register/test-report.md` |
| R7 推分支并开 PR | 协调者 | `origin/register` → PR → `main` |

决策门：R3 架构增量评审、R6 测试验收（允许合并 / 阻断修复）。

## 规则
- 不回退或重写既有登录功能；注册接口与登录接口契约冲突时先向协调者提问。
- 每阶段完成发送 `worker_done`，携带 `taskId` 与 `dispatchId`。
- 交付走 PR，禁止直接推 `main`。
