# Orca 配置与运维完整文档

> 项目：**登录页面系统**（一个系统的登陆页面）
> 最后更新：2027-01-01 13:18（配置与开发流程均已跑通并交付 GitHub）
> 仓库根：`/Users/kop/WorkBuddy/2027-01-01-10-45-17/login-system`，下文路径均相对仓库根。

---

## 1. 总览

本项目用 Orca（虎鲸，多 Coding Agent 调度工具）把一个基本需求拆成完整软件交付流程，由 6 个角色 Bot 协同完成：

```
用户基本需求 → T1 用户故事 → T2 PRD → T3 总体技术架构（架构评审门）
   → T4 后端 / T5 前端 / T6 运维 并行 → T7 联调与测试（测试验收门）
   → T8 提交 GitHub 与交付
```

**固定技术栈**（`AGENTS.md` 硬约束，不得擅自替换）：Spring Boot 3.x + Java 17 + Spring Security/JWT + MySQL 8 + Redis；React 18 + TypeScript + Vite；Docker + Docker Compose；GitHub `main` 分支，变更经 PR 合并。

**配置分层**：

| 层 | 内容 | 位置 |
| --- | --- | --- |
| 本机 Orca 环境 | Orca 桌面端、CLI、Bot 注册、SSH 凭据 | `~/.local/bin/`、`~/.orca/bots/`、`~/.ssh/`、`~/Library/Application Support/orca/` |
| 项目约定 | 技术栈、阶段门禁、角色边界 | `AGENTS.md`、`docs/workflow.md`、`orca.yaml` |
| 角色与任务定义 | 6 份角色提示词、8 份任务 spec | `orca/roles/`、`orca/tasks/` |
| 编排运行时 | Run / Task DAG / Gate 的 ID | `orca/.run-env`（Orca 应用内状态） |
| 工具脚本 | 建 Bot、初始化 Run、推送 | `orca/*.sh`、`orca/bot-create-commands.txt` |
| 阶段产物 | 文档与代码 | `docs/`、`backend/`、`frontend/`、`docker-compose.yml` 等 |

---

## 2. 环境与前置条件

| 项 | 当前值 | 说明 |
| --- | --- | --- |
| Orca 桌面端 | 1.4.329（运行中，pid 见 `orca status --json`） | `com.stablyai.orca` |
| Orca CLI | `/Applications/Orca.app/Contents/Resources/bin/orca` → 符号链接 `~/.local/bin/orca` | 交互 shell 与 Orca 终端 PATH 均含 `~/.local/bin` |
| 已装技能 | `orca-cli`、`orchestration` | `orca skills installed` |
| GitHub CLI | `gh 2.108.0`（arm64），装在 `~/.local/bin/gh` | 从 GitHub API release asset 断点续传下载；Orca 官方文档要求用 gh 连接 GitHub |
| Git | Apple Git 2.50.1 | 全局 `http.version=HTTP/1.1` |
| GitHub 仓库 | `bruce-kop/login-system` | remote：`git@github.com:bruce-kop/login-system.git`（走 `ssh.github.com:443`） |
| 本地分支 | `main`（追踪 `origin/main`），另有 `architecture`、`backend`、`devops`、`frontend`、`pm-prd`、`pm-user-story`、`qa` | 每个 worker 独立 worktree/分支 |

关键命令：

```bash
orca status --json                 # 应用/运行时就绪状态
orca bot list                      # 6 个角色 Bot
orca repo list --json               # 已注册仓库
orca skills installed | grep -E "orca-cli|orchestration"
```

---

## 3. 项目内配置清单

### 3.1 配置与规范文件

| 文件 | 作用 |
| --- | --- |
| `AGENTS.md` | 所有 Agent/Bot 的项目约定：固定技术栈、阶段流水线与门禁、角色映射、工作边界（一人一任务一 worktree、仅协调者可推送、禁止提交密钥） |
| `orca.yaml` | workspace setup 脚本（`git status --short`）、`setupAgentStartupPolicy: wait-for-setup`、默认标签页 Agent / Git status |
| `docs/workflow.md` | 流程图（DAG）、角色-Agent 表、启动顺序、阶段产物与通过标准 |
| `docs/templates/01~05-*.md` | 用户故事 / PRD / 架构 / 任务拆解 / 测试报告 5 份阶段文档模板 |
| `orca/roles/00~05-*.md` | 6 个角色的完整提示词（职责、作用域、交付物、停止条件） |
| `orca/tasks/T1~T8-*.md` | 8 个任务的 spec（路径、作用域、交付物、验收标准） |
| `orca/bot-create-commands.txt` | 6 条 `orca bot create --offer` 命令 |
| `orca/create-bots.sh` | 在 Bot 聊天终端中批量弹出创建卡片；`--dry-run` 只打印命令 |
| `orca/init-run.sh` | 在 Orca 终端内创建 Run + 8 个任务 + 依赖 DAG + 2 道决策门 |
| `orca/push-to-github.sh` | 带测试门禁检查的推送脚本 |
| `orca/.run-env` | Run/Task/Gate 的 ID 快照，供脚本与人工操作引用 |

