任务 T4：后端开发（角色：后端开发，agent: codex）
输入：docs/prd.md、docs/architecture.md、AGENTS.md、orca/roles/02-backend.md。
目标：在 backend/ 实现 Spring Boot 3.x 登录认证服务：用户模型与 MySQL 持久化、Spring Security + JWT、BCrypt 密码、Redis 验证码/失败计数与限流/令牌黑名单、统一响应与错误码、登录审计、单元测试与 MockMvc 接口测试。
文件作用域：仅 backend/。
交付物：可编译工程、DDL/迁移、测试与启动说明；本地验证 `mvn test` 通过；发送 worker_done 附接口清单与验证结果，携带 taskId 与 dispatchId。
停止条件：不得修改 frontend/、部署文件或他人阶段文档；接口契约变更须先经协调者确认。
