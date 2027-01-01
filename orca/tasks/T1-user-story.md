任务 T1：撰写用户故事（角色：产品经理，agent: claude）
输入：用户给出的登录页面系统基本需求（由协调者转交本任务 spec）；模板 docs/templates/01-user-story.md；约定 AGENTS.md。
目标：以产品经理经验把基本需求拆解为用户角色、用户故事列表、每条故事的验收标准、异常与边界、范围外事项。
文件作用域：仅可写 docs/user-story.md。
交付物：docs/user-story.md；完成后发送 worker_done，附上需求澄清问题与关键假设，携带 taskId 与 dispatchId。
停止条件：需求存在重大歧义时先向协调者提问，不自行臆造业务规则。
