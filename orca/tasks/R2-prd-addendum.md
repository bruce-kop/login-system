任务 R2：注册功能 PRD 补充与验收标准（角色：产品经理，agent: claude）
输入：`docs/register/user-story.md`、`docs/prd.md`、`docs/templates/02-prd.md`、`AGENTS.md`。
目标：在首版 PRD 基础上写增量补充：注册功能清单与优先级、字段与校验规则（用户名/邮箱/密码）、异常场景与错误码语义、安全需求（防枚举、限流、验证码、密码存储）、非功能需求与可验收标准；明确标注与首版登录 PRD 的关系，不重复抄录。
文件作用域：仅可写 `docs/register/prd-addendum.md`。
交付物：`docs/register/prd-addendum.md`；完成后发送 worker_done，附验收标准清单与未决风险，携带 taskId 与 dispatchId。
停止条件：安全边界或需求冲突未经协调者确认不得自行定稿；不得修改 `docs/prd.md` 或代码目录。
