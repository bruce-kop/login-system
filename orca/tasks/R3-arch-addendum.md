任务 R3：架构增量与 API 契约（角色：项目经理/协调者牵头，后端开发参与评审，agent: claude）
输入：`docs/register/prd-addendum.md`、`docs/architecture.md`、`docs/templates/03-architecture.md`、`AGENTS.md`、`orca/roles/00-coordinator.md`。
目标：产出注册功能架构增量：注册接口契约（路径、请求/响应、错误码）、数据模型变更与迁移、Redis 键设计与验证码/限流/黑名单策略、JWT 与既有登录链路的关系、前后端交互时序、部署配置是否需要变更、对首版架构的影响与风险；明确 R4/R5 的文件作用域与接口边界。
文件作用域：仅可写 `docs/register/architecture-addendum.md`。
交付物：`docs/register/architecture-addendum.md`；完成后发送 worker_done，附并行派发建议与未决风险，携带 taskId 与 dispatchId。
停止条件：架构评审决策门未通过前不得派发 R4/R5；接口契约变更须经协调者确认；不得修改 `docs/architecture.md` 或代码目录。
