任务 T8：提交 GitHub 与交付验收（角色：项目经理/协调者，agent: claude）
输入：docs/test-report.md（T7 门禁通过）、全部阶段产物与代码、AGENTS.md。
目标：核对交付清单（用户故事、PRD、架构、前后端、Docker、测试报告）、检查无密钥/无敏感配置入库、完成分支合并与 GitHub 推送/PR，并向用户汇报交付结果。
文件作用域：全仓库（仅本任务允许 git 提交与推送）。
交付物：GitHub 提交或 PR 链接、交付清单与未决风险；发送 worker_done，携带 taskId 与 dispatchId。
停止条件：docs/test-report.md 门禁未通过时禁止推送 GitHub。
