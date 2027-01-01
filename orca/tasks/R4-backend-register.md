任务 R4：用户注册后端接口（角色：后端开发，agent: codex）
输入：`docs/prd.md`、`docs/architecture.md`、`docs/register/prd-addendum.md`、`docs/register/architecture-addendum.md`、`AGENTS.md`、`orca/roles/02-backend.md`。
目标：在 `backend/` 增加注册接口：用户名/邮箱唯一性校验、BCrypt 密码存储、Redis 图形/邮箱验证码与校验、重复提交与限流、统一响应与错误码、注册审计；补单元测试与 MockMvc 接口测试；不改动既有登录接口行为与已通过的测试。
文件作用域：仅 `backend/`。
交付物：可编译工程、DDL/迁移、增量接口清单与测试说明；本地验证 `mvn test` 通过；完成后发送 worker_done 附接口清单、验证结果与未决风险，携带 taskId 与 dispatchId。
停止条件：不得修改 `frontend/`、部署文件、`docs/` 下非本任务文档；接口契约变更须先经协调者确认；注册与登录链路冲突立即上报。
