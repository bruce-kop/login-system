任务 R1：用户注册功能用户故事（角色：产品经理，agent: claude）
输入：用户给出的注册功能基本需求（由协调者转交本任务 spec）、`docs/user-story.md`、`docs/prd.md`、`docs/templates/01-user-story.md`、`AGENTS.md`。
目标：以产品经理视角把注册需求拆成用户角色、用户故事列表、每条故事的验收标准、异常与边界（重复用户名/邮箱、弱密码、验证码错误或过期、频繁提交）、范围外事项，并列出需用户拍板的决策点。
文件作用域：仅可写 `docs/register/user-story.md`。
交付物：`docs/register/user-story.md`；完成后发送 worker_done，附需求澄清问题与关键假设，携带 taskId 与 dispatchId。
停止条件：需求存在重大歧义（尤其是密码策略、验证码形式、是否需邮箱激活）时先向协调者提问，不自行臆造业务规则；不得修改首版 `docs/` 文档或任何代码。
