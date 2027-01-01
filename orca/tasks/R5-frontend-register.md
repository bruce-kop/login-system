任务 R5：用户注册前端页面（角色：前端开发，agent: claude）
输入：`docs/prd.md`、`docs/register/prd-addendum.md`、`docs/register/architecture-addendum.md`、`AGENTS.md`、`orca/roles/03-frontend.md`。
目标：在 `frontend/` 增加注册页与路由、表单校验（用户名/邮箱/密码/确认密码/验证码）、请求封装与错误态/加载态处理、注册成功引导至登录页、响应式样式；保持既有登录页与交互不变。
文件作用域：仅 `frontend/`。
交付物：注册页与相关组件、构建验证结果；本地验证 `npm run build` 通过；完成后发送 worker_done 附页面功能清单、验证结果与未决风险，携带 taskId 与 dispatchId。
停止条件：不得修改 `backend/`、部署文件、`docs/` 下非本任务文档；接口字段与架构增量不一致时先向协调者提问。