### 3.2 阶段产物（流程跑完后生成）

| 类别 | 路径 |
| --- | --- |
| 需求/设计文档 | `docs/user-story.md`、`docs/prd.md`、`docs/architecture.md`、`docs/task-breakdown.md`、`docs/deployment.md` |
| 后端 | `backend/`（Spring Boot + JWT + Redis 安全状态 + 迁移脚本 + 单元测试） |
| 前端 | `frontend/`（React 18 + TS + Vite，登录/找回密码/首页、表单校验、AuthContext） |
| 部署 | `backend/Dockerfile`、`frontend/Dockerfile`、`docker-compose.yml`（mysql / redis / backend / frontend + edge/data 网络）、`nginx/default.conf`、`.env.example`、`.dockerignore` |
| 测试 | `docs/test-report.md`（26/26 用例 PASS，门禁「允许提交 GitHub」） |

---

## 4. Orca 环境配置（复现步骤）

### 4.1 打通 CLI

```bash
mkdir -p ~/.local/bin
ln -sf /Applications/Orca.app/Contents/Resources/bin/orca ~/.local/bin/orca
orca status --json
```

若交互 shell 的 PATH 不含 `~/.local/bin`，可在 Orca 的 Settings → General 注册 Orca CLI，或调用脚本时用 `ORCA=~/.local/bin/orca bash orca/xxx.sh`。

### 4.2 注册仓库

```bash
orca repo add --path /Users/kop/WorkBuddy/2027-01-01-10-45-17/login-system --kind git --json
orca repo list --json
```

`orca.yaml` 会让新建 worktree 先执行 setup 再启动 Agent；`AGENTS.md` 会被 Orca 内的 Agent 自动读取。

### 4.3 在 Orca 终端内执行脚本

Orca 的 `orchestration` 命令需要调用方终端句柄（`ORCA_TERMINAL_HANDLE`），因此**必须在 Orca 内置终端**跑：

```bash
orca terminal create \
  --worktree "path:/Users/kop/WorkBuddy/2027-01-01-10-45-17/login-system" \
  --title "Orca Init" --keep-open \
  --command "cd '<repo>' && bash orca/init-run.sh; echo INIT_EXIT=\$?" --json

orca terminal read --terminal <handle> --json     # 读输出
orca terminal send --terminal <handle> --text '<命令>' --enter --json
```

从外部 shell 查编排状态时用 `--run <runId>`（如 `orchestration task-list --run run_5e514aa42d95 --json`），否则会报 `run_required` / `no_active_sender_terminal`。

---

## 5. 六个角色 Bot

| 角色 | Agent | Bot 地址 | 用途 | 角色规范（已写入其 SOUL.md） |
| --- | --- | --- | --- | --- |
| 项目经理/协调者 | claude | `bot:1f2d64fb-b216-4dee-b7e1-11414c89f608` | 统筹全流程、拆解派活、把关门禁、GitHub 交付 | `orca/roles/00-coordinator.md` |
| 产品经理 | claude | `bot:bfe6c6a8-e39e-4e79-b67b-a59e721abfc6` | 用户故事、PRD、验收标准 | `orca/roles/01-product-manager.md` |
| 后端开发 | codex | `bot:22161af7-ca76-4ed2-9b18-c17cc112de2f` | Spring Boot + MySQL + Redis 认证后端与单测 | `orca/roles/02-backend.md` |
| 前端开发 | claude | `bot:73e2e9de-3882-481b-b605-89907fb04798` | React + TS 登录页、表单交互、错误态 | `orca/roles/03-frontend.md` |
| 运维工程师 | codex | `bot:7af31122-f42e-482d-aa1b-6ade79aea2f7` | Docker / Compose / 环境变量规范 | `orca/roles/04-devops.md` |
| 测试工程师 | claude | `bot:ac867fd8-e3d8-4531-8b0f-118647347331` | 单元/接口/联调/安全测试与质量门禁 | `orca/roles/05-qa.md` |

