任务 T5：前端开发（角色：前端开发，agent: claude）
输入：docs/prd.md、docs/architecture.md、AGENTS.md、orca/roles/03-frontend.md。
目标：在 frontend/ 实现 React 18 + TypeScript + Vite 登录页面：表单与校验、提交中状态、成功跳转、错误与限流提示、记住登录（以 PRD 为准）、响应式布局、API 地址环境变量化、基础交互测试。
文件作用域：仅 frontend/。
交付物：可构建工程与启动说明；本地验证 `npm install && npm run build` 通过；发送 worker_done 附功能清单与验证结果，携带 taskId 与 dispatchId。
停止条件：不得修改 backend/、部署文件或他人阶段文档；接口字段有歧义时向协调者提问。
