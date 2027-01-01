任务 R6：注册功能联调与回归测试（角色：测试工程师，agent: claude）
输入：`docs/register/prd-addendum.md`、`docs/register/architecture-addendum.md`、`docs/test-report.md`、`docs/templates/05-test-report.md`、前后端交付物、`AGENTS.md`、`orca/roles/05-qa.md`。
目标：执行注册功能单元/接口/联调/安全测试（重复注册、弱密码、验证码错误与过期、限流、枚举防护、密码不回显），并回归首版登录 26 项用例确保无退化；记录缺陷、推动修复与复测，给出门禁结论。
文件作用域：仅可写 `docs/register/test-report.md`（缺陷修复由对应角色在自己的作用域内完成，本角色不直接改代码）。
交付物：`docs/register/test-report.md`，含用例清单、通过率、缺陷清单与 `[x] 允许合并` 或 `[ ] 阻断修复` 门禁结论；完成后发送 worker_done，携带 taskId 与 dispatchId。
停止条件：存在未修复阻断缺陷或未回归首版用例时不得勾选「允许合并」；不得覆盖 `docs/test-report.md`。
