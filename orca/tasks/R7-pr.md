任务 R7：推分支并开 PR（角色：项目经理/协调者，agent: claude）
输入：`docs/register/test-report.md`（门禁结论）、`AGENTS.md`、`orca/roles/00-coordinator.md`、本分支全部增量产物。
目标：确认测试门禁为「允许合并」且无密钥入库后，执行 `git push -u origin register`，在 GitHub 建立 `register` → `main` 的 PR（网页建 PR 或用 `orca worktree set --worktree name:register --pr <n>` 关联），整理交付清单与验收结论向用户汇报。
文件作用域：仅 `docs/register/` 下的交付说明；不改动代码与首版文档。
交付物：远端 `refs/heads/register`、PR 链接与编号、交付清单；完成后发送 worker_done，携带 taskId 与 dispatchId。
停止条件：测试门禁未通过、存在未提交变更或密钥泄漏风险时禁止推送；禁止直接推送 `main`；`gh` 未登录时 `gh pr create` 不可用，改走 GitHub 网页。
