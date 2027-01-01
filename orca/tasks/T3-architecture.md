任务 T3：总体技术架构设计（角色：协调者牵头，后端与运维参与评审，agent: claude）
输入：docs/prd.md（T2 产物）；模板 docs/templates/03-architecture.md；约定 AGENTS.md。
目标：锁定技术栈 Spring Boot 3.x + MySQL 8 + Redis + React 18/TypeScript/Vite + Docker Compose；给出部署拓扑、数据模型、API 契约、认证时序、安全设计，以及 T4/T5/T6 的任务拆分与文件作用域。
文件作用域：仅可写 docs/architecture.md 与 docs/task-breakdown.md。
交付物：docs/architecture.md、docs/task-breakdown.md；完成后发送 worker_done 请求架构评审决策门，携带 taskId 与 dispatchId。
停止条件：不得替换锁定技术栈；接口契约必须明确到前后端可无歧义并行开发。
