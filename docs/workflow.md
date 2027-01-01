# Orca 多角色开发流程

## 流程图（DAG）

```
[用户输入基本需求]
        │
        ▼
 T1 用户故事 (产品经理/claude)
        │
        ▼
 T2 PRD (产品经理/claude)
        │
        ▼
 T3 总体技术架构设计 (协调者+后端+运维评审, gate: 架构评审)
        │
        ├──────────────┬──────────────────┐
        ▼              ▼                  ▼
 T4 后端开发      T5 前端开发        T6 Docker 部署配置
 (codex)          (claude)           (codex)
        │              │                  │
        └──────────────┴──────────────────┘
                       │
                       ▼
         T7 联调与测试 (测试工程师/claude, gate: 测试验收)
                       │
                       ▼
         T8 提交 GitHub 与交付 (协调者/claude)
```

## 角色 Bot 与 Agent

| 角色 | Agent | SOUL 定义文件 |
| --- | --- | --- |
| 项目经理/协调者 | claude | `orca/roles/00-coordinator.md` |
| 产品经理 | claude | `orca/roles/01-product-manager.md` |
| 后端开发 | codex | `orca/roles/02-backend.md` |
| 前端开发 | claude | `orca/roles/03-frontend.md` |
| 运维工程师 | codex | `orca/roles/04-devops.md` |
| 测试工程师 | claude | `orca/roles/05-qa.md` |

> 完整的 Orca 环境配置、Bot/编排 ID、GitHub 交付配置与当前运行状态见 [`orca-setup.md`](orca-setup.md)。

## 启动顺序

1. 在 Orca 侧边栏打开任一 Bot 的聊天，粘贴 `orca/bot-create-commands.txt` 中的 6 条命令，逐张点击卡片上的 **Create bot** 完成角色创建；再把对应 `orca/roles/*.md` 全文贴入该 Bot 的 `SOUL.md`（或其首条聊天消息）。
2. 在 Orca 中打开本项目目录作为仓库（Add repo → `login-system`）。
3. 在本项目的 Orca 终端中执行 `bash orca/init-run.sh`，创建 Run、8 个任务及依赖、决策门。
4. 把用户的基本需求发给「项目经理/协调者」Bot，由其按 T1→T8 派发 worker；每阶段完成后按提示检查收件箱：
   `orca orchestration check --run <runId>`。
5. 测试通过后执行 `bash orca/push-to-github.sh <github-owner>/<repo>`（或在 Orca 内直接 Commit & Push / 创建 PR）。

## 阶段产物与门禁

| 任务 | 产物路径 | 通过标准 |
| --- | --- | --- |
| T1 用户故事 | `docs/user-story.md` | 角色、场景、验收要点完整，经用户确认 |
| T2 PRD | `docs/prd.md` | 功能范围、字段、异常、非功能需求明确 |
| T3 架构设计 | `docs/architecture.md` | 技术栈符合约定，接口/数据模型/部署拓扑明确，评审门通过 |
| T4 后端 | `backend/` | 编译通过，单元测试通过，接口契约与 PRD 一致 |
| T5 前端 | `frontend/` | 构建通过，登录页交互与错误态完整 |
| T6 运维 | `Dockerfile*`、`docker-compose.yml`、`.env.example` | `docker compose config` 校验通过，镜像可构建 |
| T7 测试 | `docs/test-report.md` | 单元/接口/联调/安全用例全部通过，缺陷清零或已确认豁免 |
| T8 交付 | GitHub 仓库/PR | 主分支可构建、敏感配置未入库、交付清单齐全 |