### 5.1 两种创建方式

- **方式 A（本项目实际采用）**：Orca 侧边栏 Bots 旁的 `+` →「新建 bot」，逐个填名称/身份/智能体并点「创建」。因为 `orca bot create --offer` 只能在**已有 Bot 的聊天**中运行，初始无 Bot 时只能走 UI；本项目经用户授权后通过 `orca computer` 界面自动化完成。
- **方式 B（有 Bot 之后）**：在任一 Bot 聊天里逐条执行 `orca/bot-create-commands.txt` 的 6 条命令，每张卡片点 **Create bot**；或 `bash orca/create-bots.sh`（`--dry-run` 只看命令）。

### 5.2 SOUL.md 结构

Bot 目录在 `~/.orca/bots/bot-5` ～ `bot-10`，每个 `SOUL.md` 已替换为：

```
# <Bot 名称>
<身份/用途>
## 授权与边界
- 项目所有者已授权在 login-system 中按角色规范读写；只改本角色作用域文件
- GitHub 推送、分支合并、对外发布等外部动作需所有者或协调者批准
- 遵循 AGENTS.md 与 docs/workflow.md 的阶段门禁
## 角色规范
<orca/roles/0X-*.md 全文>
```

> 注意：Orca 新建 Bot 的默认 SOUL.md 带只读限制，不替换会被"不能改文件"卡住。

---

## 6. 编排 DAG

### 6.1 Run 与任务

Run：`run_5e514aa42d95`
Objective：登录页面系统：用户故事 → PRD → 技术架构（Spring Boot/MySQL/Redis/React/Docker）→ 前后端与运维并行开发 → 联调测试 → GitHub 交付

| 任务 | ID | 依赖 | 负责角色 | 主要产物 |
| --- | --- | --- | --- | --- |
| T1 用户故事 | `task_175cb291a182` | — | 产品经理/claude | `docs/user-story.md` |
| T2 PRD | `task_79fc655f8013` | T1 | 产品经理/claude | `docs/prd.md` |
| T3 总体技术架构设计 | `task_775aa9eef1fd` | T2 | 协调者牵头，后端+运维评审 | `docs/architecture.md` |
| T4 后端开发 | `task_898dd9f8fac4` | T3 | 后端开发/codex | `backend/` |
| T5 前端开发 | `task_1d2a7397ee2d` | T3 | 前端开发/claude | `frontend/` |
| T6 Docker 部署配置 | `task_53ee053377a8` | T3 | 运维工程师/codex | `Dockerfile*` / `docker-compose.yml` / `.env.example` |
| T7 联调与测试 | `task_b8d5a4bf4d49` | T4,T5,T6 | 测试工程师/claude | `docs/test-report.md` |
| T8 提交 GitHub 与交付 | `task_2956b7e23801` | T7 | 协调者/claude | GitHub 仓库/PR |

### 6.2 决策门

| Gate | 绑定任务 | 问题 | 选项 | 当前状态 |
| --- | --- | --- | --- | --- |
| `gate_c97de7db3034` | T3 | 架构设计是否通过评审并允许并行派发 T4/T5/T6？ | 通过 / 需修改 | resolved |
| `gate_6db1c7400efd` | T7 | 测试报告门禁是否通过并允许推送 GitHub？ | 允许推送 / 阻断修复 | resolved |

### 6.3 init-run.sh

脚本用 `orchestration run-create` → 8 次 `task-create --spec-file orca/tasks/T*.md --deps '[...]'` → 2 次 `gate-create`，并把全部 ID 写入 `orca/.run-env`。`extract_id` 按前缀提取 ID（`gate_` 用于门禁，避免误取 task ID）。

前置条件：`orca` 命令可用 + `ORCA_TERMINAL_HANDLE` 存在（即在 Orca 终端内）。脚本末尾会打印派发示例：

```bash
orca orchestration worker-start --task <T1> --worktree new-child --name pm-user-story --agent claude --setup run --json
orca orchestration check --run <runId>
orca orchestration gate-resolve --id <gate> --resolution 通过 --json
```

### 6.4 运行期追加的任务

实际执行中协调者又创建了 3 个修正任务（均 completed）：
`task_22129c9e1c47` T5 修正：前端工程需位于 `frontend/`；
`task_750080dae985` T4 修复：D1 Redis 计数脚本 + D2 X-Forwarded-For；
`task_10d2a4933f57` T7 复测：D1/D2 已修复，重跑门禁用例。

---

