任务 T6：Docker 与部署配置（角色：运维工程师，agent: codex）
输入：docs/architecture.md、backend/ 与 frontend/ 的构建说明、AGENTS.md、orca/roles/04-devops.md。
目标：编写 backend/Dockerfile、frontend/Dockerfile、nginx/default.conf、docker-compose.yml（mysql/redis/backend/frontend）、.env.example、.dockerignore 与部署说明；健康检查、卷持久化、非 root 运行、密钥只从环境变量注入。
文件作用域：Dockerfile*、docker-compose.yml、nginx/、.env.example、.dockerignore、docs/deployment.md。
交付物：校验 `docker compose config`；如本机 Docker 守护进程不可用，明确列出未验证项；发送 worker_done，携带 taskId 与 dispatchId。
停止条件：不得提交真实密码或密钥；不得修改业务源代码。
