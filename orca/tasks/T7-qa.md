任务 T7：联调与测试（角色：测试工程师，agent: claude）
输入：docs/prd.md、docs/architecture.md、docs/templates/05-test-report.md、已完成的 backend/、frontend/ 与 Docker 配置。
目标：执行后端单元与接口测试、前端交互测试、前后端联调与 Compose 端到端验证、安全测试（暴力破解/限流、SQL 注入、XSS、密码存储、日志脱敏、CORS），逐条核对 PRD 验收标准，将结果与缺陷写入 docs/test-report.md。
文件作用域：docs/test-report.md 与必要的测试脚本；不得修改业务代码。
交付物：docs/test-report.md，明确「允许/不允许提交 GitHub」的门禁结论；发送 worker_done，携带 taskId 与 dispatchId。
停止条件：关键用例未全部通过或存在高危安全缺陷时，门禁必须判定不通过，由协调者派回责任角色修复后复测。