## 7. 流程与门禁规则（摘自 `docs/workflow.md` / `AGENTS.md`）

1. 严格串行到 T3；架构评审门通过后**并行**派发 T4/T5/T6；三者全部完成才进 T7；测试验收门通过才允许 T8。
2. 每阶段产物写入 `docs/` 对应文件，完成消息须含产物路径、验证方式、未决风险。
3. 需求歧义或阻塞必须通过 `orca orchestration ask` 或决策门向协调者提问，不得自行假设。
4. 一人一任务一 worktree，禁止跨作用域改文件；仅协调者可合并分支、打标签、推送 GitHub。
5. Worker 完成必须发送 `worker_done` 并携带 `taskId` 与 `dispatchId`。
6. 禁止提交密钥、真实密码、生产配置；示例配置统一放 `.env.example`。

阶段通过标准见 `docs/workflow.md` 的「阶段产物与门禁」表，例如 T7 要求单元/接口/联调/安全用例全部通过、缺陷清零或确认豁免。

---

## 8. GitHub 交付配置

### 8.1 当前方案：SSH over 443（最终采用，已验证可用）

```bash
# 1) 生成专用密钥
ssh-keygen -t ed25519 -C "orca-login-system" -f ~/.ssh/id_ed25519_orca -N ""

# 2) ~/.ssh/config（把 github.com 映射到 ssh.github.com:443）
# Host github.com
#   HostName ssh.github.com
#   Port 443
#   User git
#   IdentityFile ~/.ssh/id_ed25519_orca
#   IdentitiesOnly yes
#   ServerAliveInterval 30

# 3) 把公钥 ~/.ssh/id_ed25519_orca.pub 加到 https://github.com/settings/keys

# 4) remote 与验证
git remote set-url origin git@github.com:bruce-kop/login-system.git
ssh -T git@github.com        # 期望 Hi bruce-kop! You've successfully authenticated...
git push -u origin main
```

Orca 的「发布分支」/ Commit & Push、以及 `orca/push-to-github.sh` 都会走这个 SSH 通道，无需交互式用户名密码。

### 8.2 推送脚本

```bash
bash orca/push-to-github.sh bruce-kop/login-system [main]
```

脚本行为：解析仓库参数 → 若 `docs/test-report.md` 未勾选「允许提交 GitHub」则警告并确认 → `git ls-remote` 预检 → 设置 remote → 有未提交内容则先提交 → `git push --dry-run` 校验凭据 → 正式推送。
已做 SSH 适配：检测到 `~/.ssh/config` 里 `HostName ssh.github.com` 时自动把 `*/*` 参数构造成 `git@github.com:<owner>/<repo>.git`，不会改回 HTTPS。

### 8.3 排障记录（重要）

| 现象 | 根因 | 处理 |
| --- | --- | --- |
| `Error in the HTTP2 framing layer`（Orca「发布分支」） | 本机到 github.com 的 HTTP/2 被中间层干扰；Orca 应用**不继承** WorkBuddy 的 `HTTPS_PROXY=127.0.0.1:54259`，其终端也没有代理变量 | `git config --global http.version HTTP/1.1` 消除 HTTP2 错误（后续错误变为直连 443 超时） |
| `gh auth login --web` 的 `unexpected EOF` / `dial tcp 20.247.166.64:443: i/o timeout` | GitHub 的 DNS 在多个边缘 IP 间轮换，部分不可达；设备码流程需连续两次 POST，网络窗口撑不住 | 尝试过设备码、PAT、本地 CONNECT 转发代理（自动挑选可达 IP），均不稳定；最终改用 SSH over 443 |
| 本机 7897 代理返回 502、54259 代理时通时断 | 代理上游/规则不稳定 | 不再依赖 HTTP 代理 |
| `Permission denied (publickey)` | SSH 链路已通，只是 GitHub 账号尚未添加公钥 | 在 GitHub SSH keys 添加公钥后即通过 |

Orca 官方文档要点：Orca 通过 **GitHub CLI (`gh`)** 与 GitHub 通信并「继承 gh 的登录态」，GitHub 集成入口是 **Settings → Integrations**（本项目里程碑「连接集成」里已有「安装 GitHub CLI」按钮，点击「重新检查」后 gh 已被识别）。`gh` 已安装但**未登录**：因为推送改走 SSH，不需要 gh 登录态；若以后要用 Orca 内的 PR 状态、Checks、Issues 等 hosted review 功能，再执行 `gh auth login`（或提供 PAT）并重启 Orca 拾取凭据。

---

## 9. 常用命令速查

```bash
# Bot
orca bot list
orca bot chats --bot "项目经理/协调者"

# 编排（外部 shell 用 --run / --from；Orca 终端内可直接用）
orca orchestration run-list --json
orca orchestration task-list --run run_5e514aa42d95 --json
orca orchestration gate-list  --run run_5e514aa42d95 --json
orca orchestration check --run run_5e514aa42d95
orca orchestration worker-start --task <taskId> --worktree new-child --name <name> --agent claude|codex --setup run --json
orca orchestration gate-resolve --id <gateId> --resolution 通过 --json
orca skills get orchestration --full          # 编排命令完整指南

# 终端
orca terminal list --json
orca terminal create --worktree "path:<repo>" --title <title> --keep-open --command "<cmd>" --json
orca terminal read --terminal <handle> --json        # --screen 看渲染画面
orca terminal send --terminal <handle> --text "<cmd>" --enter --json

# 界面自动化（需要前台授权）
orca computer get-app-state --app Orca --window-id <id> --no-screenshot
orca computer click --app Orca --window-id <id> --element-index <n> --restore-window

# Git / GitHub
git status -sb; git remote -v; git ls-remote origin
ssh -T git@github.com
gh auth status -h github.com
bash orca/push-to-github.sh bruce-kop/login-system
```

---

## 10. 当前运行状态（快照，2027-01-01 13:18）

- **编排**：8 个主任务 + 3 个修正任务全部 `completed`；2 道决策门均 `resolved`。
- **测试**：`docs/test-report.md` 复测 26/26 PASS；D1（Redis 计数脚本参数类型）、D2（信任可伪造 X-Forwarded-For）已修复复测，遗留 D3（重复安全响应头）低危非阻塞；门禁结论**允许提交 GitHub**。
- **代码**：`main` 与 `origin/main` 同步，最新提交 `2992785 T7: 复测通过，门禁允许提交 GitHub（26/26）`；T8 交付已完成。
- **GitHub**：`refs/heads/main` 已存在；本地另有 7 个 worker 分支。
- **Orca 源码控制面板**：「没有更改 / 没有领先于 main 的更改」，无失败提示。
- **`gh`**：已安装、Orca 已识别，但未登录（不影响 SSH 推送）。

---

## 11. FAQ

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `run_required: No Run is bound` | 从外部 shell 调编排命令，没有绑定 Run | 加 `--run run_5e514aa42d95`，或在 Orca 终端里执行 |
| `no_active_sender_terminal` | 编排命令需要 `ORCA_TERMINAL_HANDLE` | 在 Orca 内置终端执行，或传 `--from <handle>` |
| `orca bot create --offer` 提示 `Run this from a bot's chat.` | 该命令只能在 Bot 聊天中运行 | 有 Bot 后从聊天执行；无 Bot 时用 Orca UI 新建 |
| Bot 不改文件 | 默认 SOUL.md 带只读限制 | 用 `orca/roles/*.md` 覆写 SOUL.md（见 §5.2） |
| `could not read Username` / 403 | Git 无凭据或 token 缺 `repo` scope | 走 SSH over 443；或 `gh auth login` + `gh auth setup-git` |
| `Failed to connect to github.com port 443` | 网络波动，直连不通 | 确认 `~/.ssh/config` 的 443 映射与公钥已添加，重试 |

---

## 12. 从零重建清单

1. 装/确认 Orca 桌面端运行，链接 CLI 到 `~/.local/bin/orca`。
2. 初始化 Git 仓库（`main` 分支），写入 `AGENTS.md`、`orca.yaml`、`docs/workflow.md`、`docs/templates/`、`orca/roles/`、`orca/tasks/`、`orca/*.sh`、`.gitignore` 等。
3. `orca repo add --path <repo> --kind git` 注册仓库。
4. 创建 6 个角色 Bot（UI 或 `bot-create-commands.txt`），并把角色规范写入各自 SOUL.md。
5. 在 Orca 终端执行 `bash orca/init-run.sh`，得到 Run/Task/Gate 与 `orca/.run-env`。
6. 配置 GitHub：生成 SSH key → 配 `~/.ssh/config` → GitHub 添加公钥 → `git remote set-url origin git@github.com:<owner>/<repo>.git`。
7. 把基本需求发给「项目经理/协调者」Bot，按 T1→T8 派发 worker，每阶段 `orchestration check` 处理收件箱与决策门。
8. 测试门禁通过后 `bash orca/push-to-github.sh <owner>/<repo>` 或在 Orca 内 Commit & Push。
